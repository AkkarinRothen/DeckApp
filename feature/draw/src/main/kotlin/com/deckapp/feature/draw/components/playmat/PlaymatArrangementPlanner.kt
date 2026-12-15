package com.deckapp.feature.draw.components.playmat

import com.deckapp.core.model.PlaymatSurface
import com.deckapp.feature.draw.model.state.PlaymatArrangement
import com.deckapp.feature.draw.model.state.PlaymatArrangementRequest
import com.deckapp.feature.draw.model.state.PlaymatArrangementPlan
import kotlin.math.abs

/** Calculates one shared layout for both the on-board preview and the applied arrangement. */
internal fun planPlaymatArrangement(
    surface: PlaymatSurface,
    request: PlaymatArrangementRequest
): PlaymatArrangementPlan {
    val scale = request.pieceScale.takeIf { it.isFinite() && it > 0f } ?: 1f
    if (scale != 1f) {
        val normalized = surface.copy(
            cards = surface.cards.map { it.copy(x = it.x / scale, y = it.y / scale) },
            decks = surface.decks.map { it.copy(x = it.x / scale, y = it.y / scale,
                discardX = it.discardX?.div(scale), discardY = it.discardY?.div(scale)) },
            zones = surface.zones.map { it.copy(x = it.x / scale, y = it.y / scale, width = it.width / scale, height = it.height / scale) },
            stickyNotes = surface.stickyNotes.map { it.copy(x = it.x / scale, y = it.y / scale) },
            tableChips = surface.tableChips.map { it.copy(x = it.x / scale, y = it.y / scale) },
            tokens = surface.tokens.map { it.copy(x = it.x / scale, y = it.y / scale) },
            clocks = surface.clocks.map { it.copy(x = it.x / scale, y = it.y / scale) }
        )
        val plan = planPlaymatArrangement(normalized, request.copy(centerX = request.centerX / scale, centerY = request.centerY / scale,
            viewportWorldWidth = request.viewportWorldWidth?.div(scale), viewportWorldHeight = request.viewportWorldHeight?.div(scale), pieceScale = 1f))
        return plan.copy(decks = plan.decks.mapValues { (_, p) -> p.first * scale to p.second * scale },
            cards = plan.cards.mapValues { (_, p) -> p.first * scale to p.second * scale })
    }
    val lockedGroups = surface.groups.filter { it.isLocked }.mapTo(hashSetOf()) { it.id }
    val requestedDeckIds = request.deckIds.toSet()
    val requestedCardIds = request.cardIds.toSet()
    val decksById = surface.decks.associateBy { it.stackId }
    val cardsById = surface.cards.associateBy { it.cardId }
    val decks = request.deckIds.distinct().mapNotNull(decksById::get).filter { placement ->
        placement.stackId in requestedDeckIds && (!request.preserveProtected ||
            (!placement.isLocked && placement.groupId !in lockedGroups && placement.discardGroupId !in lockedGroups))
    }
    val cards = request.cardIds.distinct().mapNotNull(cardsById::get).filter { placement ->
        placement.cardId in requestedCardIds && (!request.preserveProtected ||
            (!placement.isPinned && surface.groups.none { group ->
                group.isLocked && "card:${placement.cardId}" in group.memberIds
            }))
    }
    if (decks.isEmpty() && cards.isEmpty()) return PlaymatArrangementPlan()

    val deckColumns = when (request.mode) {
        PlaymatArrangement.ROW -> decks.size.coerceAtLeast(1)
        PlaymatArrangement.COLUMN -> 1
        else -> request.deckColumns.coerceIn(1, decks.size.coerceAtLeast(1))
    }
    val cardColumns = when (request.mode) {
        PlaymatArrangement.ROW -> cards.size.coerceAtLeast(1)
        PlaymatArrangement.COLUMN -> 1
        PlaymatArrangement.FAN -> 1
        else -> request.cardColumns.coerceIn(1, cards.size.coerceAtLeast(1))
    }
    val deckRows = if (decks.isEmpty()) 0 else (decks.size + deckColumns - 1) / deckColumns
    val deckHeight = if (decks.isEmpty()) 0f else (deckRows - 1) * 230f + 180f
    val cardRows = if (cards.isEmpty() || request.mode == PlaymatArrangement.FAN) 1
        else (cards.size + cardColumns - 1) / cardColumns
    val cardHeight = when {
        cards.isEmpty() -> 0f
        request.mode in setOf(PlaymatArrangement.GRID, PlaymatArrangement.COLUMN, PlaymatArrangement.DECK_WITH_DISCARD) -> (cardRows - 1) * 205f + 180f
        request.mode == PlaymatArrangement.FAN -> 180f + (cards.size - 1) / 2f * 12f
        else -> 180f
    }
    val sectionGap = if (decks.isNotEmpty() && cards.isNotEmpty()) 56f else 0f
    val topY = request.centerY - (deckHeight + sectionGap + cardHeight) / 2f

    val deckPositions = decks.mapIndexed { index, placement ->
        val position = if (request.mode == PlaymatArrangement.ROW) {
            val width = (decks.size - 1) * 310f + 270f
            Pair(request.centerX - width / 2f + index * 310f, topY)
        } else deckGridPosition(index, decks.size, deckColumns, request.centerX, topY + deckHeight / 2f)
        placement.stackId to position
    }.toMap()

    val cardsTopY = topY + deckHeight + sectionGap
    val cardPositions = cards.mapIndexed { index, placement ->
        val position = when (request.mode) {
            PlaymatArrangement.ROW -> {
                val width = (cards.size - 1) * 150f + 120f
                Pair(request.centerX - width / 2f + index * 150f, cardsTopY + (cardHeight - 180f) / 2f)
            }
            PlaymatArrangement.FAN -> {
                val spread = 54f
                val width = (cards.size - 1) * spread + 120f
                val middle = cards.lastIndex / 2f
                val maxFanOffset = abs(cards.lastIndex - middle) * 12f
                Pair(request.centerX - width / 2f + index * spread,
                    cardsTopY + (cardHeight - 180f) / 2f + (abs(index - middle) * 12f - maxFanOffset))
            }
            PlaymatArrangement.GRID, PlaymatArrangement.COLUMN, PlaymatArrangement.DECK_WITH_DISCARD -> cardGridPosition(index, cards.size, cardColumns,
                request.centerX, cardsTopY + cardHeight / 2f)
        }
        placement.cardId to position
    }.toMap()

    data class Bounds(val x: Float, val y: Float, val width: Float, val height: Float) {
        fun overlaps(other: Bounds) = x < other.x + other.width && x + width > other.x &&
            y < other.y + other.height && y + height > other.y
        fun contains(other: Bounds) = other.x >= x && other.y >= y &&
            other.x + other.width <= x + width && other.y + other.height <= y + height
    }
    val targetZone = request.targetZoneId?.let { id -> surface.zones.firstOrNull { it.id == id } }
    val viewportBounds = if (request.viewportWorldWidth != null && request.viewportWorldHeight != null) {
        Bounds(
            request.centerX - request.viewportWorldWidth / 2f,
            request.centerY - request.viewportWorldHeight / 2f,
            request.viewportWorldWidth,
            request.viewportWorldHeight
        )
    } else null
    val obstacles = buildList {
        surface.zones.filterNot { it.id == targetZone?.id || it.memberIds.any { member ->
            member.removePrefix("card:").toLongOrNull() in requestedCardIds || member.removePrefix("deck:").toLongOrNull() in requestedDeckIds
        } }.forEach { add(Bounds(it.x, it.y, it.width, it.height)) }
        surface.decks.takeUnless { surface.deckFrame.enabled }.orEmpty().filterNot { it.stackId in deckPositions }
            .forEach { deck ->
                add(Bounds(deck.x, deck.y, 120f, 180f))
                add(Bounds(deck.discardX ?: deck.x + 150f, deck.discardY ?: deck.y, 120f, 180f))
            }
        surface.cards.filterNot { it.cardId in cardPositions }
            .forEach { add(Bounds(it.x, it.y, 120f, 180f)) }
        surface.stickyNotes.forEach { add(Bounds(it.x, it.y, 120f, 100f)) }
        surface.tableChips.forEach { add(Bounds(it.x, it.y, 180f, 48f)) }
        surface.tokens.forEach { add(Bounds(it.x, it.y, 64f, 82f)) }
        surface.clocks.forEach { add(Bounds(it.x, it.y, 76f, 100f)) }
    }
    val movingBounds = buildList {
        deckPositions.values.forEach { (x, y) ->
            add(Bounds(x, y, 120f, 180f))
            add(Bounds(x + 150f, y, 120f, 180f))
        }
        cardPositions.values.forEach { (x, y) -> add(Bounds(x, y, 120f, 180f)) }
    }
    fun isClear(dx: Float, dy: Float) = movingBounds.all { moving ->
        val shifted = moving.copy(x = moving.x + dx, y = moving.y + dy)
        (targetZone == null || Bounds(targetZone.x, targetZone.y, targetZone.width, targetZone.height).contains(shifted)) &&
            (viewportBounds == null || viewportBounds.contains(shifted)) &&
            obstacles.none(shifted::overlaps)
    }
    val offset = sequence {
        yield(0f to 0f)
        for (radius in 1..16) {
            for (x in -radius..radius) {
                yield(x * 120f to -radius * 120f)
                yield(x * 120f to radius * 120f)
            }
            for (y in -radius + 1 until radius) {
                yield(-radius * 120f to y * 120f)
                yield(radius * 120f to y * 120f)
            }
        }
    }.firstOrNull { (dx, dy) -> isClear(dx, dy) }
        ?: return PlaymatArrangementPlan()
    val (dx, dy) = offset
    return PlaymatArrangementPlan(
        decks = deckPositions.mapValues { (_, position) -> position.first + dx to position.second + dy },
        cards = cardPositions.mapValues { (_, position) -> position.first + dx to position.second + dy }
    )
}

private fun deckGridPosition(index: Int, count: Int, columns: Int, centerX: Float, centerY: Float): Pair<Float, Float> {
    val rows = (count + columns - 1) / columns
    val col = index % columns
    val row = index / columns
    val rowCount = minOf(columns, count - row * columns)
    val width = (rowCount - 1) * 310f + 270f
    val height = (rows - 1) * 230f + 180f
    return Pair(centerX - width / 2f + col * 310f,
        centerY - height / 2f + row * 230f)
}

private fun cardGridPosition(index: Int, count: Int, columns: Int, centerX: Float, centerY: Float): Pair<Float, Float> {
    val rows = (count + columns - 1) / columns
    val col = index % columns
    val row = index / columns
    val rowCount = minOf(columns, count - row * columns)
    val width = (rowCount - 1) * 150f + 120f
    val height = (rows - 1) * 205f + 180f
    return Pair(centerX - width / 2f + col * 150f,
        centerY - height / 2f + row * 205f)
}
