package com.deckapp.feature.draw.components.playmat

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.toSize
import com.deckapp.core.model.*
import com.deckapp.feature.draw.SessionUiState
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

/**
 * Representación geométrica de una ranura dentro de una plantilla temática.
 */
data class TemplateSlotDef(
    val x: Float,
    val y: Float,
    val label: String,
    val tag: String
)

/**
 * Obtiene las posiciones de ranuras de cartas para cada molde temático.
 */
fun getTemplateSlots(template: PlaymatTemplateType): List<TemplateSlotDef> {
    return when (template) {
        PlaymatTemplateType.DECK_OF_WORLDS_MICROSETTING -> listOf(
            TemplateSlotDef(300f, 300f, "Región (Núcleo)", "REGION"),
            TemplateSlotDef(300f, 100f, "Hito / Sitio", "LANDMARK"),
            TemplateSlotDef(160f, 300f, "Nombres", "NAMESAKE"),
            TemplateSlotDef(160f, 100f, "Orígenes", "ORIGINS"),
            TemplateSlotDef(440f, 300f, "Atributos", "ATTRIBUTES"),
            TemplateSlotDef(440f, 500f, "Crisis", "ADVENT")
        )
        PlaymatTemplateType.STORY_ENGINE_PREMISE -> listOf(
            TemplateSlotDef(100f, 200f, "Potenciador", "BOOSTER"),
            TemplateSlotDef(240f, 200f, "Trasfondo", "BACKSTORY"),
            TemplateSlotDef(380f, 200f, "Misterio", "MYSTERY"),
            TemplateSlotDef(520f, 200f, "Objeto Único", "UNIQUE_ITEM")
        )
        PlaymatTemplateType.TAROT_THREE_CARDS -> listOf(
            TemplateSlotDef(160f, 240f, "Pasado", "PAST"),
            TemplateSlotDef(300f, 240f, "Presente", "PRESENT"),
            TemplateSlotDef(440f, 240f, "Futuro", "FUTURE")
        )
        PlaymatTemplateType.ORACLE_CROSS -> listOf(
            TemplateSlotDef(300f, 240f, "Centro", "CENTER"),
            TemplateSlotDef(300f, 50f, "Arriba", "TOP"),
            TemplateSlotDef(300f, 430f, "Abajo", "BOTTOM"),
            TemplateSlotDef(160f, 240f, "Izquierda", "LEFT"),
            TemplateSlotDef(440f, 240f, "Derecha", "RIGHT")
        )
        PlaymatTemplateType.FREEFORM -> emptyList()
    }
}

/**
 * Vista interactiva principal del Tapete de Cartas espacial 2D (Playmat).
 */
@Composable
fun PlaymatCanvasView(
    uiState: SessionUiState,
    actions: com.deckapp.feature.draw.model.state.PlaymatActions,
    modifier: Modifier = Modifier
) {
    PlaymatFramedCanvas(uiState, actions, modifier) {
        PlaymatCanvasContent(uiState, actions)
    }
}

