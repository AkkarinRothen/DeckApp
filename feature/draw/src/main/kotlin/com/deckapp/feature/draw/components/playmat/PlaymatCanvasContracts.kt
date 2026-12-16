package com.deckapp.feature.draw.components.playmat

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.deckapp.core.model.Card
import com.deckapp.core.model.CardAspectRatio
import com.deckapp.core.model.PlaymatConnection
import com.deckapp.core.model.PlaymatCardPlacement
import com.deckapp.core.model.PlaymatSurface
import com.deckapp.core.model.PlaymatRecoveryPoint
import com.deckapp.core.model.PlaymatTokenPlacement
import com.deckapp.core.model.Npc
import com.deckapp.core.model.SessionDeckRef
import com.deckapp.core.model.SessionLogEntry
import com.deckapp.feature.draw.model.state.PlaymatActions

/** Values used by the spatial scene. Kept separate from transient overlay and dialog state. */
internal data class PlaymatSceneState(
    val activeSurface: PlaymatSurface,
    val cameraX: Float,
    val cameraY: Float,
    val cameraZoom: Float,
    val deckNames: Map<Long, String>,
    val deckCardCounts: Map<Long, Int>,
    val deckBackImages: Map<Long, String?>,
    val selectedPlaymatCardId: Long?,
    val selectedTokenId: String?,
    val selectedClockId: String?,
    val hoveredSlotTag: String?,
    val connectingSourceEndpointId: String?,
    val cardsById: Map<Long, Card>,
    val endpointPositions: Map<String, Offset>,
    val piledCardsByDeck: Map<Long, List<Card>>,
    val cardDragPreview: PlaymatCardDragPreview? = null,
    val currentTemplateSlots: List<TemplateSlotDef>,
    val actions: PlaymatActions
)

/** Values used by floating controls and session panels. */
internal data class PlaymatOverlayState(
    val activeSurface: PlaymatSurface,
    val recoveryPoints: List<PlaymatRecoveryPoint> = emptyList(),
    val allSurfaces: List<PlaymatSurface>,
    val cameraX: Float,
    val cameraY: Float,
    val cameraZoom: Float,
    val canvasBoundsInWindow: Rect,
    val handTrayBoundsInWindow: Rect,
    val handCardDrag: PlaymatHandCardDrag?,
    val cardDragPreview: PlaymatCardDragPreview? = null,
    val isZenMode: Boolean,
    val showDiceOverlay: Boolean,
    val isSessionDrawerOpen: Boolean,
    val sessionDrawerTab: Int,
    val hand: List<Card>,
    val pile: List<Card>,
    val isPreparingTurn: Boolean,
    val dropFeedback: String? = null,
    val stackSuggestion: Pair<Long, Long>? = null,
    val showPlaymatHandTray: Boolean,
    val deckRefs: List<SessionDeckRef>,
    val deckNames: Map<Long, String>,
    val deckCardCounts: Map<Long, Int>,
    val deckAspectRatios: Map<Long, CardAspectRatio>,
    val deckBackImages: Map<Long, String?>,
    val sessionId: Long,
    val sessionLogs: List<SessionLogEntry>,
    val notesMarkdown: String,
    val isFilterCurrentScene: Boolean,
    val currentSceneTitle: String?,
    val isRulerActive: Boolean,
    val rulerStartPos: Offset?,
    val rulerCurrentPos: Offset?,
    val tokenDragStartPos: Offset?,
    val tokenDragCurrentPos: Offset?,
    val selectedTokenId: String?,
    val selectedClockId: String?,
    val connectingSourceEndpointId: String?,
    val cardsById: Map<Long, Card>,
    val placedCardIds: Set<Long>,
    val currentTemplateSlots: List<TemplateSlotDef>,
    val selectedCardPlacement: PlaymatCardPlacement?,
    val selectedCard: Card?,
    val isCardDetailsPreviewVisible: Boolean = false,
    val isGroupSelectionMode: Boolean,
    val selectedGroupMemberIds: Set<String>,
    val selectedGroupMemberCount: Int,
    val onCenterGroup: (String) -> Unit,
    val onCenterAtWorld: (Float, Float) -> Unit,
    val actions: PlaymatActions
)

