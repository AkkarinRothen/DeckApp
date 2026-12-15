package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.deckapp.core.model.*
import com.deckapp.core.ui.util.toCoilModel
import com.deckapp.feature.draw.SessionUiState
import com.deckapp.feature.draw.model.state.PlaymatActions
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun orderedFrameDeckIds(surface: PlaymatSurface): List<Long> {
    val existing = surface.decks.map { it.stackId }.toSet()
    return (surface.deckFrame.order + surface.decks.map { it.stackId }).distinct().filter { it in existing }
}

internal fun frameDeckEdges(surface: PlaymatSurface): Map<Long, PlaymatDeckEdge> {
    val ordered = orderedFrameDeckIds(surface)
    val visible = ordered.filter { id -> surface.decks.any { it.stackId == id && it.isVisibleOnPlaymat } }
    return ordered.mapIndexed { index, id ->
        val slot = visible.indexOf(id).takeIf { it >= 0 } ?: index
        id to (surface.deckFrame.edges[id] ?: PlaymatDeckEdge.entries[slot % PlaymatDeckEdge.entries.size])
    }.toMap()
}

internal fun PlaymatDeckEdge.label() = when (this) {
    PlaymatDeckEdge.TOP -> "Arriba"
    PlaymatDeckEdge.BOTTOM -> "Abajo"
    PlaymatDeckEdge.LEFT -> "Izquierda"
    PlaymatDeckEdge.RIGHT -> "Derecha"
}

/** All hit regions use window pixels, so shelves and the zoomable table share one drop rule. */
@Stable
internal class PlaymatDeckFrameRuntime {
    var enabled by mutableStateOf(false)
    var configure: () -> Unit = {}
    var canvasBounds = Rect.Zero
    var safeBounds = Rect.Zero
    var camera = Offset.Zero
    var zoom = 1f
    var pieceScale = 1f
    var drawAtCenter: (Long) -> Unit = {}
    val targets = mutableMapOf<Pair<Long, PlaymatDropKind>, Rect>()
    var hover by mutableStateOf<PlaymatDropIntent?>(null)
    var hoverCardId: Long? = null
    var draggedDeck by mutableStateOf<Long?>(null)
    var dragPointer by mutableStateOf(Offset.Zero)
    fun target(card: Card, point: Offset): PlaymatDropIntent? {
        if (!enabled) return null
        val origin = card.originDeckId ?: card.stackId
        val kind = targets.entries.firstOrNull { it.key.first == origin && it.value.contains(point) }?.key?.second ?: return null
        return PlaymatDropIntent(kind, if (kind == PlaymatDropKind.DISCARD) "Descartar" else "Devolver al mazo", origin)
    }
    fun updateHover(card: Card, point: Offset) { hoverCardId = card.id; hover = target(card, point) }
    fun clearHover() { hover = null; hoverCardId = null }
    fun worldPosition(point: Offset) = Offset((point.x - canvasBounds.left - camera.x) / zoom - 60f * pieceScale,
        (point.y - canvasBounds.top - camera.y) / zoom - 90f * pieceScale)
}

internal val LocalPlaymatDeckFrame = staticCompositionLocalOf<PlaymatDeckFrameRuntime?> { null }

internal fun initialFrameCamera(surface: PlaymatSurface, width: Float, height: Float, density: Float): Triple<Float, Float, Float>? {
    val hidden = surface.groups.filter { it.isHidden }.flatMap { it.memberIds }.toSet()
    val bounds = PlaymatSpatialIndex(surface.copy(decks = emptyList())).entries.filterNot { it.id in hidden }.map { entry ->
        entry.bounds.let { Rect(it.left, it.top, it.left + it.width * density, it.top + it.height * density) }
    } + surface.zones.map { Rect(it.x, it.y, it.x + it.width * density, it.y + it.height * density) }
    if (bounds.isEmpty() || width <= 0f || height <= 0f) return null
    val left = bounds.minOf { it.left }; val right = bounds.maxOf { it.right }
    val top = bounds.minOf { it.top }; val bottom = bounds.maxOf { it.bottom }
    val zoom = minOf(surface.cameraZoom, (width - 24f * density).coerceAtLeast(1f) / (right - left).coerceAtLeast(1f),
        (height - 24f * density).coerceAtLeast(1f) / (bottom - top).coerceAtLeast(1f)).coerceIn(0.1f, 2.5f)
    return Triple(width / 2f - (left + right) / 2f * zoom, height / 2f - (top + bottom) / 2f * zoom, zoom)
}

