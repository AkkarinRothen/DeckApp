package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.deckapp.core.model.PlaymatSurface

@Composable
internal fun PlaymatSelectionLayer(
    surface: PlaymatSurface,
    cameraX: Float,
    cameraY: Float,
    cameraZoom: Float,
    enabled: Boolean,
    selectedIds: Set<String>,
    draggableIds: Set<String> = selectedIds,
    onSelectionChanged: (Set<String>) -> Unit,
    onSelectionDragOffsetChanged: (Offset?) -> Unit = {},
    onMoveSelection: (Set<String>, Float, Float) -> Unit = { _, _, _ -> }
) {
    if (!enabled) return
    val spatialIndex = androidx.compose.runtime.remember(surface) { PlaymatSpatialIndex(surface) }
    val currentSpatialIndex by rememberUpdatedState(spatialIndex)
    var marqueeStart by remember(surface.id) { mutableStateOf<Offset?>(null) }
    var marqueeEnd by remember(surface.id) { mutableStateOf<Offset?>(null) }
    var movingSelection by remember(surface.id) { mutableStateOf(false) }
    var dragMemberIds by remember(surface.id) { mutableStateOf(emptySet<String>()) }
    var dragOffset by remember(surface.id) { mutableStateOf(Offset.Zero) }

    fun worldPosition(point: Offset) = Offset((point.x - cameraX) / cameraZoom, (point.y - cameraY) / cameraZoom)

    Canvas(
        Modifier.fillMaxSize()
            .playmatPieceDrag(
                id = "selection:${surface.id}", x = 0f, y = 0f,
                onStarted = { world ->
                    val hitId = currentSpatialIndex.hitTest(world.x, world.y)?.id
                    movingSelection = hitId in draggableIds && draggableIds.isNotEmpty()
                    dragMemberIds = if (movingSelection) draggableIds else emptySet()
                    dragOffset = Offset.Zero
                    marqueeStart = if (movingSelection) null else world
                    marqueeEnd = marqueeStart
                },
                onDragging = { dragging ->
                    if (!dragging) {
                        onSelectionDragOffsetChanged(null)
                        marqueeStart = null; marqueeEnd = null; movingSelection = false
                        dragMemberIds = emptySet(); dragOffset = Offset.Zero
                    }
                },
                onPreview = { x, y ->
                    dragOffset = Offset(x, y)
                    if (movingSelection) onSelectionDragOffsetChanged(dragOffset)
                    else marqueeEnd = marqueeStart?.plus(dragOffset)
                },
                onCommit = { x, y ->
                    if (movingSelection) {
                        if (x != 0f || y != 0f) onMoveSelection(dragMemberIds, x, y)
                    } else {
                        val start = marqueeStart
                        val end = marqueeEnd
                        if (start != null && end != null) onSelectionChanged(currentSpatialIndex.query(
                            Rect(minOf(start.x, end.x), minOf(start.y, end.y), maxOf(start.x, end.x), maxOf(start.y, end.y))
                        ).mapTo(linkedSetOf()) { it.id })
                    }
                },
                onTap = { world ->
                    currentSpatialIndex.hitTest(world.x, world.y)?.id?.let { hit ->
                        onSelectionChanged(if (hit in selectedIds) selectedIds - hit else selectedIds + hit)
                    }
                }
            )
    ) {
        val selectedBounds = buildList {
            surface.cards.filter { "card:${it.cardId}" in selectedIds }.forEach { add(it.x to (it.y to (120f to 180f))) }
            surface.tokens.filter { "token:${it.id}" in selectedIds }.forEach { add(it.x to (it.y to (64f to 82f))) }
            surface.clocks.filter { "clock:${it.id}" in selectedIds }.forEach { add(it.x to (it.y to (76f to 100f))) }
            surface.stickyNotes.filter { "note:${it.id}" in selectedIds }.forEach { add(it.x to (it.y to (100f to 100f))) }
            surface.tableChips.filter { "chip:${it.id}" in selectedIds }.forEach { add(it.x to (it.y to (180f to 48f))) }
            surface.decks.forEach { deck ->
                if ("deck:${deck.stackId}" in selectedIds) add(deck.x to (deck.y to (120f to 180f)))
                if ("discard:${deck.stackId}" in selectedIds) add((deck.discardX ?: deck.x + 150f) to ((deck.discardY ?: deck.y) to (120f to 180f)))
            }
        }
        selectedBounds.forEach { (x, rest) ->
            val (y, dimensions) = rest
            val (width, height) = dimensions
            drawRoundRect(
                color = Color(0x4400E5FF),
                topLeft = Offset(cameraX + x * cameraZoom, cameraY + y * cameraZoom),
                size = Size(width * cameraZoom, height * cameraZoom),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f)
            )
            drawRoundRect(
                color = Color(0xFF00E5FF),
                topLeft = Offset(cameraX + x * cameraZoom, cameraY + y * cameraZoom),
                size = Size(width * cameraZoom, height * cameraZoom),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f),
                style = Stroke(width = 3.dp.toPx())
            )
        }

        val start = marqueeStart
        val end = marqueeEnd
        if (!movingSelection && start != null && end != null) {
            val left = minOf(start.x, end.x)
            val top = minOf(start.y, end.y)
            val width = kotlin.math.abs(end.x - start.x)
            val height = kotlin.math.abs(end.y - start.y)
            drawRect(
                color = Color(0x3300E5FF),
                topLeft = Offset(cameraX + left * cameraZoom, cameraY + top * cameraZoom),
                size = Size(width * cameraZoom, height * cameraZoom)
            )
            drawRect(
                color = Color(0xFF00E5FF),
                topLeft = Offset(cameraX + left * cameraZoom, cameraY + top * cameraZoom),
                size = Size(width * cameraZoom, height * cameraZoom),
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}
