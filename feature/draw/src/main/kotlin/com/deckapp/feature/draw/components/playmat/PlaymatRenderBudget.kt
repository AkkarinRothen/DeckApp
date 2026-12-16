package com.deckapp.feature.draw.components.playmat

import androidx.compose.ui.geometry.Rect
import kotlin.math.ceil
import kotlin.math.floor

/** Cartas visibles a partir de las cuales la mesa baja el nivel de detalle (sombras, banners). */
internal const val PLAYMAT_LOW_DETAIL_CARD_COUNT = 60

/** Con zoom bajo las cartas son chicas: no vale la pena dibujar sombra ni banner de pista. */
internal const val PLAYMAT_LOW_DETAIL_ZOOM = 0.5f

internal fun playmatLowDetail(visibleCardCount: Int, zoom: Float): Boolean =
    visibleCardCount > PLAYMAT_LOW_DETAIL_CARD_COUNT || zoom < PLAYMAT_LOW_DETAIL_ZOOM

/**
 * Redondea hacia afuera el rectangulo visible a multiplos de [step]. Asi el conjunto de piezas
 * visibles solo se recalcula cuando la camara cruza un escalon y no en cada fotograma del paneo.
 */
internal fun quantizeWorldBounds(bounds: Rect, step: Float = 128f): Rect = Rect(
    floor(bounds.left / step) * step, floor(bounds.top / step) * step,
    ceil(bounds.right / step) * step, ceil(bounds.bottom / step) * step
)
