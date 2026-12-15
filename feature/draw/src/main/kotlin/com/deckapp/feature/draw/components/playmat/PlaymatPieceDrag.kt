package com.deckapp.feature.draw.components.playmat

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import android.view.HapticFeedbackConstants
import com.deckapp.core.ui.theme.LocalGeneralPreferences
import kotlinx.coroutines.withTimeoutOrNull

/** One screen-space origin per gesture; camera movement is compensated exactly once. */
@Composable
internal fun Modifier.playmatPieceDrag(
    id: Any, x: Float, y: Float, enabled: Boolean = true,
    onDragging: (Boolean) -> Unit,
    onPreview: (Float, Float) -> Unit,
    onCommit: (Float, Float) -> Unit,
    onTap: ((Offset) -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    onStarted: (Offset) -> Unit = {},
    onPointer: (Offset, Offset) -> Unit = { _, _ -> }
): Modifier {
    var coordinates by remember(id) { mutableStateOf<LayoutCoordinates?>(null) }
    val latestCoordinates by rememberUpdatedState(coordinates)
    val environment by rememberUpdatedState(LocalPlaymatGestureEnvironment.current)
    val options by rememberUpdatedState(LocalPlaymatOptions.current)
    val currentPosition by rememberUpdatedState(Offset(x, y))
    val preview by rememberUpdatedState(onPreview)
    val commit by rememberUpdatedState(onCommit)
    val draggingChanged by rememberUpdatedState(onDragging)
    val tapped by rememberUpdatedState(onTap)
    val held by rememberUpdatedState(onLongPress)
    val started by rememberUpdatedState(onStarted)
    val pointerChanged by rememberUpdatedState(onPointer)
    val density = LocalDensity.current.density
    val view = LocalView.current
    val haptics by rememberUpdatedState(LocalGeneralPreferences.current.hapticsEnabled && !LocalPlaymatOptions.current.batterySaver)
    val gestureEpoch = LocalPlaymatGestureEpoch.current
    val qol = LocalPlaymatQol.current
    val deckFrame = LocalPlaymatDeckFrame.current
    val guideEntries by rememberUpdatedState(qol.entries)
    val movementEnabled = enabled && (!options.protectedTable || id.toString().startsWith("draw:"))
    DisposableEffect(id, qol) { onDispose { qol.cardBounds.remove(id.toString()); qol.pieceSizes.remove(id.toString()) } }
    return onGloballyPositioned {
        coordinates = it
        if (id.toString().startsWith("card:")) qol.cardBounds[id.toString()] = it.boundsInWindow()
        if (!id.toString().startsWith("draw:") && !id.toString().startsWith("zone:")) {
            qol.pieceSizes[id.toString()] = if (id.toString().startsWith("deck:")) androidx.compose.ui.geometry.Size(120f * density, 180f * density)
                else androidx.compose.ui.geometry.Size(it.size.width / environment.zoom, it.size.height / environment.zoom)
        }
    }.pointerInput(id, movementEnabled, gestureEpoch) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            val origin = currentPosition
            val initialCamera = environment.camera
            val zoom = environment.zoom.coerceAtLeast(0.1f)
            fun screen(point: Offset) = latestCoordinates?.takeIf { it.isAttached }?.localToWindow(point) ?: point
            val firstScreen = screen(down.position)
            var lastScreen = firstScreen
            var dragging = false
            var longPress = false
            var released = false
            var committed = false
            var target = origin
            fun guided(raw: Offset): Offset {
                if (!options.alignmentGuides || id.toString().startsWith("draw:")) return raw
                val companions = qol.groupedMembers[id.toString()].orEmpty() - id.toString()
                val measured = guideEntries.filter { it.id !in companions }.map { entry ->
                    qol.pieceSizes[entry.id]?.let { size -> entry.copy(bounds = androidx.compose.ui.geometry.Rect(
                        entry.bounds.left, entry.bounds.top, entry.bounds.left + size.width, entry.bounds.top + size.height)) } ?: entry
                }
                val match = findPlaymatGuides(id.toString(), raw, measured, 8f * density / zoom)
                qol.guideX = match.x; qol.guideY = match.y; qol.equalSpacing = match.equalSpacing
                return if (options.magneticGuides) match.position else raw
            }
            var lastFrame = SystemClock.uptimeMillis()
            try {
                while (true) {
                    val now = SystemClock.uptimeMillis()
                    val wait = if (dragging) { if (options.batterySaver) 33L else 16L }
                        else if (!longPress && held != null) (viewConfiguration.longPressTimeoutMillis - (now - down.uptimeMillis)).coerceAtLeast(1L)
                        else null
                    val event = if (wait == null) awaitPointerEvent() else withTimeoutOrNull(wait) { awaitPointerEvent() }
                    if (event != null) {
                        if (event.changes.count { it.pressed } > 1) break
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed && (!change.pressed || change.position != change.previousPosition)) break
                        lastScreen = screen(change.position)
                        if (!change.pressed) {
                            if (dragging) {
                                target = guided(origin + (lastScreen - firstScreen - (environment.camera - initialCamera)) / zoom)
                                preview(target.x, target.y)
                            }
                            released = true
                            if (dragging || longPress || tapped != null) change.consume()
                            break
                        }
                        if (!dragging && !longPress && (lastScreen - firstScreen).getDistance() >= viewConfiguration.touchSlop) {
                            if (!movementEnabled) { change.consume(); break }
                            dragging = true
                            lastFrame = SystemClock.uptimeMillis()
                            if (haptics) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            draggingChanged(true)
                            started(Offset((firstScreen.x - environment.bounds.left - initialCamera.x) / zoom,
                                (firstScreen.y - environment.bounds.top - initialCamera.y) / zoom))
                        }
                        if (dragging || longPress) change.consume()
                    } else if (!dragging && !longPress && held != null) {
                        longPress = true
                        if (haptics) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        held?.invoke()
                    }
                    if (dragging) {
                        val env = environment
                        val dt = ((SystemClock.uptimeMillis() - lastFrame).coerceIn(1L, 40L)) / 1000f
                        lastFrame = SystemClock.uptimeMillis()
                        val band = 56f * density
                        fun velocity(value: Float, extent: Float): Float {
                            if (extent <= band * 2) return 0f
                            return when {
                                value < band -> ((band - value) / band).coerceIn(0f, 1f)
                                value > extent - band -> -((value - extent + band) / band).coerceIn(0f, 1f)
                                else -> 0f
                            } * 420f * density * dt
                        }
                        val pan = if (deckFrame?.hover != null) Offset.Zero else Offset(velocity(lastScreen.x - env.bounds.left, env.bounds.width),
                            velocity(lastScreen.y - env.bounds.top, env.bounds.height))
                        if (pan != Offset.Zero) env.panBy(pan.x, pan.y)
                        target = guided(origin + (lastScreen - firstScreen - (env.camera + pan - initialCamera)) / zoom)
                        preview(target.x, target.y)
                        pointerChanged(lastScreen, target)
                    }
                }
                if (released && dragging) {
                    commit(target.x, target.y); committed = true
                    if (haptics) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                }
                else if (released && !longPress) {
                    val point = Offset(
                    (lastScreen.x - environment.bounds.left - environment.camera.x) / zoom,
                    (lastScreen.y - environment.bounds.top - environment.camera.y) / zoom)
                    if (!qol.interceptTap(id.toString(), lastScreen)) tapped?.invoke(point)
                }
            } finally {
                qol.clearGuides()
                draggingChanged(false)
                if (dragging && !committed) preview(currentPosition.x, currentPosition.y)
            }
        }
    }
}