@Composable
private fun PlaymatCanvasContent(
    uiState: SessionUiState,
    actions: com.deckapp.feature.draw.model.state.PlaymatActions,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val activeSurface = uiState.activePlaymatSurface
    val (interactionOptions, updateInteractionOptions) = rememberPlaymatInteractionOptions()
    var pieceGestureEpoch by remember { mutableIntStateOf(0) }
    var lifecycleGestureEpoch by remember { mutableIntStateOf(0) }
    var interactive by remember { mutableStateOf(true) }
    val allSurfaces = uiState.boardMemory.playmatSurfaces.ifEmpty { listOf(activeSurface) }
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val viewportDensity = androidx.compose.ui.platform.LocalDensity.current.density
    var canvasBoundsInWindow by remember { mutableStateOf(Rect.Zero) }
    val canvasWidthDp = if (canvasBoundsInWindow.width > 0f) canvasBoundsInWindow.width / viewportDensity else configuration.screenWidthDp.toFloat()
    val canvasHeightDp = if (canvasBoundsInWindow.height > 0f) canvasBoundsInWindow.height / viewportDensity else configuration.screenHeightDp.toFloat()
    val bottomBarHeight = playmatBottomBarHeight(interactionOptions.oneHand)
    val compactControlsVisible = !uiState.isZenMode && (canvasWidthDp < 600 || canvasHeightDp < 480)
    val baseDeviceProfile = "${if (configuration.smallestScreenWidthDp >= 600) "tablet" else "celular"}.${configuration.orientation}"
    val deviceProfile = baseDeviceProfile + if (activeSurface.deckFrame.enabled) ".bordes.centro" else ""
    val devicePreferences = remember(uiState.sessionId, activeSurface.id, deviceProfile) {
        PlaymatDevicePreferences(context, "${uiState.sessionId}.${activeSurface.id}.$deviceProfile")
    }
    val panelPreferences = remember(uiState.sessionId, activeSurface.id, baseDeviceProfile) {
        PlaymatDevicePreferences(context, "${uiState.sessionId}.${activeSurface.id}.$baseDeviceProfile")
    }
    var restoredDeviceView by remember(devicePreferences) { mutableStateOf(false) }

    var cameraX by remember(activeSurface.id) { mutableFloatStateOf(activeSurface.cameraX) }
    var cameraY by remember(activeSurface.id) { mutableFloatStateOf(activeSurface.cameraY) }
    var cameraZoom by remember(activeSurface.id) { mutableFloatStateOf(activeSurface.cameraZoom.coerceIn(0.1f, 2.5f)) }

    var showQuickDrawDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var isGroupSelectionMode by androidx.compose.runtime.saveable.rememberSaveable(activeSurface.id) { mutableStateOf(false) }
    var selectedGroupMemberIds by androidx.compose.runtime.saveable.rememberSaveable(activeSurface.id) { mutableStateOf(emptySet<String>()) }
    var selectionDragOffset by remember(activeSurface.id) { mutableStateOf<Offset?>(null) }
    var showStickyNoteDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showSendToTacticalDialog by remember { mutableStateOf(false) }
    var showDiceOverlay by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showTokenPickerDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showClockCreationDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showTacticalSettingsDialog by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var isRulerActive by remember { mutableStateOf(false) }
    var rulerStartPos by remember { mutableStateOf<Offset?>(null) }
    var rulerCurrentPos by remember { mutableStateOf<Offset?>(null) }
    var tokenDragStartPos by remember { mutableStateOf<Offset?>(null) }
    var tokenDragCurrentPos by remember { mutableStateOf<Offset?>(null) }
    var editingHpToken by remember { mutableStateOf<PlaymatTokenPlacement?>(null) }
    var selectedTokenId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var selectedClockId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var stickyNoteText by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var hoveredSlotTag by remember { mutableStateOf<String?>(null) }
    var connectingSourceEndpointId by remember { mutableStateOf<String?>(null) }
    var editingConnection by remember { mutableStateOf<PlaymatConnection?>(null) }
    var previousViewport by remember(devicePreferences) { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }
    LaunchedEffect(devicePreferences, canvasBoundsInWindow.width, canvasBoundsInWindow.height) {
        if (!restoredDeviceView && canvasBoundsInWindow.width > 0f && canvasBoundsInWindow.height > 0f) {
            val savedCamera = devicePreferences.camera()
            savedCamera?.let { camera ->
                cameraZoom = camera.zoom
                cameraX = canvasBoundsInWindow.width / 2f - camera.centerX * camera.zoom
                cameraY = canvasBoundsInWindow.height / 2f - camera.centerY * camera.zoom
            }
            if (savedCamera == null && activeSurface.deckFrame.enabled) {
                val controlsHeight = if (compactControlsVisible) (bottomBarHeight + 8.dp).value * viewportDensity else 64f * viewportDensity
                val topControls = minOf(56f * viewportDensity, canvasBoundsInWindow.height / 4f)
                initialFrameCamera(activeSurface, canvasBoundsInWindow.width, canvasBoundsInWindow.height - controlsHeight - topControls, viewportDensity)?.let { (x, y, zoom) ->
                    cameraX = x; cameraY = y + topControls; cameraZoom = zoom
                }
            }
            actions.onSetHandTrayVisible(panelPreferences.handVisible(false))
            actions.onSetSessionDrawerVisible(panelPreferences.drawerVisible(uiState.isSessionDrawerOpen))
            actions.onSetSessionDrawerTab(panelPreferences.drawerTab(uiState.sessionDrawerTab))
            restoredDeviceView = true
        } else if (restoredDeviceView && previousViewport.width > 0f && previousViewport.height > 0f) {
            cameraX += (canvasBoundsInWindow.width - previousViewport.width) / 2f
            cameraY += (canvasBoundsInWindow.height - previousViewport.height) / 2f
        }
        previousViewport = canvasBoundsInWindow.size
    }
    LaunchedEffect(devicePreferences, restoredDeviceView, cameraX, cameraY, cameraZoom, canvasBoundsInWindow.width, canvasBoundsInWindow.height) {
        if (restoredDeviceView && canvasBoundsInWindow.width > 0 && canvasBoundsInWindow.height > 0) {
            delay(150)
            devicePreferences.saveCamera((canvasBoundsInWindow.width / 2f - cameraX) / cameraZoom,
                (canvasBoundsInWindow.height / 2f - cameraY) / cameraZoom, cameraZoom)
            actions.onUpdateCamera(cameraX, cameraY, cameraZoom)
        }
    }
    LaunchedEffect(devicePreferences, restoredDeviceView, uiState.showPlaymatHandTray, uiState.isSessionDrawerOpen, uiState.sessionDrawerTab) {
        if (restoredDeviceView) panelPreferences.savePanels(uiState.showPlaymatHandTray, uiState.isSessionDrawerOpen, uiState.sessionDrawerTab)
    }
    var handTrayBoundsInWindow by remember { mutableStateOf(Rect.Zero) }
    var handCardDrag by remember { mutableStateOf<PlaymatHandCardDrag?>(null) }
    val currentHandDrag by rememberUpdatedState(handCardDrag)
    val currentCanvasBounds by rememberUpdatedState(canvasBoundsInWindow)
    val currentTrayBounds by rememberUpdatedState(handTrayBoundsInWindow)
    val currentOptions by rememberUpdatedState(interactionOptions)
    val dragDensity = androidx.compose.ui.platform.LocalDensity.current.density
    val deckFrameRuntime = LocalPlaymatDeckFrame.current
    SideEffect {
        deckFrameRuntime?.let { frame ->
            frame.camera = Offset(cameraX, cameraY)
            frame.zoom = cameraZoom
            frame.canvasBounds = canvasBoundsInWindow
            frame.safeBounds = canvasBoundsInWindow.copy(
                bottom = (canvasBoundsInWindow.bottom - (if (compactControlsVisible) (bottomBarHeight + 8.dp).value else 0f) * dragDensity).coerceAtLeast(canvasBoundsInWindow.top)
            )
        }
    }
    LaunchedEffect(handCardDrag?.cardId) {
        while (currentHandDrag != null) {
            val drag = currentHandDrag ?: break
            val bounds = currentCanvasBounds
            if (!currentTrayBounds.contains(drag.pointerInWindow) && bounds.contains(drag.pointerInWindow)) {
                val band = 56f * dragDensity
                val interval = if (currentOptions.batterySaver) 33L else 16L
                fun pan(value: Float, extent: Float) = when {
                    value < band -> ((band - value) / band).coerceIn(0f, 1f)
                    value > extent - band -> -((value - extent + band) / band).coerceIn(0f, 1f)
                    else -> 0f
                } * 420f * dragDensity * interval / 1000f
                cameraX += pan(drag.pointerInWindow.x - bounds.left, bounds.width)
                cameraY += pan(drag.pointerInWindow.y - bounds.top, bounds.height - 88f * dragDensity)
            }
            delay(if (currentOptions.batterySaver) 33 else 16)
        }
    }
    var cardDragPreview by remember { mutableStateOf<PlaymatCardDragPreview?>(null) }
    var dropFeedback by remember { mutableStateOf<String?>(null) }
    var dropSequence by remember { mutableIntStateOf(0) }
    var stackSuggestion by remember(activeSurface.id) { mutableStateOf<Pair<Long, Long>?>(null) }
    LaunchedEffect(stackSuggestion) {
        if (stackSuggestion != null) { delay(6000); stackSuggestion = null }
    }
    LaunchedEffect(dropSequence) {
        if (dropFeedback != null) { delay(1100); dropFeedback = null }
    }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, devicePreferences) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE || event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                if (canvasBoundsInWindow.width > 0f && canvasBoundsInWindow.height > 0f) {
                    devicePreferences.saveCamera((canvasBoundsInWindow.width / 2f - cameraX) / cameraZoom,
                        (canvasBoundsInWindow.height / 2f - cameraY) / cameraZoom, cameraZoom)
                }
                interactive = false
                lifecycleGestureEpoch++; pieceGestureEpoch++
                handCardDrag = null; cardDragPreview = null; selectionDragOffset = null
                hoveredSlotTag = null; tokenDragStartPos = null; tokenDragCurrentPos = null
            } else if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                interactive = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var showCardDetailsPreview by androidx.compose.runtime.saveable.rememberSaveable(activeSurface.id) { mutableStateOf(false) }
    var rememberedCardId by androidx.compose.runtime.saveable.rememberSaveable(activeSurface.id) { mutableStateOf(uiState.selectedPlaymatCardId) }
    LaunchedEffect(activeSurface.id) {
        if (uiState.selectedPlaymatCardId == null && rememberedCardId != null) actions.onSelectCard(rememberedCardId)
    }
    LaunchedEffect(uiState.selectedPlaymatCardId) { rememberedCardId = uiState.selectedPlaymatCardId }

    val cardsById = remember(uiState.hand, uiState.pile) {
        (uiState.hand + uiState.pile).associateBy { it.id }
    }

    val renderSurface = remember(activeSurface) {
        val hidden = activeSurface.groups.filter { it.isHidden }.map { it.id }.toSet()
        activeSurface.copy(
            zones = if (activeSurface.deckFrame.enabled) activeSurface.zones.map { zone ->
                zone.copy(memberIds = zone.memberIds.filterNot { it.startsWith("deck:") || it.startsWith("discard:") }.toSet())
            } else activeSurface.zones,
            cards = activeSurface.cards.filterNot { it.clusterId in hidden },
            stickyNotes = activeSurface.stickyNotes.filterNot { it.groupId in hidden },
            tableChips = activeSurface.tableChips.filterNot { it.groupId in hidden },
            tokens = activeSurface.tokens.filterNot { it.groupId in hidden },
            clocks = activeSurface.clocks.filterNot { it.groupId in hidden },
            decks = activeSurface.decks.filterNot { it.groupId in hidden || it.discardGroupId in hidden }
                .filter { it.isVisibleOnPlaymat }
                .takeUnless { activeSurface.deckFrame.enabled }.orEmpty()
        )
    }
    val visibleMemberIds = remember(renderSurface) {
        buildSet {
            renderSurface.cards.forEach { add("card:${it.cardId}") }
            renderSurface.tokens.forEach { add("token:${it.id}") }
            renderSurface.clocks.forEach { add("clock:${it.id}") }
            renderSurface.stickyNotes.forEach { add("note:${it.id}") }
            renderSurface.tableChips.forEach { add("chip:${it.id}") }
            renderSurface.decks.forEach {
                add("deck:${it.stackId}")
                add("discard:${it.stackId}")
            }
        }
    }
    val visibleSelectedGroupMemberIds = selectedGroupMemberIds intersect visibleMemberIds
    val lockedSelectionGroups = remember(renderSurface.groups) { renderSurface.groups.filter { it.isLocked }.mapTo(hashSetOf()) { it.id } }
    val movableSelectedGroupMemberIds = remember(renderSurface, visibleSelectedGroupMemberIds, lockedSelectionGroups) {
        visibleSelectedGroupMemberIds.filterTo(linkedSetOf()) { memberId ->
            when {
                memberId.startsWith("card:") -> renderSurface.cards.firstOrNull { "card:${it.cardId}" == memberId }
                    ?.let { !it.isPinned && it.clusterId !in lockedSelectionGroups } == true
                memberId.startsWith("note:") -> renderSurface.stickyNotes.firstOrNull { "note:${it.id}" == memberId }
                    ?.let { it.groupId !in lockedSelectionGroups } == true
                memberId.startsWith("chip:") -> renderSurface.tableChips.firstOrNull { "chip:${it.id}" == memberId }
                    ?.let { it.groupId !in lockedSelectionGroups } == true
                memberId.startsWith("token:") -> renderSurface.tokens.firstOrNull { "token:${it.id}" == memberId }
                    ?.let { it.groupId !in lockedSelectionGroups } == true
                memberId.startsWith("clock:") -> renderSurface.clocks.firstOrNull { "clock:${it.id}" == memberId }
                    ?.let { it.groupId !in lockedSelectionGroups } == true
                memberId.startsWith("deck:") -> renderSurface.decks.firstOrNull { "deck:${it.stackId}" == memberId }
                    ?.let { !it.isLocked && it.groupId !in lockedSelectionGroups } == true
                memberId.startsWith("discard:") -> renderSurface.decks.firstOrNull { "discard:${it.stackId}" == memberId }
                    ?.let { it.discardGroupId !in lockedSelectionGroups } == true
                else -> false
            }
        }
    }
    val selectionPreviewSurface = remember(renderSurface, movableSelectedGroupMemberIds, selectionDragOffset) {
        val offset = selectionDragOffset
        if (offset == null || offset == Offset.Zero) renderSurface
        else translatePlaymatMembers(renderSurface, movableSelectedGroupMemberIds, offset.x, offset.y)
    }
    val playmatSpatialIndex = remember(selectionPreviewSurface) { PlaymatSpatialIndex(selectionPreviewSurface) }

    val endpointPositions = remember(selectionPreviewSurface.cards, selectionPreviewSurface.tokens, selectionPreviewSurface.clocks) {
        val map = mutableMapOf<String, Offset>()
        selectionPreviewSurface.cards.forEach { card ->
            map["card_${card.cardId}"] = Offset(card.x + 60f, card.y + 18f)
        }
        selectionPreviewSurface.tokens.forEach { token ->
            map["token_${token.id}"] = Offset(token.x + 32f, token.y + 32f)
        }
        selectionPreviewSurface.clocks.forEach { clock ->
            map["clock_${clock.id}"] = Offset(clock.x + 38f, clock.y + 38f)
        }
        map
    }

    val piledCardsByDeck = remember(uiState.pile) {
        uiState.pile.groupBy { it.stackId }
    }

    val placedCardIds = remember(activeSurface.cards) {
        activeSurface.cards.map { it.cardId }.toSet()
    }

    val currentTemplateSlots = remember(activeSurface.template) {
        getTemplateSlots(activeSurface.template)
    }

    val selectedCardPlacement = remember(selectionPreviewSurface.cards, uiState.selectedPlaymatCardId) {
        selectionPreviewSurface.cards.find { it.cardId == uiState.selectedPlaymatCardId }
    }
    val selectedCard = remember(selectedCardPlacement, cardsById) {
        selectedCardPlacement?.let { cardsById[it.cardId] }
    }

    val graphicsLayer = rememberGraphicsLayer()
    val latestSurfaceCamera = rememberUpdatedState(Triple(activeSurface.cameraX, activeSurface.cameraY, activeSurface.cameraZoom))
    val latestCameraUpdater = rememberUpdatedState(actions.onUpdateCamera)
    val centerAtWorld: (Float, Float) -> Unit = { x, y ->
        cameraX = canvasBoundsInWindow.width / 2f - x * cameraZoom
        cameraY = canvasBoundsInWindow.height / 2f - y * cameraZoom
    }
    val fitContent: () -> Unit = {
        val selectionIds = buildSet {
            addAll(visibleSelectedGroupMemberIds)
            uiState.selectedPlaymatCardId?.let { add("card:$it") }
            selectedTokenId?.let { add("token:$it") }
            selectedClockId?.let { add("clock:$it") }
        }
        val bounds = playmatContentBounds(renderSurface, selectionIds) ?: playmatContentBounds(renderSurface)
        if (bounds != null) {
            val insetTop = minOf(56f * viewportDensity, canvasBoundsInWindow.height / 4f)
            val insetBottom = if (compactControlsVisible) (bottomBarHeight + 8.dp).value * viewportDensity else 64f * viewportDensity
            fitCameraToBounds(bounds, canvasBoundsInWindow.width, canvasBoundsInWindow.height, insetTop, insetBottom)?.let { fit ->
                cameraX = fit.cameraX; cameraY = fit.cameraY; cameraZoom = fit.zoom
                actions.onUpdateCamera(fit.cameraX, fit.cameraY, fit.zoom)
            }
        }
    }
    val latestFitContent = rememberUpdatedState(fitContent)
    val centerGroup: (String) -> Unit = { groupId ->
        findPlaymatGroupCenter(renderSurface, groupId)?.let { centerAtWorld(it.first, it.second) }
    }

    val canvasEvents = remember(activeSurface, canvasBoundsInWindow, actions, context, graphicsLayer, coroutineScope) {
        PlaymatCanvasEvents(
            onHoveredSlotTagChanged = { hoveredSlotTag = it },
            onConnectingSourceChanged = { connectingSourceEndpointId = it },
            onSelectedTokenChanged = { selectedTokenId = it },
            onSelectedClockChanged = { selectedClockId = it },
            onTokenDragPositionsChanged = { start, current ->
                tokenDragStartPos = start
                tokenDragCurrentPos = current
            },
            onEditingHpTokenChanged = { editingHpToken = it },
            onEditingConnectionChanged = { editingConnection = it },
            onShowQuickDrawDialogChanged = { showQuickDrawDialog = it },
            onShowStickyNoteDialogChanged = { showStickyNoteDialog = it },
            onShowSendToTacticalDialogChanged = { showSendToTacticalDialog = it },
            onShowDiceOverlayChanged = { showDiceOverlay = it },
            onShowTokenPickerDialogChanged = { showTokenPickerDialog = it },
            onShowClockCreationDialogChanged = { showClockCreationDialog = it },
            onShowTacticalSettingsDialogChanged = { showTacticalSettingsDialog = it },
            onIsRulerActiveChanged = { isRulerActive = it },
            onRulerPositionsChanged = { start, current ->
                rulerStartPos = start
                rulerCurrentPos = current
            },
            onStickyNoteTextChanged = { stickyNoteText = it },
            onResetCamera = {
                cameraX = 0f
                cameraY = 0f
                cameraZoom = 1f
            },
            onFitContent = { latestFitContent.value() },
            onSetCameraTransform = { x, y, zoom ->
                cameraX = x
                cameraY = y
                cameraZoom = zoom.coerceIn(0.1f, 2.5f)
                actions.onUpdateCamera(x, y, zoom.coerceIn(0.1f, 2.5f))
            },
            onCameraPanBy = { dx, dy ->
                cameraX += dx
                cameraY += dy
            },
            onExportSnapshot = {
                coroutineScope.launch {
                    try {
                        val imageBitmap = graphicsLayer.toImageBitmap()
                        val bitmap = imageBitmap.asAndroidBitmap()
                        PlaymatSnapshotHelper.shareBitmap(context, bitmap)
                    } catch (e: Exception) {
                        android.util.Log.e("PlaymatCanvasView", "Fallo al capturar snapshot de tapete", e)
                    }
                }
            },
            onHandCardDragChanged = { handCardDrag = it },
            onHandTrayBoundsChanged = { handTrayBoundsInWindow = it },
            onGroupSelectionModeChanged = { enabled ->
                isGroupSelectionMode = enabled
                if (!enabled) selectedGroupMemberIds = emptySet()
            },
            onGroupSelectionFinished = {
                isGroupSelectionMode = false
                selectedGroupMemberIds = emptySet()
            },
            onShowCardDetailsPreviewChanged = { showCardDetailsPreview = it },
            onCardDragPreviewChanged = { cardDragPreview = it },
            onDropConfirmed = { dropFeedback = it; dropSequence++ },
            onStackSuggested = { moved, target -> stackSuggestion = moved to target },
            onStackSuggestionDismissed = { stackSuggestion = null },
            onSelectAreaMembers = { ids -> selectedGroupMemberIds = ids; isGroupSelectionMode = true }
        )
    }

    // Reuse each slice while its layer-specific inputs stay equal so unrelated UI changes can skip it.
    val sceneState = remember(
        selectionPreviewSurface, cameraX, cameraY, cameraZoom,
        uiState.deckNames, uiState.deckCardCounts, uiState.deckBackImages,
        uiState.selectedPlaymatCardId, selectedTokenId, selectedClockId,
        hoveredSlotTag, connectingSourceEndpointId, cardsById, endpointPositions,
        piledCardsByDeck, cardDragPreview, currentTemplateSlots, actions
    ) {
        PlaymatSceneState(
            activeSurface = selectionPreviewSurface,
            cameraX = cameraX,
            cameraY = cameraY,
            cameraZoom = cameraZoom,
            deckNames = uiState.deckNames,
            deckCardCounts = uiState.deckCardCounts,
            deckBackImages = uiState.deckBackImages,
            selectedPlaymatCardId = uiState.selectedPlaymatCardId,
            selectedTokenId = selectedTokenId,
            selectedClockId = selectedClockId,
            hoveredSlotTag = hoveredSlotTag,
            connectingSourceEndpointId = connectingSourceEndpointId,
            cardsById = cardsById,
            endpointPositions = endpointPositions,
            piledCardsByDeck = piledCardsByDeck,
            cardDragPreview = cardDragPreview,
            currentTemplateSlots = currentTemplateSlots,
            actions = actions
        )
    }

    val currentSceneTitle = remember(uiState.scenes, uiState.focusedSceneId) {
        uiState.scenes.find { it.id == uiState.focusedSceneId }?.title
    }
    val overlayState = remember(
        activeSurface, allSurfaces, cameraX, cameraY, cameraZoom,
        uiState.isZenMode, showDiceOverlay, uiState.isSessionDrawerOpen,
        uiState.sessionDrawerTab, uiState.hand, uiState.pile, uiState.playmat.isPreparingTurn, dropFeedback, stackSuggestion, uiState.showPlaymatHandTray,
        uiState.deckRefs, uiState.deckNames, uiState.deckCardCounts, uiState.deckAspectRatios, uiState.deckBackImages,
        uiState.sessionId, uiState.sessionLog.logs, uiState.sessionLog.noteDraftMarkdown, uiState.boardMemory.playmatRecoveryPoints,
        uiState.sessionLog.isFilterCurrentScene, currentSceneTitle,
        isRulerActive, rulerStartPos, rulerCurrentPos, tokenDragStartPos,
        tokenDragCurrentPos, selectedTokenId, selectedClockId,
        connectingSourceEndpointId, cardsById, placedCardIds, currentTemplateSlots,
        selectedCardPlacement, selectedCard, canvasBoundsInWindow,
        handTrayBoundsInWindow, handCardDrag, cardDragPreview, showCardDetailsPreview, isGroupSelectionMode, visibleSelectedGroupMemberIds, actions,
        centerGroup, centerAtWorld
    ) {
        PlaymatOverlayState(
            activeSurface = activeSurface.copy(zones = renderSurface.zones),
            recoveryPoints = uiState.boardMemory.playmatRecoveryPoints,
            allSurfaces = allSurfaces,
            cameraX = cameraX,
            cameraY = cameraY,
            cameraZoom = cameraZoom,
            canvasBoundsInWindow = canvasBoundsInWindow,
            handTrayBoundsInWindow = handTrayBoundsInWindow,
            handCardDrag = handCardDrag,
            cardDragPreview = cardDragPreview,
            isZenMode = uiState.isZenMode,
            showDiceOverlay = showDiceOverlay,
            isSessionDrawerOpen = uiState.isSessionDrawerOpen,
            sessionDrawerTab = uiState.sessionDrawerTab,
            hand = uiState.hand,
            pile = uiState.pile,
            isPreparingTurn = uiState.playmat.isPreparingTurn,
            dropFeedback = dropFeedback,
            stackSuggestion = stackSuggestion,
            showPlaymatHandTray = uiState.showPlaymatHandTray,
            deckRefs = uiState.deckRefs,
            deckNames = uiState.deckNames,
            deckCardCounts = uiState.deckCardCounts,
            deckAspectRatios = uiState.deckAspectRatios,
            deckBackImages = uiState.deckBackImages,
            sessionId = uiState.sessionId,
            sessionLogs = uiState.sessionLog.logs,
            notesMarkdown = uiState.sessionLog.noteDraftMarkdown,
            isFilterCurrentScene = uiState.sessionLog.isFilterCurrentScene,
            currentSceneTitle = currentSceneTitle,
            isRulerActive = isRulerActive,
            rulerStartPos = rulerStartPos,
            rulerCurrentPos = rulerCurrentPos,
            tokenDragStartPos = tokenDragStartPos,
            tokenDragCurrentPos = tokenDragCurrentPos,
            selectedTokenId = selectedTokenId,
            selectedClockId = selectedClockId,
            connectingSourceEndpointId = connectingSourceEndpointId,
            cardsById = cardsById,
            placedCardIds = placedCardIds,
            currentTemplateSlots = currentTemplateSlots,
            selectedCardPlacement = selectedCardPlacement,
            selectedCard = selectedCard,
            isCardDetailsPreviewVisible = showCardDetailsPreview,
            isGroupSelectionMode = isGroupSelectionMode,
            selectedGroupMemberIds = visibleSelectedGroupMemberIds,
            selectedGroupMemberCount = visibleSelectedGroupMemberIds.size,
            onCenterGroup = centerGroup,
            onCenterAtWorld = centerAtWorld,
            actions = actions
        )
    }

    val dialogState = remember(
        activeSurface, cameraX, cameraY, cameraZoom,
        uiState.deckRefs, uiState.deckNames, uiState.deckCardCounts, uiState.npcs,
        showQuickDrawDialog, showStickyNoteDialog, showSendToTacticalDialog,
        showTokenPickerDialog, showClockCreationDialog, showTacticalSettingsDialog,
        editingHpToken, stickyNoteText, editingConnection, selectedCard, actions
    ) {
        PlaymatDialogState(
            activeSurface = activeSurface,
            cameraX = cameraX,
            cameraY = cameraY,
            cameraZoom = cameraZoom,
            deckRefs = uiState.deckRefs,
            deckNames = uiState.deckNames,
            deckCardCounts = uiState.deckCardCounts,
            npcs = uiState.npcs,
            showQuickDrawDialog = showQuickDrawDialog,
            showStickyNoteDialog = showStickyNoteDialog,
            showSendToTacticalDialog = showSendToTacticalDialog,
            showTokenPickerDialog = showTokenPickerDialog,
            showClockCreationDialog = showClockCreationDialog,
            showTacticalSettingsDialog = showTacticalSettingsDialog,
            editingHpToken = editingHpToken,
            stickyNoteText = stickyNoteText,
            editingConnection = editingConnection,
            selectedCard = selectedCard,
            actions = actions
        )
    }

    val qol = remember(activeSurface.id) { PlaymatQolRuntime() }
    LaunchedEffect(uiState.playmat.isPreparingTurn) {
        if (uiState.playmat.isPreparingTurn) {
            pieceGestureEpoch++
            handCardDrag = null; cardDragPreview = null; selectionDragOffset = null
        }
    }
    qol.entries = playmatSpatialIndex.entries
    qol.groupedMembers = remember(renderSurface.groups) { buildMap {
        renderSurface.groups.forEach { group -> group.memberIds.forEach { put(it, group.memberIds) } }
    } }
    qol.interceptTap = { id, point ->
        when {
            id.startsWith("group:") -> {
                val group = renderSurface.groups.firstOrNull { it.id == id.substringAfter(':') && it.isCollapsed }
                if (group != null) {
                    qol.overlappingIds = renderSurface.cards.filter { "card:${it.cardId}" in group.memberIds }.sortedByDescending { it.zIndex }.map { it.cardId }
                    true
                } else false
            }
            id.startsWith("card:") && connectingSourceEndpointId == null && !isGroupSelectionMode -> {
                val hits = qol.cardBounds.filterValues { it.contains(point) }.keys.mapNotNull { it.substringAfter(':').toLongOrNull() }
                val ids = (hits + listOfNotNull(id.substringAfter(':').toLongOrNull())).distinct()
                if (ids.size > 1) {
                    qol.overlappingIds = renderSurface.cards.filter { it.cardId in ids }.sortedByDescending { it.zIndex }.map { it.cardId }
                    true
                } else false
            }
            else -> false
        }
    }
    CompositionLocalProvider(LocalPlaymatQol provides qol, LocalPlaymatOptions provides interactionOptions,
        LocalPlaymatOptionsUpdater provides updateInteractionOptions,
        LocalPlaymatGestureEpoch provides pieceGestureEpoch,
        LocalPlaymatGestureEnvironment provides PlaymatGestureEnvironment(Offset(cameraX, cameraY), cameraZoom,
            canvasBoundsInWindow.copy(bottom = (canvasBoundsInWindow.bottom - with(androidx.compose.ui.platform.LocalDensity.current) { (if (compactControlsVisible) bottomBarHeight + 8.dp else 0.dp).toPx() }).coerceAtLeast(canvasBoundsInWindow.top)),
            panBy = { dx, dy -> cameraX += dx; cameraY += dy })) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .onGloballyPositioned { coordinates ->
                canvasBoundsInWindow = Rect(coordinates.positionInWindow(), coordinates.size.toSize())
            }
            .playmatCanvasGestures(
                isRulerActive = isRulerActive,
                surfaceId = activeSurface.id,
                cameraX = cameraX,
                cameraY = cameraY,
                cameraZoom = cameraZoom,
                rulerStartPos = rulerStartPos,
                connectingSourceEndpointId = connectingSourceEndpointId,
                onRulerPositionsChanged = canvasEvents.onRulerPositionsChanged,
                onTransform = { pan, zoom, center ->
                    val nextZoom = (cameraZoom * zoom).coerceIn(0.1f, 2.5f)
                    val ratio = nextZoom / cameraZoom
                    cameraX = (cameraX - center.x) * ratio + center.x + pan.x
                    cameraY = (cameraY - center.y) * ratio + center.y + pan.y
                    cameraZoom = nextZoom
                },
                onMultiTouch = {
                    pieceGestureEpoch++
                    handCardDrag = null; cardDragPreview = null; selectionDragOffset = null
                    hoveredSlotTag = null
                },
                gestureEpoch = lifecycleGestureEpoch,
                interactive = interactive,
                allowTransformAt = { point ->
                    val onNavigation = compactControlsVisible && point.y > canvasBoundsInWindow.height - 88f * dragDensity
                    val onToolbar = !uiState.isZenMode && !compactControlsVisible && point.y < 64f * dragDensity
                    val drawerWidth = canvasWidthDp.coerceAtMost(420f) * dragDensity
                    val onDrawer = uiState.isSessionDrawerOpen && if (interactionOptions.controlsOnLeft) point.x < drawerWidth else point.x > canvasBoundsInWindow.width - drawerWidth
                    val onReader = qol.readerBounds.contains(point + canvasBoundsInWindow.topLeft)
                    val onQuickActions = qol.actionsBounds.contains(point + canvasBoundsInWindow.topLeft)
                    !onNavigation && !onDrawer && !onToolbar && !onReader && !onQuickActions
                },
                onTransformEnd = {
                    val persisted = latestSurfaceCamera.value
                    if (cameraX != persisted.first || cameraY != persisted.second || cameraZoom != persisted.third) {
                        latestCameraUpdater.value(cameraX, cameraY, cameraZoom)
                    }
                },
                onCancelConnection = { connectingSourceEndpointId = null },
                onCanvasTap = { tapPosition ->
                    val canvasX = (tapPosition.x - cameraX) / cameraZoom
                    val canvasY = (tapPosition.y - cameraY) / cameraZoom
                    val tappedCard = playmatSpatialIndex.hitTest(canvasX, canvasY)?.kind == PlaymatSpatialIndex.Kind.CARD
                    if (!tappedCard) {
                        actions.onSelectCard(null)
                        selectedTokenId = null
                        selectedClockId = null
                    }
                }
            )
    ) {
        key(pieceGestureEpoch) {
        PlaymatSceneLayer(state = sceneState, events = canvasEvents, graphicsLayer = graphicsLayer)
        PlaymatSpatialAids(sceneState)
        PlaymatSelectionLayer(
            surface = selectionPreviewSurface,
            cameraX = cameraX,
            cameraY = cameraY,
            cameraZoom = cameraZoom,
            enabled = isGroupSelectionMode,
            selectedIds = visibleSelectedGroupMemberIds,
            draggableIds = movableSelectedGroupMemberIds,
            onSelectionChanged = { selectedGroupMemberIds = it },
            onSelectionDragOffsetChanged = { selectionDragOffset = it },
            onMoveSelection = actions.onMovePlaymatSelection
        )
        }
        PlaymatCanvasOverlays(state = overlayState, events = canvasEvents)
        PlaymatDialogsHost(state = dialogState, events = canvasEvents)
        if (uiState.playmat.isPreparingTurn) Box(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        }, contentAlignment = androidx.compose.ui.Alignment.Center) {
            Surface(shape = MaterialTheme.shapes.large, tonalElevation = 12.dp) {
                Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text("Guardando cambios de la mesa…")
                }
            }
        }
    }
    }
}

