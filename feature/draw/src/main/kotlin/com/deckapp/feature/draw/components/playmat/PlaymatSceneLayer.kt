package com.deckapp.feature.draw.components.playmat

import android.view.HapticFeedbackConstants
import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.layer.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.LocalView
import com.deckapp.core.model.*
import com.deckapp.feature.draw.model.state.PlaymatActions
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun PlaymatSceneLayer(
    state: PlaymatSceneState,
    events: PlaymatCanvasEvents,
    graphicsLayer: GraphicsLayer
) {
    val actions = state.actions
    val oneHandMode = LocalPlaymatOptions.current.oneHand
    val gestureEnvironment = LocalPlaymatGestureEnvironment.current
    val activeSurface = state.activeSurface
    val cameraX = state.cameraX
    val cameraY = state.cameraY
    val cameraZoom = state.cameraZoom
    val sceneView = LocalView.current
    val onMoveCard = actions.onMoveCard
    val onSelectCard = actions.onSelectCard
    val onMoveStickyNote = actions.onMoveStickyNote
    val onDeleteStickyNote = actions.onDeleteStickyNote
    val onCardDetailClick = actions.onCardDetailClick
    val onMoveDeck = actions.onMoveDeck
    val onMoveDiscardPile = actions.onMoveDiscardPile
    val onDrawFromDeck = actions.onDrawFromDeck
    val onReshuffleDeck = actions.onReshuffleDeck
    val onCreateConnection = actions.onCreateConnection
    val onMoveToken = actions.onMoveToken
    val onUpdateTokenType = actions.onUpdateTokenType
    val onRemoveToken = actions.onRemoveToken
    val onUpdateClockProgress = actions.onUpdateClockProgress
    val onMoveClock = actions.onMoveClock
    val onRemoveClock = actions.onRemoveClock
    val selectedTokenId = state.selectedTokenId
    val selectedClockId = state.selectedClockId
    val hoveredSlotTag = state.hoveredSlotTag
    val connectingSourceEndpointId = state.connectingSourceEndpointId
    val cardsById = state.cardsById
    val endpointPositions = state.endpointPositions
    val piledCardsByDeck = state.piledCardsByDeck
    val currentTemplateSlots = state.currentTemplateSlots
    val spatialIndex = remember(activeSurface) { PlaymatSpatialIndex(activeSurface) }

    val sceneStartUptime = remember(activeSurface.id) { android.os.SystemClock.uptimeMillis() }
    var hoveredDropTargetDeckId by remember { mutableStateOf<Long?>(null) }
    var hoveredDropTargetIsDiscard by remember { mutableStateOf(false) }

    fun moveAsGroup(groupId: String?, originalX: Float, originalY: Float, newX: Float, newY: Float, moveSingle: () -> Unit) {
        val group = activeSurface.groups.firstOrNull { it.id == groupId }
        when {
            group == null -> moveSingle()
            group.isLocked -> Unit
            else -> actions.onMovePlaymatGroup(group.id, newX - originalX, newY - originalY)
        }
    }

// 1. Contenido Dibujable de la Mesa (Capturable por Snapshot)
BoxWithConstraints(
    modifier = Modifier
        .fillMaxSize()
        .drawWithContent {
            graphicsLayer.record {
                this@drawWithContent.drawContent()
            }
            drawLayer(graphicsLayer)
        }
) {
    val viewportWidth = constraints.maxWidth.toFloat()
    val viewportHeight = constraints.maxHeight.toFloat()
    val marginX = viewportWidth / cameraZoom / 2f
    val marginY = viewportHeight / cameraZoom / 2f
    val visibleWorldBounds = quantizeWorldBounds(Rect(
        left = -cameraX / cameraZoom - marginX,
        top = -cameraY / cameraZoom - marginY,
        right = (viewportWidth - cameraX) / cameraZoom + marginX,
        bottom = (viewportHeight - cameraY) / cameraZoom + marginY
    ))
    val visibleEntries = remember(spatialIndex, visibleWorldBounds) { spatialIndex.query(visibleWorldBounds) }
    val visibleIdsByKind = remember(visibleEntries) { visibleEntries.groupBy { it.kind }.mapValues { (_, entries) -> entries.mapTo(mutableSetOf()) { it.id } } }
    val visibleCardIds = visibleIdsByKind[PlaymatSpatialIndex.Kind.CARD].orEmpty() + listOfNotNull(state.selectedPlaymatCardId?.let { "card:$it" }, connectingSourceEndpointId?.takeIf { it.startsWith("card_") }?.removePrefix("card_")?.let { "card:$it" })
    val visibleTokenIds = visibleIdsByKind[PlaymatSpatialIndex.Kind.TOKEN].orEmpty() + listOfNotNull(state.selectedTokenId?.let { "token:$it" }, connectingSourceEndpointId?.takeIf { it.startsWith("token_") }?.removePrefix("token_")?.let { "token:$it" })
    val visibleClockIds = visibleIdsByKind[PlaymatSpatialIndex.Kind.CLOCK].orEmpty() + listOfNotNull(state.selectedClockId?.let { "clock:$it" }, connectingSourceEndpointId?.takeIf { it.startsWith("clock_") }?.removePrefix("clock_")?.let { "clock:$it" })
    val lowDetail = playmatLowDetail(visibleCardIds.size, cameraZoom)
    val visibleNotes = visibleIdsByKind[PlaymatSpatialIndex.Kind.NOTE].orEmpty()
    val visibleChips = visibleIdsByKind[PlaymatSpatialIndex.Kind.CHIP].orEmpty()
    val visibleDecks = visibleIdsByKind[PlaymatSpatialIndex.Kind.DECK].orEmpty()
    val visibleDiscards = visibleIdsByKind[PlaymatSpatialIndex.Kind.DISCARD].orEmpty()

    // Fondo Texturizado / Tapete
    PlaymatBackground(theme = activeSurface.backgroundTheme)

    // Capa de Battlemap y Preset Atmosférico
    PlaymatBattlemapLayer(
        customImageUri = activeSurface.customImageUri,
        preset = activeSurface.backgroundPreset,
        opacity = activeSurface.backgroundOpacity,
        scale = activeSurface.backgroundScale,
        offsetX = activeSurface.backgroundX,
        offsetY = activeSurface.backgroundY,
        zoom = cameraZoom
    )

    // Capa de Cuadrícula Táctica (Squares / Hexes / Dots)
    PlaymatGridLayer(
        gridType = activeSurface.gridType,
        gridStyle = activeSurface.gridStyle,
        cellSizeDp = activeSurface.cellSizeDp,
        cameraX = cameraX,
        cameraY = cameraY,
        zoom = cameraZoom
    )

    // Contenido Espacial 2D Transformado (Plantillas, Cartas, Notas)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(cameraX.roundToInt(), cameraY.roundToInt()) }
    ) {

        // Renderizado de Moldes y Plantillas Temáticas
        PlaymatTemplateSilhouettes(
            template = activeSurface.template,
            zoom = cameraZoom,
            highlightedSlotTag = hoveredSlotTag
        )

        val dragPreview = state.cardDragPreview
        val dragWorldX = dragPreview?.dropWorldX
        val dragWorldY = dragPreview?.dropWorldY
        val dragTargetZoneId = activeSurface.zones.asReversed().firstOrNull { zone ->
            dragWorldX != null && dragWorldY != null && dragWorldX in zone.x..(zone.x + zone.width) && dragWorldY in zone.y..(zone.y + zone.height)
        }?.id
        LaunchedEffect(dragPreview?.cardId, dragTargetZoneId) {
            if (dragPreview != null && dragTargetZoneId != null) {
                sceneView.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            }
        }
        activeSurface.zones.forEach { zone -> key("zone_${zone.id}") {
            var dragX by remember(zone.id) { mutableFloatStateOf(zone.x) }
            var dragY by remember(zone.id) { mutableFloatStateOf(zone.y) }
            var zoneWidth by remember(zone.id, zone.width) { mutableFloatStateOf(zone.width) }
            var zoneHeight by remember(zone.id, zone.height) { mutableFloatStateOf(zone.height) }
            val defaultZoneColor = MaterialTheme.colorScheme.primary
            val zoneColor = remember(zone.colorHex) {
                runCatching { Color(android.graphics.Color.parseColor(zone.colorHex)) }.getOrDefault(defaultZoneColor)
            }
            val isDropTarget = dragTargetZoneId == zone.id
            Surface(
                modifier = Modifier
                    .offset { IntOffset((dragX * cameraZoom).roundToInt(), (dragY * cameraZoom).roundToInt()) }
                    .size((zoneWidth * cameraZoom).dp, (zoneHeight * cameraZoom).dp),
                shape = RoundedCornerShape((12f * cameraZoom).dp),
                color = zoneColor.copy(alpha = if (isDropTarget) 0.2f else 0.07f),
                border = BorderStroke((if (isDropTarget) 3f else 1.5f).times(cameraZoom).dp, zoneColor.copy(alpha = if (isDropTarget) 1f else 0.75f))
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(zoneColor.copy(alpha = 0.2f))
                            .playmatPieceDrag(
                                id = "zone:${zone.id}", x = zone.x, y = zone.y,
                                enabled = !zone.isLocked && activeSurface.isPreparationMode,
                                onDragging = {},
                                onPreview = { x, y -> dragX = x; dragY = y },
                                onCommit = { x, y -> actions.onMovePlaymatZone(zone.id, x, y) }
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(if (zone.isLocked) Icons.Default.Lock else Icons.Default.DragIndicator, null, modifier = Modifier.size(16.dp), tint = zoneColor)
                        Spacer(Modifier.width(6.dp))
                        Text("${zone.name} · ${zone.memberIds.size}", style = MaterialTheme.typography.labelLarge, color = zoneColor, maxLines = 1)
                        if (isDropTarget) {
                            Spacer(Modifier.width(8.dp))
                            Text("Soltar aquí", style = MaterialTheme.typography.labelSmall, color = zoneColor)
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (!zone.isLocked && activeSurface.isPreparationMode && !LocalPlaymatOptions.current.protectedTable) Box(
                            modifier = Modifier.align(Alignment.BottomEnd)
                                .size(48.dp)
                                .background(zoneColor.copy(alpha = 0.2f), RoundedCornerShape(topStart = 8.dp))
                                .pointerInput(zone.id, cameraZoom) {
                                    var lastPointerWorld = Offset.Zero
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            zoneWidth = zone.width
                                            zoneHeight = zone.height
                                            lastPointerWorld = Offset(
                                                zoneWidth - size.width / cameraZoom + start.x / cameraZoom,
                                                zoneHeight - size.height / cameraZoom + start.y / cameraZoom
                                            )
                                        },
                                        onDragEnd = { actions.onResizePlaymatZone(zone.id, zoneWidth, zoneHeight) }
                                    ) { change, _ ->
                                        change.consume()
                                        val pointerWorld = Offset(
                                            zoneWidth - size.width / cameraZoom + change.position.x / cameraZoom,
                                            zoneHeight - size.height / cameraZoom + change.position.y / cameraZoom
                                        )
                                        val delta = pointerWorld - lastPointerWorld
                                        lastPointerWorld = pointerWorld
                                        zoneWidth = (zoneWidth + delta.x).coerceAtLeast(220f)
                                        zoneHeight = (zoneHeight + delta.y).coerceAtLeast(160f)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Default.OpenInFull, "Cambiar tamaño", modifier = Modifier.size(16.dp), tint = zoneColor) }
                    }
                }
            }
        } }

        // Fichas de Tablas
        activeSurface.tableChips.filter { "chip:${it.id}" in visibleChips }.forEach { chip ->
            PlaymatTableChipItem(
                chip = chip,
                zoom = cameraZoom,
                isMovementEnabled = activeSurface.groups.none { it.id == chip.groupId && it.isLocked },
                snapToGrid = activeSurface.snapToGrid,
                gridType = activeSurface.gridType,
                cellSizeDp = activeSurface.cellSizeDp,
                onMove = { newX, newY ->
                    moveAsGroup(chip.groupId, chip.x, chip.y, newX, newY) {
                        actions.onMoveTableChip(chip.id, newX, newY)
                    }
                }
            )
        }

        // Notas Adhesivas
        activeSurface.stickyNotes.filter { "note:${it.id}" in visibleNotes }.forEach { note ->
            PlaymatStickyNoteItem(
                note = note,
                zoom = cameraZoom,
                isMovementEnabled = activeSurface.groups.none { it.id == note.groupId && it.isLocked },
                snapToGrid = activeSurface.snapToGrid,
                gridType = activeSurface.gridType,
                cellSizeDp = activeSurface.cellSizeDp,
                onDelete = { onDeleteStickyNote(note.id) },
                onMove = { newX, newY -> moveAsGroup(note.groupId, note.x, note.y, newX, newY) { onMoveStickyNote(note.id, newX, newY) } }
            )
        }

        // Fichas de estado y tensión
        activeSurface.statusChips.forEach { chip ->
            PlaymatStatusChipItem(
                chip = chip,
                zoom = cameraZoom,
                onMove = { newX, newY -> actions.onMoveStatusChip(chip.id, newX, newY) },
                onAdjust = { delta -> actions.onAdjustStatusChip(chip.id, delta) },
                onDelete = { actions.onDeleteStatusChip(chip.id) }
            )
        }

        // Mazos Físicos 3D y Pilas de Descarte en la Mesa
        activeSurface.decks.filter { "deck:${it.stackId}" in visibleDecks || "discard:${it.stackId}" in visibleDiscards }.forEach { deckPlacement ->
            val deckName = state.deckNames[deckPlacement.stackId] ?: "Mazo"
            val availableCount = state.deckCardCounts[deckPlacement.stackId] ?: 0
            val piledCards = piledCardsByDeck[deckPlacement.stackId] ?: emptyList()
            val totalCount = availableCount + piledCards.size
            val backImage = state.deckBackImages[deckPlacement.stackId]

            key("deck_${deckPlacement.stackId}") {
                if ("deck:${deckPlacement.stackId}" in visibleDecks) PlaymatDeckItem(
                    placement = deckPlacement,
                    deckName = deckName,
                    availableCount = availableCount,
                    totalCount = totalCount,
                    backImage = backImage,
                    zoom = cameraZoom,
                    templateSlots = currentTemplateSlots,
                    isGroupLocked = !activeSurface.isPreparationMode || activeSurface.groups.any { it.id == deckPlacement.groupId && it.isLocked },
                    isDropTargetHovered = (hoveredDropTargetDeckId == deckPlacement.stackId && !hoveredDropTargetIsDiscard),
                    snapToGrid = activeSurface.snapToGrid,
                    gridType = activeSurface.gridType,
                    cellSizeDp = activeSurface.cellSizeDp,
                    onTapDraw = {
                        val target = nextDeckDrawPosition(activeSurface, deckPlacement.stackId, state.cardsById)
                        actions.onQuickDraw(
                            deckPlacement.stackId,
                            target.x,
                            target.y
                        )
                    },
                    onDragDrawCardToPlaymat = { targetX, targetY, slotTag ->
                        onDrawFromDeck(deckPlacement.stackId, targetX, targetY, slotTag)
                        events.onDropConfirmed("Colocar en mesa")
                    },
                    onDrawPointer = { pointer, position ->
                        val preview = if (pointer == null || position == null) null else {
                            val zone = activeSurface.zones.asReversed().firstOrNull { position.x + 60f in it.x..(it.x + it.width) && position.y + 90f in it.y..(it.y + it.height) }
                            PlaymatCardDragPreview(-deckPlacement.stackId,
                                pointer.x - gestureEnvironment.bounds.left, pointer.y - gestureEnvironment.bounds.top,
                                position.x + 60f, position.y + 90f, zone?.let { "Colocar en ${it.name}" } ?: "Colocar en mesa")
                        }
                        events.onCardDragPreviewChanged(preview)
                    },
                    onMoveDeck = { newX, newY -> moveAsGroup(deckPlacement.groupId, deckPlacement.x, deckPlacement.y, newX, newY) { onMoveDeck(deckPlacement.stackId, newX, newY) } },
                    onHoverSlotChanged = { tag ->
                        events.onHoveredSlotTagChanged(tag)
                    },
                    onShuffleDeck = {
                        onReshuffleDeck(deckPlacement.stackId)
                    },
                    onTogglePositionLock = { actions.onToggleDeckPositionLock(deckPlacement.stackId) }
                )

                if ("discard:${deckPlacement.stackId}" in visibleDiscards) PlaymatDiscardPileItem(
                    stackId = deckPlacement.stackId,
                    x = deckPlacement.discardX ?: (deckPlacement.x + 150f),
                    y = deckPlacement.discardY ?: deckPlacement.y,
                    zoom = cameraZoom,
                    isMovementEnabled = activeSurface.isPreparationMode && activeSurface.groups.none { it.id == deckPlacement.discardGroupId && it.isLocked },
                    isDropTargetHovered = (hoveredDropTargetDeckId == deckPlacement.stackId && hoveredDropTargetIsDiscard),
                    snapToGrid = activeSurface.snapToGrid,
                    gridType = activeSurface.gridType,
                    cellSizeDp = activeSurface.cellSizeDp,
                    piledCards = piledCards,
                    onReshuffleToDeck = {
                        onReshuffleDeck(deckPlacement.stackId)
                    },
                    onMoveDiscardPile = { newX, newY ->
                        val oldX = deckPlacement.discardX ?: (deckPlacement.x + 150f)
                        val oldY = deckPlacement.discardY ?: deckPlacement.y
                        moveAsGroup(deckPlacement.discardGroupId, oldX, oldY, newX, newY) { onMoveDiscardPile(deckPlacement.stackId, newX, newY) }
                    },
                    onInspectCard = onCardDetailClick
                )
            }
        }

        // Hilos Narrativos y Conexiones de Investigación
        activeSurface.connections.filter { conn ->
            val from = endpointPositions[conn.effectiveFromId] ?: return@filter false
            val to = endpointPositions[conn.effectiveToId] ?: return@filter false
            val middleX = (from.x + to.x) / 2f
            val middleY = (from.y + to.y) / 2f + (kotlin.math.hypot(to.x - from.x, to.y - from.y) * 0.05f).coerceAtMost(35f)
            Rect(
                left = minOf(from.x, to.x, middleX) - 60f,
                top = minOf(from.y, to.y, middleY) - 40f,
                right = maxOf(from.x, to.x, middleX) + 60f,
                bottom = maxOf(from.y, to.y, middleY) + 40f
            ).overlaps(visibleWorldBounds)
        }.forEach { conn ->
            val fromPos = endpointPositions[conn.effectiveFromId]
            val toPos = endpointPositions[conn.effectiveToId]
            if (fromPos != null && toPos != null) {
                key("conn_${conn.id}") {
                    PlaymatConnectionLine(
                        connection = conn,
                        fromPos = fromPos,
                        toPos = toPos,
                        onEdit = { events.onEditingConnectionChanged(conn) }
                    )
                }
            }
        }

        // Cartas colocadas sobre el tapete con arrastre desacoplado y ultra fluido
        val collapsedCardGroups = activeSurface.groups.filter { group ->
            group.isCollapsed && !group.isHidden && group.memberIds.size >= 2 && group.memberIds.all { it.startsWith("card:") }
        }
        val collapsedCardIds = collapsedCardGroups.flatMapTo(hashSetOf()) { group ->
            group.memberIds.mapNotNull { it.substringAfter(':').toLongOrNull() }
        }
        collapsedCardGroups.forEach { group ->
            val members = activeSurface.cards.filter { "card:${it.cardId}" in group.memberIds }
            if (members.isNotEmpty() && members.any { "card:${it.cardId}" in visibleCardIds }) {
                val pileX = members.minOf { it.x }
                val pileY = members.minOf { it.y }
                val pileTint = MaterialTheme.colorScheme.primary
                var dragX by remember(group.id, pileX) { mutableFloatStateOf(pileX) }
                var dragY by remember(group.id, pileY) { mutableFloatStateOf(pileY) }
                val dragStartX = pileX
                val dragStartY = pileY
                Surface(
                    modifier = Modifier.offset { IntOffset((dragX * cameraZoom).roundToInt(), (dragY * cameraZoom).roundToInt()) }
                        .size(120.dp * cameraZoom, 180.dp * cameraZoom)
                        .zIndex(1_000_000f)
                        .playmatPieceDrag(
                            id = "group:${group.id}", x = pileX, y = pileY, enabled = !group.isLocked,
                            onDragging = {},
                            onPreview = { x, y -> dragX = x; dragY = y },
                            onCommit = { x, y -> actions.onMovePlaymatGroup(group.id, x - pileX, y - pileY) },
                            onTap = { actions.onTogglePlaymatGroupCollapsed(group.id) }
                        ),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(2.dp, pileTint),
                    shadowElevation = 12.dp
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val offset = 5.dp.toPx()
                            drawRoundRect(pileTint.copy(alpha = 0.18f), topLeft = Offset(offset, offset), size = Size(size.width - offset * 2, size.height - offset * 2), cornerRadius = CornerRadius(12.dp.toPx()))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Layers, null, tint = pileTint, modifier = Modifier.size(34.dp))
                            Text("${members.size} cartas", style = MaterialTheme.typography.titleSmall)
                            Text(group.name, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                            Text("Tocá para ver las cartas", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        val coveredIds = remember(activeSurface.cards) { coveredCardIds(activeSurface.cards) }
        activeSurface.cards.filter { "card:${it.cardId}" in visibleCardIds && it.cardId !in collapsedCardIds }.sortedBy { it.zIndex }.forEach { placement ->
            val card = cardsById[placement.cardId]
            if (card != null) {
                val isSelected = state.selectedPlaymatCardId == placement.cardId
                val isConnectingSource = connectingSourceEndpointId == "card_${placement.cardId}"
                val stackId = card.originDeckId ?: card.stackId
                val backImage = state.deckBackImages[stackId]

                key(placement.cardId) {
                    PlaymatCardItem(
                        placement = placement,
                        card = card,
                        backImage = backImage,
                        isSelected = isSelected,
                        isConnectingSource = isConnectingSource,
                        onStackSuggested = events.onStackSuggested,
                        isCovered = placement.cardId in coveredIds,
                        lowDetail = lowDetail,
                        onBringToFront = { actions.onSetCardLayer(placement.cardId, true) },
                        flashOnArrival = android.os.SystemClock.uptimeMillis() - sceneStartUptime > 1500L,
                        isMovementEnabled = activeSurface.groups.none { it.id == placement.clusterId && it.isLocked },
                        zoom = cameraZoom,
                        cameraX = cameraX,
                        cameraY = cameraY,
                        viewportWidthPx = viewportWidth,
                        viewportHeightPx = viewportHeight,
                        onCameraPanBy = events.onCameraPanBy,
                        onCardDragPreviewChanged = events.onCardDragPreviewChanged,
                        templateSlots = currentTemplateSlots,
                        snapToGrid = activeSurface.snapToGrid,
                        gridType = activeSurface.gridType,
                        cellSizeDp = activeSurface.cellSizeDp,
                        decks = activeSurface.decks,
                        dropSurface = activeSurface,
                        onDropConfirmed = events.onDropConfirmed,
                        onCardClick = {
                            if (connectingSourceEndpointId != null) {
                                val targetEndpoint = "card_${placement.cardId}"
                                if (connectingSourceEndpointId != targetEndpoint) {
                                    onCreateConnection(connectingSourceEndpointId!!, targetEndpoint)
                                }
                                events.onConnectingSourceChanged(null)
                            } else {
                                events.onSelectedTokenChanged(null)
                                events.onSelectedClockChanged(null)
                                // A tap selects the card. Selection is cleared by tapping empty canvas
                                // or by dismissing its action bar, so tapping again remains predictable.
                                onSelectCard(placement.cardId)
                            }
                        },
                        onCardDoubleTap = {
                            if (connectingSourceEndpointId == null) {
                                if (oneHandMode) {
                                    // Modo una mano: doble toque voltea la carta; ver detalle queda en la barra de la carta.
                                    actions.onFlipCard(placement.cardId)
                                } else {
                                    onSelectCard(placement.cardId)
                                    events.onShowCardDetailsPreviewChanged(true)
                                }
                            }
                        },
                        onCardLongPress = {
                            events.onSelectedTokenChanged(null)
                            events.onSelectedClockChanged(null)
                            onSelectCard(placement.cardId)
                        },
                        onMove = { cardId, finalX, finalY, slotTag ->
                            moveAsGroup(placement.clusterId, placement.x, placement.y, finalX, finalY) {
                                onMoveCard(cardId, finalX, finalY, slotTag)
                            }
                        },
                        onHoverSlotChanged = { tag ->
                            events.onHoveredSlotTagChanged(tag)
                        },
                        onReturnToDeck = { cardId -> actions.onReturnToDeck(cardId) },
                        onDiscardCard = { cardId -> actions.onDiscardCard(cardId) },
                        onDropTargetHoverChanged = { deckId, isDiscard ->
                            hoveredDropTargetDeckId = deckId
                            hoveredDropTargetIsDiscard = isDiscard
                        }
                    )
                }
            }
        }

        // Tokens de Personajes (PJ / PNJ)
        activeSurface.tokens.filter { "token:${it.id}" in visibleTokenIds }.forEach { token ->
            val isTokenSelected = selectedTokenId == token.id
            val isTokenConnectingSource = connectingSourceEndpointId == "token_${token.id}"
            key("token_${token.id}") {
                PlaymatTokenItem(
                    token = token,
                    isSelected = isTokenSelected,
                    isConnectingSource = isTokenConnectingSource,
                    zoom = cameraZoom,
                    isMovementEnabled = activeSurface.groups.none { it.id == token.groupId && it.isLocked },
                    snapToGrid = activeSurface.snapToGrid,
                    gridType = activeSurface.gridType,
                    cellSizeDp = activeSurface.cellSizeDp,
                    onTokenClick = {
                        if (connectingSourceEndpointId != null) {
                            val targetEndpoint = "token_${token.id}"
                            if (connectingSourceEndpointId != targetEndpoint) {
                                onCreateConnection(connectingSourceEndpointId!!, targetEndpoint)
                            }
                            events.onConnectingSourceChanged(null)
                        } else {
                            events.onSelectedTokenChanged(if (isTokenSelected) null else token.id)
                            events.onSelectedClockChanged(null)
                            onSelectCard(null)
                        }
                    },
                    onDragProgress = { start, current ->
                        events.onTokenDragPositionsChanged(start, current)
                    },
                    onMove = { tokenId, finalX, finalY ->
                        moveAsGroup(token.groupId, token.x, token.y, finalX, finalY) { onMoveToken(tokenId, finalX, finalY) }
                    },
                    onStartConnection = {
                        events.onConnectingSourceChanged("token_${token.id}")
                        events.onSelectedTokenChanged(null)
                    },
                    onEditHp = {
                        events.onEditingHpTokenChanged(token)
                        events.onSelectedTokenChanged(null)
                    },
                    onToggleFaction = {
                        val nextType = when (token.tokenType) {
                            PlaymatTokenType.ALLY -> PlaymatTokenType.NEUTRAL
                            PlaymatTokenType.NEUTRAL -> PlaymatTokenType.ENEMY
                            PlaymatTokenType.ENEMY -> PlaymatTokenType.ALLY
                        }
                        onUpdateTokenType(token.id, nextType)
                    },
                    onRemove = {
                        onRemoveToken(token.id)
                        events.onSelectedTokenChanged(null)
                    },
                    onDismissMenu = {
                        events.onSelectedTokenChanged(null)
                    }
                )
            }
        }

        // Relojes de Progreso (Progress Clocks estilo Blades in the Dark)
        activeSurface.clocks.filter { "clock:${it.id}" in visibleClockIds }.forEach { clock ->
            val isClockSelected = selectedClockId == clock.id
            val isClockConnectingSource = connectingSourceEndpointId == "clock_${clock.id}"
            key("clock_${clock.id}") {
                PlaymatClockItem(
                    clock = clock,
                    isSelected = isClockSelected,
                    isConnectingSource = isClockConnectingSource,
                    zoom = cameraZoom,
                    isMovementEnabled = activeSurface.groups.none { it.id == clock.groupId && it.isLocked },
                    snapToGrid = activeSurface.snapToGrid,
                    gridType = activeSurface.gridType,
                    cellSizeDp = activeSurface.cellSizeDp,
                    onClockClick = {
                        if (connectingSourceEndpointId != null) {
                            val targetEndpoint = "clock_${clock.id}"
                            if (connectingSourceEndpointId != targetEndpoint) {
                                onCreateConnection(connectingSourceEndpointId!!, targetEndpoint)
                            }
                            events.onConnectingSourceChanged(null)
                        } else {
                            events.onSelectedClockChanged(if (isClockSelected) null else clock.id)
                            events.onSelectedTokenChanged(null)
                            onSelectCard(null)
                        }
                    },
                    onMove = { clockId, finalX, finalY ->
                        moveAsGroup(clock.groupId, clock.x, clock.y, finalX, finalY) { onMoveClock(clockId, finalX, finalY) }
                    },
                    onAdvanceProgress = {
                        val nextProgress = (clock.filledSegments + 1).coerceAtMost(clock.totalSegments)
                        onUpdateClockProgress(clock.id, nextProgress)
                    },
                    onReduceProgress = {
                        val prevProgress = (clock.filledSegments - 1).coerceAtLeast(0)
                        onUpdateClockProgress(clock.id, prevProgress)
                    },
                    onResetProgress = {
                        onUpdateClockProgress(clock.id, 0)
                    },
                    onStartConnection = {
                        events.onConnectingSourceChanged("clock_${clock.id}")
                        events.onSelectedClockChanged(null)
                    },
                    onRemove = {
                        onRemoveClock(clock.id)
                        events.onSelectedClockChanged(null)
                    },
                    onDismissMenu = {
                        events.onSelectedClockChanged(null)
                    }
                )
            }
        }
    }
}
}
