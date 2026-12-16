package com.deckapp.core.model

import kotlinx.serialization.Serializable
import java.util.UUID

/** A recoverable game state, including deck availability and order, without copying artwork. */
@Serializable
data class PlaymatRecoveryPoint(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val timestamp: Long = System.currentTimeMillis(),
    val surfaces: List<PlaymatSurface>,
    val cardStates: List<PlaymatCardState>,
    val activeSurfaceId: String?
)

@Serializable
data class PlaymatCardState(
    val cardId: Long, val stackId: Long, val isDrawn: Boolean, val isDiscarded: Boolean,
    val sortOrder: Int, val rotation: Int, val faceIndex: Int, val isReversed: Boolean,
    val isRevealed: Boolean, val lastDrawnAt: Long?
)

/**
 * Representa una superficie o mesa de juego dentro de la sesión (Playmat).
 */
@Serializable
data class PlaymatSurface(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Mesa Principal",
    val backgroundTheme: PlaymatTheme = PlaymatTheme.FELT_GREEN,
    val customImageUri: String? = null,
    val template: PlaymatTemplateType = PlaymatTemplateType.FREEFORM,
    val cameraX: Float = 0f,
    val cameraY: Float = 0f,
    val cameraZoom: Float = 1f,
    val isPreparationMode: Boolean = true,
    val cameraBookmarks: List<PlaymatCameraBookmark> = emptyList(),
    val cards: List<PlaymatCardPlacement> = emptyList(),
    val stickyNotes: List<PlaymatStickyNote> = emptyList(),
    val statusChips: List<PlaymatStatusChip> = emptyList(),
    val tableChips: List<PlaymatTableChip> = emptyList(),
    val decks: List<PlaymatDeckPlacement> = emptyList(),
    val deckFrame: PlaymatDeckFrame = PlaymatDeckFrame(),
    /** Session-local quick access list; independent from whether decks are placed on the board. */
    val favoriteDeckIds: Set<Long> = emptySet(),
    val connections: List<PlaymatConnection> = emptyList(),
    val tokens: List<PlaymatTokenPlacement> = emptyList(),
    val clocks: List<PlaymatClockPlacement> = emptyList(),
    val groups: List<PlaymatElementGroup> = emptyList(),
    val zones: List<PlaymatZone> = emptyList(),
    /** Used only for automatic additions. Explicit drag destinations always win. */
    val defaultDestinationZoneId: String? = null,
    val generators: List<PlaymatGeneratorRecipe> = emptyList(),
    val savedLayouts: List<PlaymatSavedLayout> = emptyList(),
    val backgroundPreset: PlaymatAtmosphericPreset = PlaymatAtmosphericPreset.NONE,
    val backgroundOpacity: Float = 1.0f,
    val backgroundScale: Float = 1.0f,
    val backgroundX: Float = 0f,
    val backgroundY: Float = 0f,
    val isBackgroundLocked: Boolean = true,
    val gridType: PlaymatGridType = PlaymatGridType.NONE,
    val gridStyle: PlaymatGridStyle = PlaymatGridStyle.LINES,
    val cellSizeDp: Float = 48f,
    val snapToGrid: Boolean = false
)

/** Screen-edge shelves are independent from world positions and the manager's list order. */
@Serializable
data class PlaymatDeckFrame(
    val enabled: Boolean = true,
    val order: List<Long> = emptyList(),
    val edges: Map<Long, PlaymatDeckEdge> = emptyMap()
)

@Serializable
enum class PlaymatDeckEdge { TOP, BOTTOM, LEFT, RIGHT }

/** Named spatial area on a playmat, persisted with its surface. */
@Serializable
data class PlaymatZone(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val x: Float,
    val y: Float,
    val width: Float = 520f,
    val height: Float = 340f,
    val colorHex: String = "#42A5F5",
    val isLocked: Boolean = false,
    val moveContentsWithZone: Boolean = false,
    /** Stable ids such as "card:42" or "deck:42" for pieces owned by this area. */
    val memberIds: Set<String> = emptySet(),
    val rules: PlaymatZoneRules = PlaymatZoneRules()
)