private fun translatePlaymatMembers(surface: PlaymatSurface, memberIds: Set<String>, dx: Float, dy: Float): PlaymatSurface =
    surface.copy(
        cards = surface.cards.map { item ->
            if ("card:${item.cardId}" in memberIds) item.copy(x = item.x + dx, y = item.y + dy) else item
        },
        stickyNotes = surface.stickyNotes.map { item ->
            if ("note:${item.id}" in memberIds) item.copy(x = item.x + dx, y = item.y + dy) else item
        },
        tableChips = surface.tableChips.map { item ->
            if ("chip:${item.id}" in memberIds) item.copy(x = item.x + dx, y = item.y + dy) else item
        },
        tokens = surface.tokens.map { item ->
            if ("token:${item.id}" in memberIds) item.copy(x = item.x + dx, y = item.y + dy) else item
        },
        clocks = surface.clocks.map { item ->
            if ("clock:${item.id}" in memberIds) item.copy(x = item.x + dx, y = item.y + dy) else item
        },
        decks = surface.decks.map { item ->
            val moveDeck = "deck:${item.stackId}" in memberIds
            val moveDiscard = "discard:${item.stackId}" in memberIds
            item.copy(
                x = if (moveDeck) item.x + dx else item.x,
                y = if (moveDeck) item.y + dy else item.y,
                discardX = if (moveDiscard) (item.discardX ?: item.x + 150f) + dx else item.discardX,
                discardY = if (moveDiscard) (item.discardY ?: item.y) + dy else item.discardY
            )
        }
    )

