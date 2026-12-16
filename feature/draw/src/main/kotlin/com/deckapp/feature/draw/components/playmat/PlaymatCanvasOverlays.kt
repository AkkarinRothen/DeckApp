package com.deckapp.feature.draw.components.playmat

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.deckapp.core.model.*
import com.deckapp.feature.draw.model.state.PlaymatArrangement
import com.deckapp.feature.draw.model.state.PlaymatArrangementScope
import com.deckapp.feature.draw.model.state.PlaymatArrangementOrder
import com.deckapp.feature.draw.model.state.PlaymatArrangementRequest
import com.deckapp.feature.draw.model.state.PlaymatArrangementPlan
import com.deckapp.feature.draw.model.state.PlaymatActions
import com.deckapp.feature.draw.model.state.PlaymatSelectionAction
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import com.deckapp.core.ui.util.toCoilModel
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.roundToInt

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun PlaymatCanvasOverlays(
    state: PlaymatOverlayState,
    events: PlaymatCanvasEvents
) {
    val actions = state.actions
    val options = LocalPlaymatOptions.current
    val updateOptions = LocalPlaymatOptionsUpdater.current
    val qol = LocalPlaymatQol.current
    val bottomBarHeight = playmatBottomBarHeight(options.oneHand)
    val keyboardVisible = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    val activeSurface = state.activeSurface
    val deckFrame = LocalPlaymatDeckFrame.current
    val cameraX = state.cameraX
    val cameraY = state.cameraY
    val cameraZoom = state.cameraZoom
    val density = androidx.compose.ui.platform.LocalDensity.current
    val onPlaceCardOnPlaymat = actions.onPlaceCardOnPlaymat
    val onRotateCard = actions.onRotateCard
    val onFlipCard = actions.onFlipCard
    val onReturnToHand = actions.onReturnToHand
    val onDiscardCard = actions.onDiscardCard
    val onSelectCard = actions.onSelectCard
    val onToggleHandTray = actions.onToggleHandTray
    val onSelectSurface = actions.onSelectSurface
    val onCreateSurface = actions.onCreateSurface
    val onDeleteSurface = actions.onDeleteSurface
    val onSetTheme = actions.onSetTheme
    val onSetTemplate = actions.onSetTemplate
    val onUpdateCamera = actions.onUpdateCamera
    val onQuickDraw = actions.onQuickDraw
    val onAddStickyNote = actions.onAddStickyNote
    val onCardDetailClick = actions.onCardDetailClick
    val onAddTableChip = actions.onAddTableChip
    val allSurfaces = state.allSurfaces
    val handCardDrag = state.handCardDrag
    val showDiceOverlay = state.showDiceOverlay
    val isRulerActive = state.isRulerActive
    val rulerStartPos = state.rulerStartPos
    val rulerCurrentPos = state.rulerCurrentPos
    val tokenDragStartPos = state.tokenDragStartPos
    val tokenDragCurrentPos = state.tokenDragCurrentPos
    val connectingSourceEndpointId = state.connectingSourceEndpointId
    val placedCardIds = state.placedCardIds
    val selectedCardPlacement = state.selectedCardPlacement
    var radialMenuSize by remember { mutableStateOf(IntSize.Zero) }
    var showGroupsDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showComfortDialog by androidx.compose.runtime.saveable.rememberSaveable(activeSurface.id) { mutableStateOf(false) }
    if (showComfortDialog) PlaymatComfortDialog(activeSurface, state.pile, actions, cameraZoom, state.isPreparingTurn,
        onZoom = { zoom ->
            val centerX = (state.canvasBoundsInWindow.width / 2f - cameraX) / cameraZoom
            val centerY = (state.canvasBoundsInWindow.height / 2f - cameraY) / cameraZoom
            events.onSetCameraTransform(state.canvasBoundsInWindow.width / 2f - centerX * zoom,
                state.canvasBoundsInWindow.height / 2f - centerY * zoom, zoom)
        }, onDismiss = { showComfortDialog = false })
    var showZonesDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showLayoutsDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showCameraViewsDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showMinimap by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showSearchDialog by androidx.compose.runtime.saveable.rememberSaveable(activeSurface.id) { mutableStateOf(false) }
    var showDeckManager by androidx.compose.runtime.saveable.rememberSaveable(activeSurface.id) { mutableStateOf(false) }
    var openArrangementOnDeckManager by remember(activeSurface.id) { mutableStateOf(false) }
    var compactPreviewCardId by androidx.compose.runtime.saveable.rememberSaveable(activeSurface.id) { mutableStateOf<Long?>(null) }
    var favoritesDockExpanded by androidx.compose.runtime.saveable.rememberSaveable(activeSurface.id) { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    var pendingArrangement by remember(activeSurface.id) { mutableStateOf<PlaymatArrangementRequest?>(null) }
    var pendingArrangementPlan by remember(activeSurface.id) { mutableStateOf<PlaymatArrangementPlan?>(null) }
    var pendingArrangementZoom by remember(activeSurface.id) { mutableFloatStateOf(cameraZoom) }
    var previewPanelHeight by remember { mutableFloatStateOf(0f) }
    var showFineAdjustment by remember { mutableStateOf(false) }
    val arrangementSnackbar = remember { SnackbarHostState() }
    val arrangementScope = rememberCoroutineScope()
    if (showSearchDialog) PlaymatSearchDialog(
        surface = activeSurface,
        cardsById = state.cardsById,
        deckNames = state.deckNames,
        onDismiss = { showSearchDialog = false },
        onBringHere = { result ->
            val zoom = cameraZoom.coerceAtLeast(0.1f)
            actions.onBringPieceHere(result.id,
                (state.canvasBoundsInWindow.width / 2f - cameraX) / zoom,
                (state.canvasBoundsInWindow.height * 0.4f - cameraY) / zoom)
            showSearchDialog = false
        },
        onFocus = { result ->
            result.hiddenGroupIds.forEach(actions.onTogglePlaymatGroupVisibility)
            if (result.focusGroupId != null) state.onCenterGroup(result.focusGroupId)
            else result.position?.let { state.onCenterAtWorld(it.x, it.y) }
            showSearchDialog = false
        }
    )
    if (showGroupsDialog) PlaymatGroupsDialog(
        surface = activeSurface,
        actions = actions,
        deckNames = state.deckNames,
        onJumpToGroup = state.onCenterGroup,
        onDismiss = { showGroupsDialog = false }
    )
    if (showZonesDialog) {
        val bounds = state.canvasBoundsInWindow
        val zoom = cameraZoom.coerceAtLeast(0.1f)
        PlaymatZonesDialog(
            onSelectZoneMembers = { ids -> events.onSelectAreaMembers(ids); showZonesDialog = false },
            surface = activeSurface,
            actions = actions,
            selectedMemberIds = state.selectedGroupMemberIds,
            memberLabels = remember(activeSurface, state.cardsById, state.deckNames) {
                buildMap {
                    activeSurface.cards.forEach { placement ->
                        put("card:${placement.cardId}", if (!placement.isFaceUp || activeSurface.groups.any { it.id == placement.clusterId && it.isHidden }) "Carta oculta" else state.cardsById[placement.cardId]?.title?.takeIf(String::isNotBlank) ?: "Carta ${placement.cardId}")
                    }
                    activeSurface.decks.forEach { deck ->
                        put("deck:${deck.stackId}", "Mazo: ${state.deckNames[deck.stackId] ?: deck.stackId}")
                        put("discard:${deck.stackId}", "Descarte: ${state.deckNames[deck.stackId] ?: deck.stackId}")
                    }
                    activeSurface.stickyNotes.forEach { put("note:${it.id}", "Nota: ${it.text.take(30)}") }
                    activeSurface.tableChips.forEach { put("chip:${it.id}", "Ficha: ${it.tableName}") }
                    activeSurface.tokens.forEach { put("token:${it.id}", "Token: ${it.name}") }
                    activeSurface.clocks.forEach { put("clock:${it.id}", "Reloj: ${it.title}") }
                }
            },
            centerX = (bounds.width / 2f - cameraX) / zoom,
            centerY = (bounds.height / 2f - cameraY) / zoom,
            onFocus = state.onCenterAtWorld,
            onFocusMember = { memberId ->
                val point = when {
                    memberId.startsWith("card:") -> activeSurface.cards.firstOrNull { "card:${it.cardId}" == memberId }?.let { it.x + 60f to it.y + 90f }
                    memberId.startsWith("deck:") -> activeSurface.decks.firstOrNull { "deck:${it.stackId}" == memberId }?.let { it.x + 60f to it.y + 90f }
                    memberId.startsWith("discard:") -> activeSurface.decks.firstOrNull { "discard:${it.stackId}" == memberId }?.let { (it.discardX ?: it.x + 150f) + 60f to (it.discardY ?: it.y) + 90f }
                    memberId.startsWith("note:") -> activeSurface.stickyNotes.firstOrNull { "note:${it.id}" == memberId }?.let { it.x + 60f to it.y + 50f }
                    memberId.startsWith("chip:") -> activeSurface.tableChips.firstOrNull { "chip:${it.id}" == memberId }?.let { it.x + 60f to it.y + 30f }
                    memberId.startsWith("token:") -> activeSurface.tokens.firstOrNull { "token:${it.id}" == memberId }?.let { it.x + 32f to it.y + 32f }
                    memberId.startsWith("clock:") -> activeSurface.clocks.firstOrNull { "clock:${it.id}" == memberId }?.let { it.x + 40f to it.y + 40f }
                    else -> null
                }
                point?.let { state.onCenterAtWorld(it.first, it.second) }
            },
            onMoveSelectionIntoZone = { zone ->
                fun centerFor(memberId: String): Pair<Float, Float>? = when {
                    memberId.startsWith("card:") -> activeSurface.cards.firstOrNull { "card:${it.cardId}" == memberId }?.let { it.x + 60f to it.y + 90f }
                    memberId.startsWith("deck:") -> activeSurface.decks.firstOrNull { "deck:${it.stackId}" == memberId }?.let { it.x + 60f to it.y + 90f }
                    memberId.startsWith("discard:") -> activeSurface.decks.firstOrNull { "discard:${it.stackId}" == memberId }?.let { (it.discardX ?: it.x + 150f) + 60f to (it.discardY ?: it.y) + 90f }
                    memberId.startsWith("note:") -> activeSurface.stickyNotes.firstOrNull { "note:${it.id}" == memberId }?.let { it.x + 60f to it.y + 50f }
                    memberId.startsWith("chip:") -> activeSurface.tableChips.firstOrNull { "chip:${it.id}" == memberId }?.let { it.x + 60f to it.y + 30f }
                    memberId.startsWith("token:") -> activeSurface.tokens.firstOrNull { "token:${it.id}" == memberId }?.let { it.x + 32f to it.y + 32f }
                    memberId.startsWith("clock:") -> activeSurface.clocks.firstOrNull { "clock:${it.id}" == memberId }?.let { it.x + 40f to it.y + 40f }
                    else -> null
                }
                val points = state.selectedGroupMemberIds.mapNotNull(::centerFor)
                if (points.isNotEmpty()) {
                    val centerX = (points.minOf { it.first } + points.maxOf { it.first }) / 2f
                    val centerY = (points.minOf { it.second } + points.maxOf { it.second }) / 2f
                    actions.onMovePlaymatSelection(
                        state.selectedGroupMemberIds,
                        zone.x + zone.width / 2f - centerX,
                        zone.y + zone.height / 2f - centerY
                    )
                }
                showZonesDialog = false
            },
            onMoveSelectionOutOfZone = { zone ->
                fun centerFor(memberId: String): Pair<Float, Float>? = when {
                    memberId.startsWith("card:") -> activeSurface.cards.firstOrNull { "card:${it.cardId}" == memberId }?.let { it.x + 60f to it.y + 90f }
                    memberId.startsWith("deck:") -> activeSurface.decks.firstOrNull { "deck:${it.stackId}" == memberId }?.let { it.x + 60f to it.y + 90f }
                    memberId.startsWith("discard:") -> activeSurface.decks.firstOrNull { "discard:${it.stackId}" == memberId }?.let { (it.discardX ?: it.x + 150f) + 60f to (it.discardY ?: it.y) + 90f }
                    memberId.startsWith("note:") -> activeSurface.stickyNotes.firstOrNull { "note:${it.id}" == memberId }?.let { it.x + 60f to it.y + 50f }
                    memberId.startsWith("chip:") -> activeSurface.tableChips.firstOrNull { "chip:${it.id}" == memberId }?.let { it.x + 60f to it.y + 30f }
                    memberId.startsWith("token:") -> activeSurface.tokens.firstOrNull { "token:${it.id}" == memberId }?.let { it.x + 32f to it.y + 32f }
                    memberId.startsWith("clock:") -> activeSurface.clocks.firstOrNull { "clock:${it.id}" == memberId }?.let { it.x + 40f to it.y + 40f }
                    else -> null
                }
                val movableMembers = state.selectedGroupMemberIds intersect zone.memberIds
                val points = movableMembers.mapNotNull(::centerFor)
                if (points.isNotEmpty()) {
                    val centerX = (points.minOf { it.first } + points.maxOf { it.first }) / 2f
                    val centerY = (points.minOf { it.second } + points.maxOf { it.second }) / 2f
                    actions.onMovePlaymatSelection(movableMembers, zone.x - 90f - centerX, zone.y + zone.height / 2f - centerY)
                }
                showZonesDialog = false
            },
            onArrangeZone = { zone ->
                val deckIds = zone.memberIds.filter { it.startsWith("deck:") || it.startsWith("discard:") }
                    .mapNotNull { it.substringAfter(':').toLongOrNull() }.distinct()
                    .takeUnless { activeSurface.deckFrame.enabled }.orEmpty()
                val cardIds = zone.memberIds.filter { it.startsWith("card:") }
                    .mapNotNull { it.substringAfter(':').toLongOrNull() }
                if (deckIds.isNotEmpty() || cardIds.isNotEmpty()) {
                    val layout = calculatePlaymatArrangementLayout(
                        deckCount = deckIds.size,
                        cardCount = cardIds.size,
                        mode = PlaymatArrangement.GRID,
                        viewportWidth = zone.width / density.density,
                        viewportHeight = zone.height / density.density,
                        currentZoom = 1f
                    )
                    val request = PlaymatArrangementRequest(
                        deckIds = deckIds,
                        cardIds = cardIds,
                        mode = PlaymatArrangement.GRID,
                        preserveProtected = true,
                        centerX = zone.x + zone.width / 2f,
                        centerY = zone.y + zone.height / 2f,
                        deckColumns = layout.deckColumns,
                        cardColumns = layout.cardColumns,
                        targetZoneId = zone.id,
                        pieceScale = density.density
                    )
                    val plan = actions.onPreviewPlaymatArrangement(request)
                    if (plan.itemCount > 0) {
                        pendingArrangement = request
                        pendingArrangementPlan = plan
                        pendingArrangementZoom = minOf(cameraZoom, layout.zoom)
                        showZonesDialog = false
                    } else {
                        arrangementScope.launch {
                            arrangementSnackbar.showSnackbar("El área no tiene espacio para ordenar sus piezas. Aumenta su tamaño e inténtalo de nuevo.")
                        }
                    }
                }
            },
            onDismiss = { showZonesDialog = false }
        )
    }
    if (showLayoutsDialog) PlaymatLayoutsDialog(
        surface = activeSurface,
        actions = actions,
        sessionDeckIds = state.deckRefs.map { it.stackId },
        onDismiss = { showLayoutsDialog = false }
    )
    if (showCameraViewsDialog) PlaymatCameraViewsDialog(
        surface = activeSurface,
        actions = actions,
        cameraX = cameraX,
        cameraY = cameraY,
        cameraZoom = cameraZoom,
        viewportWidth = state.canvasBoundsInWindow.width,
        viewportHeight = state.canvasBoundsInWindow.height,
        onApply = events.onSetCameraTransform,
        onDismiss = { showCameraViewsDialog = false }
    )
    if (showCreateGroupDialog) AlertDialog(
        onDismissRequest = { showCreateGroupDialog = false },
        title = { Text("Crear grupo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${state.selectedGroupMemberCount} piezas seleccionadas")
                OutlinedTextField(
                    value = newGroupName,
                    onValueChange = { newGroupName = it },
                    label = { Text("Nombre del grupo") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (newGroupName.isNotBlank() && state.selectedGroupMemberIds.isNotEmpty()) {
                    actions.onCreatePlaymatGroup(newGroupName, state.selectedGroupMemberIds)
                    showCreateGroupDialog = false
                }
            }) { Text("Crear") }
        },
        dismissButton = { TextButton(onClick = { showCreateGroupDialog = false }) { Text("Cancelar") } }
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val isCompactWidth = maxWidth < 600.dp || maxHeight < 480.dp
    val isTabletWidth = maxWidth >= 720.dp && maxHeight >= 480.dp
    if (!keyboardVisible && !state.isZenMode && pendingArrangement == null && !showDeckManager) {
        PlaymatQolControls(state,
            onQuickDraw = { events.onShowQuickDrawDialogChanged(true) }, onSearch = { showSearchDialog = true },
            modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = if (isCompactWidth) 8.dp else 76.dp)
                .widthIn(max = maxWidth - 16.dp).zIndex(15f))
    }
    val compactPreviewCard = compactPreviewCardId?.let(state.cardsById::get) ?: state.selectedCard
    if (!isTabletWidth && state.isCardDetailsPreviewVisible && compactPreviewCard != null) {
        PlaymatMobileReader(state, compactPreviewCard.id, onClose = {
            compactPreviewCardId = null
            events.onShowCardDetailsPreviewChanged(false)
        })
    }
    PlaymatOverlapSheet(state, onRead = { id ->
        compactPreviewCardId = id
        actions.onSelectCard(id)
        events.onShowCardDetailsPreviewChanged(true)
    })
    if (showDeckManager && !state.isZenMode) {
        PlaymatDeckManagerDialog(
            deckRefs = state.deckRefs,
            deckNames = state.deckNames,
            deckCardCounts = state.deckCardCounts,
            placements = activeSurface.decks,
            placedCardCount = activeSurface.cards.size,
            favoriteDeckIds = activeSurface.favoriteDeckIds,
            groups = activeSurface.groups,
            zones = activeSurface.zones,
            selectedMemberIds = state.selectedGroupMemberIds,
            openArrangementOnLaunch = openArrangementOnDeckManager,
            resources = remember(activeSurface, state.cardsById, state.deckNames) {
                buildPlaymatSearchResults(activeSurface, state.cardsById, state.deckNames)
            },
            windowClass = when {
                maxWidth >= 1000.dp -> DeckManagerWindowClass.EXPANDED
                maxWidth >= 720.dp -> DeckManagerWindowClass.MEDIUM
                else -> DeckManagerWindowClass.COMPACT
            },
            onSetVisible = actions.onSetDeckVisibleOnPlaymat,
            onSetFavorite = actions.onSetDeckFavorite,
            onReorderDecks = actions.onReorderSessionDecks,
            onArrangePlaymat = { scope, targetZoneId, mode, order, preserveProtected ->
                openArrangementOnDeckManager = false
                val hiddenGroupIds = activeSurface.groups.filter { it.isHidden }.mapTo(hashSetOf()) { it.id }
                val visibleDeckIds = activeSurface.decks.filter { placement ->
                    !activeSurface.deckFrame.enabled && placement.isVisibleOnPlaymat &&
                        placement.groupId !in hiddenGroupIds && placement.discardGroupId !in hiddenGroupIds &&
                        activeSurface.groups.none { group ->
                            group.isHidden && ("deck:${placement.stackId}" in group.memberIds ||
                                "discard:${placement.stackId}" in group.memberIds)
                        }
                }.map { it.stackId }
                val visibleCardIds = activeSurface.cards.filter { placement ->
                    activeSurface.groups.none { group -> group.isHidden && "card:${placement.cardId}" in group.memberIds }
                }.map { it.cardId }
                val selectedIds = when (scope) {
                    PlaymatArrangementScope.SELECTION -> state.selectedGroupMemberIds
                    PlaymatArrangementScope.ZONE -> activeSurface.zones.firstOrNull { it.id == targetZoneId }?.memberIds.orEmpty()
                    else -> emptySet()
                }
                val deckScopeIds = when (scope) {
                    PlaymatArrangementScope.ALL -> visibleDeckIds
                    PlaymatArrangementScope.DECKS -> visibleDeckIds
                    PlaymatArrangementScope.CARDS -> emptyList()
                    PlaymatArrangementScope.SELECTION, PlaymatArrangementScope.ZONE -> visibleDeckIds.filter { "deck:$it" in selectedIds }
                }
                val cardScopeIds = when (scope) {
                    PlaymatArrangementScope.ALL, PlaymatArrangementScope.CARDS -> visibleCardIds
                    PlaymatArrangementScope.DECKS -> emptyList()
                    PlaymatArrangementScope.SELECTION, PlaymatArrangementScope.ZONE -> visibleCardIds.filter { "card:$it" in selectedIds }
                }
                val deckIds = when (order) {
                    PlaymatArrangementOrder.MANUAL -> deckScopeIds
                    PlaymatArrangementOrder.NAME, PlaymatArrangementOrder.TYPE -> deckScopeIds.sortedBy { state.deckNames[it].orEmpty().lowercase() }
                }
                val cardIds = when (order) {
                    PlaymatArrangementOrder.MANUAL -> cardScopeIds
                    PlaymatArrangementOrder.NAME -> cardScopeIds.sortedBy { state.cardsById[it]?.title.orEmpty().lowercase() }
                    PlaymatArrangementOrder.TYPE -> cardScopeIds.sortedWith(compareBy<Long> {
                        state.cardsById[it]?.let { card -> state.deckNames[card.originDeckId ?: card.stackId].orEmpty().lowercase() }.orEmpty()
                    }.thenBy { state.cardsById[it]?.title.orEmpty().lowercase() })
                }
                val viewport = state.canvasBoundsInWindow
                val safeZoom = cameraZoom.coerceAtLeast(0.1f)
                val targetZone = activeSurface.zones.firstOrNull { it.id == targetZoneId }
                    ?.takeIf { scope == PlaymatArrangementScope.ZONE }
                val centerX = targetZone?.let { it.x + it.width / 2f } ?: (viewport.width / 2f - cameraX) / safeZoom
                val centerY = targetZone?.let { it.y + it.height / 2f } ?: (viewport.height / 2f - cameraY) / safeZoom
                val availableWidth = targetZone?.width ?: viewport.width
                val availableHeight = targetZone?.height ?: viewport.height
                val layout = calculatePlaymatArrangementLayout(
                    deckCount = deckIds.size,
                    cardCount = cardIds.size,
                    mode = mode,
                    viewportWidth = availableWidth / density.density,
                    viewportHeight = (availableHeight - 150f * density.density).coerceAtLeast(80f) / density.density,
                    currentZoom = safeZoom
                )
                if (deckIds.isNotEmpty() || cardIds.isNotEmpty()) {
                    val request = PlaymatArrangementRequest(
                            deckIds = deckIds,
                            cardIds = cardIds,
                            mode = mode,
                            preserveProtected = preserveProtected,
                            centerX = centerX,
                            centerY = centerY,
                            deckColumns = layout.deckColumns,
                            cardColumns = layout.cardColumns,
                            targetZoneId = targetZone?.id,
                            viewportWorldWidth = if (targetZone == null) (viewport.width - 32f).coerceAtLeast(1f) / layout.zoom else targetZone.width,
                            viewportWorldHeight = if (targetZone == null) (viewport.height - 32f).coerceAtLeast(1f) / layout.zoom else targetZone.height,
                            order = order,
                            pieceScale = density.density
                        )
                    val plan = actions.onPreviewPlaymatArrangement(request)
                    if (plan.itemCount > 0) {
                        val leftEdges = plan.decks.values.flatMap { listOf(it.first, it.first + 150f) } + plan.cards.values.map { it.first }
                        val rightEdges = plan.decks.values.map { it.first + 270f } + plan.cards.values.map { it.first + 120f }
                        val topEdges = plan.decks.values.map { it.second } + plan.cards.values.map { it.second }
                        val bottomEdges = plan.decks.values.map { it.second + 180f } + plan.cards.values.map { it.second + 180f }
                        val centeredRequest = request.copy(
                            centerX = (leftEdges.min() + rightEdges.max()) / 2f,
                            centerY = (topEdges.min() + bottomEdges.max()) / 2f
                        )
                        pendingArrangement = centeredRequest
                        pendingArrangementPlan = plan
                        pendingArrangementZoom = layout.zoom
                        showDeckManager = false
                    } else {
                        arrangementScope.launch {
                            arrangementSnackbar.showSnackbar("No se encontró una disposición segura fuera de las zonas y piezas protegidas.")
                        }
                    }
                }
            },
            onFocusResource = { result ->
                result.hiddenGroupIds.forEach(actions.onTogglePlaymatGroupVisibility)
                if (activeSurface.deckFrame.enabled && result.kind in setOf(PlaymatSearchKind.DECK, PlaymatSearchKind.DISCARD)) deckFrame?.configure?.invoke()
                else if (result.focusGroupId != null) state.onCenterGroup(result.focusGroupId)
                else result.position?.let { state.onCenterAtWorld(it.x, it.y) }
                showDeckManager = false
            },
            onQuickAction = { result ->
                when (result.kind) {
                    PlaymatSearchKind.CARD -> result.id.removePrefix("card:").toLongOrNull()?.let { cardId ->
                        showDeckManager = false
                        actions.onCardDetailClick(cardId)
                    }
                    PlaymatSearchKind.DECK -> result.id.removePrefix("deck:").toLongOrNull()?.let { stackId ->
                        if (activeSurface.deckFrame.enabled) deckFrame?.drawAtCenter?.invoke(stackId)
                        else activeSurface.decks.firstOrNull { it.stackId == stackId }?.let { deck ->
                            val target = nextDeckDrawPosition(activeSurface, stackId, state.cardsById, deck.x, deck.y)
                            actions.onQuickDraw(stackId, target.x, target.y)
                        }
                    }
                    PlaymatSearchKind.DISCARD -> result.id.removePrefix("discard:").toLongOrNull()?.let(actions.onReshuffleDeck)
                    else -> Unit
                }
            },
            onCreateGroupForDeck = { name, stackId ->
                actions.onCreatePlaymatGroup(name, setOf("deck:$stackId"))
            },
            onAssignDeckToGroup = { stackId, targetGroupId ->
                val memberId = "deck:$stackId"
                activeSurface.groups.forEach { group ->
                    val existingMembers = group.memberIds - memberId
                    val updatedMembers = if (group.id == targetGroupId) existingMembers + memberId else existingMembers
                    actions.onSetPlaymatGroupMembers(group.id, updatedMembers)
                }
            },
            onManageGroups = {
                showDeckManager = false
                showGroupsDialog = true
            },
            onDismiss = { showDeckManager = false; openArrangementOnDeckManager = false }
        )
    }
    val previewRequest = pendingArrangement
    val previewPlan = pendingArrangementPlan
    if (previewRequest != null && previewPlan != null) {
        val previewBounds = state.canvasBoundsInWindow
        val scale = previewRequest.pieceScale
        val minX = (previewPlan.decks.values.map { it.first } + previewPlan.cards.values.map { it.first }).min()
        val maxX = (previewPlan.decks.values.map { it.first + 270f * scale } + previewPlan.cards.values.map { it.first + 120f * scale }).max()
        val minY = (previewPlan.decks.values.map { it.second } + previewPlan.cards.values.map { it.second }).min()
        val maxY = (previewPlan.decks.values.map { it.second + 180f * scale } + previewPlan.cards.values.map { it.second + 180f * scale }).max()
        val safeHeight = (previewBounds.height - maxOf(previewPanelHeight, 120f * density.density) - 28f * density.density).coerceAtLeast(1f)
        val previewZoom = minOf(pendingArrangementZoom, (previewBounds.width - 24f * density.density).coerceAtLeast(1f) / (maxX - minX).coerceAtLeast(1f),
            safeHeight / (maxY - minY).coerceAtLeast(1f)).coerceAtLeast(0.1f)
        val previewCameraX = previewBounds.width / 2f - (minX + maxX) / 2f * previewZoom
        val previewCameraY = safeHeight / 2f + 8f * density.density - (minY + maxY) / 2f * previewZoom
        val previewBorder = MaterialTheme.colorScheme.primary
        val previewBack = MaterialTheme.colorScheme.surfaceVariant
        val previewBottomPadding = 12.dp
        val movedDeckCount = previewPlan.decks.count { (stackId, position) ->
            activeSurface.decks.firstOrNull { it.stackId == stackId }?.let { it.x != position.first || it.y != position.second } == true
        }
        val movedCardCount = previewPlan.cards.count { (cardId, position) ->
            activeSurface.cards.firstOrNull { it.cardId == cardId }?.let { it.x != position.first || it.y != position.second } == true
        }
        previewPlan.decks.forEach { (stackId, position) ->
            val back = state.deckBackImages[stackId]
            Box(
                Modifier.offset { IntOffset((position.first * previewZoom + previewCameraX).roundToInt(), (position.second * previewZoom + previewCameraY).roundToInt()) }
                    .size(120.dp * previewZoom, 180.dp * previewZoom)
                    .clip(RoundedCornerShape(8.dp)).background(previewBack).border(2.dp, previewBorder, RoundedCornerShape(8.dp))
            ) {
                if (back != null) AsyncImage(model = back.toCoilModel(), contentDescription = "Vista previa del mazo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Icon(Icons.Default.Style, null, modifier = Modifier.align(Alignment.Center), tint = previewBorder)
            }
            Box(
                Modifier.offset { IntOffset(((position.first + 150f * scale) * previewZoom + previewCameraX).roundToInt(), (position.second * previewZoom + previewCameraY).roundToInt()) }
                    .size(120.dp * previewZoom, 180.dp * previewZoom)
                    .clip(RoundedCornerShape(8.dp)).background(previewBack).border(2.dp, previewBorder.copy(alpha = 0.65f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.DeleteOutline, "Descarte", tint = previewBorder.copy(alpha = 0.65f)) }
        }
        previewPlan.cards.forEach { (cardId, position) ->
            val card = state.cardsById[cardId]
            val image = if (card?.isRevealed == false) state.deckBackImages[card.originDeckId ?: card.stackId]
                else card?.activeFace?.imagePath ?: card?.activeFace?.reversedImagePath
            Box(
                Modifier.offset { IntOffset((position.first * previewZoom + previewCameraX).roundToInt(), (position.second * previewZoom + previewCameraY).roundToInt()) }
                    .size(120.dp * previewZoom, 180.dp * previewZoom)
                    .clip(RoundedCornerShape(8.dp)).background(previewBack).border(2.dp, previewBorder, RoundedCornerShape(8.dp))
            ) {
                if (image != null) AsyncImage(model = image.toCoilModel(), contentDescription = card?.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Text(if (card?.isRevealed == false) "Carta boca abajo" else card?.title ?: "Carta",
                    modifier = Modifier.align(Alignment.Center).padding(8.dp), style = MaterialTheme.typography.labelMedium, maxLines = 3)
            }
        }
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter)
                .padding(bottom = previewBottomPadding, start = 12.dp, end = 12.dp, top = 12.dp)
                .widthIn(max = 620.dp).fillMaxWidth().onSizeChanged { previewPanelHeight = it.height.toFloat() },
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
            tonalElevation = 8.dp,
            shadowElevation = 8.dp
        ) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Vista previa · $movedDeckCount mazos · $movedCardCount cartas", style = MaterialTheme.typography.labelLarge, maxLines = 2)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { pendingArrangement = null; pendingArrangementPlan = null }, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                    Button(onClick = {
                        actions.onArrangePlaymat(previewRequest.copy(previewPlan = previewPlan))
                        events.onSetCameraTransform(
                            previewCameraX,
                            previewCameraY,
                            previewZoom
                        )
                        arrangementSnackbar.currentSnackbarData?.dismiss()
                        arrangementScope.launch {
                            val result = arrangementSnackbar.showSnackbar(
                                message = "Mesa ordenada", actionLabel = "Deshacer",
                                withDismissAction = true, duration = SnackbarDuration.Long
                            )
                            if (result == SnackbarResult.ActionPerformed) actions.onUndoPlaymatChange()
                        }
                        pendingArrangement = null
                        pendingArrangementPlan = null
                    }, modifier = Modifier.weight(1f)) { Text("Aplicar") }
                    IconButton(onClick = { showFineAdjustment = !showFineAdjustment }, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.Tune, "Ajuste fino") }
                }
                if (showFineAdjustment) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    listOf(
                        Triple(Icons.Default.KeyboardArrowLeft, -24f, 0f),
                        Triple(Icons.Default.ArrowUpward, 0f, -24f),
                        Triple(Icons.Default.ArrowDownward, 0f, 24f),
                        Triple(Icons.Default.KeyboardArrowRight, 24f, 0f)
                    ).forEach { (icon, dx, dy) ->
                        FilledTonalIconButton(
                            onClick = {
                                pendingArrangementPlan = previewPlan.copy(
                                    decks = previewPlan.decks.mapValues { (_, point) -> point.first + dx to point.second + dy },
                                    cards = previewPlan.cards.mapValues { (_, point) -> point.first + dx to point.second + dy }
                                )
                                pendingArrangement = previewRequest.copy(
                                    centerX = previewRequest.centerX + dx,
                                    centerY = previewRequest.centerY + dy
                                )
                            },
                            modifier = Modifier.size(48.dp)
                        ) { Icon(icon, contentDescription = "Ajustar vista previa") }
                    }
                }
            }
        }
    }
    if (showMinimap && !state.isZenMode) {
        PlaymatMinimap(
            surface = if (activeSurface.deckFrame.enabled) activeSurface.copy(decks = emptyList()) else activeSurface,
            cameraX = cameraX,
            cameraY = cameraY,
            cameraZoom = cameraZoom,
            viewportWidth = state.canvasBoundsInWindow.width,
            viewportHeight = state.canvasBoundsInWindow.height,
            onCenterAt = state.onCenterAtWorld,
            modifier = Modifier.align(Alignment.TopEnd)
                .padding(top = if (isCompactWidth) 8.dp else 72.dp, end = 12.dp)
                .width(if (isCompactWidth) 140.dp else 190.dp)
        )
    }
    // 2. Menú Radial Contextual sobre la carta seleccionada
    if (selectedCardPlacement != null && !isTabletWidth && !isCompactWidth) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val horizontalMargin = with(density) { 8.dp.roundToPx() }
        val gap = with(density) { 8.dp.roundToPx() }
        val cardWidthPx = with(density) { 120.dp.toPx() } * cameraZoom
        val cardHeightPx = with(density) { 180.dp.toPx() } * cameraZoom
        val cardScreenX = (selectedCardPlacement.x * cameraZoom) + cameraX
        val cardScreenY = (selectedCardPlacement.y * cameraZoom) + cameraY
        val viewportWidth = constraints.maxWidth
        val viewportHeight = constraints.maxHeight
    
        Box(
            modifier = Modifier
                .onSizeChanged { radialMenuSize = it }
                .offset {
                    val menuWidth = radialMenuSize.width
                    val menuHeight = radialMenuSize.height
                    val maxX = (viewportWidth - menuWidth - horizontalMargin).coerceAtLeast(horizontalMargin)
                    val maxY = (viewportHeight - menuHeight - horizontalMargin).coerceAtLeast(horizontalMargin)
                    val centeredX = cardScreenX + cardWidthPx / 2f - menuWidth / 2f
                    val aboveCardY = cardScreenY - menuHeight - gap
                    val belowCardY = cardScreenY + cardHeightPx + gap
                    val preferredY = if (aboveCardY >= horizontalMargin) aboveCardY else belowCardY
                    IntOffset(
                        centeredX.roundToInt().coerceIn(horizontalMargin, maxX),
                        preferredY.roundToInt().coerceIn(horizontalMargin, maxY)
                    )
                }
        ) {
            PlaymatRadialMenu(
                visible = true,
                onRotate = { onRotateCard(selectedCardPlacement.cardId, 90) },
                onFlip = { onFlipCard(selectedCardPlacement.cardId) },
                onReturnToHand = { onReturnToHand(selectedCardPlacement.cardId) },
                onDiscard = { onDiscardCard(selectedCardPlacement.cardId) },
                onInspect = { onCardDetailClick(selectedCardPlacement.cardId) },
                onSendToTacticalMap = { events.onShowSendToTacticalDialogChanged(true) },
                onStartConnection = {
                    events.onConnectingSourceChanged("card_${selectedCardPlacement.cardId}")
                    onSelectCard(null)
                },
                onDismiss = { onSelectCard(null) }
            )
        }
    }
    if (isTabletWidth && pendingArrangement == null && !state.isZenMode) {
        PlaymatTabletReader(state, maxWidth.value, onClose = { onSelectCard(null) },
            modifier = Modifier.align(if (options.controlsOnLeft) Alignment.CenterStart else Alignment.CenterEnd).padding(12.dp))
    }
    // 3. Barra Superior Flotante del Tapete (Ocultable en Modo Zen)
    AnimatedVisibility(
        visible = !state.isZenMode && !isCompactWidth,
        enter = if (options.quietEffects) EnterTransition.None else fadeIn() + slideInVertically(initialOffsetY = { -it }),
        exit = if (options.quietEffects) ExitTransition.None else fadeOut() + slideOutVertically(targetOffsetY = { -it }),
        modifier = Modifier.align(Alignment.TopStart)
    ) {
        PlaymatToolbar(
            activeSurface = activeSurface,
            allSurfaces = allSurfaces,
            onSelectSurface = onSelectSurface,
            onCreateSurface = onCreateSurface,
            onDeleteSurface = onDeleteSurface,
            onSetTheme = onSetTheme,
            onSetTemplate = onSetTemplate,
            onResetCamera = events.onResetCamera,
            onFitContent = events.onFitContent,
            onAddStickyNote = {
                events.onStickyNoteTextChanged("")
                events.onShowStickyNoteDialogChanged(true)
            },
            onOpenQuickDraw = { events.onShowQuickDrawDialogChanged(true) },
            onManageDecks = { showDeckManager = true },
            onArrangePlaymat = {
                openArrangementOnDeckManager = true
                showDeckManager = true
            },
            isPreparationMode = activeSurface.isPreparationMode,
            onTogglePreparationMode = { actions.onSetPlaymatPreparationMode(!activeSurface.isPreparationMode) },
            onManageCameraViews = { showCameraViewsDialog = true },
            onComfortSettings = { showComfortDialog = true },
            onOpenTokenPicker = { events.onShowTokenPickerDialogChanged(true) },
            onOpenClockCreator = { events.onShowClockCreationDialogChanged(true) },
            onOpenTacticalSettings = { events.onShowTacticalSettingsDialogChanged(true) },
            onToggleRuler = {
                        events.onIsRulerActiveChanged(!isRulerActive)
                        events.onRulerPositionsChanged(null, null)
                    },
            isRulerActive = isRulerActive,
            onToggleDiceRoller = { events.onShowDiceOverlayChanged(!showDiceOverlay) },
            onExportSnapshot = events.onExportSnapshot,
                    onToggleZenMode = actions.onToggleZenMode,
            onToggleSessionDrawer = actions.onToggleSessionDrawer,
            isSessionDrawerOpen = state.isSessionDrawerOpen,
            onManageGroups = { showGroupsDialog = true },
            onManageZones = { showZonesDialog = true },
            onManageLayouts = { showLayoutsDialog = true },
            onToggleMinimap = { showMinimap = !showMinimap },
            isMinimapOpen = showMinimap,
            onSearch = { showSearchDialog = true },
            isGroupSelectionMode = state.isGroupSelectionMode,
            selectedGroupMemberCount = state.selectedGroupMemberCount,
            selectedMemberIds = state.selectedGroupMemberIds,
            onTransformSelected = { action -> actions.onTransformPlaymatSelection(state.selectedGroupMemberIds, action) },
            onToggleGroupSelection = {
                if (state.isGroupSelectionMode) events.onGroupSelectionFinished()
                else events.onGroupSelectionModeChanged(true)
            },
            onCreateSelectedGroup = {
                newGroupName = ""
                showCreateGroupDialog = true
            },
            canUndoPlaymatChange = actions.canUndoPlaymatChange(),
            canRedoPlaymatChange = actions.canRedoPlaymatChange(),
            onUndoPlaymatChange = actions.onUndoPlaymatChange,
            onRedoPlaymatChange = actions.onRedoPlaymatChange
        )
    }

    if (!state.isZenMode && !showDeckManager && state.deckRefs.any { it.stackId in activeSurface.favoriteDeckIds }) {
        val handTrayOpen = state.showPlaymatHandTray && state.hand.isNotEmpty()
        val dockBottomPadding = when {
            isCompactWidth && handTrayOpen -> (maxHeight * 0.29f).coerceIn(170.dp, 300.dp)
            isCompactWidth -> bottomBarHeight + 4.dp
            handTrayOpen -> (maxHeight * 0.29f).coerceIn(112.dp, 260.dp)
            else -> 14.dp
        }
        PlaymatFavoriteDeckDock(
            deckRefs = state.deckRefs,
            favoriteDeckIds = activeSurface.favoriteDeckIds,
            deckNames = state.deckNames,
            deckCardCounts = state.deckCardCounts,
            placements = activeSurface.decks,
            expanded = favoritesDockExpanded,
            onToggleExpanded = { favoritesDockExpanded = !favoritesDockExpanded },
            onShowDeck = { stackId, x, y ->
                val placement = activeSurface.decks.firstOrNull { it.stackId == stackId }
                activeSurface.groups.filter { it.isHidden && "deck:$stackId" in it.memberIds }
                    .forEach { actions.onTogglePlaymatGroupVisibility(it.id) }
                if (placement == null) {
                    actions.onSetDeckVisibleOnPlaymat(stackId, true)
                    actions.onMoveDeck(stackId, x, y)
                } else if (!placement.isVisibleOnPlaymat) {
                    actions.onSetDeckVisibleOnPlaymat(stackId, true)
                }
                state.onCenterAtWorld((placement?.x ?: x) + 75f, (placement?.y ?: y) + 90f)
            },
            onDrawCard = { stackId, x, y ->
                val placement = activeSurface.decks.firstOrNull { it.stackId == stackId }
                activeSurface.groups.filter { it.isHidden && "deck:$stackId" in it.memberIds }
                    .forEach { actions.onTogglePlaymatGroupVisibility(it.id) }
                if (placement == null) {
                    actions.onSetDeckVisibleOnPlaymat(stackId, true)
                    actions.onMoveDeck(stackId, x, y)
                } else if (!placement.isVisibleOnPlaymat) {
                    actions.onSetDeckVisibleOnPlaymat(stackId, true)
                }
                if (activeSurface.deckFrame.enabled) deckFrame?.drawAtCenter?.invoke(stackId)
                else {
                    val target = nextDeckDrawPosition(activeSurface, stackId, state.cardsById, placement?.x ?: x, placement?.y ?: y)
                    actions.onQuickDraw(stackId, target.x, target.y)
                }
            },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = dockBottomPadding)
        )
    }
    
    // Fichas de estado: selector + medidor global de tensión.
    var showStatusPicker by remember { mutableStateOf(false) }
    if (showStatusPicker) PlaymatStatusChipPicker(
        onPick = { preset ->
            showStatusPicker = false
            val centerX = (-cameraX + 300) / cameraZoom
            val centerY = (-cameraY + 300) / cameraZoom
            actions.onAddStatusChip(preset, centerX, centerY)
        },
        onDismiss = { showStatusPicker = false }
    )
    if (!state.isZenMode) {
        SmallFloatingActionButton(
            onClick = { showStatusPicker = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 200.dp)
        ) { Text("🩸") }
        val tension = activeSurface.statusChips.filter { it.countsAsTension }.sumOf { it.count }
        if (tension > 0) PlaymatTensionMeter(
            total = tension,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp)
        )
    }

    // Nota por voz: crea una nota adhesiva en el centro de la vista y la manda a la bitácora.
    if (!state.isZenMode) {
        PlaymatVoiceNoteButton(
            onTranscript = { text ->
                val centerX = (-cameraX + 300) / cameraZoom
                val centerY = (-cameraY + 300) / cameraZoom
                onAddStickyNote(text, centerX, centerY)
                actions.onAddManualLog(text)
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 140.dp)
        )
    }

    // Botón Minimalista para Salir del Modo Zen (Solo visible en Zen Mode)
    if (state.isZenMode) {
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp),
            shape = CircleShape,
            color = Color(0xFF14151B).copy(alpha = 0.85f),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF81C784).copy(alpha = 0.6f)),
            shadowElevation = 6.dp
        ) {
            IconButton(
                onClick = actions.onToggleZenMode,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FullscreenExit,
                    contentDescription = "Salir de Modo Zen",
                    tint = Color(0xFF81C784),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
    
    // Lanzador de Dados Flotante en el Tapete
    PlaymatDiceOverlay(
        visible = showDiceOverlay,
        onDismiss = { events.onShowDiceOverlayChanged(false) },
        onPinResultToTable = { name, resultText ->
            val centerX = (-cameraX + 300) / cameraZoom
            val centerY = (-cameraY + 300) / cameraZoom
            onAddTableChip(0L, name, resultText, centerX, centerY)
        },
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = 64.dp, end = 12.dp)
    )
    
    // 4. Bandeja Inferior Acoplable de la Mano (Ocultable en Modo Zen)
    if (!keyboardVisible && !state.isZenMode && pendingArrangement == null && !showDeckManager && (!isCompactWidth || state.showPlaymatHandTray)) PlaymatHandTray(
        visible = state.showPlaymatHandTray,
        hand = state.hand,
        placedCardIds = placedCardIds,
        deckNames = state.deckNames,
        deckAspectRatios = state.deckAspectRatios,
        deckBackImages = state.deckBackImages,
        sessionId = state.sessionId,
        onToggleVisible = onToggleHandTray,
        onOpenDeckManager = { showDeckManager = true },
        onPlaceOnPlaymat = { cardId ->
            val centerX = (-cameraX + 300) / cameraZoom
            val centerY = (-cameraY + 300) / cameraZoom
            onPlaceCardOnPlaymat(cardId, centerX, centerY)
        },
        onCardClick = { cardId ->
            if (!isTabletWidth) {
                compactPreviewCardId = cardId
                events.onShowCardDetailsPreviewChanged(true)
            } else onCardDetailClick(cardId)
        },
        onDiscardCard = onDiscardCard,
        onRotateCard = { cardId -> onRotateCard(cardId, 90) },
        draggedCardId = handCardDrag?.cardId,
        onHandCardDragChanged = events.onHandCardDragChanged,
        onTrayBoundsChanged = events.onHandTrayBoundsChanged,
        compactHeight = maxHeight < 430.dp,
        onDropHandCard = { drag ->
            val pointer = drag.pointerInWindow
            val canvasBounds = state.canvasBoundsInWindow
            val releasedOnTray = state.handTrayBoundsInWindow.contains(pointer)
            if (canvasBounds.contains(pointer) && !releasedOnTray) {
                val cardWidth = with(density) { 120.dp.toPx() }
                val cardHeight = with(density) { 180.dp.toPx() }
                val canvasPoint = Offset(
                    pointer.x - canvasBounds.left,
                    pointer.y - canvasBounds.top
                )
                var cardX = (canvasPoint.x - cameraX) / cameraZoom - drag.grabFraction.x * cardWidth
                var cardY = (canvasPoint.y - cameraY) / cameraZoom - drag.grabFraction.y * cardHeight
                val card = state.cardsById[drag.cardId]
                val intent = card?.let { resolvePlaymatDrop(activeSurface, it, cardX + 60f, cardY + 90f) }
                val nearestSlot = state.currentTemplateSlots
                    .map { slot ->
                        val dx = slot.x - cardX
                        val dy = slot.y - cardY
                        slot to kotlin.math.hypot(dx, dy)
                    }
                    .filter { (_, distance) -> distance <= 60f }
                    .minByOrNull { (_, distance) -> distance }
                    ?.first

                if (nearestSlot != null) {
                    cardX = nearestSlot.x
                    cardY = nearestSlot.y
                } else if (activeSurface.snapToGrid && activeSurface.gridType != PlaymatGridType.NONE) {
                    cardX = kotlin.math.round(cardX / activeSurface.cellSizeDp) * activeSurface.cellSizeDp
                    cardY = kotlin.math.round(cardY / activeSurface.cellSizeDp) * activeSurface.cellSizeDp
                }

                when (intent?.kind) {
                    PlaymatDropKind.DECK -> actions.onReturnToDeck(drag.cardId)
                    PlaymatDropKind.DISCARD -> actions.onDiscardCard(drag.cardId)
                    else -> {
                        onPlaceCardOnPlaymat(drag.cardId, cardX, cardY)
                        if (nearestSlot != null || (activeSurface.snapToGrid && activeSurface.gridType != PlaymatGridType.NONE)) {
                            actions.onMoveCard(drag.cardId, cardX, cardY, nearestSlot?.tag)
                        }
                    }
                }
                events.onDropConfirmed(intent?.label ?: "Colocar en mesa")
            }
            events.onHandCardDragChanged(null)
        },
        modifier = Modifier.align(Alignment.BottomCenter).padding(
            bottom = if (isCompactWidth) {
                if (selectedCardPlacement != null || (state.isGroupSelectionMode && state.selectedGroupMemberCount > 0)) bottomBarHeight + 62.dp else bottomBarHeight - 4.dp
            } else 0.dp
        )
    )

    if (!keyboardVisible && isCompactWidth && !state.isZenMode && !showDeckManager && pendingArrangement == null) {
        PlaymatCompactControls(
            handCount = state.hand.count { it.id !in state.placedCardIds },
            handExpanded = state.showPlaymatHandTray,
            selectionMode = state.isGroupSelectionMode,
            selectedPieceCount = state.selectedGroupMemberCount,
            canCreatePile = state.selectedGroupMemberIds.size >= 2 && state.selectedGroupMemberIds.all { it.startsWith("card:") },
            onTransformSelected = { action -> actions.onTransformPlaymatSelection(state.selectedGroupMemberIds, action) },
            onCreateGroup = { newGroupName = ""; showCreateGroupDialog = true },
            onMoveTo = {
                qol.movingMembers = if (state.isGroupSelectionMode) state.selectedGroupMemberIds
                    else setOfNotNull(selectedCardPlacement?.let { "card:${it.cardId}" })
            },
            onCreatePile = {
                val cardIds = state.selectedGroupMemberIds.mapNotNull { it.substringAfter(':').toLongOrNull() }.toSet()
                actions.onCreatePlaymatPile("Pila de cartas", cardIds)
            },
            selectedCardId = selectedCardPlacement?.cardId,
            selectedCardTitle = state.selectedCard?.title,
            onToggleHand = onToggleHandTray,
            onOpenDecks = { showDeckManager = true },
            onArrange = {
                updateOptions(options.copy(protectedTable = false))
                actions.onSetPlaymatPreparationMode(true)
                openArrangementOnDeckManager = true
                showDeckManager = true
            },
            onToggleSelection = {
                if (state.isGroupSelectionMode) events.onGroupSelectionFinished()
                else events.onGroupSelectionModeChanged(true)
            },
            onRotate = { selectedCardPlacement?.let { onRotateCard(it.cardId, 90) } },
            onFlip = { selectedCardPlacement?.let { onFlipCard(it.cardId) } },
            onCardToFront = { selectedCardPlacement?.let { actions.onSetCardLayer(it.cardId, true) } },
            onCardToBack = { selectedCardPlacement?.let { actions.onSetCardLayer(it.cardId, false) } },
            onInspect = {
                compactPreviewCardId = selectedCardPlacement?.cardId
                events.onShowCardDetailsPreviewChanged(true)
            },
            onReturnToHand = { selectedCardPlacement?.let { onReturnToHand(it.cardId) } },
            onDiscard = { selectedCardPlacement?.let { onDiscardCard(it.cardId) } },
            onSearch = { showSearchDialog = true },
            onGroups = { showGroupsDialog = true },
            onZones = { showZonesDialog = true },
            onLayouts = { showLayoutsDialog = true },
            onCameraViews = { showCameraViewsDialog = true },
            onFitContent = events.onFitContent,
            onComfortSettings = { showComfortDialog = true },
            isPreparationMode = activeSurface.isPreparationMode,
            onTogglePreparationMode = { actions.onSetPlaymatPreparationMode(!activeSurface.isPreparationMode) },
            onMinimap = { showMinimap = !showMinimap },
            onQuickDraw = { events.onShowQuickDrawDialogChanged(true) },
            onStickyNote = { events.onStickyNoteTextChanged(""); events.onShowStickyNoteDialogChanged(true) },
            onTokens = { events.onShowTokenPickerDialogChanged(true) },
            onClock = { events.onShowClockCreationDialogChanged(true) },
            onDice = { events.onShowDiceOverlayChanged(!showDiceOverlay) },
            onRuler = { events.onIsRulerActiveChanged(!isRulerActive); events.onRulerPositionsChanged(null, null) },
            onSessionDrawer = actions.onToggleSessionDrawer,
            onZen = actions.onToggleZenMode,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // Preview follows the pointer while the original card remains dimmed in the hand.
    handCardDrag?.let { drag ->
        val card = state.hand.firstOrNull { it.id == drag.cardId }
        if (card != null) {
            val stackId = card.originDeckId ?: card.stackId
            val aspectRatio = state.deckAspectRatios[stackId] ?: CardAspectRatio.STANDARD
            val backImage = state.deckBackImages[stackId]
            val previewWidth = with(density) { 100.dp.toPx() }
            val previewHeight = previewWidth / aspectRatio.ratio
            val localX = drag.pointerInWindow.x - state.canvasBoundsInWindow.left
            val localY = drag.pointerInWindow.y - state.canvasBoundsInWindow.top

            // Ghost Preview proyectado en el tapete mientras la carta sobrevuela desde la mano
            val worldX = (localX - cameraX) / cameraZoom
            val worldY = (localY - cameraY) / cameraZoom
            val templateSlots = remember(activeSurface.template) { getTemplateSlots(activeSurface.template) }
            val nearestSlot = templateSlots.find { slot -> hypot(slot.x - worldX, slot.y - worldY) <= 60f }
            val ghostWorldX = nearestSlot?.x ?: if (activeSurface.snapToGrid && activeSurface.gridType != PlaymatGridType.NONE && activeSurface.cellSizeDp > 0f) {
                round(worldX / activeSurface.cellSizeDp) * activeSurface.cellSizeDp
            } else null
            val ghostWorldY = nearestSlot?.y ?: if (activeSurface.snapToGrid && activeSurface.gridType != PlaymatGridType.NONE && activeSurface.cellSizeDp > 0f) {
                round(worldY / activeSurface.cellSizeDp) * activeSurface.cellSizeDp
            } else null

            if (ghostWorldX != null && ghostWorldY != null) {
                PlaymatGhostSilhouette(
                    x = ghostWorldX,
                    y = ghostWorldY,
                    width = 120.dp,
                    height = 180.dp,
                    zoom = cameraZoom,
                    shape = RoundedCornerShape(8.dp),
                    accentColor = if (nearestSlot != null) Color(0xFF00E5FF) else MaterialTheme.colorScheme.primary,
                    label = nearestSlot?.label
                )
            }

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (localX - previewWidth * drag.grabFraction.x).roundToInt(),
                            (localY - previewHeight * drag.grabFraction.y).roundToInt()
                        )
                    }
                    .zIndex(20f)
                    .graphicsLayer {
                        scaleX = 1.05f
                        scaleY = 1.05f
                        alpha = 0.95f
                    }
                    .shadow(22.dp, RoundedCornerShape(8.dp))
            ) {
                com.deckapp.feature.draw.components.CardItem(
                    card = card,
                    aspectRatio = aspectRatio,
                    showTitle = true,
                    backImagePath = backImage,
                    onClick = {},
                    onDiscard = {},
                    onReveal = {},
                    onRollTable = {}
                )
            }
        }
    }

    if (!options.batterySaver) state.cardDragPreview?.let { drag ->
        val card = state.cardsById[drag.cardId]
        if (card != null) {
            val stackId = card.originDeckId ?: card.stackId
            val aspectRatio = state.deckAspectRatios[stackId]?.ratio ?: (2f / 3f)
            val previewWidth = 54.dp
            val previewHeight = previewWidth / aspectRatio
            val previewWidthPx = with(density) { previewWidth.toPx() }
            val previewHeightPx = with(density) { previewHeight.toPx() }
            val image = if (!card.isRevealed) state.deckBackImages[stackId]
                else card.faces.getOrNull(card.currentFaceIndex)?.let { it.imagePath ?: it.reversedImagePath }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (drag.pointerX - previewWidthPx / 2f).roundToInt(),
                            (drag.pointerY - previewHeightPx - with(density) { 18.dp.toPx() }).roundToInt()
                        )
                    }
                    .zIndex(30f)
                    .size(previewWidth, previewHeight)
                    .shadow(12.dp, RoundedCornerShape(7.dp))
                    .clip(RoundedCornerShape(7.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(7.dp))
            ) {
                if (image != null) AsyncImage(
                    model = image.toCoilModel(), contentDescription = "Vista previa de ${card.title}",
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                ) else Text(
                    card.title, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.Center).padding(4.dp), maxLines = 3,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
    }
    
    val intentPreview = state.cardDragPreview ?: handCardDrag?.let { drag ->
        val pointer = drag.pointerInWindow - state.canvasBoundsInWindow.topLeft
        val cardWidth = with(density) { 120.dp.toPx() }
        val cardHeight = with(density) { 180.dp.toPx() }
        PlaymatCardDragPreview(drag.cardId, pointer.x, pointer.y,
            (pointer.x - cameraX) / cameraZoom - drag.grabFraction.x * cardWidth + 60f,
            (pointer.y - cameraY) / cameraZoom - drag.grabFraction.y * cardHeight + 90f)
    }
    intentPreview?.let { preview ->
        val card = state.cardsById[preview.cardId]
        val resolved = card?.let { resolvePlaymatDrop(activeSurface, it, preview.dropWorldX, preview.dropWorldY) }
            ?: preview.labelOverride?.let { PlaymatDropIntent(PlaymatDropKind.TABLE, it) }
        resolved?.let { intent ->
            val color = when (intent.kind) { PlaymatDropKind.DISCARD -> MaterialTheme.colorScheme.error; PlaymatDropKind.DECK -> MaterialTheme.colorScheme.primary; PlaymatDropKind.TABLE -> MaterialTheme.colorScheme.tertiary }
            Surface(Modifier.zIndex(40f).widthIn(max = 260.dp).offset {
                IntOffset((preview.pointerX - with(density) { 100.dp.toPx() }).coerceIn(8f,
                    (state.canvasBoundsInWindow.width - with(density) { 260.dp.toPx() }).coerceAtLeast(8f)).roundToInt(),
                    (preview.pointerY - with(density) { 142.dp.toPx() }).coerceAtLeast(8f).roundToInt())
            }, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(2.dp, color)) {
                Text(if (handCardDrag != null && state.handTrayBoundsInWindow.contains(handCardDrag.pointerInWindow)) "Conservar en mano" else intent.label,
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp), color = color, style = MaterialTheme.typography.labelLarge, maxLines = 2)
            }
        }
    }
    state.dropFeedback?.let { feedback ->
        Surface(Modifier.align(Alignment.TopCenter).padding(top = if (isCompactWidth) 12.dp else 80.dp).zIndex(50f),
            color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(16.dp)) {
            Text("✓ $feedback", Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge)
        }
    }

    state.stackSuggestion?.let { (movedId, targetId) ->
        val target = activeSurface.cards.firstOrNull { it.cardId == targetId }
        val movedExists = activeSurface.cards.any { it.cardId == movedId }
        if (target != null && movedExists) {
            val targetTitle = state.cardsById[targetId]?.title ?: "otra carta"
            Surface(
                Modifier.align(Alignment.BottomCenter).padding(bottom = bottomBarHeight + 12.dp, start = 12.dp, end = 12.dp).zIndex(50f),
                color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(16.dp), shadowElevation = 8.dp
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Soltaste sobre «$targetTitle»", style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(onClick = {
                            events.onStackSuggestionDismissed()
                            actions.onCreatePlaymatPile("Pila de cartas", setOf(movedId, targetId))
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Apilar") }
                        FilledTonalButton(onClick = {
                            events.onStackSuggestionDismissed()
                            actions.onMoveCard(movedId, target.x + 36f, target.y, null)
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Abanicar") }
                        TextButton(onClick = events.onStackSuggestionDismissed, modifier = Modifier.heightIn(min = 48.dp)) { Text("Dejar así") }
                    }
                }
            }
        }
    }

    // 5. Banner indicador de modo Conexión de Hilos
    AnimatedVisibility(
        visible = connectingSourceEndpointId != null,
        enter = if (options.quietEffects) EnterTransition.None else fadeIn() + slideInVertically(initialOffsetY = { it }),
        exit = if (options.quietEffects) ExitTransition.None else fadeOut() + slideOutVertically(targetOffsetY = { it }),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = bottomBarHeight - 4.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            shadowElevation = 8.dp,
            border = androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Toca la segunda carta o personaje para tender el hilo",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                TextButton(
                    onClick = { events.onConnectingSourceChanged(null) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Cancelar")
                }
            }
        }
    }
    
    // 6. Cinta métrica táctica y herramienta de Regla Libre
    PlaymatMeasurementRuler(
        startPos = tokenDragStartPos,
        currentPos = tokenDragCurrentPos,
        cellSizeDp = activeSurface.cellSizeDp,
        zoom = cameraZoom,
        cameraX = cameraX,
        cameraY = cameraY
    )
    
    PlaymatMeasurementRuler(
        startPos = rulerStartPos,
        currentPos = rulerCurrentPos,
        cellSizeDp = activeSurface.cellSizeDp,
        zoom = cameraZoom,
        cameraX = cameraX,
        cameraY = cameraY
    )

    SnackbarHost(
        hostState = arrangementSnackbar,
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomBarHeight + 8.dp)
    )
    
    // Banner indicador de modo Regla
    AnimatedVisibility(
        visible = isRulerActive,
        enter = if (options.quietEffects) EnterTransition.None else fadeIn() + slideInVertically(initialOffsetY = { it }),
        exit = if (options.quietEffects) ExitTransition.None else fadeOut() + slideOutVertically(targetOffsetY = { it }),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = bottomBarHeight - 4.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
            shadowElevation = 8.dp,
            border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF00E5FF)),
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Straighten,
                    contentDescription = null,
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Modo Regla activo: arrastra sobre la mesa para medir distancias",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                TextButton(
                    onClick = {
                        events.onIsRulerActiveChanged(false)
                        events.onRulerPositionsChanged(null, null)
                    }
                ) {
                    Text("Cerrar")
                }
            }
        }
    }
    
    // 7. Panel Lateral / Bottom Sheet de Bitácora y Notas Rápidas
    PlaymatSessionDrawer(
        isOpen = state.isSessionDrawerOpen,
        selectedTab = state.sessionDrawerTab,
        logs = state.sessionLogs,
        notesMarkdown = state.notesMarkdown,
        isFilterCurrentScene = state.isFilterCurrentScene,
        currentSceneTitle = state.currentSceneTitle,
        onClose = actions.onToggleSessionDrawer,
        onTabSelected = actions.onSetSessionDrawerTab,
        onToggleFilterCurrentScene = actions.onToggleFilterCurrentScene,
        onAddManualLog = actions.onAddManualLog,
        onSaveNotes = actions.onSaveNotes,
        onClearLogs = actions.onClearLogs,
        modifier = Modifier.align(if (options.controlsOnLeft) Alignment.CenterStart else Alignment.CenterEnd)
    )
    }
}

