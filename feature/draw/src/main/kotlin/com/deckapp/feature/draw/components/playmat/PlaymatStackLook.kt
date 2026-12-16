package com.deckapp.feature.draw.components.playmat

import kotlin.math.max

/** Capas visibles bajo un mazo o descarte: crece de forma escalonada, hasta 6. */
internal fun playmatStackLayers(cardCount: Int): Int = when {
    cardCount <= 0 -> 0
    cardCount <= 2 -> 1
    cardCount <= 6 -> 2
    cardCount <= 14 -> 3
    cardCount <= 26 -> 4
    cardCount <= 45 -> 5
    else -> 6
}

/** Desfase en px de una capa. No baja de [minPx] para que el grosor se vea con zoom bajo. */
internal fun playmatStackLayerOffsetPx(layer: Int, zoom: Float, density: Float): Float =
    layer * max(2.5f * zoom * density, 1.5f * density)

/** Quedan pocas cartas: el mazo se avisa en otro color. */
internal fun isDeckRunningLow(available: Int, total: Int): Boolean =
    available in 1..3 || (total >= 20 && available > 0 && available * 5 <= total)