private fun findPlaymatGroupCenter(surface: PlaymatSurface, groupId: String): Pair<Float, Float>? {
    val memberIds = surface.groups.firstOrNull { it.id == groupId }?.memberIds ?: return null
    val points = buildList {
        surface.cards.filter { "card:${it.cardId}" in memberIds }.forEach { add(it.x + 60f to it.y + 90f) }
        surface.tokens.filter { "token:${it.id}" in memberIds }.forEach { add(it.x + 32f to it.y + 41f) }
        surface.clocks.filter { "clock:${it.id}" in memberIds }.forEach { add(it.x + 38f to it.y + 50f) }
        surface.stickyNotes.filter { "note:${it.id}" in memberIds }.forEach { add(it.x + 50f to it.y + 50f) }
        surface.tableChips.filter { "chip:${it.id}" in memberIds }.forEach { add(it.x + 90f to it.y + 24f) }
        surface.decks.forEach { deck ->
            if ("deck:${deck.stackId}" in memberIds) add(deck.x + 60f to deck.y + 90f)
            if ("discard:${deck.stackId}" in memberIds) add((deck.discardX ?: deck.x + 150f) + 60f to (deck.discardY ?: deck.y) + 90f)
        }
    }
    if (points.isEmpty()) return null
    return points.map { it.first }.average().toFloat() to points.map { it.second }.average().toFloat()
}

