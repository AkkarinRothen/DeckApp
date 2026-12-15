package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.*
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt

@Composable
internal fun PlaymatSpatialAids(state: PlaymatSceneState) {
    val qol = LocalPlaymatQol.current
    val options = LocalPlaymatOptions.current
    val accent = MaterialTheme.colorScheme.tertiary
    Canvas(Modifier.fillMaxSize()) {
        qol.guideX?.let { x -> drawLine(accent, Offset(state.cameraX + x * state.cameraZoom, 0f), Offset(state.cameraX + x * state.cameraZoom, size.height), 2.dp.toPx()) }
        qol.guideY?.let { y -> drawLine(accent, Offset(0f, state.cameraY + y * state.cameraZoom), Offset(size.width, state.cameraY + y * state.cameraZoom), 2.dp.toPx()) }
    }
    if (qol.equalSpacing) Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.padding(top = 132.dp, start = 12.dp), shape = MaterialTheme.shapes.small) {
        Text("Mismo espacio", Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium)
    }
    if (state.cameraZoom >= 0.65f && options.labelScale <= 1f) return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        data class Label(val id: String, val text: String, val x: Float, val y: Float)
        val surface = state.activeSurface
        val collapsedGroups = surface.groups.filter { it.isCollapsed && !it.isHidden }
        val collapsedIds = collapsedGroups.flatMap { it.memberIds }.toSet()
        val labels = buildList {
            collapsedGroups.forEach { group ->
                val cards = surface.cards.filter { "card:${it.cardId}" in group.memberIds }
                if (cards.isNotEmpty()) add(Label("group:${group.id}", "${group.name} · ${cards.size}", cards.minOf { it.x }, cards.minOf { it.y }))
            }
            surface.cards.filter { "card:${it.cardId}" !in collapsedIds }.sortedByDescending { if (it.cardId == state.selectedPlaymatCardId) Int.MAX_VALUE else it.zIndex }.forEach {
                val card = state.cardsById[it.cardId]
                add(Label("card:${it.cardId}", if (it.isFaceUp && card != null) card.title else "Boca abajo", it.x, it.y))
            }
            surface.decks.filter { it.isVisibleOnPlaymat }.forEach {
                add(Label("deck:${it.stackId}", "${state.deckNames[it.stackId] ?: "Mazo"} · ${state.deckCardCounts[it.stackId] ?: 0}", it.x, it.y))
                val count = state.piledCardsByDeck[it.stackId].orEmpty().size
                if (count > 0) add(Label("discard:${it.stackId}", "Descartes · $count", it.discardX ?: it.x + 150f, it.discardY ?: it.y))
            }
            surface.tokens.forEach { add(Label("token:${it.id}", it.name, it.x, it.y)) }
            surface.clocks.forEach { add(Label("clock:${it.id}", "${it.title} · ${it.filledSegments}/${it.totalSegments}", it.x, it.y)) }
        }
        val density = androidx.compose.ui.platform.LocalDensity.current
        val occupied = mutableListOf<Rect>()
        val labelWidth = with(density) { (112f * options.labelScale).dp.toPx() }
        val labelHeight = with(density) { (32f * options.labelScale).dp.toPx() }
        labels.forEach { label ->
            val x = state.cameraX + label.x * state.cameraZoom
            val y = state.cameraY + label.y * state.cameraZoom - labelHeight
            val bounds = Rect(x, y, x + labelWidth, y + labelHeight)
            if (bounds.right >= 0 && bounds.bottom >= 0 && x < constraints.maxWidth && y < constraints.maxHeight && occupied.none { it.overlaps(bounds) }) {
                occupied.add(bounds)
                key(label.id) { Surface(Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.width((112f * options.labelScale).dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.95f), shape = MaterialTheme.shapes.small) {
                    Text(label.text, Modifier.padding(horizontal = 5.dp, vertical = 3.dp), fontSize = (11f * options.labelScale).sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                } }
            }
        }
    }
}