private data class PlaymatArrangementLayout(
    val deckColumns: Int,
    val cardColumns: Int,
    val zoom: Float
)

private fun calculatePlaymatArrangementLayout(
    deckCount: Int,
    cardCount: Int,
    mode: PlaymatArrangement,
    viewportWidth: Float,
    viewportHeight: Float,
    currentZoom: Float
): PlaymatArrangementLayout {
    val deckColumnOptions = if (deckCount <= 0) listOf(1) else when (mode) {
        PlaymatArrangement.ROW -> listOf(deckCount)
        PlaymatArrangement.COLUMN -> listOf(1)
        else -> (1..minOf(4, deckCount)).toList()
    }
    val cardColumnOptions = if (cardCount <= 0) listOf(1) else when (mode) {
        PlaymatArrangement.ROW -> listOf(cardCount)
        PlaymatArrangement.COLUMN -> listOf(1)
        PlaymatArrangement.FAN -> listOf(1)
        PlaymatArrangement.GRID, PlaymatArrangement.DECK_WITH_DISCARD -> (1..minOf(8, cardCount)).toList()
    }
    val availableWidth = (viewportWidth - 32f).coerceAtLeast(1f)
    val availableHeight = (viewportHeight - 32f).coerceAtLeast(1f)

    data class Candidate(val deckColumns: Int, val cardColumns: Int, val zoom: Float, val occupiedHeight: Float)
    val best = deckColumnOptions.flatMap { deckColumns ->
        cardColumnOptions.map { cardColumns ->
            val deckRows = if (deckCount == 0) 0 else (deckCount + deckColumns - 1) / deckColumns
            val deckWidth = if (deckCount == 0) 0f else (deckColumns - 1) * 310f + 270f
            val deckHeight = if (deckCount == 0) 0f else (deckRows - 1) * 230f + 180f
            val cardRows = if (cardCount == 0 || mode == PlaymatArrangement.FAN) 1
                else (cardCount + cardColumns - 1) / cardColumns
            val cardWidth = when {
                cardCount == 0 -> 0f
                mode == PlaymatArrangement.FAN -> (cardCount - 1) * 54f + 120f
                else -> (cardColumns - 1) * 150f + 120f
            }
            val cardHeight = when {
                cardCount == 0 -> 0f
                mode == PlaymatArrangement.GRID -> (cardRows - 1) * 205f + 180f
                mode == PlaymatArrangement.FAN -> 180f + (cardCount - 1) / 2f * 12f
                mode == PlaymatArrangement.COLUMN || mode == PlaymatArrangement.DECK_WITH_DISCARD -> (cardRows - 1) * 205f + 180f
                else -> 180f
            }
            val combinedWidth = maxOf(deckWidth, cardWidth).coerceAtLeast(1f)
            val combinedHeight = (deckHeight + cardHeight + if (deckCount > 0 && cardCount > 0) 56f else 0f)
                .coerceAtLeast(1f)
            val fitZoom = minOf(availableWidth / combinedWidth, availableHeight / combinedHeight)
                .coerceAtLeast(0.1f)
            Candidate(deckColumns, cardColumns, minOf(currentZoom, fitZoom).coerceAtLeast(0.1f), combinedHeight)
        }
    }.maxWithOrNull(compareBy<Candidate> { it.zoom }.thenBy { -it.occupiedHeight })

    return best?.let { PlaymatArrangementLayout(it.deckColumns, it.cardColumns, it.zoom) }
        ?: PlaymatArrangementLayout(1, 1, currentZoom.coerceAtLeast(0.1f))
}
