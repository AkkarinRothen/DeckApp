package com.deckapp.feature.draw.components.playmat

import com.deckapp.core.model.PlaymatSurface
import kotlin.math.hypot

/** Distancia maxima (unidades del mundo) entre centros para sugerir apilar. */
internal const val STACK_SUGGESTION_DISTANCE = 45f

/**
 * Carta de la mesa sobre la que quedo suelta [movedCardId] (centro en [centerX], [centerY]).
 * Ignora cartas fijas o en grupos bloqueados; devuelve la mas cercana o null.
 */
internal fun findStackTarget(surface: PlaymatSurface, movedCardId: Long, centerX: Float, centerY: Float): Long? {
    val locked = surface.groups.filter { it.isLocked }.mapTo(hashSetOf()) { it.id }
    return surface.cards
        .filter { it.cardId != movedCardId && !it.isPinned && it.clusterId !in locked }
        .map { it.cardId to hypot(it.x + 60f - centerX, it.y + 90f - centerY) }
        .filter { it.second <= STACK_SUGGESTION_DISTANCE }
        .minByOrNull { it.second }
        ?.first
}
