package com.deckapp.feature.draw.model.state

import com.deckapp.core.model.*
import com.deckapp.feature.draw.delegates.PlaymatDelegate

/**
 * Contrato agrupado de acciones y callbacks para el Tapete 2D (Playmat).
 * Elimina el prop-drilling de más de 40 lambdas individuales en SessionScreen y PlaymatCanvasView.
 */
data class PlaymatActions(
    val onSetZoneRules: (String, PlaymatZoneRules) -> Unit = { _, _ -> },
    val onRevealZone: (String, Boolean) -> Unit = { _, _ -> },
    val onPrepareZoneReveal: (String, Set<Long>, Int) -> Unit = { _, _, _ -> },
    val onSaveGenerator: (PlaymatGeneratorRecipe) -> Unit = {},
    val onDeleteGenerator: (String) -> Unit = {},
    val onRunGenerator: (String, Float, Float) -> Unit = { _, _, _ -> },
    val generatorDecks: () -> Map<Long, String> = { emptyMap() },
    val generatorTables: () -> Map<Long, String> = { emptyMap() },
    val automationBusy: () -> Boolean = { false },
    val onSetDeckFrame: (PlaymatDeckFrame) -> Unit = {},
    val onMoveMembersTo: (Set<String>, Float, Float) -> Unit = { _, _, _ -> },
    val onSendCardsTo: (Set<Long>, Boolean) -> Unit = { _, _ -> },
    val recoveryPoints: () -> List<PlaymatRecoveryPoint> = { emptyList() },
    val onCreateRecoveryPoint: () -> Unit = {},
    val onRestoreRecoveryPoint: (String) -> Unit = {},
    val onPlaceCardOnPlaymat: (Long, Float, Float) -> Unit = { _, _, _ -> },
    val onMoveCard: (Long, Float, Float, String?) -> Unit = { _, _, _, _ -> },
    val onRotateCard: (Long, Int) -> Unit = { _, _ -> },
    val onFlipCard: (Long) -> Unit = {},
    val onSetCardLayer: (Long, Boolean) -> Unit = { _, _ -> },
    val onReturnToHand: (Long) -> Unit = {},
    val onReturnToDeck: (Long) -> Unit = {},
    val onDiscardCard: (Long) -> Unit = {},
    val onSelectCard: (Long?) -> Unit = {},
    val onToggleHandTray: () -> Unit = {},
    val onSelectSurface: (String) -> Unit = {},
    val onCreateSurface: (String, PlaymatTheme, PlaymatTemplateType) -> Unit = { _, _, _ -> },
    val onDeleteSurface: (String) -> Unit = {},
    val onSetTheme: (PlaymatTheme) -> Unit = {},
    val onSetTemplate: (PlaymatTemplateType) -> Unit = {},
    val onUpdateCamera: (Float, Float, Float) -> Unit = { _, _, _ -> },
    val onQuickDraw: (Long, Float, Float) -> Unit = { _, _, _ -> },
    val onAddStickyNote: (String, Float, Float) -> Unit = { _, _, _ -> },
    val onMoveStickyNote: (String, Float, Float) -> Unit = { _, _, _ -> },
    val onDeleteStickyNote: (String) -> Unit = {},
    val onAddStatusChip: (PlaymatStatusChip, Float, Float) -> Unit = { _, _, _ -> },
    val onMoveStatusChip: (String, Float, Float) -> Unit = { _, _, _ -> },
    val onAdjustStatusChip: (String, Int) -> Unit = { _, _ -> },
    val onDeleteStatusChip: (String) -> Unit = {},
    val onCardDetailClick: (Long) -> Unit = {},
    val onSendCardToTacticalMap: (Card, Boolean) -> Unit = { _, _ -> },
    val onMoveDeck: (Long, Float, Float) -> Unit = { _, _, _ -> },
    val onToggleDeckPositionLock: (Long) -> Unit = {},
    val onBringPieceHere: (String, Float, Float) -> Unit = { _, _, _ -> },
    val onSetDefaultDestination: (String?) -> Unit = {},
    val onPrepareNextTurn: (PlaymatTurnRequest) -> Unit = {},
    val onSetHandTrayVisible: (Boolean) -> Unit = {},
    val onSetSessionDrawerVisible: (Boolean) -> Unit = {},
    val onArrangePlaymat: (PlaymatArrangementRequest) -> Unit = {},
    val onPreviewPlaymatArrangement: (PlaymatArrangementRequest) -> PlaymatArrangementPlan = { PlaymatArrangementPlan() },
    val onMovePlaymatSelection: (Set<String>, Float, Float) -> Unit = { _, _, _ -> },
    val onTransformPlaymatSelection: (Set<String>, PlaymatSelectionAction) -> Unit = { _, _ -> },
    val onUndoPlaymatChange: () -> Unit = {},
    val onRedoPlaymatChange: () -> Unit = {},
    val canUndoPlaymatChange: () -> Boolean = { false },
    val canRedoPlaymatChange: () -> Boolean = { false },
    val onSetDeckVisibleOnPlaymat: (Long, Boolean) -> Unit = { _, _ -> },
    val onSetDeckFavorite: (Long, Boolean) -> Unit = { _, _ -> },
    val onReorderSessionDecks: (List<Long>) -> Unit = {},
    val onMoveDiscardPile: (Long, Float, Float) -> Unit = { _, _, _ -> },
    val onDrawFromDeck: (Long, Float, Float, String?) -> Unit = { _, _, _, _ -> },
    val onReshuffleDeck: (Long) -> Unit = {},
    val onAddTableChip: (Long, String, String, Float, Float) -> Unit = { _, _, _, _, _ -> },
    val onMoveTableChip: (String, Float, Float) -> Unit = { _, _, _ -> },
    val onCreateConnection: (String, String) -> Unit = { _, _ -> },
    val onUpdateConnection: (String, String, String) -> Unit = { _, _, _ -> },
    val onRemoveConnection: (String) -> Unit = {},
    val onAddToken: (name: String, imagePath: String?, npcId: Long?, x: Float, y: Float, maxHp: Int, currentHp: Int, tokenType: PlaymatTokenType, ringColorHex: String) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    val onMoveToken: (String, Float, Float) -> Unit = { _, _, _ -> },
    val onUpdateTokenHp: (String, Int) -> Unit = { _, _ -> },
    val onUpdateTokenType: (String, PlaymatTokenType) -> Unit = { _, _ -> },
    val onRemoveToken: (String) -> Unit = {},
    val onAddClock: (title: String, segments: Int, colorHex: String, x: Float, y: Float) -> Unit = { _, _, _, _, _ -> },
    val onUpdateClockProgress: (clockId: String, filledSegments: Int) -> Unit = { _, _ -> },
    val onMoveClock: (clockId: String, x: Float, y: Float) -> Unit = { _, _, _ -> },
    val onRemoveClock: (clockId: String) -> Unit = {},
    val onSetBackgroundMap: (uri: String?, preset: PlaymatAtmosphericPreset) -> Unit = { _, _ -> },
    val onSetBackgroundTransform: (opacity: Float, scale: Float) -> Unit = { _, _ -> },
    val onToggleBackgroundLock: () -> Unit = {},
    val onSetGridConfig: (gridType: PlaymatGridType, gridStyle: PlaymatGridStyle, cellSizeDp: Float, snapToGrid: Boolean) -> Unit = { _, _, _, _ -> },
    val onToggleZenMode: () -> Unit = {},
    val onToggleSessionDrawer: () -> Unit = {},
    val onSetSessionDrawerTab: (Int) -> Unit = {},
    val onAddManualLog: (String) -> Unit = {},
    val onSaveNotes: (String) -> Unit = {},
    val onClearLogs: () -> Unit = {},
    val onToggleFilterCurrentScene: () -> Unit = {},
    val onCreatePlaymatGroup: (String, Set<String>) -> Unit = { _, _ -> },
    val onRenamePlaymatGroup: (String, String) -> Unit = { _, _ -> },
    val onTogglePlaymatGroupLock: (String) -> Unit = {},
    val onTogglePlaymatGroupVisibility: (String) -> Unit = {},
    val onDeletePlaymatGroup: (String) -> Unit = {},
    val onMovePlaymatGroup: (String, Float, Float) -> Unit = { _, _, _ -> },
    val onSetPlaymatGroupMembers: (String, Set<String>) -> Unit = { _, _ -> },
    val onCreatePlaymatPile: (String, Set<Long>) -> Unit = { _, _ -> },
    val onTogglePlaymatGroupCollapsed: (String) -> Unit = {},
    val onSetPlaymatPreparationMode: (Boolean) -> Unit = {},
    val onSaveCameraBookmark: (String, Float, Float, Float) -> Unit = { _, _, _, _ -> },
    val onDeleteCameraBookmark: (String) -> Unit = {},
    val onCreatePlaymatZone: (String, Float, Float) -> Unit = { _, _, _ -> },
    val onCreatePlaymatZoneFromSelection: (String, Set<String>) -> Unit = { _, _ -> },
    val onRenamePlaymatZone: (String, String) -> Unit = { _, _ -> },
    val onMovePlaymatZone: (String, Float, Float) -> Unit = { _, _, _ -> },
    val onDeletePlaymatZone: (String) -> Unit = {},
    val onResizePlaymatZone: (String, Float, Float) -> Unit = { _, _, _ -> },
    val onTogglePlaymatZoneLock: (String) -> Unit = {},
    val onSetPlaymatZoneColor: (String, String) -> Unit = { _, _ -> },
    val onSetPlaymatZoneMoveContents: (String, Boolean) -> Unit = { _, _ -> },
    val onSavePlaymatLayout: (String) -> Unit = {},
    val onApplyTableTemplate: (com.deckapp.core.model.PlaymatSurface) -> Unit = {},
    val onApplyPlaymatLayout: (String) -> Unit = {},
    val onDeletePlaymatLayout: (String) -> Unit = {}
)