/** Compatibility adapter for callers that still pass the canvas callbacks individually. */
@Deprecated(
    message = "Usar la sobrecarga principal que recibe PlaymatActions",
    replaceWith = ReplaceWith("PlaymatCanvasView(uiState = uiState, actions = actions, modifier = modifier)")
)
@Composable
fun PlaymatCanvasView(
    uiState: SessionUiState,
    onPlaceCardOnPlaymat: (Long, Float, Float) -> Unit,
    onMoveCard: (Long, Float, Float, String?) -> Unit,
    onRotateCard: (Long, Int) -> Unit,
    onFlipCard: (Long) -> Unit,
    onReturnToHand: (Long) -> Unit,
    onDiscardCard: (Long) -> Unit,
    onSelectCard: (Long?) -> Unit,
    onToggleHandTray: () -> Unit,
    onSelectSurface: (String) -> Unit,
    onCreateSurface: (String, PlaymatTheme, PlaymatTemplateType) -> Unit,
    onDeleteSurface: (String) -> Unit,
    onSetTheme: (PlaymatTheme) -> Unit,
    onSetTemplate: (PlaymatTemplateType) -> Unit,
    onUpdateCamera: (Float, Float, Float) -> Unit,
    onQuickDraw: (Long, Float, Float) -> Unit,
    onAddStickyNote: (String, Float, Float) -> Unit,
    onMoveStickyNote: (String, Float, Float) -> Unit = { _, _, _ -> },
    onDeleteStickyNote: (String) -> Unit,
    onCardDetailClick: (Long) -> Unit,
    onSendCardToTacticalMap: (Card, Boolean) -> Unit = { _, _ -> },
    onMoveDeck: (Long, Float, Float) -> Unit = { _, _, _ -> },
    onMoveDiscardPile: (Long, Float, Float) -> Unit = { _, _, _ -> },
    onDrawFromDeck: (Long, Float, Float, String?) -> Unit = { _, _, _, _ -> },
    onReshuffleDeck: (Long) -> Unit = {},
    onAddTableChip: (Long, String, String, Float, Float) -> Unit = { _, _, _, _, _ -> },
    onCreateConnection: (String, String) -> Unit = { _, _ -> },
    onUpdateConnection: (String, String, String) -> Unit = { _, _, _ -> },
    onRemoveConnection: (String) -> Unit = {},
    onAddToken: (name: String, imagePath: String?, npcId: Long?, x: Float, y: Float, maxHp: Int, currentHp: Int, tokenType: PlaymatTokenType, ringColorHex: String) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onMoveToken: (String, Float, Float) -> Unit = { _, _, _ -> },
    onUpdateTokenHp: (String, Int) -> Unit = { _, _ -> },
    onUpdateTokenType: (String, PlaymatTokenType) -> Unit = { _, _ -> },
    onRemoveToken: (String) -> Unit = {},
    onAddClock: (title: String, segments: Int, colorHex: String, x: Float, y: Float) -> Unit = { _, _, _, _, _ -> },
    onUpdateClockProgress: (clockId: String, filledSegments: Int) -> Unit = { _, _ -> },
    onMoveClock: (clockId: String, x: Float, y: Float) -> Unit = { _, _, _ -> },
    onRemoveClock: (clockId: String) -> Unit = {},
    onSetBackgroundMap: (uri: String?, preset: PlaymatAtmosphericPreset) -> Unit = { _, _ -> },
    onSetBackgroundTransform: (opacity: Float, scale: Float) -> Unit = { _, _ -> },
    onToggleBackgroundLock: () -> Unit = {},
    onSetGridConfig: (gridType: PlaymatGridType, gridStyle: PlaymatGridStyle, cellSizeDp: Float, snapToGrid: Boolean) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier
) = PlaymatCanvasView(
    uiState = uiState,
    actions = com.deckapp.feature.draw.model.state.PlaymatActions(
        onPlaceCardOnPlaymat = onPlaceCardOnPlaymat,
        onMoveCard = onMoveCard,
        onRotateCard = onRotateCard,
        onFlipCard = onFlipCard,
        onReturnToHand = onReturnToHand,
        onDiscardCard = onDiscardCard,
        onSelectCard = onSelectCard,
        onToggleHandTray = onToggleHandTray,
        onSelectSurface = onSelectSurface,
        onCreateSurface = onCreateSurface,
        onDeleteSurface = onDeleteSurface,
        onSetTheme = onSetTheme,
        onSetTemplate = onSetTemplate,
        onUpdateCamera = onUpdateCamera,
        onQuickDraw = onQuickDraw,
        onAddStickyNote = onAddStickyNote,
        onMoveStickyNote = onMoveStickyNote,
        onDeleteStickyNote = onDeleteStickyNote,
        onCardDetailClick = onCardDetailClick,
        onSendCardToTacticalMap = onSendCardToTacticalMap,
        onMoveDeck = onMoveDeck,
        onMoveDiscardPile = onMoveDiscardPile,
        onDrawFromDeck = onDrawFromDeck,
        onReshuffleDeck = onReshuffleDeck,
        onAddTableChip = onAddTableChip,
        onCreateConnection = onCreateConnection,
        onUpdateConnection = onUpdateConnection,
        onRemoveConnection = onRemoveConnection,
        onAddToken = onAddToken,
        onMoveToken = onMoveToken,
        onUpdateTokenHp = onUpdateTokenHp,
        onUpdateTokenType = onUpdateTokenType,
        onRemoveToken = onRemoveToken,
        onAddClock = onAddClock,
        onUpdateClockProgress = onUpdateClockProgress,
        onMoveClock = onMoveClock,
        onRemoveClock = onRemoveClock,
        onSetBackgroundMap = onSetBackgroundMap,
        onSetBackgroundTransform = onSetBackgroundTransform,
        onToggleBackgroundLock = onToggleBackgroundLock,
        onSetGridConfig = onSetGridConfig
    ),
    modifier = modifier
)
