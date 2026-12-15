package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.deckapp.core.model.Card
import com.deckapp.core.model.CardAspectRatio
import com.deckapp.feature.draw.components.CardItem
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** Geometría pura del abanico: separación entre cartas y carta bajo un punto. */
internal object PlaymatHandFanLayout {
    /** Distancia horizontal entre cartas consecutivas; se solapan cuando no caben. */
    fun step(count: Int, cardWidth: Float, available: Float, naturalGap: Float, minStep: Float): Float {
        if (count <= 1) return 0f
        val fit = (available - cardWidth) / (count - 1)
        return fit.coerceAtMost(cardWidth + naturalGap).coerceAtLeast(minStep)
    }

    fun totalWidth(count: Int, cardWidth: Float, step: Float) = if (count <= 0) 0f else cardWidth + step * (count - 1)

    /** Índice de la carta cuyo tramo visible contiene [x] (coordenadas del abanico); la última se muestra completa. */
    fun indexAt(x: Float, count: Int, cardWidth: Float, step: Float, startX: Float): Int {
        if (count <= 0) return -1
        if (step <= 0f) return 0
        return (((x - startX) / step).toInt()).coerceIn(0, count - 1)
    }
}

/**
 * Mano en abanico. Mantener presionada una carta la agranda sobre la bandeja sin soltarla de la mano;
 * deslizar de lado cambia la carta agrandada; deslizar hacia arriba la arrastra a la mesa.
 * Un toque corto conserva la acción de siempre ([onCardClick]).
 */