/**
 * Conecta cómodamente un [PlaymatDelegate] a un contrato de [PlaymatActions].
 */
fun PlaymatDelegate.toActions(
    activeSurfaceIdProvider: () -> String,
    sessionLogDelegate: com.deckapp.feature.draw.delegates.SessionLogDelegate? = null,
    onCardDetailClick: (Long) -> Unit = {},
    onSendCardToTacticalMap: (Card, Boolean) -> Unit = { _, _ -> },
    onReorderSessionDecks: (List<Long>) -> Unit = {}
): PlaymatActions = PlaymatActions(
    onSetZoneRules = ::setZoneRules,
    onRevealZone = ::revealZone,
    onPrepareZoneReveal = ::prepareZoneReveal,
    onSaveGenerator = ::saveGenerator,
    onDeleteGenerator = ::deleteGenerator,
    onRunGenerator = ::runGenerator,
    generatorDecks = ::generatorDecks,
    generatorTables = ::generatorTables,
    automationBusy = ::automationBusy,
    onSetDeckFrame = ::setDeckFrame,
    onMoveMembersTo = ::moveMembersTo,
    onSendCardsTo = ::sendCardsTo,
    recoveryPoints = ::recoveryPoints,
    onCreateRecoveryPoint = ::createRecoveryPoint,
    onRestoreRecoveryPoint = ::restoreRecoveryPoint,
    onPlaceCardOnPlaymat = { cardId, x, y -> placeCardOnPlaymat(cardId, x, y) },
    onMoveCard = { cardId, x, y, slotTag -> moveCard(cardId, x, y, slotTag) },
    onRotateCard = { cardId, delta ->
        rotateCard(cardId, delta)
        sessionLogDelegate?.logCardAction("Carta", "Rotada $delta°")
    },
    onSetCardLayer = { cardId, toFront -> setCardLayer(cardId, toFront) },
    onFlipCard = { cardId ->
        flipCard(cardId)
        sessionLogDelegate?.logCardAction("Carta", "Volteada")
    },
    onReturnToHand = { cardId ->
        returnCardToHand(cardId)
        sessionLogDelegate?.logCardAction("Carta", "Devuelta a la mano")
    },
    onReturnToDeck = { cardId ->
        returnCardToDeck(cardId)
        sessionLogDelegate?.logCardAction("Carta", "Devuelta al mazo")
    },
    onDiscardCard = { cardId ->
        discardCard(cardId)
        sessionLogDelegate?.logCardAction("Carta", "Descartada")
    },
    onSelectCard = { cardId -> selectCard(cardId) },
    onToggleHandTray = { toggleHandTray() },
    onSelectSurface = { surfaceId -> switchSurface(surfaceId) },
    onCreateSurface = { name, theme, template -> createSurface(name, theme, template) },
    onDeleteSurface = { surfaceId -> deleteSurface(surfaceId) },
    onSetTheme = { theme -> setSurfaceTheme(activeSurfaceIdProvider(), theme) },
    onSetTemplate = { template -> setSurfaceTemplate(activeSurfaceIdProvider(), template) },
    onUpdateCamera = { x, y, zoom -> updateCamera(x, y, zoom) },
    onQuickDraw = { stackId, x, y ->
        quickDrawToPlaymat(stackId, x, y)
        sessionLogDelegate?.logCardAction("Mazo", "Robo rápido al tapete")
    },
    onAddStickyNote = { text, x, y -> addStickyNote(text, x, y) },
    onMoveStickyNote = { noteId, x, y -> moveStickyNote(noteId, x, y) },
    onDeleteStickyNote = { noteId -> deleteStickyNote(noteId) },
    onAddStatusChip = { preset, x, y -> addStatusChip(preset, x, y) },
    onMoveStatusChip = { id, x, y -> moveStatusChip(id, x, y) },
    onAdjustStatusChip = { id, delta -> adjustStatusChip(id, delta) },
    onDeleteStatusChip = { id -> deleteStatusChip(id) },
    onCardDetailClick = onCardDetailClick,
    onSendCardToTacticalMap = onSendCardToTacticalMap,
    onMoveDeck = { stackId, x, y -> moveDeck(stackId, x, y) },
    onToggleDeckPositionLock = ::toggleDeckPositionLock,
    onBringPieceHere = ::bringPieceHere,
    onSetDefaultDestination = ::setDefaultDestination,
    onPrepareNextTurn = ::prepareNextTurn,
    onSetHandTrayVisible = ::setHandTrayVisible,
    onSetSessionDrawerVisible = { visible -> updatePlaymatState { it.copy(isSessionDrawerOpen = visible) } },
    onArrangePlaymat = ::arrangePlaymat,
    onPreviewPlaymatArrangement = ::previewPlaymatArrangement,
    onMovePlaymatSelection = { ids, dx, dy -> movePlaymatSelection(ids, dx, dy) },
    onTransformPlaymatSelection = ::transformPlaymatSelection,
    onUndoPlaymatChange = ::undoPlaymatChange,
    onRedoPlaymatChange = ::redoPlaymatChange,
    canUndoPlaymatChange = ::canUndoPlaymatChange,
    canRedoPlaymatChange = ::canRedoPlaymatChange,
    onSetDeckVisibleOnPlaymat = { stackId, visible -> setDeckVisibleOnPlaymat(stackId, visible) },
    onSetDeckFavorite = { stackId, favorite -> setDeckFavorite(stackId, favorite) },
    onReorderSessionDecks = onReorderSessionDecks,
    onMoveDiscardPile = { stackId, x, y -> moveDiscardPile(stackId, x, y) },
    onDrawFromDeck = { stackId, x, y, slotTag ->
        drawFromPhysicalDeck(stackId, x, y, true, slotTag)
        sessionLogDelegate?.logCardAction("Mazo", "Carta colocada en mesa")
    },
    onReshuffleDeck = { stackId ->
        reshuffleDeck(stackId)
        sessionLogDelegate?.logCardAction("Mazo", "Mazo barajado")
    },
    onAddTableChip = { tableId, name, resultText, x, y -> addTableChip(tableId, name, resultText, x, y) },
    onMoveTableChip = { chipId, x, y -> moveTableChip(chipId, x, y) },
    onCreateConnection = { fromId, toId -> createConnection(fromId, toId) },
    onUpdateConnection = { id, label, color -> updateConnection(id, label, color) },
    onRemoveConnection = { id -> removeConnection(id) },
    onAddToken = { name, imagePath, npcId, x, y, maxHp, currentHp, tokenType, ringColor ->
        addTokenToPlaymat(name, imagePath, npcId, x, y, maxHp, currentHp, tokenType, ringColor)
        sessionLogDelegate?.logTokenHpChange(name, 0, currentHp, maxHp)
    },
    onMoveToken = { tokenId, x, y -> moveToken(tokenId, x, y) },
    onUpdateTokenHp = { tokenId, hp ->
        updateTokenHp(tokenId, hp)
        sessionLogDelegate?.logTokenHpChange("Token", 0, hp, hp)
    },
    onUpdateTokenType = { tokenId, type -> updateTokenType(tokenId, type) },
    onRemoveToken = { tokenId -> removeToken(tokenId) },
    onAddClock = { title, segments, colorHex, x, y -> addClockToPlaymat(title, segments, x, y, colorHex) },
    onUpdateClockProgress = { clockId, progress ->
        updateClockProgress(clockId, progress)
        sessionLogDelegate?.logClockStep("Reloj", progress, progress)
    },
    onMoveClock = { clockId, x, y -> moveClock(clockId, x, y) },
    onRemoveClock = { clockId -> removeClock(clockId) },
    onSetBackgroundMap = { uri, preset -> setBackgroundMap(uri, preset) },
    onSetBackgroundTransform = { opacity, scale -> setBackgroundTransform(opacity = opacity, scale = scale) },
    onToggleBackgroundLock = { toggleBackgroundLock() },
    onSetGridConfig = { gridType, gridStyle, cellSizeDp, snapToGrid ->
        setGridConfig(gridType, gridStyle, cellSizeDp, snapToGrid)
    },
    onToggleZenMode = { sessionLogDelegate?.toggleZenMode() },
    onToggleSessionDrawer = { sessionLogDelegate?.toggleDrawer() },
    onSetSessionDrawerTab = { tab -> sessionLogDelegate?.setDrawerTab(tab) },
    onAddManualLog = { text -> sessionLogDelegate?.addManualNote(text) },
    onSaveNotes = { md -> sessionLogDelegate?.saveSceneNote(md) },
    onClearLogs = { sessionLogDelegate?.clearLogs() },
    onToggleFilterCurrentScene = { sessionLogDelegate?.toggleFilterCurrentScene() },
    onCreatePlaymatGroup = { name, ids -> createPlaymatGroup(name, ids) },
    onRenamePlaymatGroup = { id, name -> renamePlaymatGroup(id, name) },
    onTogglePlaymatGroupLock = { id -> togglePlaymatGroupLock(id) },
    onTogglePlaymatGroupVisibility = { id -> togglePlaymatGroupVisibility(id) },
    onDeletePlaymatGroup = { id -> deletePlaymatGroup(id) },
    onMovePlaymatGroup = { id, dx, dy -> movePlaymatGroup(id, dx, dy) },
    onSetPlaymatGroupMembers = { id, ids -> setPlaymatGroupMembers(id, ids) },
    onCreatePlaymatPile = { name, ids -> createPlaymatPile(name, ids) },
    onTogglePlaymatGroupCollapsed = ::togglePlaymatGroupCollapsed,
    onSetPlaymatPreparationMode = { enabled -> setPlaymatPreparationMode(enabled) },
    onSaveCameraBookmark = { name, x, y, zoom -> saveCameraBookmark(name, x, y, zoom) },
    onDeleteCameraBookmark = ::deleteCameraBookmark,
    onCreatePlaymatZone = { name, x, y -> createPlaymatZone(name, x, y) },
    onCreatePlaymatZoneFromSelection = { name, members -> createPlaymatZoneFromMembers(name, members) },
    onRenamePlaymatZone = { id, name -> renamePlaymatZone(id, name) },
    onMovePlaymatZone = { id, x, y -> movePlaymatZone(id, x, y) },
    onDeletePlaymatZone = ::deletePlaymatZone,
    onResizePlaymatZone = { id, width, height -> resizePlaymatZone(id, width, height) },
    onTogglePlaymatZoneLock = ::togglePlaymatZoneLock,
    onSetPlaymatZoneColor = { id, color -> setPlaymatZoneColor(id, color) },
    onSetPlaymatZoneMoveContents = { id, move -> setPlaymatZoneMoveContents(id, move) },
    onSavePlaymatLayout = ::savePlaymatLayout,
    onApplyTableTemplate = ::addSurfaceFromTemplate,
    onApplyPlaymatLayout = ::applyPlaymatLayout,
    onDeletePlaymatLayout = ::deletePlaymatLayout
)

