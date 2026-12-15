package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.gestures.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.*

/** Two fingers own the gesture until every finger is lifted, even when starting on a piece. */
@Composable
internal fun Modifier.playmatCanvasGestures(
    isRulerActive: Boolean, surfaceId: String, cameraX: Float, cameraY: Float, cameraZoom: Float,
    rulerStartPos: Offset?, connectingSourceEndpointId: String?,
    onRulerPositionsChanged: (Offset?, Offset?) -> Unit,
    onTransform: (Offset, Float, Offset) -> Unit,
    onTransformEnd: () -> Unit,
    onCancelConnection: () -> Unit, onCanvasTap: (Offset) -> Unit,
    onMultiTouch: () -> Unit = {}, gestureEpoch: Int = 0, interactive: Boolean = true,
    allowTransformAt: (Offset) -> Boolean = { true }
): Modifier {
    val transformAllowed by rememberUpdatedState(allowTransformAt)
    val currentCamera by rememberUpdatedState(Triple(cameraX, cameraY, cameraZoom))
    val transform by rememberUpdatedState(onTransform)
    val canvasTapped by rememberUpdatedState(onCanvasTap)
    val currentRuler by rememberUpdatedState(rulerStartPos)
    val currentConnection by rememberUpdatedState(connectingSourceEndpointId)
    return pointerInput(surfaceId, gestureEpoch, interactive, isRulerActive) {
    if (!interactive) return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!transformAllowed(down.position)) return@awaitEachGesture
        var multi = false
        var childOwnsGesture = false
        var accumulated = Offset.Zero
        var panning = false
        // Con dos dedos, el zoom solo se activa tras superar el umbral de toque: asi un paneo
        // a dos dedos no cambia la escala por el ruido natural de los dedos en pantallas chicas.
        var zoomActive = false
        var zoomMotion = 0f
        var pinchBase = 1f
        try {
            while (true) {
                val initial = awaitPointerEvent(PointerEventPass.Initial)
                if (initial.changes.count { it.pressed } >= 2 && !multi) {
                    multi = true
                    onMultiTouch()
                }
                if (multi) {
                    val pan = initial.calculatePan()
                    val rawZoom = initial.calculateZoom()
                    val center = initial.calculateCentroid(useCurrent = false)
                    val fingers = initial.changes.count { it.pressed }
                    var zoom = 1f
                    if (fingers >= 2) {
                        if (zoomActive) zoom = rawZoom
                        else {
                            pinchBase *= rawZoom
                            val spread = initial.calculateCentroidSize(useCurrent = false)
                            zoomMotion += kotlin.math.abs(1f - rawZoom) * spread
                            if (kotlin.math.abs(1f - pinchBase) * spread > viewConfiguration.touchSlop || zoomMotion > viewConfiguration.touchSlop * 2f) {
                                zoomActive = true
                                zoom = pinchBase
                            }
                        }
                    }
                    if (center != Offset.Unspecified) transform(pan, zoom, center)
                    initial.changes.forEach { it.consume() }
                } else {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change != null && change.pressed) {
                        val delta = change.position - change.previousPosition
                        if (delta != Offset.Zero && change.isConsumed) childOwnsGesture = true
                        if (!childOwnsGesture) {
                            if (isRulerActive) {
                                val (x, y, zoom) = currentCamera
                                val start = Offset((down.position.x - x) / zoom, (down.position.y - y) / zoom)
                                if (delta != Offset.Zero) onRulerPositionsChanged(start, Offset((change.position.x - x) / zoom, (change.position.y - y) / zoom))
                            } else {
                                accumulated += delta
                                if (!panning && accumulated.getDistance() >= viewConfiguration.touchSlop) {
                                    panning = true
                                    transform(accumulated, 1f, change.position)
                                } else if (panning) transform(delta, 1f, change.position)
                            }
                            if (panning || isRulerActive) change.consume()
                        }
                    }
                }
                if (initial.changes.none { it.pressed }) break
            }
        } finally { onTransformEnd() }
    }
}.pointerInput(surfaceId, gestureEpoch, interactive) {
    if (!interactive) return@pointerInput
    detectTapGestures { position ->
        when {
            currentRuler != null -> onRulerPositionsChanged(null, null)
            currentConnection != null -> onCancelConnection()
            else -> canvasTapped(position)
        }
    }
}
}