@Composable
internal fun PlaymatHandFan(
    cards: List<Card>,
    deckAspectRatios: Map<Long, CardAspectRatio>,
    deckBackImages: Map<Long, String?>,
    draggedCardId: Long?,
    onCardClick: (Long) -> Unit,
    onDiscardCard: (Long) -> Unit,
    onRotateCard: (Long) -> Unit,
    onHandCardDragChanged: (PlaymatHandCardDrag?) -> Unit,
    onDropHandCard: (PlaymatHandCardDrag) -> Unit,
    cardWidth: Dp,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val cardWidthPx = with(density) { cardWidth.toPx() }
    val minStepPx = with(density) { 22.dp.toPx() }
    val gapPx = with(density) { 10.dp.toPx() }
    val latestCards by rememberUpdatedState(cards)
    val latestDragChanged by rememberUpdatedState(onHandCardDragChanged)
    val latestDrop by rememberUpdatedState(onDropHandCard)
    val latestClick by rememberUpdatedState(onCardClick)
    var peekId by remember { mutableStateOf<Long?>(null) }
    var containerOrigin by remember { mutableStateOf(Offset.Zero) }
    var containerWidthPx by remember { mutableStateOf(0f) }
    var containerHeightPx by remember { mutableStateOf(0f) }

    val count = cards.size
    val step = PlaymatHandFanLayout.step(count, cardWidthPx, containerWidthPx, gapPx, minStepPx)
    val startX = (containerWidthPx - PlaymatHandFanLayout.totalWidth(count, cardWidthPx, step)) / 2f
    val cardHeightDp = cardWidth * 1.5f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(cardHeightDp + 28.dp)
            .onGloballyPositioned {
                containerOrigin = it.positionInWindow()
                containerWidthPx = it.size.width.toFloat()
                containerHeightPx = it.size.height.toFloat()
            }
            .pointerInput(count, step, startX, cardWidthPx) {
                val slop = viewConfiguration.touchSlop
                val peekDelay = 140L
                val liftToDrag = 36.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    down.consume()
                    val pointerId = down.id
                    var index = PlaymatHandFanLayout.indexAt(down.position.x, latestCards.size, cardWidthPx, step, startX)
                    var peeking = false
                    var dragging = false
                    var last = down.position
                    var cardId = latestCards.getOrNull(index)?.id ?: return@awaitEachGesture
                    var tapCandidate = true
                    var dragEnded = false
                    try {
                        while (true) {
                            val timeout = if (!peeking && !dragging) {
                                (peekDelay - (android.os.SystemClock.uptimeMillis() - down.uptimeMillis)).coerceAtLeast(0L)
                            } else Long.MAX_VALUE
                            val event = withTimeoutOrNull(timeout) { awaitPointerEvent(PointerEventPass.Initial) }
                            if (event == null) {
                                peeking = true; tapCandidate = false; peekId = cardId
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            change.consume()
                            last = change.position
                            if (!change.pressed) {
                                if (dragging) {
                                    val card = latestCards.firstOrNull { it.id == cardId }
                                    if (card != null) {
                                        val left = startX + index * step
                                        latestDrop(
                                            PlaymatHandCardDrag(
                                                cardId = cardId,
                                                pointerInWindow = containerOrigin + last,
                                                grabFraction = Offset(((last.x - left) / cardWidthPx).coerceIn(0f, 1f), 0.5f)
                                            )
                                        )
                                    }
                                    dragEnded = true
                                } else if (tapCandidate) latestClick(cardId)
                                break
                            }
                            val dx = last.x - down.position.x
                            val dy = last.y - down.position.y
                            if (dragging) {
                                latestDragChanged(
                                    PlaymatHandCardDrag(cardId, containerOrigin + last,
                                        Offset(((last.x - (startX + index * step)) / cardWidthPx).coerceIn(0f, 1f), 0.5f))
                                )
                            } else if (-dy > liftToDrag && -dy > abs(dx)) {
                                dragging = true; tapCandidate = false; peeking = false; peekId = null
                                latestDragChanged(
                                    PlaymatHandCardDrag(cardId, containerOrigin + last,
                                        Offset(((last.x - (startX + index * step)) / cardWidthPx).coerceIn(0f, 1f), 0.5f))
                                )
                            } else if (abs(dx) > slop) {
                                tapCandidate = false
                                peeking = true
                                val newIndex = PlaymatHandFanLayout.indexAt(last.x, latestCards.size, cardWidthPx, step, startX)
                                latestCards.getOrNull(newIndex)?.let { index = newIndex; cardId = it.id; peekId = it.id }
                            }
                        }
                    } finally {
                        peekId = null
                        if (dragging && !dragEnded) latestDragChanged(null)
                    }
                }
            }
    ) {
        val center = (count - 1) / 2f
        cards.forEachIndexed { i, card ->
            val stackId = card.originDeckId ?: card.stackId
            val offsetPx = startX + i * step
            val tilt = if (count <= 1) 0f else ((i - center) / center.coerceAtLeast(1f)) * 6f
            val lift = if (count <= 1) 0f else abs(i - center) / center.coerceAtLeast(1f) * 10f
            val isPeeked = peekId == card.id
            CardItem(
                card = card,
                aspectRatio = deckAspectRatios[stackId] ?: CardAspectRatio.STANDARD,
                showTitle = false,
                backImagePath = deckBackImages[stackId],
                onClick = {},
                onDiscard = { onDiscardCard(card.id) },
                onReveal = {},
                onRollTable = {},
                onRotate = { onRotateCard(card.id) },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .width(cardWidth)
                    .offset { IntOffset(offsetPx.toInt(), with(density) { (lift + if (isPeeked) 0f else 10f).dp.roundToPx() }) }
                    .graphicsLayer {
                        rotationZ = tilt
                        alpha = if (draggedCardId == card.id) 0.42f else 1f
                        scaleX = if (isPeeked) 1.04f else 1f
                        scaleY = if (isPeeked) 1.04f else 1f
                    }
            )
        }

        val peeked = cards.firstOrNull { it.id == peekId }
        if (peeked != null) {
            val stackId = peeked.originDeckId ?: peeked.stackId
            Popup(
                alignment = Alignment.BottomCenter,
                offset = IntOffset(0, -(containerHeightPx.toInt() + with(density) { 8.dp.roundToPx() })),
                properties = PopupProperties(focusable = false, clippingEnabled = false)
            ) {
                CardItem(
                    card = peeked,
                    aspectRatio = deckAspectRatios[stackId] ?: CardAspectRatio.STANDARD,
                    showTitle = true,
                    backImagePath = deckBackImages[stackId],
                    onClick = {},
                    onDiscard = {},
                    onReveal = {},
                    onRollTable = {},
                    modifier = Modifier.width(210.dp)
                )
            }
        }
    }
}