enum class PlaymatArrangement { GRID, ROW, COLUMN, FAN, DECK_WITH_DISCARD }

data class PlaymatTurnRequest(
    val surfaceId: String,
    val returnCardIds: Set<Long>,
    val discardCardIds: Set<Long>,
    val clearResultIds: Set<String>
)

enum class PlaymatArrangementScope { ALL, DECKS, CARDS, SELECTION, ZONE }

enum class PlaymatArrangementOrder { MANUAL, NAME, TYPE }

data class PlaymatArrangementRequest(
    val deckIds: List<Long>,
    val cardIds: List<Long>,
    val mode: PlaymatArrangement,
    val preserveProtected: Boolean,
    val centerX: Float,
    val centerY: Float,
    val deckColumns: Int,
    val cardColumns: Int,
    val targetZoneId: String? = null,
    val viewportWorldWidth: Float? = null,
    val viewportWorldHeight: Float? = null,
    val order: PlaymatArrangementOrder = PlaymatArrangementOrder.MANUAL,
    val pieceScale: Float = 1f,
    val previewPlan: PlaymatArrangementPlan? = null
)

data class PlaymatArrangementPlan(
    val decks: Map<Long, Pair<Float, Float>> = emptyMap(),
    val cards: Map<Long, Pair<Float, Float>> = emptyMap()
) {
    val itemCount: Int get() = decks.size + cards.size
}

enum class PlaymatSelectionAction {
    ALIGN_LEFT, ALIGN_CENTER_X, ALIGN_RIGHT,
    ALIGN_TOP, ALIGN_CENTER_Y, ALIGN_BOTTOM,
    DISTRIBUTE_HORIZONTAL, DISTRIBUTE_VERTICAL,
    ROTATE_CARDS, FLIP_CARDS
}