@Serializable
data class PlaymatSavedLayout(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val positions: Map<String, PlaymatPosition> = emptyMap(),
    val zoneMemberships: Map<String, Set<String>> = emptyMap(),
    val deckFrame: PlaymatDeckFrame? = null,
    val cameraX: Float = 0f,
    val cameraY: Float = 0f,
    val cameraZoom: Float = 1f
)

/** Camera-only bookmark; world center makes it portable across screen sizes and orientations. */
@Serializable
data class PlaymatCameraBookmark(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val worldCenterX: Float,
    val worldCenterY: Float,
    val zoom: Float = 1f
)

@Serializable
data class PlaymatPosition(val x: Float, val y: Float)

/** Named, persistent grouping of movable objects on one playmat surface. */
@Serializable
data class PlaymatElementGroup(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val memberIds: Set<String> = emptySet(),
    val isLocked: Boolean = false,
    val isHidden: Boolean = false,
    val isCollapsed: Boolean = false
)

/**
 * Temas visuales para el fondo del tapete.
 */
@Serializable
enum class PlaymatTheme {
    FELT_GREEN,
    FELT_RED,
    RUSTIC_WOOD,
    PARCHMENT_LEATHER,
    DARK_MINIMAL
}

/**
 * Presets atmosféricos de escenas y mapas para el tapete.
 */
@Serializable
enum class PlaymatAtmosphericPreset {
    NONE,
    DUNGEON_STONE,
    MEDIEVAL_TAVERN,
    MYSTIC_FOREST,
    PARCHMENT_MAP
}

/**
 * Tipo o forma geométrica de la cuadrícula táctica.
 */
@Serializable
enum class PlaymatGridType {
    NONE,
    SQUARE,
    HEXAGONAL
}

/**
 * Estilo visual de la cuadrícula sobre la mesa.
 */
@Serializable
enum class PlaymatGridStyle {
    LINES,
    DOTS
}

/**
 * Moldes y plantillas temáticas con zonas magnéticas preconfiguradas.
 */
@Serializable
enum class PlaymatTemplateType {
    FREEFORM,
    DECK_OF_WORLDS_MICROSETTING,
    STORY_ENGINE_PREMISE,
    TAROT_THREE_CARDS,
    ORACLE_CROSS
}

/**
 * Posición, rotación y estado de una carta sobre el tapete.
 */
@Serializable
data class PlaymatCardPlacement(
    val cardId: Long,
    val x: Float,
    val y: Float,
    val rotationDegrees: Int = 0, // 0, 90, 180, 270
    val zIndex: Int = 0,
    val isFaceUp: Boolean = true,
    val isPinned: Boolean = false,
    val clusterId: String? = null,
    val slotTag: String? = null, // Ej: "REGION", "LANDMARK", "ORIGIN", etc.
    val revealStage: Int = 1,
    val generatorOrigin: PlaymatGeneratorOrigin? = null
)

/**
 * Nota adhesiva colocada sobre el tapete.
 */
@Serializable
data class PlaymatStickyNote(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val colorHex: String = "#FFF59D", // Amarillo pastel
    val x: Float,
    val y: Float,
    val rotationDegrees: Float = 0f,
    val groupId: String? = null
)

/**
 * Ficha de estado o tensión arrastrable (herido, miedo, +1 tensión...). [count] es un contador rápido;
 * las fichas con [countsAsTension] suman al medidor global de tensión de la mesa.
 */
@Serializable
data class PlaymatStatusChip(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val emoji: String,
    val colorHex: String,
    val count: Int = 1,
    val x: Float,
    val y: Float,
    val countsAsTension: Boolean = false
)