/** Fixed shelves reserve layout space; only the central table pans and zooms. */
@Composable
internal fun PlaymatFramedCanvas(
    uiState: SessionUiState,
    actions: PlaymatActions,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val surface = uiState.activePlaymatSurface
    val runtime = remember(surface.id) { PlaymatDeckFrameRuntime() }
    var configure by remember(surface.id) { mutableStateOf(false) }
    var discardDeckId by remember(surface.id) { mutableStateOf<Long?>(null) }
    val frame = surface.deckFrame
    SideEffect { runtime.enabled = frame.enabled; runtime.configure = { configure = true } }
    val edges = frameDeckEdges(surface)
    val hidden = surface.groups.filter { it.isHidden }.map { it.id }.toSet()
    val visible = orderedFrameDeckIds(surface).filter { id ->
        surface.decks.any { it.stackId == id && it.isVisibleOnPlaymat && it.groupId !in hidden }
    }
    val counts = uiState.pile.groupBy { it.originDeckId ?: it.stackId }
    val pieceScale = LocalDensity.current.density
    val drawAtCenter: (Long) -> Unit = { id ->
        if (runtime.canvasBounds.width > 0f && uiState.deckCardCounts[id] != 0) {
            val center = runtime.safeBounds.center
            val offset = (surface.cards.size % 4) * 22f
            val world = runtime.worldPosition(center)
            actions.onQuickDraw(id, world.x + offset, world.y + offset)
        }
    }
    SideEffect { runtime.drawAtCenter = drawAtCenter; runtime.pieceScale = pieceScale }
    CompositionLocalProvider(LocalPlaymatDeckFrame provides runtime) {
        BoxWithConstraints(modifier.fillMaxSize()) {
            val short = maxHeight < 320.dp
            val narrow = maxWidth < 360.dp
            val shelfWidth = if (short) 120.dp else if (narrow) 64.dp else 76.dp
            val shelfHeight = if (short) 52.dp else 84.dp
            val displayedEdges = if (short) visible.associateWith { PlaymatDeckEdge.LEFT } else edges
            val shelf: @Composable (PlaymatDeckEdge) -> Unit = { edge ->
                val ids = visible.filter { displayedEdges[it] == edge }
                if (ids.isNotEmpty()) {
                    val horizontal = edge == PlaymatDeckEdge.TOP || edge == PlaymatDeckEdge.BOTTOM
                    Surface(
                        modifier = if (horizontal) Modifier.fillMaxWidth().height(shelfHeight) else Modifier.width(shelfWidth).fillMaxHeight(),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        val tile: @Composable (Long) -> Unit = { id ->
                            FrameDeckTile(id, uiState.deckNames[id] ?: "Mazo", uiState.deckCardCounts[id] ?: 0,
                                uiState.deckBackImages[id], counts[id].orEmpty().size, horizontal, short, runtime,
                                onDraw = { drawAtCenter(id) }, onConfigure = { configure = true },
                                onDiscard = { discardDeckId = id },
                                onDrop = { pointer ->
                                    if (runtime.safeBounds.contains(pointer)) {
                                        val world = runtime.worldPosition(pointer)
                                        actions.onDrawFromDeck(id, world.x, world.y, null)
                                    }
                                })
                        }
                        if (horizontal) LazyRow(contentPadding = PaddingValues(2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                            items(ids, key = { it }) { tile(it) }
                        } else LazyColumn(contentPadding = PaddingValues(2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(ids, key = { it }) { tile(it) }
                        }
                    }
                }
            }
            if (frame.enabled) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (!short) Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Cartas y recursos", Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { configure = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Default.Dashboard, null, Modifier.size(18.dp))
                        Text("Mazos · ${visible.size}", Modifier.padding(start = 4.dp))
                    }
                }
                shelf(PlaymatDeckEdge.TOP)
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    shelf(PlaymatDeckEdge.LEFT)
                    Box(Modifier.weight(1f).fillMaxHeight().border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))) { content() }
                    if (!short) shelf(PlaymatDeckEdge.RIGHT)
                }
                if (!short) shelf(PlaymatDeckEdge.BOTTOM)
            } else content()
            val dragId = runtime.draggedDeck
            if (dragId != null) {
                var rootBounds by remember { mutableStateOf(Rect.Zero) }
                Box(Modifier.fillMaxSize().onGloballyPositioned { rootBounds = it.boundsInWindow() }) {
                    val density = LocalDensity.current
                    Surface(Modifier.offset { IntOffset((runtime.dragPointer.x - rootBounds.left - with(density) { 28.dp.toPx() }).roundToInt(),
                        (runtime.dragPointer.y - rootBounds.top - with(density) { 100.dp.toPx() }).roundToInt()) }.size(56.dp, 80.dp),
                        shape = RoundedCornerShape(6.dp), tonalElevation = 8.dp, border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)) {
                        val back = uiState.deckBackImages[dragId]
                        if (back != null) AsyncImage(back.toCoilModel(), "Carta hacia la mesa", contentScale = ContentScale.Crop)
                        else Icon(Icons.Default.Style, "Carta hacia la mesa")
                    }
                }
            }
        }
        if (configure) DeckFrameSettings(surface, uiState.deckNames, actions, onDismiss = { configure = false })
        discardDeckId?.let { id -> FrameDiscardSheet(uiState.deckNames[id] ?: "Mazo", counts[id].orEmpty(),
            onInspect = { cardId -> discardDeckId = null; actions.onCardDetailClick(cardId) }, onReturn = actions.onReturnToDeck,
            onRecoverAll = { actions.onReshuffleDeck(id); discardDeckId = null }, onDismiss = { discardDeckId = null }) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FrameDeckTile(
    id: Long, name: String, count: Int, back: String?, discardCount: Int,
    horizontal: Boolean, short: Boolean, runtime: PlaymatDeckFrameRuntime,
    onDraw: () -> Unit, onConfigure: () -> Unit, onDiscard: () -> Unit, onDrop: (Offset) -> Unit
) {
    val mainKey = id to PlaymatDropKind.DECK
    val discardKey = id to PlaymatDropKind.DISCARD
    DisposableEffect(id) { onDispose { runtime.targets.remove(mainKey); runtime.targets.remove(discardKey) } }
    val drop by rememberUpdatedState(onDrop)
    var tileBounds by remember { mutableStateOf(Rect.Zero) }
    val main: @Composable () -> Unit = {
        Column(Modifier.then(if (horizontal) Modifier.width(if (short) 116.dp else 106.dp).fillMaxHeight() else Modifier.fillMaxWidth().height(if (short) 52.dp else 80.dp))
            .onGloballyPositioned { tileBounds = it.boundsInWindow(); runtime.targets[mainKey] = tileBounds }
            .clip(RoundedCornerShape(8.dp))
            .background(if (runtime.hover?.deckId == id && runtime.hover?.kind == PlaymatDropKind.DECK) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(enabled = count > 0 || runtime.hover != null, onClick = onDraw, onLongClick = onConfigure, onClickLabel = "Robar de $name")
            .pointerInput(id, horizontal, count) {
                if (count <= 0) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val start = tileBounds.topLeft + down.position
                    var dragging = false
                    var pointer = start
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } > 1) break
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            pointer = tileBounds.topLeft + change.position
                            if (!change.pressed) {
                                if (dragging) { change.consume(); drop(pointer) }
                                break
                            }
                            val delta = pointer - start
                            if (!dragging && delta.getDistance() > viewConfiguration.touchSlop) {
                                // Let the shelf scroll along its own axis; draw across its edge.
                                if ((horizontal && abs(delta.x) > abs(delta.y)) || (!horizontal && abs(delta.y) > abs(delta.x))) break
                                dragging = true; runtime.draggedDeck = id
                            }
                            if (dragging) { change.consume(); runtime.dragPointer = pointer }
                        }
                    } finally { runtime.draggedDeck = null }
                }
            }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (!short) Row(verticalAlignment = Alignment.CenterVertically) {
                if (back != null) AsyncImage(back.toCoilModel(), null, contentScale = ContentScale.Crop, modifier = Modifier.size(24.dp, 32.dp).clip(RoundedCornerShape(3.dp)))
                else Icon(Icons.Default.Style, null, Modifier.size(24.dp))
                Text("$count", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelMedium)
            }
            val label = name.substringAfter(':', name).trim()
            Text(if (short) "$label · $count" else label, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
    val discard: @Composable () -> Unit = {
        Surface(onClick = onDiscard,
            modifier = (if (horizontal) Modifier.width(48.dp).fillMaxHeight() else Modifier.fillMaxWidth().height(48.dp))
                .onGloballyPositioned { runtime.targets[discardKey] = it.boundsInWindow() },
            shape = RoundedCornerShape(8.dp),
            color = if (runtime.hover?.deckId == id && runtime.hover?.kind == PlaymatDropKind.DISCARD) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Default.DeleteOutline, "Descarte de $name: $discardCount cartas", Modifier.size(20.dp))
                Text("$discardCount", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    if (horizontal) Row(Modifier.fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(2.dp)) { main(); discard() }
    else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) { main(); discard() }
}

@Composable
private fun DeckFrameSettings(surface: PlaymatSurface, names: Map<Long, String>, actions: PlaymatActions, onDismiss: () -> Unit) {
    var draft by remember(surface.id) { mutableStateOf(surface.deckFrame) }
    val currentEdges = frameDeckEdges(surface.copy(deckFrame = draft))
    val ids = orderedFrameDeckIds(surface.copy(deckFrame = draft)).filter { id ->
        surface.decks.any { it.stackId == id && it.isVisibleOnPlaymat }
    }
    var menuId by remember { mutableStateOf<Long?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Mazos en los bordes") }, text = {
        LazyColumn(Modifier.heightIn(max = 480.dp)) {
            item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Reservar el centro para jugar", Modifier.weight(1f))
                Switch(draft.enabled, onCheckedChange = { draft = draft.copy(enabled = it) })
            }
            Text("Tocá un mazo para robar al centro; arrastrá hacia la mesa para elegir el lugar. El botón de descarte muestra y recupera sus cartas.", style = MaterialTheme.typography.bodySmall)
            Text("En pantallas bajas, las bandejas se reúnen a un costado para ampliar la mesa.", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { draft = draft.copy(order = orderedFrameDeckIds(surface.copy(deckFrame = draft)).sortedBy { names[it].orEmpty().lowercase() }, edges = currentEdges) }) { Text("Por nombre") }
                TextButton(onClick = { draft = draft.copy(edges = emptyMap()) }) { Text("Repartir bordes") }
            }
            Text("Este orden pertenece a los bordes de la mesa.", style = MaterialTheme.typography.labelSmall)
            Text("Elegí los mazos visibles desde el administrador de Mazos.", style = MaterialTheme.typography.bodySmall)
            }
            PlaymatDeckEdge.entries.forEach { edge ->
                val edgeIds = ids.filter { currentEdges[it] == edge }
                if (edgeIds.isNotEmpty()) item(key = edge.name) {
                    Text("${edge.label()} · ${edgeIds.size}", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
                }
                items(edgeIds, key = { it }) { id ->
                    val index = edgeIds.indexOf(id)
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(names[id] ?: "Mazo", style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                TextButton(onClick = { menuId = id }) { Text(currentEdges.getValue(id).label()) }
                                DropdownMenu(menuId == id, onDismissRequest = { menuId = null }) {
                                    PlaymatDeckEdge.entries.forEach { targetEdge -> DropdownMenuItem(text = { Text(targetEdge.label()) }, onClick = {
                                        draft = draft.copy(edges = currentEdges + (id to targetEdge)); menuId = null
                                    }) }
                                }
                            }
                            fun move(delta: Int) {
                                val order = orderedFrameDeckIds(surface.copy(deckFrame = draft)).toMutableList()
                                val from = order.indexOf(id); val to = order.indexOf(edgeIds[index + delta])
                                order[from] = order[to]; order[to] = id
                                draft = draft.copy(order = order, edges = currentEdges)
                            }
                            IconButton(onClick = { move(-1) }, enabled = index > 0, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.ArrowUpward, "Antes en el borde") }
                            IconButton(onClick = { move(1) }, enabled = index < edgeIds.lastIndex, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.ArrowDownward, "Después en el borde") }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = { actions.onSetDeckFrame(draft); onDismiss() }) { Text("Aplicar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FrameDiscardSheet(name: String, cards: List<Card>, onInspect: (Long) -> Unit, onReturn: (Long) -> Unit,
    onRecoverAll: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("Descarte · $name", style = MaterialTheme.typography.titleLarge)
            Text("${cards.size} cartas", style = MaterialTheme.typography.bodyMedium)
            if (cards.isEmpty()) Text("El descarte está vacío. Arrastrá una carta de este mazo sobre su botón de descarte.", Modifier.padding(vertical = 24.dp))
            else {
                FilledTonalButton(onClick = onRecoverAll, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Recuperar descarte al mazo") }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                    items(cards.asReversed(), key = { it.id }) { card ->
                        ListItem(headlineContent = { Text(card.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text("Tocá para leer") },
                            trailingContent = { IconButton(onClick = { onReturn(card.id) }, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.Undo, "Devolver esta carta al mazo") } },
                            modifier = Modifier.clickable { onInspect(card.id) })
                    }
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Cerrar") }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}