/** Values consumed by conditional dialogs, isolated from scene and overlay state. */
internal data class PlaymatDialogState(
    val activeSurface: PlaymatSurface,
    val cameraX: Float,
    val cameraY: Float,
    val cameraZoom: Float,
    val deckRefs: List<SessionDeckRef>,
    val deckNames: Map<Long, String>,
    val deckCardCounts: Map<Long, Int>,
    val npcs: List<Npc>,
    val showQuickDrawDialog: Boolean,
    val showStickyNoteDialog: Boolean,
    val showSendToTacticalDialog: Boolean,
    val showTokenPickerDialog: Boolean,
    val showClockCreationDialog: Boolean,
    val showTacticalSettingsDialog: Boolean,
    val editingHpToken: PlaymatTokenPlacement?,
    val stickyNoteText: String,
    val editingConnection: PlaymatConnection?,
    val selectedCard: Card?,
    val actions: PlaymatActions
)

/** Events let each stateless layer update state owned by PlaymatCanvasView. */
internal data class PlaymatCanvasEvents(
    val onHoveredSlotTagChanged: (String?) -> Unit,
    val onConnectingSourceChanged: (String?) -> Unit,
    val onSelectedTokenChanged: (String?) -> Unit,
    val onSelectedClockChanged: (String?) -> Unit,
    val onTokenDragPositionsChanged: (Offset?, Offset?) -> Unit,
    val onEditingHpTokenChanged: (PlaymatTokenPlacement?) -> Unit,
    val onEditingConnectionChanged: (PlaymatConnection?) -> Unit,
    val onShowQuickDrawDialogChanged: (Boolean) -> Unit,
    val onShowStickyNoteDialogChanged: (Boolean) -> Unit,
    val onShowSendToTacticalDialogChanged: (Boolean) -> Unit,
    val onShowDiceOverlayChanged: (Boolean) -> Unit,
    val onShowTokenPickerDialogChanged: (Boolean) -> Unit,
    val onShowClockCreationDialogChanged: (Boolean) -> Unit,
    val onShowTacticalSettingsDialogChanged: (Boolean) -> Unit,
    val onIsRulerActiveChanged: (Boolean) -> Unit,
    val onRulerPositionsChanged: (Offset?, Offset?) -> Unit,
    val onStickyNoteTextChanged: (String) -> Unit,
    val onResetCamera: () -> Unit,
    val onFitContent: () -> Unit = {},
    val onSetCameraTransform: (Float, Float, Float) -> Unit,
    val onCameraPanBy: (Float, Float) -> Unit,
    val onExportSnapshot: () -> Unit,
    val onHandCardDragChanged: (PlaymatHandCardDrag?) -> Unit,
    val onHandTrayBoundsChanged: (Rect) -> Unit,
    val onGroupSelectionModeChanged: (Boolean) -> Unit,
    val onGroupSelectionFinished: () -> Unit,
    val onShowCardDetailsPreviewChanged: (Boolean) -> Unit = {},
    val onCardDragPreviewChanged: (PlaymatCardDragPreview?) -> Unit = {},
    val onDropConfirmed: (String) -> Unit = {},
    val onStackSuggested: (Long, Long) -> Unit = { _, _ -> },
    val onStackSuggestionDismissed: () -> Unit = {},
    val onSelectAreaMembers: (Set<String>) -> Unit = {}
)

/** Temporary pointer state used to render and place a card dragged out of the hand tray. */
internal data class PlaymatHandCardDrag(
    val cardId: Long,
    val pointerInWindow: Offset,
    val grabFraction: Offset
)

internal data class PlaymatCardDragPreview(
    val cardId: Long,
    val pointerX: Float,
    val pointerY: Float,
    val dropWorldX: Float,
    val dropWorldY: Float,
    val labelOverride: String? = null
)

internal fun nextDeckDrawPosition(
    surface: PlaymatSurface,
    stackId: Long,
    cardsById: Map<Long, Card>,
    fallbackX: Float = 0f,
    fallbackY: Float = 0f
): Offset {
    val deck = surface.decks.firstOrNull { it.stackId == stackId }
    val drawnOnPlaymat = surface.cards.count { placement ->
        val card = cardsById[placement.cardId]
        card != null && (card.originDeckId ?: card.stackId) == stackId
    }
    val column = drawnOnPlaymat % 5
    val row = drawnOnPlaymat / 5
    return Offset(
        x = (deck?.x ?: fallbackX) + 300f + column * 26f,
        y = (deck?.y ?: fallbackY) + row * 28f
    )
}