/** Plantillas rápidas de fichas de estado. */
val PLAYMAT_STATUS_PRESETS: List<PlaymatStatusChip> = listOf(
    PlaymatStatusChip(label = "Herido", emoji = "🩸", colorHex = "#E57373", x = 0f, y = 0f),
    PlaymatStatusChip(label = "Miedo", emoji = "😱", colorHex = "#BA68C8", x = 0f, y = 0f),
    PlaymatStatusChip(label = "Aturdido", emoji = "💫", colorHex = "#FFD54F", x = 0f, y = 0f),
    PlaymatStatusChip(label = "Envenenado", emoji = "☠️", colorHex = "#81C784", x = 0f, y = 0f),
    PlaymatStatusChip(label = "Oculto", emoji = "👁️", colorHex = "#90A4AE", x = 0f, y = 0f),
    PlaymatStatusChip(label = "Tensión", emoji = "⚡", colorHex = "#FF8A65", x = 0f, y = 0f, countsAsTension = true)
)

/**
 * Ficha que representa una tirada de tabla aleatoria sobre el tapete.
 */
@Serializable
data class PlaymatTableChip(
    val id: String = UUID.randomUUID().toString(),
    val tableId: Long,
    val tableName: String,
    val rollResultText: String,
    val x: Float,
    val y: Float,
    val groupId: String? = null,
    val generatorOrigin: PlaymatGeneratorOrigin? = null
)

/**
 * Posición espacial 2D de un mazo físico y su pila de descarte asociada en el tapete.
 */
@Serializable
data class PlaymatDeckPlacement(
    val stackId: Long,
    val x: Float,
    val y: Float,
    val discardX: Float? = null,
    val discardY: Float? = null,
    val isLocked: Boolean = false,
    val groupId: String? = null,
    val discardGroupId: String? = null,
    /** Whether this session deck and its discard pile are drawn on this playmat surface. */
    val isVisibleOnPlaymat: Boolean = true
)

/**
 * Tipo o facción del token en el tapete.
 */
@Serializable
enum class PlaymatTokenType {
    ALLY,
    NEUTRAL,
    ENEMY
}

/**
 * Posición espacial 2D, estadísticas y apariencia de un token de personaje (PJ/PNJ) sobre el tapete.
 */
@Serializable
data class PlaymatTokenPlacement(
    val id: String = UUID.randomUUID().toString(),
    val npcId: Long? = null,
    val name: String,
    val imagePath: String? = null,
    val x: Float,
    val y: Float,
    val currentHp: Int = 10,
    val maxHp: Int = 10,
    val tokenType: PlaymatTokenType = PlaymatTokenType.ALLY,
    val ringColorHex: String = "#4CAF50",
    val notes: String = "",
    val groupId: String? = null
)

/**
 * Reloj de progreso interactivo (estilo Blades in the Dark / PBTA / TTRPG).
 * Permite seguir tensión, sigilo, cuenta regresiva o proyectos en 4, 6 u 8 segmentos.
 */
@Serializable
data class PlaymatClockPlacement(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Reloj de Tensión",
    val totalSegments: Int = 4, // 4, 6 u 8
    val filledSegments: Int = 0,
    val x: Float,
    val y: Float,
    val colorHex: String = "#E53935",
    val groupId: String? = null
)

/**
 * Conexión o hilo narrativo entre elementos del tapete (cartas y/o tokens de personajes).
 */
@Serializable
data class PlaymatConnection(
    val id: String = UUID.randomUUID().toString(),
    val fromCardId: Long = 0L,
    val toCardId: Long = 0L,
    val fromEndpointId: String = "",
    val toEndpointId: String = "",
    val label: String = "",
    val colorHex: String = "#E53935", // Rojo investigación por defecto
    val isBidirectional: Boolean = false
) {
    val effectiveFromId: String
        get() = fromEndpointId.ifBlank { if (fromCardId != 0L) "card_$fromCardId" else "" }

    val effectiveToId: String
        get() = toEndpointId.ifBlank { if (toCardId != 0L) "card_$toCardId" else "" }
}

