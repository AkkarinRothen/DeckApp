package com.deckapp.feature.draw.components.playmat

import com.deckapp.core.model.Card
import com.deckapp.core.model.PlaymatSurface
import kotlin.math.hypot

internal enum class PlaymatDropKind { TABLE, DECK, DISCARD }
internal data class PlaymatDropIntent(val kind: PlaymatDropKind, val label: String, val deckId: Long? = null)

/** The preview and release share the same nearest-target rule. */
internal fun resolvePlaymatDrop(surface: PlaymatSurface, card: Card, centerX: Float, centerY: Float): PlaymatDropIntent {
    val origin = card.originDeckId ?: card.stackId
    val hidden = surface.groups.filter { it.isHidden }.mapTo(hashSetOf()) { it.id }
    val deck = surface.decks.firstOrNull { it.stackId == origin && it.isVisibleOnPlaymat }
    val candidates = if (deck == null) emptyList() else buildList {
        if (deck.groupId !in hidden) add(hypot(deck.x + 60f - centerX, deck.y + 90f - centerY) to PlaymatDropKind.DECK)
        if (deck.discardGroupId !in hidden) add(hypot((deck.discardX ?: deck.x + 150f) + 60f - centerX, (deck.discardY ?: deck.y) + 90f - centerY) to PlaymatDropKind.DISCARD)
    }
    candidates.filter { it.first <= 85f }.minByOrNull { it.first }?.second?.let { kind ->
        return PlaymatDropIntent(kind, if (kind == PlaymatDropKind.DECK) "Devolver al mazo" else "Descartar", origin)
    }
    val zone = surface.zones.asReversed().firstOrNull { centerX in it.x..(it.x + it.width) && centerY in it.y..(it.y + it.height) }
    return PlaymatDropIntent(PlaymatDropKind.TABLE, zone?.let { "Colocar en ${it.name}" } ?: "Colocar en mesa")
}
