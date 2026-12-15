package com.deckapp.core.domain.usecase

import com.deckapp.core.model.*
import kotlin.math.ceil

/** Pure rules shared by drag, bulk moves, draws and generators. */
object PlaymatZoneRulesUseCase {
    fun zoneFor(surface: PlaymatSurface, card: PlaymatCardPlacement): PlaymatZone? =
        surface.zones.asReversed().firstOrNull { zone ->
            card.x + 60f in zone.x..(zone.x + zone.width) &&
                card.y + 90f in zone.y..(zone.y + zone.height)
        }

    data class Result(val surface: PlaymatSurface, val fullZoneName: String? = null)

    fun apply(before: PlaymatSurface, candidate: PlaymatSurface): Result {
        val oldOwners = before.cards.associate { it.cardId to zoneFor(before, it)?.id }
        val owners = candidate.cards.associate { it.cardId to zoneFor(candidate, it)?.id }
        val full = candidate.zones.firstOrNull { zone ->
            val count = owners.values.count { it == zone.id }
            val previous = oldOwners.values.count { it == zone.id }
            val capacity = zone.rules.cardCapacity
            capacity != null && count > capacity.coerceAtLeast(1) && count > previous
        }
        if (full != null) return Result(before, full.name)
        var cards = candidate.cards.map { card ->
            val zone = candidate.zones.firstOrNull { it.id == owners[card.cardId] }
            if (zone?.rules?.enterFaceDown == true && oldOwners[card.cardId] != zone.id)
                card.copy(isFaceUp = false) else card
        }
        var chips = candidate.tableChips
        val zones = candidate.zones.map { zone ->
            val previousZone = before.zones.firstOrNull { it.id == zone.id }
            val members = cards.filter { owners[it.cardId] == zone.id }
            fun chipZone(surface: PlaymatSurface, chip: PlaymatTableChip) = surface.zones.asReversed().firstOrNull {
                chip.x + 60f in it.x..(it.x + it.width) && chip.y + 30f in it.y..(it.y + it.height)
            }?.id
            val zoneChips = chips.filter { chipZone(candidate, it) == zone.id }
            val previousChipIds = before.tableChips.filter { chipZone(before, it) == zone.id }.map { it.id }.toSet()
            val chipsChanged = previousChipIds != zoneChips.map { it.id }.toSet()
            val membershipChanged = members.map { it.cardId }.toSet() != oldOwners.filterValues { it == zone.id }.keys
            if (!zone.rules.autoAlign || zone.isLocked ||
                (!membershipChanged && !chipsChanged && previousZone?.rules == zone.rules)) return@map zone
            // Preserve pinned cards and locked groups, reserving their occupied slots.
            val protected = members.filter { card -> card.isPinned || candidate.groups.any { it.id == card.clusterId && it.isLocked } }
            val columns = ((zone.width - 32f) / 140f).toInt().coerceAtLeast(1)
            val used = mutableSetOf<Int>()
            protected.forEach { card ->
                val column = ((card.x - zone.x - 16f) / 140f).toInt().coerceIn(0, columns - 1)
                val row = ((card.y - zone.y - 40f) / 200f).toInt().coerceAtLeast(0)
                used.add(row * columns + column)
            }
            val positions = mutableMapOf<Long, Pair<Float, Float>>()
            var slot = 0
            members.filterNot { it in protected }.forEach { card ->
                while (slot in used) slot++
                positions[card.cardId] = (zone.x + 16f + slot % columns * 140f) to (zone.y + 40f + slot / columns * 200f)
                used.add(slot++)
            }
            cards = cards.map { card -> positions[card.cardId]?.let { card.copy(x = it.first, y = it.second) } ?: card }
            val rows = ceil(((used.maxOrNull() ?: 0) + 1).toFloat() / columns).toInt()
            val cardBottom = cards.filter { owners[it.cardId] == zone.id }.maxOfOrNull { it.y + 180f } ?: (zone.y + 20f)
            var chipY = cardBottom + 20f
            val chipPositions = mutableMapOf<String, Float>()
            zoneChips.forEach { chip ->
                if (candidate.groups.none { it.id == chip.groupId && it.isLocked }) {
                    chipPositions[chip.id] = chipY
                    chipY += 64f
                }
            }
            chips = chips.map { chip -> chipPositions[chip.id]?.let { chip.copy(x = zone.x + 16f, y = it) } ?: chip }
            zone.copy(height = maxOf(zone.height, rows * 200f + 40f, chipY - zone.y + 16f))
        }
        val arranged = candidate.copy(cards = cards, tableChips = chips, zones = zones)
        // An expanding grid must not silently overfill another overlapping area.
        val finalOwners = arranged.cards.associate { it.cardId to zoneFor(arranged, it)?.id }
        val overflow = zones.firstOrNull { zone -> zone.rules.cardCapacity?.let { capacity ->
            val count = finalOwners.values.count { it == zone.id }
            count > capacity.coerceAtLeast(1) && count > oldOwners.values.count { it == zone.id }
        } == true }
        if (overflow != null) return Result(before, overflow.name)
        return Result(arranged.copy(cards = cards.map { card ->
            val owner = zones.firstOrNull { it.id == finalOwners[card.cardId] }
            if (owner?.rules?.enterFaceDown == true && oldOwners[card.cardId] != owner.id) card.copy(isFaceUp = false) else card
        }))
    }

    /** Stage order is independent from z-order (moving a card does not reorder reveals). */
    fun reveal(surface: PlaymatSurface, zoneId: String, wholeStage: Boolean): PlaymatSurface {
        val zone = surface.zones.firstOrNull { it.id == zoneId } ?: return surface
        if (zone.isLocked) return surface
        val hidden = surface.cards.filter { card -> zoneFor(surface, card)?.id == zoneId && !card.isFaceUp &&
            !card.isPinned && surface.groups.none { it.id == card.clusterId && it.isLocked } }
        val stage = hidden.minOfOrNull { it.revealStage } ?: return surface
        val stageCards = hidden.filter { it.revealStage == stage }
        val ids = (if (wholeStage) stageCards else stageCards.take(1)).map { it.cardId }.toSet()
        return surface.copy(cards = surface.cards.map { if (it.cardId in ids) it.copy(isFaceUp = true) else it })
    }
}
