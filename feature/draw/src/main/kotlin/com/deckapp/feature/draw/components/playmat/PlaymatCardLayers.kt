package com.deckapp.feature.draw.components.playmat

import com.deckapp.core.model.PlaymatCardPlacement

private const val CARD_W = 120f
private const val CARD_H = 180f
private const val COVER_RATIO = 0.35f
private const val MAX_CARDS_FOR_COVER_SCAN = 300

/**
 * Cartas tapadas: otra carta con zIndex mayor cubre al menos el 35 % de su area
 * (aproximacion con rectangulos sin rotar). Con mas de 300 cartas no se calcula, por rendimiento.
 */
internal fun coveredCardIds(cards: List<PlaymatCardPlacement>): Set<Long> {
    if (cards.size < 2 || cards.size > MAX_CARDS_FOR_COVER_SCAN) return emptySet()
    val covered = hashSetOf<Long>()
    for (below in cards) {
        for (above in cards) {
            if (above.cardId == below.cardId || above.zIndex <= below.zIndex) continue
            val w = minOf(below.x, above.x) + CARD_W - maxOf(below.x, above.x)
            val h = minOf(below.y, above.y) + CARD_H - maxOf(below.y, above.y)
            if (w > 0f && h > 0f && (w * h) / (CARD_W * CARD_H) >= COVER_RATIO) {
                covered += below.cardId
                break
            }
        }
    }
    return covered
}

/** Nuevo zIndex para llevar [cardId] al frente (true) o al fondo (false); null si ya esta ahi. */
internal fun nextLayerZIndex(cards: List<PlaymatCardPlacement>, cardId: Long, toFront: Boolean): Int? {
    val current = cards.firstOrNull { it.cardId == cardId } ?: return null
    val others = cards.filter { it.cardId != cardId }
    if (others.isEmpty()) return null
    return if (toFront) {
        val max = others.maxOf { it.zIndex }
        if (current.zIndex > max) null else max + 1
    } else {
        val min = others.minOf { it.zIndex }
        if (current.zIndex < min) null else min - 1
    }
}
