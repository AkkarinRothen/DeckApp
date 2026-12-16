package com.deckapp.feature.draw.delegates

import com.deckapp.core.model.*
import com.deckapp.core.domain.usecase.PlaymatZoneRulesUseCase
import com.deckapp.feature.draw.SessionUiState
import com.deckapp.feature.draw.components.playmat.planPlaymatArrangement
import com.deckapp.feature.draw.model.state.PlaymatArrangement
import com.deckapp.feature.draw.model.state.PlaymatArrangementRequest
import com.deckapp.feature.draw.model.state.PlaymatArrangementPlan
import com.deckapp.feature.draw.model.state.PlaymatSelectionAction
import com.deckapp.feature.draw.model.state.PlaymatUiState
import com.deckapp.feature.draw.model.state.PlaymatTurnRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Delegado encargado de la gestión espacial del Tapete de Cartas (Playmat).
 * Controla superficies 2D, colocación, arrastre, rotación, volteo,
 * notas adhesivas y moldes temáticos.
 */
class PlaymatDelegate(
    private val sessionId: Long,
    private val _uiState: MutableStateFlow<SessionUiState>,
    private val scope: CoroutineScope,
    private val updateBoardMemory: ((BoardSessionMemory) -> BoardSessionMemory) -> Unit,
    private val deckDelegate: SessionDeckDelegate,
    private val onLogTokenHp: ((tokenName: String, delta: Int, newHp: Int, maxHp: Int) -> Unit)? = null,
    private val onLogClockProgress: ((title: String, current: Int, max: Int) -> Unit)? = null,
    private val onLogCardAction: ((cardTitle: String, action: String) -> Unit)? = null,
    private val globalFavoriteDeckIds: (() -> Set<Long>)? = null,
    private val onGlobalDeckFavoriteChanged: ((Long, Boolean) -> Unit)? = null,
    private val rollGeneratorTable: (suspend (Long) -> TableRollResult)? = null
) {
    private val playmatUndoHistory = ArrayDeque<PlaymatSurface>()
    private val playmatRedoHistory = ArrayDeque<PlaymatSurface>()
    private val recoveryMutex = Mutex()

    fun recoveryPoints(): List<PlaymatRecoveryPoint> = _uiState.value.boardMemory.playmatRecoveryPoints

    private suspend fun saveRecoveryPoint(label: String) {
        val cards = deckDelegate.capturePlaymatCards()
        val memory = _uiState.value.boardMemory
        val point = PlaymatRecoveryPoint(label = label, surfaces = memory.playmatSurfaces,
            cardStates = cards, activeSurfaceId = memory.activePlaymatSurfaceId)
        updateBoardMemory { it.copy(playmatRecoveryPoints = (listOf(point) + it.playmatRecoveryPoints).take(8)) }
    }

    fun createRecoveryPoint() = recoverable("Punto guardado", clearSpatialHistory = false) {
        _uiState.update { it.copy(snackbarMessage = "Punto de recuperación guardado") }
    }

    private fun recoverable(label: String, clearSpatialHistory: Boolean = true, operation: suspend () -> Unit) {
        if (_uiState.value.playmat.isPreparingTurn) return
        updatePlaymatState { it.copy(isPreparingTurn = true) }
        scope.launch { recoveryMutex.withLock {
            try {
                saveRecoveryPoint(label)
                operation()
                if (clearSpatialHistory) { playmatUndoHistory.clear(); playmatRedoHistory.clear() }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { _uiState.update { it.copy(snackbarMessage = "No se pudo completar la acción. Revisá Recuperar mesa.") } }
            finally { updatePlaymatState { it.copy(isPreparingTurn = false) } }
        } }
    }

    fun restoreRecoveryPoint(id: String) {
        val point = recoveryPoints().firstOrNull { it.id == id } ?: return
        recoverable("Antes de recuperar ${point.label}") {
            deckDelegate.restorePlaymatCards(point.cardStates)
            updateBoardMemory { it.copy(playmatSurfaces = point.surfaces, activePlaymatSurfaceId = point.activeSurfaceId) }
            selectCard(null)
            _uiState.update { it.copy(snackbarMessage = "Mesa recuperada · ${point.label}") }
        }
    }


    /**
     * Helper para mutaciones atómicas del sub-estado [PlaymatUiState].
     */
    fun updatePlaymatState(transform: (PlaymatUiState) -> PlaymatUiState) {
        _uiState.update { it.copy(playmat = transform(it.playmat)) }
    }

    /**
     * Asegura que exista al menos una superficie de tapete activa.
     */
    fun ensureInitialSurface(): PlaymatSurface {
        val memory = _uiState.value.boardMemory
        var surface = if (memory.playmatSurfaces.isNotEmpty()) {
            val activeId = memory.activePlaymatSurfaceId ?: memory.playmatSurfaces.first().id
            memory.playmatSurfaces.find { it.id == activeId } ?: memory.playmatSurfaces.first()
        } else {
            val defaultSurface = PlaymatSurface(
                id = "surface_default_$sessionId",
                name = "Mesa Principal",
                backgroundTheme = PlaymatTheme.FELT_GREEN,
                template = PlaymatTemplateType.FREEFORM,
                cameraX = 0f,
                cameraY = 0f,
                cameraZoom = 1f
            )
            updateBoardMemory {
                it.copy(
                    playmatSurfaces = listOf(defaultSurface),
                    activePlaymatSurfaceId = defaultSurface.id
                )
            }
            defaultSurface
        }
        val migrated = surface.copy(zones = surface.zones.map { zone ->
            if (zone.moveContentsWithZone && zone.memberIds.isEmpty()) {
                zone.copy(memberIds = collectZoneMembers(surface, zone))
            } else zone
        })
        if (migrated.zones != surface.zones) {
            updateBoardMemory { latest ->
                latest.copy(playmatSurfaces = latest.playmatSurfaces.map { current ->
                    if (current.id == migrated.id) current.copy(zones = migrated.zones) else current
                })
            }
            surface = migrated
        }
        globalFavoriteDeckIds?.invoke()?.let { ids ->
            syncFavoriteDecks(ids)
            surface = surface.copy(favoriteDeckIds = ids)
        }
        ensureDecksPlaced()
        return surface
    }

    fun selectCard(cardId: Long?) {
        updatePlaymatState { it.copy(selectedCardId = cardId) }
    }

    fun toggleHandTray() {
        updatePlaymatState { it.copy(showHandTray = !it.showHandTray) }
    }

    fun setHandTrayVisible(visible: Boolean) {
        updatePlaymatState { it.copy(showHandTray = visible) }
    }

    fun createPlaymatGroup(name: String, memberIds: Set<String>) {
        val cleanName = name.trim().ifBlank { "Nuevo grupo" }
        if (memberIds.isEmpty()) return
        val group = PlaymatElementGroup(name = cleanName, memberIds = memberIds)
        updateCurrentActiveSurface { surface ->
            val existingIds = surface.groups.map { it.id }.toSet()
            val validMembers = memberIds.filterTo(mutableSetOf()) { member ->
                when {
                    member.startsWith("card:") -> surface.cards.any { it.cardId == member.removePrefix("card:").toLongOrNull() }
                    member.startsWith("note:") -> surface.stickyNotes.any { it.id == member.removePrefix("note:") }
                    member.startsWith("chip:") -> surface.tableChips.any { it.id == member.removePrefix("chip:") }
                    member.startsWith("deck:") || member.startsWith("discard:") -> surface.decks.any { it.stackId == member.substringAfter(':').toLongOrNull() }
                    member.startsWith("token:") -> surface.tokens.any { it.id == member.removePrefix("token:") }
                    member.startsWith("clock:") -> surface.clocks.any { it.id == member.removePrefix("clock:") }
                    else -> false
                }
            }
            if (validMembers.isEmpty()) return@updateCurrentActiveSurface surface
            val groupId = if (group.id in existingIds) UUID.randomUUID().toString() else group.id
            val nextGroup = group.copy(id = groupId, memberIds = validMembers)
            fun assign(id: String, current: String?) = if (id in validMembers) groupId else current?.takeIf { old ->
                surface.groups.none { it.id == old && id in it.memberIds }
            }
            surface.copy(
                groups = surface.groups.map { old -> old.copy(memberIds = old.memberIds - validMembers) }.filter { it.memberIds.isNotEmpty() } + nextGroup,
                cards = surface.cards.map { it.copy(clusterId = assign("card:${it.cardId}", it.clusterId)) },
                stickyNotes = surface.stickyNotes.map { it.copy(groupId = assign("note:${it.id}", it.groupId)) },
                tableChips = surface.tableChips.map { it.copy(groupId = assign("chip:${it.id}", it.groupId)) },
                decks = surface.decks.map { it.copy(groupId = assign("deck:${it.stackId}", it.groupId)) }
            ).let { updated ->
                updated.copy(
                    decks = updated.decks.map { placement ->
                        placement.copy(discardGroupId = assign("discard:${placement.stackId}", placement.discardGroupId))
                    },
                    tokens = updated.tokens.map { it.copy(groupId = assign("token:${it.id}", it.groupId)) },
                    clocks = updated.clocks.map { it.copy(groupId = assign("clock:${it.id}", it.groupId)) }
                )
            }
        }
    }

    fun createPlaymatPile(name: String, cardIds: Set<Long>) {
        val currentSurface = _uiState.value.activePlaymatSurface
        val lockedGroups = currentSurface.groups.filter { it.isLocked }.mapTo(hashSetOf()) { it.id }
        val movableCardIds = cardIds.filterTo(linkedSetOf()) { cardId ->
            currentSurface.cards.firstOrNull { it.cardId == cardId }
                ?.let { !it.isPinned && it.clusterId !in lockedGroups } == true
        }
        if (movableCardIds.size < 2) return
        val cleanName = name.trim().ifBlank { "Pila de cartas" }
        val members = movableCardIds.mapTo(linkedSetOf()) { "card:$it" }
        createPlaymatGroup(cleanName, members)
        updateCurrentActiveSurface { surface ->
            surface.copy(groups = surface.groups.map { group ->
                if (group.name == cleanName && group.memberIds == members) group.copy(isCollapsed = true) else group
            })
        }
    }

    fun togglePlaymatGroupCollapsed(groupId: String) {
        updateCurrentActiveSurface { surface ->
            surface.copy(groups = surface.groups.map { group ->
                if (group.id == groupId) group.copy(isCollapsed = !group.isCollapsed) else group
            })
        }
    }

    fun setPlaymatPreparationMode(enabled: Boolean) {
        updateCurrentActiveSurface { it.copy(isPreparationMode = enabled) }
    }

    fun saveCameraBookmark(name: String, worldCenterX: Float, worldCenterY: Float, zoom: Float) {
        val cleanName = name.trim().ifBlank { "Vista ${_uiState.value.activePlaymatSurface.cameraBookmarks.size + 1}" }
        updateCurrentActiveSurface { surface ->
            val bookmark = PlaymatCameraBookmark(
                name = cleanName,
                worldCenterX = worldCenterX,
                worldCenterY = worldCenterY,
                zoom = zoom.coerceIn(0.4f, 2.5f)
            )
            surface.copy(cameraBookmarks = surface.cameraBookmarks + bookmark)
        }
    }

    fun deleteCameraBookmark(bookmarkId: String) {
        updateCurrentActiveSurface { surface ->
            surface.copy(cameraBookmarks = surface.cameraBookmarks.filterNot { it.id == bookmarkId })
        }
    }

    fun createPlaymatZone(name: String, x: Float, y: Float) {
        val cleanName = name.trim().ifBlank { "Nueva zona" }
        updateCurrentActiveSurfaceWithHistory { surface ->
            surface.copy(zones = surface.zones + PlaymatZone(name = cleanName, x = x, y = y, moveContentsWithZone = true))
        }
    }

    fun createPlaymatZoneFromMembers(name: String, memberIds: Set<String>) {
        if (memberIds.isEmpty()) return
        val cleanName = name.trim().ifBlank { "En juego" }
        updateCurrentActiveSurfaceWithHistory { surface ->
            val bounds = buildList {
                surface.cards.filter { "card:${it.cardId}" in memberIds }.forEach { add(it.x to it.y to (120f to 180f)) }
                surface.stickyNotes.filter { "note:${it.id}" in memberIds }.forEach { add(it.x to it.y to (120f to 100f)) }
                surface.tableChips.filter { "chip:${it.id}" in memberIds }.forEach { add(it.x to it.y to (180f to 48f)) }
                surface.tokens.filter { "token:${it.id}" in memberIds }.forEach { add(it.x to it.y to (64f to 82f)) }
                surface.clocks.filter { "clock:${it.id}" in memberIds }.forEach { add(it.x to it.y to (76f to 100f)) }
                surface.decks.forEach { deck ->
                    if ("deck:${deck.stackId}" in memberIds) add(deck.x to deck.y to (120f to 180f))
                    if ("discard:${deck.stackId}" in memberIds) add((deck.discardX ?: deck.x + 150f) to (deck.discardY ?: deck.y) to (120f to 180f))
                }
            }
            if (bounds.isEmpty()) return@updateCurrentActiveSurfaceWithHistory surface
            val minX = bounds.minOf { it.first.first } - 56f
            val minY = bounds.minOf { it.first.second } - 56f
            val maxX = bounds.maxOf { it.first.first + it.second.first } + 56f
            val maxY = bounds.maxOf { it.first.second + it.second.second } + 56f
            val zone = PlaymatZone(
                name = cleanName,
                x = minX,
                y = minY,
                width = (maxX - minX).coerceAtLeast(520f),
                height = (maxY - minY).coerceAtLeast(340f),
                moveContentsWithZone = true
            )
            surface.copy(zones = surface.zones + zone)
        }
    }

    fun renamePlaymatZone(zoneId: String, name: String) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        updateCurrentActiveSurfaceWithHistory { surface ->
            surface.copy(zones = surface.zones.map { if (it.id == zoneId) it.copy(name = cleanName) else it })
        }
    }

    fun movePlaymatZone(zoneId: String, x: Float, y: Float) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val zone = surface.zones.firstOrNull { it.id == zoneId } ?: return@updateCurrentActiveSurfaceWithHistory surface
            if (zone.isLocked) return@updateCurrentActiveSurfaceWithHistory surface
            val dx = x - zone.x
            val dy = y - zone.y
            val memberIds = zone.memberIds.ifEmpty {
                if (zone.moveContentsWithZone) collectZoneMembers(surface, zone) else emptySet()
            }
            val lockedGroups = surface.groups.filter { it.isLocked }.mapTo(hashSetOf()) { it.id }
            val moved = surface.copy(
                zones = surface.zones.map { if (it.id == zoneId) it.copy(x = x, y = y, memberIds = memberIds) else it },
                cards = if (zone.moveContentsWithZone) surface.cards.map { item ->
                    if ("card:${item.cardId}" in memberIds && !item.isPinned && item.clusterId !in lockedGroups) item.copy(x = item.x + dx, y = item.y + dy) else item
                } else surface.cards,
                stickyNotes = if (zone.moveContentsWithZone) surface.stickyNotes.map { item ->
                    if ("note:${item.id}" in memberIds && item.groupId !in lockedGroups) item.copy(x = item.x + dx, y = item.y + dy) else item
                } else surface.stickyNotes,
                tableChips = if (zone.moveContentsWithZone) surface.tableChips.map { item ->
                    if ("chip:${item.id}" in memberIds && item.groupId !in lockedGroups) item.copy(x = item.x + dx, y = item.y + dy) else item
                } else surface.tableChips,
                tokens = if (zone.moveContentsWithZone) surface.tokens.map { item ->
                    if ("token:${item.id}" in memberIds && item.groupId !in lockedGroups) item.copy(x = item.x + dx, y = item.y + dy) else item
                } else surface.tokens,
                clocks = if (zone.moveContentsWithZone) surface.clocks.map { item ->
                    if ("clock:${item.id}" in memberIds && item.groupId !in lockedGroups) item.copy(x = item.x + dx, y = item.y + dy) else item
                } else surface.clocks,
                decks = if (zone.moveContentsWithZone) surface.decks.map { deck ->
                    val moveDeck = "deck:${deck.stackId}" in memberIds && !deck.isLocked && deck.groupId !in lockedGroups
                    val discardX = deck.discardX ?: deck.x + 150f
                    val discardY = deck.discardY ?: deck.y
                    val moveDiscard = "discard:${deck.stackId}" in memberIds && deck.discardGroupId !in lockedGroups
                    deck.copy(
                        x = if (moveDeck) deck.x + dx else deck.x,
                        y = if (moveDeck) deck.y + dy else deck.y,
                        discardX = if (moveDiscard) discardX + dx else deck.discardX,
                        discardY = if (moveDiscard) discardY + dy else deck.discardY
                    )
                } else surface.decks
            )
            moved
        }
    }

    private fun collectZoneMembers(surface: PlaymatSurface, zone: PlaymatZone): Set<String> {
        fun belongs(x: Float, y: Float) = surface.zones.asReversed().firstOrNull { candidate ->
            x >= candidate.x && x <= candidate.x + candidate.width && y >= candidate.y && y <= candidate.y + candidate.height
        }?.id == zone.id
        return buildSet {
            surface.cards.filter { belongs(it.x + 60f, it.y + 90f) }.forEach { add("card:${it.cardId}") }
            surface.stickyNotes.filter { belongs(it.x + 60f, it.y + 50f) }.forEach { add("note:${it.id}") }
            surface.tableChips.filter { belongs(it.x + 60f, it.y + 30f) }.forEach { add("chip:${it.id}") }
            surface.tokens.filter { belongs(it.x + 32f, it.y + 32f) }.forEach { add("token:${it.id}") }
            surface.clocks.filter { belongs(it.x + 40f, it.y + 40f) }.forEach { add("clock:${it.id}") }
            surface.decks.forEach { deck ->
                if (belongs(deck.x + 60f, deck.y + 90f)) add("deck:${deck.stackId}")
                if (belongs((deck.discardX ?: deck.x + 150f) + 60f, (deck.discardY ?: deck.y) + 90f)) add("discard:${deck.stackId}")
            }
        }
    }

    fun resizePlaymatZone(zoneId: String, width: Float, height: Float) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            surface.copy(zones = surface.zones.map { zone ->
                if (zone.id == zoneId && !zone.isLocked) zone.copy(width = width.coerceAtLeast(220f), height = height.coerceAtLeast(160f)) else zone
            })
        }
    }

    fun togglePlaymatZoneLock(zoneId: String) {
        updateCurrentActiveSurfaceWithHistory { surface -> surface.copy(zones = surface.zones.map { if (it.id == zoneId) it.copy(isLocked = !it.isLocked) else it }) }
    }

    fun setPlaymatZoneColor(zoneId: String, colorHex: String) {
        updateCurrentActiveSurfaceWithHistory { surface -> surface.copy(zones = surface.zones.map { if (it.id == zoneId) it.copy(colorHex = colorHex) else it }) }
    }

    fun setPlaymatZoneMoveContents(zoneId: String, moveContents: Boolean) {
        updateCurrentActiveSurfaceWithHistory { surface -> surface.copy(zones = surface.zones.map { if (it.id == zoneId) it.copy(moveContentsWithZone = moveContents) else it }) }
    }

    fun deletePlaymatZone(zoneId: String) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            surface.copy(zones = surface.zones.filterNot { it.id == zoneId },
                defaultDestinationZoneId = surface.defaultDestinationZoneId?.takeUnless { it == zoneId })
        }
    }


    fun generatorDecks(): Map<Long, String> = _uiState.value.deckRefs.associate { it.stackId to (_uiState.value.deckNames[it.stackId] ?: "Mazo") }
    fun generatorTables(): Map<Long, String> = _uiState.value.allTables.associate { it.id to it.name }
    fun automationBusy(): Boolean = _uiState.value.playmat.isPreparingTurn

    fun setZoneRules(zoneId: String, rules: PlaymatZoneRules) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val count = surface.cards.count { PlaymatZoneRulesUseCase.zoneFor(surface, it)?.id == zoneId }
            val capacity = rules.cardCapacity
            if (capacity != null && capacity < maxOf(1, count)) {
                _uiState.update { it.copy(snackbarMessage = "La capacidad debe permitir las $count cartas actuales") }
                return@updateCurrentActiveSurfaceWithHistory surface
            }
            surface.copy(zones = surface.zones.map { if (it.id == zoneId && !it.isLocked) it.copy(rules = rules) else it })
        }
    }

    fun revealZone(zoneId: String, wholeStage: Boolean) {
        updateCurrentActiveSurfaceWithHistory { PlaymatZoneRulesUseCase.reveal(it, zoneId, wholeStage) }
    }

    fun prepareZoneReveal(zoneId: String, cardIds: Set<Long>, stage: Int) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val zone = surface.zones.firstOrNull { it.id == zoneId } ?: return@updateCurrentActiveSurfaceWithHistory surface
            if (zone.isLocked) return@updateCurrentActiveSurfaceWithHistory surface
            surface.copy(cards = surface.cards.map { card ->
                if ((cardIds.isEmpty() || card.cardId in cardIds) && PlaymatZoneRulesUseCase.zoneFor(surface, card)?.id == zoneId &&
                    !card.isPinned && surface.groups.none { it.id == card.clusterId && it.isLocked })
                    card.copy(isFaceUp = false, revealStage = stage.coerceIn(1, 99)) else card
            })
        }
    }

    fun saveGenerator(recipe: PlaymatGeneratorRecipe) {
        if (recipe.name.isBlank() || recipe.steps.isEmpty() || recipe.steps.size > 20 || recipe.steps.any { it.resourceId <= 0 }) return
        updateCurrentActiveSurface { surface -> surface.copy(generators = surface.generators.filterNot { it.id == recipe.id } +
            recipe.copy(name = recipe.name.trim(), steps = recipe.steps.map { it.copy(revealStage = it.revealStage.coerceIn(1, 99)) })) }
    }

    fun deleteGenerator(id: String) {
        updateCurrentActiveSurface { it.copy(generators = it.generators.filterNot { recipe -> recipe.id == id }) }
    }

    fun runGenerator(id: String, centerX: Float, centerY: Float) {
        if (automationBusy()) return
        val surface = _uiState.value.activePlaymatSurface
        val recipe = surface.generators.firstOrNull { it.id == id } ?: return
        val zone = recipe.destinationZoneId?.let { zoneId -> surface.zones.firstOrNull { it.id == zoneId } }
        val missing = recipe.steps.any { step -> when (step.type) {
            PlaymatGeneratorStepType.DRAW_CARD -> step.resourceId !in generatorDecks()
            PlaymatGeneratorStepType.ROLL_TABLE -> step.resourceId !in generatorTables() || rollGeneratorTable == null
        } }
        if (missing || (recipe.destinationZoneId != null && zone == null)) {
            _uiState.update { it.copy(snackbarMessage = "Revisá la receta: falta un recurso o el área de destino") }; return
        }
        val needed = recipe.steps.count { it.type == PlaymatGeneratorStepType.DRAW_CARD }
        if (zone != null && zone.rules.cardCapacity?.let { capacity ->
                surface.cards.count { PlaymatZoneRulesUseCase.zoneFor(surface, it)?.id == zone.id } + needed > capacity } == true) {
            _uiState.update { it.copy(snackbarMessage = "No hay espacio para $needed cartas en "+zone.name) }; return
        }
        recoverable("Antes de generar · "+recipe.name) {
            val runId = UUID.randomUUID().toString()
            var completed = 0
            try {
                for ((index, step) in recipe.steps.withIndex()) {
                    val current = findSurface(surface.id) ?: error("Mesa eliminada")
                    val targetZone = recipe.destinationZoneId?.let { zoneId -> current.zones.firstOrNull { it.id == zoneId } ?: error("Área eliminada") }
                    val destination = targetZone?.let { automaticDestination(current.copy(defaultDestinationZoneId = it.id), centerX, centerY) }
                    val x = destination?.first ?: (centerX + index % 3 * 200f)
                    val y = destination?.second ?: (centerY + index / 3 * 210f)
                    val sourceName = (if (step.type == PlaymatGeneratorStepType.DRAW_CARD) generatorDecks() else generatorTables())[step.resourceId] ?: error("Recurso eliminado")
                    val origin = PlaymatGeneratorOrigin(runId, recipe.id, recipe.name, index + 1, step.label, step.resourceId, sourceName)
                    when (step.type) {
                        PlaymatGeneratorStepType.DRAW_CARD -> {
                            if (targetZone?.rules?.cardCapacity?.let { cap -> current.cards.count { PlaymatZoneRulesUseCase.zoneFor(current, it)?.id == targetZone.id } >= cap } == true) error("Área llena")
                            val card = deckDelegate.drawCardForPlaymat(step.resourceId) ?: error("Mazo agotado")
                            var accepted = false
                            updateActiveSurface { latest ->
                                if (latest.id != surface.id) latest else {
                                    val placement = PlaymatCardPlacement(card.id, x, y, rotationDegrees = card.currentRotation,
                                        zIndex = (latest.cards.maxOfOrNull { it.zIndex } ?: 0) + 1,
                                        isFaceUp = !recipe.cardsFaceDown && card.isRevealed, revealStage = step.revealStage,
                                        generatorOrigin = origin, slotTag = step.label)
                                    val result = PlaymatZoneRulesUseCase.apply(latest, latest.copy(cards = latest.cards + placement))
                                    accepted = result.fullZoneName == null
                                    syncZoneMemberships(result.surface)
                                }
                            }
                            if (!accepted) { deckDelegate.returnCardForNextTurn(card.id); error("Destino no disponible") }
                        }
                        PlaymatGeneratorStepType.ROLL_TABLE -> {
                            val result = rollGeneratorTable!!.invoke(step.resourceId)
                            updateActiveSurface { latest -> if (latest.id != surface.id) latest else applyZoneRules(latest, latest.copy(
                                tableChips = latest.tableChips + PlaymatTableChip(tableId = result.tableId, tableName = result.tableName,
                                    rollResultText = result.resolvedText, generatorOrigin = origin, x = x, y = y))) }
                        }
                    }
                    completed++
                }
                _uiState.update { it.copy(snackbarMessage = recipe.name+" · $completed resultados creados") }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (failure: Exception) {
                val reason = failure.message?.takeIf { it in setOf("Mazo agotado", "Área llena", "Recurso eliminado", "Destino no disponible", "Mesa eliminada", "Área eliminada") } ?: "No se pudo completar el paso"
                _uiState.update { it.copy(snackbarMessage = "Generación detenida: $reason. $completed de "+recipe.steps.size+" pasos. Se conservan los resultados; podés recuperar el estado anterior.") }
            }
        }
    }

    private fun applyZoneRules(before: PlaymatSurface, candidate: PlaymatSurface): PlaymatSurface {
        val result = PlaymatZoneRulesUseCase.apply(before, candidate)
        result.fullZoneName?.let { name -> _uiState.update { it.copy(snackbarMessage = "Área llena: $name. La carta conserva su posición anterior.") } }
        return syncZoneMemberships(result.surface)
    }

    fun setDefaultDestination(zoneId: String?) {
        updateCurrentActiveSurface { surface ->
            surface.copy(defaultDestinationZoneId = zoneId?.takeIf { id -> surface.zones.any { it.id == id } })
        }
    }

    fun prepareNextTurn(request: PlaymatTurnRequest) {
        if (_uiState.value.playmat.isPreparingTurn) return
        val state = _uiState.value
        val surface = state.activePlaymatSurface
        if (surface.id != request.surfaceId) return
        val protected = surface.cards.filter { it.isPinned || surface.groups.any { group -> group.id == it.clusterId && group.isLocked } }.mapTo(hashSetOf()) { it.cardId }
        val returnIds = request.returnCardIds.intersect(surface.cards.mapTo(hashSetOf()) { it.cardId }) - protected
        val discardIds = request.discardCardIds.intersect(state.pile.mapTo(hashSetOf()) { it.id })
        val resultIds = request.clearResultIds.intersect(surface.tableChips.filter { chip ->
            surface.groups.none { it.id == chip.groupId && it.isLocked }
        }.mapTo(hashSetOf()) { it.id })
        val cards = (state.hand + state.pile).associateBy { it.id }
        updatePlaymatState { it.copy(isPreparingTurn = true) }
        _uiState.update { it.copy(snackbarMessage = "Preparando próximo turno…") }
        scope.launch {
            var returned = 0
            try {
                saveRecoveryPoint("Antes de preparar turno · ${returnIds.size + discardIds.size} cartas")
                for (id in returnIds + discardIds) {
                    deckDelegate.returnCardForNextTurn(id)
                    // State is committed after every successful return, even if a later return fails.
                    updateBoardMemory { memory -> memory.copy(playmatSurfaces = memory.playmatSurfaces.map { current ->
                        val remaining = current.cards.filterNot { it.cardId == id }
                        current.copy(cards = remaining, connections = current.connections.filterNot {
                            it.fromCardId == id || it.toCardId == id || it.effectiveFromId == "card_$id" || it.effectiveToId == "card_$id"
                        }, groups = current.groups.map { it.copy(memberIds = it.memberIds - "card:$id") },
                            zones = current.zones.map { it.copy(memberIds = it.memberIds - "card:$id") })
                    }) }
                    returned++
                }
                (returnIds + discardIds).mapNotNull { cards[it]?.let { card -> card.originDeckId ?: card.stackId } }.toSet().forEach { deckDelegate.shuffleForNextTurn(it) }
                updateBoardMemory { memory -> memory.copy(playmatSurfaces = memory.playmatSurfaces.map { current ->
                    if (current.id != request.surfaceId) current else current.copy(
                        tableChips = current.tableChips.filterNot { it.id in resultIds },
                        zones = current.zones.map { zone -> zone.copy(memberIds = zone.memberIds - resultIds.map { "chip:$it" }.toSet()) },
                        groups = current.groups.map { group -> group.copy(memberIds = group.memberIds - resultIds.map { "chip:$it" }.toSet()) })
                }) }
                selectCard(null)
                _uiState.update { it.copy(snackbarMessage = "Turno preparado · $returned cartas reunidas") }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) {
                _uiState.update { it.copy(snackbarMessage = "Se reunieron $returned cartas. No se pudo completar la preparación; podés revisar la mesa e intentarlo otra vez.") }
            } finally {
                // Spatial undo cannot restore card availability; avoid resurrecting stale placements.
                playmatUndoHistory.clear(); playmatRedoHistory.clear()
                updatePlaymatState { it.copy(isPreparingTurn = false) }
            }
        }
    }

    private fun automaticDestination(surface: PlaymatSurface, x: Float, y: Float): Pair<Float, Float> {
        val zone = surface.zones.firstOrNull { it.id == surface.defaultDestinationZoneId } ?: return x to y
        val columns = ((zone.width - 48f) / 150f).toInt().coerceAtLeast(1)
        val rows = ((zone.height - 48f) / 210f).toInt().coerceAtLeast(1)
        val index = zone.memberIds.size
        val slot = index % (columns * rows)
        val stackOffset = (index / (columns * rows) % 5) * 4f
        return (zone.x + 24f + slot % columns * 150f + stackOffset) to
            (zone.y + 40f + slot / columns * 210f + stackOffset)
    }

    fun setDeckFrame(frame: PlaymatDeckFrame) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val ids = surface.decks.mapTo(hashSetOf()) { it.stackId }
            surface.copy(deckFrame = frame.copy(order = frame.order.distinct().filter { it in ids },
                edges = frame.edges.filterKeys { it in ids }))
        }
    }

    fun savePlaymatLayout(name: String) {
        val cleanName = name.trim().ifBlank { "Disposición ${_uiState.value.activePlaymatSurface.savedLayouts.size + 1}" }
        updateCurrentActiveSurface { surface ->
            val positions = buildMap {
                surface.cards.forEach { put("card:${it.cardId}", PlaymatPosition(it.x, it.y)) }
                surface.stickyNotes.forEach { put("note:${it.id}", PlaymatPosition(it.x, it.y)) }
                surface.tableChips.forEach { put("chip:${it.id}", PlaymatPosition(it.x, it.y)) }
                surface.decks.forEach { deck ->
                    put("deck:${deck.stackId}", PlaymatPosition(deck.x, deck.y))
                    put("discard:${deck.stackId}", PlaymatPosition(deck.discardX ?: deck.x + 150f, deck.discardY ?: deck.y))
                }
                surface.tokens.forEach { put("token:${it.id}", PlaymatPosition(it.x, it.y)) }
                surface.clocks.forEach { put("clock:${it.id}", PlaymatPosition(it.x, it.y)) }
                surface.zones.forEach { put("zone:${it.id}", PlaymatPosition(it.x, it.y)) }
            }
            val preset = PlaymatSavedLayout(
                name = cleanName,
                positions = positions,
                deckFrame = surface.deckFrame,
                zoneMemberships = surface.zones.associate { it.id to it.memberIds }
            )
            surface.copy(savedLayouts = surface.savedLayouts + preset)
        }
    }

    fun deletePlaymatLayout(layoutId: String) {
        updateCurrentActiveSurface { surface -> surface.copy(savedLayouts = surface.savedLayouts.filterNot { it.id == layoutId }) }
    }

    fun applyPlaymatLayout(layoutId: String) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val layout = surface.savedLayouts.firstOrNull { it.id == layoutId } ?: return@updateCurrentActiveSurfaceWithHistory surface
            val lockedGroups = surface.groups.filter { it.isLocked }.mapTo(hashSetOf()) { it.id }
            fun target(id: String) = layout.positions[id]
            surface.copy(
                deckFrame = layout.deckFrame ?: surface.deckFrame,
                cards = surface.cards.map { item -> target("card:${item.cardId}")?.let { p ->
                    if (!item.isPinned && item.clusterId !in lockedGroups) item.copy(x = p.x, y = p.y) else item
                } ?: item },
                stickyNotes = surface.stickyNotes.map { item -> target("note:${item.id}")?.let { p ->
                    if (item.groupId !in lockedGroups) item.copy(x = p.x, y = p.y) else item
                } ?: item },
                tableChips = surface.tableChips.map { item -> target("chip:${item.id}")?.let { p ->
                    if (item.groupId !in lockedGroups) item.copy(x = p.x, y = p.y) else item
                } ?: item },
                decks = surface.decks.map { item ->
                    val deckPos = target("deck:${item.stackId}")
                    val discardPos = target("discard:${item.stackId}")
                    item.copy(
                        x = if (deckPos != null && !item.isLocked && item.groupId !in lockedGroups) deckPos.x else item.x,
                        y = if (deckPos != null && !item.isLocked && item.groupId !in lockedGroups) deckPos.y else item.y,
                        discardX = if (discardPos != null && item.discardGroupId !in lockedGroups) discardPos.x else item.discardX,
                        discardY = if (discardPos != null && item.discardGroupId !in lockedGroups) discardPos.y else item.discardY
                    )
                },
                tokens = surface.tokens.map { item -> target("token:${item.id}")?.let { p ->
                    if (item.groupId !in lockedGroups) item.copy(x = p.x, y = p.y) else item
                } ?: item },
                clocks = surface.clocks.map { item -> target("clock:${item.id}")?.let { p ->
                    if (item.groupId !in lockedGroups) item.copy(x = p.x, y = p.y) else item
                } ?: item },
                zones = surface.zones.map { item ->
                    val position = target("zone:${item.id}")
                    item.copy(
                        x = if (position != null && !item.isLocked) position.x else item.x,
                        y = if (position != null && !item.isLocked) position.y else item.y,
                        memberIds = layout.zoneMemberships[item.id] ?: item.memberIds
                    )
                }
            )
        }
    }

    fun renamePlaymatGroup(groupId: String, name: String) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        updateCurrentActiveSurface { surface ->
            surface.copy(groups = surface.groups.map { if (it.id == groupId) it.copy(name = cleanName) else it })
        }
    }

    fun setPlaymatGroupMembers(groupId: String, memberIds: Set<String>) {
        updateCurrentActiveSurface { surface ->
            val validMembers = memberIds.filterTo(mutableSetOf()) { member ->
                when {
                    member.startsWith("card:") -> surface.cards.any { it.cardId == member.removePrefix("card:").toLongOrNull() }
                    member.startsWith("note:") -> surface.stickyNotes.any { it.id == member.removePrefix("note:") }
                    member.startsWith("chip:") -> surface.tableChips.any { it.id == member.removePrefix("chip:") }
                    member.startsWith("deck:") || member.startsWith("discard:") -> surface.decks.any { it.stackId == member.substringAfter(':').toLongOrNull() }
                    member.startsWith("token:") -> surface.tokens.any { it.id == member.removePrefix("token:") }
                    member.startsWith("clock:") -> surface.clocks.any { it.id == member.removePrefix("clock:") }
                    else -> false
                }
            }
            fun groupFor(id: String, existing: String?) = when {
                id in validMembers -> groupId
                existing == groupId -> null
                else -> existing
            }
            surface.copy(
                groups = surface.groups.map { group ->
                    if (group.id == groupId) group.copy(memberIds = validMembers)
                    else group.copy(memberIds = group.memberIds - validMembers)
                }.filter { it.id == groupId || it.memberIds.isNotEmpty() },
                cards = surface.cards.map { it.copy(clusterId = groupFor("card:${it.cardId}", it.clusterId)) },
                stickyNotes = surface.stickyNotes.map { it.copy(groupId = groupFor("note:${it.id}", it.groupId)) },
                tableChips = surface.tableChips.map { it.copy(groupId = groupFor("chip:${it.id}", it.groupId)) },
                decks = surface.decks.map { placement ->
                    placement.copy(
                        groupId = groupFor("deck:${placement.stackId}", placement.groupId),
                        discardGroupId = groupFor("discard:${placement.stackId}", placement.discardGroupId)
                    )
                },
                tokens = surface.tokens.map { it.copy(groupId = groupFor("token:${it.id}", it.groupId)) },
                clocks = surface.clocks.map { it.copy(groupId = groupFor("clock:${it.id}", it.groupId)) }
            )
        }
    }

    fun togglePlaymatGroupLock(groupId: String) {
        updateCurrentActiveSurface { surface ->
            surface.copy(groups = surface.groups.map { if (it.id == groupId) it.copy(isLocked = !it.isLocked) else it })
        }
    }

    fun togglePlaymatGroupVisibility(groupId: String) {
        updateCurrentActiveSurface { surface ->
            surface.copy(groups = surface.groups.map {
                if (it.id == groupId) it.copy(isHidden = !it.isHidden) else it
            })
        }
    }

    fun deletePlaymatGroup(groupId: String) {
        updateCurrentActiveSurface { surface ->
            surface.copy(
                groups = surface.groups.filterNot { it.id == groupId },
                cards = surface.cards.map { if (it.clusterId == groupId) it.copy(clusterId = null) else it },
                stickyNotes = surface.stickyNotes.map { if (it.groupId == groupId) it.copy(groupId = null) else it },
                tableChips = surface.tableChips.map { if (it.groupId == groupId) it.copy(groupId = null) else it },
                decks = surface.decks.map { it.copy(
                    groupId = it.groupId?.takeUnless { id -> id == groupId },
                    discardGroupId = it.discardGroupId?.takeUnless { id -> id == groupId }
                ) },
                tokens = surface.tokens.map { if (it.groupId == groupId) it.copy(groupId = null) else it },
                clocks = surface.clocks.map { if (it.groupId == groupId) it.copy(groupId = null) else it }
            )
        }
    }

    fun movePlaymatGroup(groupId: String, dx: Float, dy: Float) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val group = surface.groups.firstOrNull { it.id == groupId } ?: return@updateCurrentActiveSurfaceWithHistory surface
            if (group.isLocked) return@updateCurrentActiveSurfaceWithHistory surface
            fun member(type: String, id: Any) = "$type:$id" in group.memberIds
            surface.copy(
                cards = surface.cards.map { if (member("card", it.cardId) && !it.isPinned) it.copy(x = it.x + dx, y = it.y + dy) else it },
                stickyNotes = surface.stickyNotes.map { if (member("note", it.id)) it.copy(x = it.x + dx, y = it.y + dy) else it },
                tableChips = surface.tableChips.map { if (member("chip", it.id)) it.copy(x = it.x + dx, y = it.y + dy) else it },
                decks = surface.decks.map { placement ->
                    val moveDeck = surface.isPreparationMode && !placement.isLocked && member("deck", placement.stackId)
                    val moveDiscard = surface.isPreparationMode && member("discard", placement.stackId)
                    placement.copy(
                        x = if (moveDeck) placement.x + dx else placement.x,
                        y = if (moveDeck) placement.y + dy else placement.y,
                        discardX = if (moveDiscard) (placement.discardX ?: placement.x + 150f) + dx else placement.discardX,
                        discardY = if (moveDiscard) (placement.discardY ?: placement.y) + dy else placement.discardY
                    )
                },
                tokens = surface.tokens.map { if (member("token", it.id)) it.copy(x = it.x + dx, y = it.y + dy) else it },
                clocks = surface.clocks.map { if (member("clock", it.id)) it.copy(x = it.x + dx, y = it.y + dy) else it }
            )
        }
    }

    fun switchSurface(surfaceId: String) {
        updateBoardMemory {
            it.copy(activePlaymatSurfaceId = surfaceId)
        }
        selectCard(null)
    }

    fun createSurface(
        name: String,
        theme: PlaymatTheme = PlaymatTheme.FELT_GREEN,
        template: PlaymatTemplateType = PlaymatTemplateType.FREEFORM
    ) {
        val newSurface = PlaymatSurface(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { "Mesa ${(_uiState.value.boardMemory.playmatSurfaces.size + 1)}" },
            backgroundTheme = theme,
            template = template,
            cameraX = 0f,
            cameraY = 0f,
            cameraZoom = 1f
        )
        updateBoardMemory {
            it.copy(
                playmatSurfaces = it.playmatSurfaces + newSurface,
                activePlaymatSurfaceId = newSurface.id
            )
        }
        selectCard(null)
    }

    /** Agrega una mesa ya armada desde una plantilla y la activa; la mesa actual queda intacta. */
    fun addSurfaceFromTemplate(surface: PlaymatSurface) {
        updateBoardMemory {
            it.copy(playmatSurfaces = it.playmatSurfaces + surface, activePlaymatSurfaceId = surface.id)
        }
        selectCard(null)
        _uiState.update { it.copy(snackbarMessage = "Mesa \"${surface.name}\" creada desde la plantilla") }
    }

    fun deleteSurface(surfaceId: String) {
        val currentSurfaces = _uiState.value.boardMemory.playmatSurfaces
        if (currentSurfaces.size <= 1) return // Mantener al menos una mesa
        val remaining = currentSurfaces.filterNot { it.id == surfaceId }
        val newActiveId = if (_uiState.value.boardMemory.activePlaymatSurfaceId == surfaceId) {
            remaining.first().id
        } else {
            _uiState.value.boardMemory.activePlaymatSurfaceId
        }
        updateBoardMemory {
            it.copy(
                playmatSurfaces = remaining,
                activePlaymatSurfaceId = newActiveId
            )
        }
        selectCard(null)
    }

    fun setSurfaceTheme(surfaceId: String, theme: PlaymatTheme) {
        updateActiveSurface { surface ->
            if (surface.id == surfaceId) surface.copy(backgroundTheme = theme) else surface
        }
    }

    fun setSurfaceTemplate(surfaceId: String, template: PlaymatTemplateType) {
        updateActiveSurface { surface ->
            if (surface.id == surfaceId) surface.copy(template = template) else surface
        }
    }

    fun updateCamera(x: Float, y: Float, zoom: Float) {
        updateCurrentActiveSurface { it.copy(cameraX = x, cameraY = y, cameraZoom = zoom) }
    }

    /**
     * Coloca una carta de la mano en el tapete en las coordenadas dadas.
     */
    fun placeCardOnPlaymat(
        cardId: Long,
        x: Float,
        y: Float,
        rotationDegrees: Int = 0,
        isFaceUp: Boolean = true,
        slotTag: String? = null
    ) {
        updateCurrentActiveSurface { surface ->
            val highestZ = (surface.cards.maxOfOrNull { it.zIndex } ?: 0) + 1
            val filtered = surface.cards.filterNot { it.cardId == cardId }
            val newPlacement = PlaymatCardPlacement(
                cardId = cardId,
                x = x,
                y = y,
                rotationDegrees = rotationDegrees,
                zIndex = highestZ,
                isFaceUp = isFaceUp,
                slotTag = slotTag
            )
            surface.copy(cards = filtered + newPlacement)
        }
        selectCard(cardId)
    }

    /**
     * Coloca automáticamente una carta robada desde la guía de Story Engine en su ranura temática correspondiente.
     */
    fun placeStepCardOnPlaymat(
        tab: com.deckapp.feature.draw.model.StoryEngineGuideTab,
        stepIndex: Int,
        cardId: Long,
        rotationDegrees: Int = 0
    ) {
        ensureInitialSurface()
        val templateType = if (tab == com.deckapp.feature.draw.model.StoryEngineGuideTab.DECK_OF_WORLDS) {
            PlaymatTemplateType.DECK_OF_WORLDS_MICROSETTING
        } else {
            PlaymatTemplateType.STORY_ENGINE_PREMISE
        }

        val (slotX, slotY, slotTag) = if (tab == com.deckapp.feature.draw.model.StoryEngineGuideTab.DECK_OF_WORLDS) {
            when (stepIndex) {
                0 -> Triple(300f, 300f, "REGION")
                1 -> Triple(300f, 100f, "LANDMARK")
                2 -> Triple(160f, 300f, "NAMESAKE")
                3 -> Triple(160f, 100f, "ORIGINS")
                4 -> Triple(440f, 300f, "ATTRIBUTES")
                5 -> Triple(440f, 500f, "ADVENT")
                else -> Triple(300f, 300f, "SLOT_$stepIndex")
            }
        } else {
            when (stepIndex) {
                0 -> Triple(100f, 200f, "BOOSTER")
                1 -> Triple(240f, 200f, "BACKSTORY")
                2 -> Triple(380f, 200f, "MYSTERY")
                3 -> Triple(520f, 200f, "UNIQUE_ITEM")
                else -> Triple(100f + (stepIndex * 140f), 200f, "SLOT_$stepIndex")
            }
        }

        updateCurrentActiveSurface { surface ->
            val highestZ = (surface.cards.maxOfOrNull { it.zIndex } ?: 0) + 1
            val filtered = surface.cards.filterNot { it.cardId == cardId }
            val newPlacement = PlaymatCardPlacement(
                cardId = cardId,
                x = slotX,
                y = slotY,
                rotationDegrees = rotationDegrees,
                zIndex = highestZ,
                isFaceUp = true,
                slotTag = slotTag
            )
            surface.copy(
                template = templateType,
                cards = filtered + newPlacement
            )
        }
        selectCard(cardId)
    }

    /**
     * Mueve una carta ya presente en el tapete.
     */
    fun moveCard(cardId: Long, newX: Float, newY: Float, slotTag: String? = null) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val nextZIndex = (surface.cards.maxOfOrNull { it.zIndex } ?: 0) + 1
            val updatedCards = surface.cards.map { placement ->
                if (placement.cardId == cardId) {
                    placement.copy(
                        x = newX,
                        y = newY,
                        zIndex = nextZIndex,
                        slotTag = slotTag ?: placement.slotTag
                    )
                } else placement
            }
            surface.copy(cards = updatedCards)
        }
    }

    /** Lleva una carta al frente o al fondo del apilado visual de la mesa. */
    fun setCardLayer(cardId: Long, toFront: Boolean) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val z = com.deckapp.feature.draw.components.playmat.nextLayerZIndex(surface.cards, cardId, toFront) ?: return@updateCurrentActiveSurfaceWithHistory surface
            surface.copy(cards = surface.cards.map { if (it.cardId == cardId) it.copy(zIndex = z) else it })
        }
    }

    /**
     * Rota la carta especificada sobre el tapete (por defecto 90° en sentido horario).
     */
    fun rotateCard(cardId: Long, deltaDegrees: Int = 90) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val updatedCards = surface.cards.map { placement ->
                if (placement.cardId == cardId) {
                    placement.copy(rotationDegrees = (placement.rotationDegrees + deltaDegrees) % 360)
                } else placement
            }
            surface.copy(cards = updatedCards)
        }
    }

    /**
     * Alterna la cara visible (frente / dorso).
     */
    fun flipCard(cardId: Long) {
        var isNowFaceUp = true
        updateCurrentActiveSurfaceWithHistory { surface ->
            val updatedCards = surface.cards.map { placement ->
                if (placement.cardId == cardId) {
                    val next = !placement.isFaceUp
                    isNowFaceUp = next
                    placement.copy(isFaceUp = next)
                } else placement
            }
            surface.copy(cards = updatedCards)
        }
        val cardName = _uiState.value.hand.find { it.id == cardId }?.title ?: "Carta #$cardId"
        onLogCardAction?.invoke(cardName, if (isNowFaceUp) "Revelada boca arriba" else "Volteada boca abajo")
    }

    /**
     * Devuelve una carta colocada en el tapete a la mano privada.
     */
    private fun removeCardFromTable(cardId: Long, message: String = "Carta devuelta a la mano") {
        val cardKey = "card_$cardId"
        updateCurrentActiveSurface { surface ->
            surface.copy(
                cards = surface.cards.filterNot { it.cardId == cardId },
                groups = surface.groups.map { it.copy(memberIds = it.memberIds - "card:$cardId") },
                zones = surface.zones.map { it.copy(memberIds = it.memberIds - "card:$cardId") },
                connections = surface.connections.filterNot {
                    it.fromCardId == cardId || it.toCardId == cardId ||
                    it.effectiveFromId == cardKey || it.effectiveToId == cardKey
                }
            )
        }
        if (_uiState.value.selectedPlaymatCardId == cardId) {
            selectCard(null)
        }
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun returnCardToHand(cardId: Long) = recoverable("Devolver carta a la mano") { removeCardFromTable(cardId) }

    /**
     * Descarta una carta directamente desde el tapete.
     */
    fun discardCard(cardId: Long) {
        val cardName = _uiState.value.hand.find { it.id == cardId }?.title ?: "Carta #$cardId"
        recoverable("Descartar $cardName") {
            deckDelegate.discardForPlaymat(cardId)
            removeCardFromTable(cardId, "Carta enviada al descarte")
        }
        onLogCardAction?.invoke(cardName, "Descartada al cementerio")
    }

    /**
     * Devuelve una carta directamente al mazo desde el tapete.
     */
    fun returnCardToDeck(cardId: Long) {
        val cardName = _uiState.value.hand.find { it.id == cardId }?.title ?: "Carta #$cardId"
        recoverable("Devolver $cardName al mazo") {
            deckDelegate.returnCardForNextTurn(cardId)
            removeCardFromTable(cardId, "Carta devuelta al mazo")
        }
        onLogCardAction?.invoke(cardName, "Devuelta al mazo")
    }

    /**
     * Roba del mazo seleccionado y la ubica directamente en el tapete en las coordenadas dadas.
     */
    fun quickDrawToPlaymat(stackId: Long, x: Float, y: Float) {
        drawIntoSurface(stackId, x, y, automatic = true)
    }

    private fun drawIntoSurface(stackId: Long, x: Float, y: Float, automatic: Boolean = false,
        faceUp: Boolean = true, slotTag: String? = null) {
        if (automationBusy()) return
        val targetId = _uiState.value.activePlaymatSurface.id
        scope.launch { recoveryMutex.withLock {
            if (automationBusy()) return@withLock
            var drawn: Card? = null
            try {
                val surface = findSurface(targetId) ?: return@withLock
                val destination = if (automatic) automaticDestination(surface, x, y) else x to y
                val probe = PlaymatCardPlacement(-1, destination.first, destination.second)
                val zone = PlaymatZoneRulesUseCase.zoneFor(surface, probe)
                if (zone?.rules?.cardCapacity?.let { cap -> surface.cards.count { PlaymatZoneRulesUseCase.zoneFor(surface, it)?.id == zone.id } >= cap } == true) {
                    _uiState.update { it.copy(snackbarMessage = "Área llena: "+zone.name) }; return@withLock
                }
                val card = deckDelegate.drawCardForPlaymat(stackId) ?: return@withLock
                drawn = card
                var accepted = false
                updateActiveSurface { latest -> if (latest.id != targetId) latest else {
                    val placement = probe.copy(cardId = card.id, rotationDegrees = card.currentRotation, isFaceUp = faceUp && card.isRevealed,
                        zIndex = (latest.cards.maxOfOrNull { it.zIndex } ?: 0) + 1, slotTag = slotTag)
                    val result = PlaymatZoneRulesUseCase.apply(latest, latest.copy(cards = latest.cards.filterNot { it.cardId == card.id } + placement))
                    accepted = result.fullZoneName == null
                    syncZoneMemberships(result.surface)
                } }
                if (accepted) { drawn = null; if (_uiState.value.activePlaymatSurface.id == targetId) selectCard(card.id) }
                else {
                    deckDelegate.returnCardForNextTurn(card.id); drawn = null
                    _uiState.update { it.copy(snackbarMessage = "El destino ya no está disponible. La carta volvió al mazo.") }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) {
                drawn?.let { card -> runCatching { deckDelegate.returnCardForNextTurn(card.id) } }
                _uiState.update { it.copy(snackbarMessage = "No se pudo colocar la carta. Revisá el mazo y la mesa.") }
            }
        } }
    }

    /**
     * Añade una nota adhesiva al tapete.
     */
    fun addStickyNote(text: String, x: Float, y: Float, colorHex: String = "#FFF59D") {
        if (text.isBlank()) return
        val destination = automaticDestination(_uiState.value.activePlaymatSurface, x, y)
        val note = PlaymatStickyNote(
            id = UUID.randomUUID().toString(),
            text = text.trim(),
            colorHex = colorHex,
            x = destination.first,
            y = destination.second
        )
        updateCurrentActiveSurface { surface ->
            surface.copy(stickyNotes = surface.stickyNotes + note)
        }
    }

    fun addStatusChip(preset: PlaymatStatusChip, x: Float, y: Float) {
        val destination = automaticDestination(_uiState.value.activePlaymatSurface, x, y)
        val chip = preset.copy(id = UUID.randomUUID().toString(), count = 1, x = destination.first, y = destination.second)
        updateCurrentActiveSurface { surface -> surface.copy(statusChips = surface.statusChips + chip) }
    }

    fun moveStatusChip(chipId: String, newX: Float, newY: Float) {
        updateCurrentActiveSurface { surface ->
            surface.copy(statusChips = surface.statusChips.map { if (it.id == chipId) it.copy(x = newX, y = newY) else it })
        }
    }

    /** Suma [delta] al contador; si llega a 0 la ficha se retira. */
    fun adjustStatusChip(chipId: String, delta: Int) {
        updateCurrentActiveSurface { surface ->
            surface.copy(statusChips = surface.statusChips.mapNotNull {
                if (it.id != chipId) it else it.copy(count = (it.count + delta).coerceAtMost(99)).takeIf { c -> c.count > 0 }
            })
        }
    }

    fun deleteStatusChip(chipId: String) {
        updateCurrentActiveSurface { surface -> surface.copy(statusChips = surface.statusChips.filterNot { it.id == chipId }) }
    }

    fun moveStickyNote(noteId: String, newX: Float, newY: Float) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val updated = surface.stickyNotes.map {
                if (it.id == noteId) it.copy(x = newX, y = newY) else it
            }
            surface.copy(stickyNotes = updated)
        }
    }

    fun deleteStickyNote(noteId: String) {
        updateCurrentActiveSurface { surface ->
            surface.copy(stickyNotes = surface.stickyNotes.filterNot { it.id == noteId })
        }
    }

    /**
     * Añade una ficha de tirada de tabla al tapete.
     */
    fun addTableChip(tableId: Long, tableName: String, rollResultText: String, x: Float, y: Float) {
        val destination = automaticDestination(_uiState.value.activePlaymatSurface, x, y)
        val chip = PlaymatTableChip(
            id = UUID.randomUUID().toString(),
            tableId = tableId,
            tableName = tableName,
            rollResultText = rollResultText,
            x = destination.first,
            y = destination.second
        )
        updateCurrentActiveSurface { surface ->
            surface.copy(tableChips = surface.tableChips + chip)
        }
    }

    fun moveTableChip(chipId: String, newX: Float, newY: Float) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val updated = surface.tableChips.map {
                if (it.id == chipId) it.copy(x = newX, y = newY) else it
            }
            surface.copy(tableChips = updated)
        }
    }

    fun deleteTableChip(chipId: String) {
        updateCurrentActiveSurface { surface ->
            surface.copy(tableChips = surface.tableChips.filterNot { it.id == chipId })
        }
    }

    /**
     * Asegura que los mazos activos en sesión tengan colocación inicial en la mesa si no existen aún.
     */
    fun ensureDecksPlaced() {
        val memory = _uiState.value.boardMemory
        val surfaces = memory.playmatSurfaces
        if (surfaces.isEmpty()) return
        val activeId = memory.activePlaymatSurfaceId ?: surfaces.first().id
        val activeSurface = surfaces.find { it.id == activeId } ?: surfaces.first()
        val deckRefs = _uiState.value.deckRefs
        if (deckRefs.isEmpty()) return

        val currentPlacements = activeSurface.decks.associateBy { it.stackId }
        var changed = false
        val newPlacements = deckRefs.mapIndexed { index, ref ->
            val existing = currentPlacements[ref.stackId]
            if (existing != null) {
                existing
            } else {
                changed = true
                val (x, y) = defaultDeckGridPosition(index, deckRefs.size)
                PlaymatDeckPlacement(
                    stackId = ref.stackId,
                    x = x,
                    y = y,
                    discardX = x + 150f,
                    discardY = y
                )
            }
        }

        if (changed) {
            updateActiveSurface { surface ->
                if (surface.id == activeId) surface.copy(decks = newPlacements) else surface
            }
        }
    }

    fun moveDeck(stackId: Long, newX: Float, newY: Float) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val updated = surface.decks.map { deck ->
                if (deck.stackId == stackId && !deck.isLocked && surface.groups.none { it.id == deck.groupId && it.isLocked }) {
                    deck.copy(x = newX, y = newY)
                } else deck
            }
            surface.copy(decks = updated)
        }
    }

    fun toggleDeckPositionLock(stackId: Long) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            surface.copy(decks = surface.decks.map { if (it.stackId == stackId) it.copy(isLocked = !it.isLocked) else it })
        }
    }

    /** Explicit relocation of one piece; protected pieces keep their position. */
    fun bringPieceHere(memberId: String, centerX: Float, centerY: Float) {
        val surface = _uiState.value.activePlaymatSurface
        val group = surface.groups.firstOrNull { memberId in it.memberIds }
        val pinned = surface.cards.any { "card:${it.cardId}" == memberId && it.isPinned } ||
            surface.decks.any { "deck:${it.stackId}" == memberId && it.isLocked }
        if (pinned || group?.isLocked == true) {
            _uiState.update { it.copy(snackbarMessage = "Desbloqueá la pieza o su grupo antes de traerla.") }
            return
        }
        // Keep a group's arrangement intact when recovering one of its members.
        val members = group?.memberIds ?: setOf(memberId)
        if (surface.cards.any { "card:${it.cardId}" in members && it.isPinned } ||
            surface.decks.any { "deck:${it.stackId}" in members && it.isLocked }) {
            _uiState.update { it.copy(snackbarMessage = "El grupo contiene piezas bloqueadas. Desbloquealas antes de traerlo.") }
            return
        }
        val positions = buildMap<String, Pair<Float, Float>> {
            surface.cards.forEach { put("card:${it.cardId}", it.x to it.y) }
            surface.decks.forEach { put("deck:${it.stackId}", it.x to it.y); put("discard:${it.stackId}", (it.discardX ?: it.x + 150f) to (it.discardY ?: it.y)) }
            surface.stickyNotes.forEach { put("note:${it.id}", it.x to it.y) }
            surface.tableChips.forEach { put("chip:${it.id}", it.x to it.y) }
            surface.tokens.forEach { put("token:${it.id}", it.x to it.y) }
            surface.clocks.forEach { put("clock:${it.id}", it.x to it.y) }
        }
        val origin = positions[memberId] ?: return
        movePlaymatSelection(members, centerX - 60f - origin.first, centerY - 90f - origin.second, allowDeckMovement = true)
        surface.decks.filter { "deck:${it.stackId}" in members && !it.isVisibleOnPlaymat }.forEach { setDeckVisibleOnPlaymat(it.stackId, true) }
        group?.takeIf { it.isHidden }?.let { togglePlaymatGroupVisibility(it.id) }
        _uiState.update { it.copy(snackbarMessage = if (group != null) "Grupo traído a la pantalla · podés deshacer el movimiento" else "Pieza traída a la pantalla · podés deshacer el movimiento") }
    }

    fun arrangePlaymat(request: PlaymatArrangementRequest) {
        if (request.deckIds.isEmpty() && request.cardIds.isEmpty()) return
        updateCurrentActiveSurfaceWithHistory { surface ->
            val plan = request.previewPlan ?: planPlaymatArrangement(surface, request)
            if (plan.itemCount == 0) return@updateCurrentActiveSurfaceWithHistory surface
            val locked = surface.groups.filter { it.isLocked }.flatMap { it.memberIds }.toSet()
            val lockedGroups = surface.groups.filter { it.isLocked }.map { it.id }.toSet()
            surface.copy(
                decks = surface.decks.map { placement ->
                    if (request.preserveProtected && (placement.isLocked || placement.groupId in lockedGroups || placement.discardGroupId in lockedGroups || "deck:${placement.stackId}" in locked || "discard:${placement.stackId}" in locked)) placement
                    else plan.decks[placement.stackId]?.takeIf { placement.stackId in request.deckIds }?.let { (x, y) ->
                        placement.copy(x = x, y = y, discardX = x + 150f * request.pieceScale, discardY = y) } ?: placement
                },
                cards = surface.cards.map { placement ->
                    if (request.preserveProtected && (placement.isPinned || placement.clusterId in lockedGroups || "card:${placement.cardId}" in locked)) placement
                    else plan.cards[placement.cardId]?.takeIf { placement.cardId in request.cardIds }?.let { (x, y) -> placement.copy(x = x, y = y) } ?: placement
                }
            )
        }
    }

    fun previewPlaymatArrangement(request: PlaymatArrangementRequest): PlaymatArrangementPlan {
        val memory = _uiState.value.boardMemory
        val activeId = memory.activePlaymatSurfaceId
        val surface = memory.playmatSurfaces.firstOrNull { it.id == activeId }
            ?: memory.playmatSurfaces.firstOrNull()
            ?: return PlaymatArrangementPlan()
        return planPlaymatArrangement(surface, request)
    }

    fun movePlaymatSelection(memberIds: Set<String>, dx: Float, dy: Float, allowDeckMovement: Boolean = false) {
        if (memberIds.isEmpty() || (dx == 0f && dy == 0f)) return
        updateCurrentActiveSurfaceWithHistory { surface ->
            val lockedGroups = surface.groups.filter { it.isLocked }.mapTo(hashSetOf()) { it.id }
            surface.copy(
                cards = surface.cards.map { card ->
                    if ("card:${card.cardId}" in memberIds && !card.isPinned && card.clusterId !in lockedGroups)
                        card.copy(x = card.x + dx, y = card.y + dy)
                    else card
                },
                stickyNotes = surface.stickyNotes.map { note ->
                    if ("note:${note.id}" in memberIds && note.groupId !in lockedGroups)
                        note.copy(x = note.x + dx, y = note.y + dy)
                    else note
                },
                tableChips = surface.tableChips.map { chip ->
                    if ("chip:${chip.id}" in memberIds && chip.groupId !in lockedGroups)
                        chip.copy(x = chip.x + dx, y = chip.y + dy)
                    else chip
                },
                decks = surface.decks.map { deck ->
                    val moveDeck = (surface.isPreparationMode || allowDeckMovement) && "deck:${deck.stackId}" in memberIds && !deck.isLocked && deck.groupId !in lockedGroups
                    val moveDiscard = (surface.isPreparationMode || allowDeckMovement) && "discard:${deck.stackId}" in memberIds && deck.discardGroupId !in lockedGroups
                    deck.copy(
                        x = if (moveDeck) deck.x + dx else deck.x,
                        y = if (moveDeck) deck.y + dy else deck.y,
                        discardX = if (moveDiscard) (deck.discardX ?: deck.x + 150f) + dx else deck.discardX,
                        discardY = if (moveDiscard) (deck.discardY ?: deck.y) + dy else deck.discardY
                    )
                },
                tokens = surface.tokens.map { token ->
                    if ("token:${token.id}" in memberIds && token.groupId !in lockedGroups)
                        token.copy(x = token.x + dx, y = token.y + dy)
                    else token
                },
                clocks = surface.clocks.map { clock ->
                    if ("clock:${clock.id}" in memberIds && clock.groupId !in lockedGroups)
                        clock.copy(x = clock.x + dx, y = clock.y + dy)
                    else clock
                }
            )
        }
    }

    fun moveMembersTo(memberIds: Set<String>, centerX: Float, centerY: Float) {
        val surface = _uiState.value.activePlaymatSurface
        val locked = surface.groups.filter { it.isLocked }.mapTo(hashSetOf()) { it.id }
        val points = buildList {
            surface.cards.filter { "card:${it.cardId}" in memberIds && !it.isPinned && it.clusterId !in locked }
                .forEach { add(it.x + 60f to it.y + 90f) }
            surface.decks.forEach {
                if ("deck:${it.stackId}" in memberIds && !it.isLocked && it.groupId !in locked) add(it.x + 60f to it.y + 90f)
                if ("discard:${it.stackId}" in memberIds && it.discardGroupId !in locked) add((it.discardX ?: it.x + 150f) + 60f to (it.discardY ?: it.y) + 90f)
            }
            surface.tokens.filter { "token:${it.id}" in memberIds && it.groupId !in locked }.forEach { add(it.x + 32f to it.y + 41f) }
            surface.clocks.filter { "clock:${it.id}" in memberIds && it.groupId !in locked }.forEach { add(it.x + 38f to it.y + 50f) }
            surface.stickyNotes.filter { "note:${it.id}" in memberIds && it.groupId !in locked }.forEach { add(it.x + 50f to it.y + 50f) }
            surface.tableChips.filter { "chip:${it.id}" in memberIds && it.groupId !in locked }.forEach { add(it.x + 90f to it.y + 24f) }
        }
        if (points.isEmpty()) return
        movePlaymatSelection(memberIds, centerX - (points.minOf { it.first } + points.maxOf { it.first }) / 2f,
            centerY - (points.minOf { it.second } + points.maxOf { it.second }) / 2f, allowDeckMovement = true)
    }

    fun sendCardsTo(ids: Set<Long>, discard: Boolean) {
        val surface = _uiState.value.activePlaymatSurface
        val movable = ids.filter { id -> surface.cards.firstOrNull { it.cardId == id }?.let { card ->
            !card.isPinned && surface.groups.none { it.id == card.clusterId && it.isLocked }
        } ?: _uiState.value.hand.any { it.id == id } }
        if (movable.isEmpty()) return
        recoverable("${if (discard) "Descartar" else "Enviar a mano"} ${movable.size} cartas") {
            movable.forEach { id ->
                if (discard) deckDelegate.discardForPlaymat(id)
                removeCardFromTable(id)
            }
        }
    }

    fun transformPlaymatSelection(memberIds: Set<String>, action: PlaymatSelectionAction) {
        if (memberIds.isEmpty()) return
        updateCurrentActiveSurfaceWithHistory { surface ->
            val lockedGroups = surface.groups.filter { it.isLocked }.mapTo(hashSetOf()) { it.id }
            val movable = buildList {
                surface.cards.filter { "card:${it.cardId}" in memberIds && !it.isPinned && it.clusterId !in lockedGroups }
                    .forEach { add(SelectionNode("card:${it.cardId}", it.x, it.y, 120f, 180f)) }
                surface.stickyNotes.filter { "note:${it.id}" in memberIds && it.groupId !in lockedGroups }
                    .forEach { add(SelectionNode("note:${it.id}", it.x, it.y, 100f, 100f)) }
                surface.tableChips.filter { "chip:${it.id}" in memberIds && it.groupId !in lockedGroups }
                    .forEach { add(SelectionNode("chip:${it.id}", it.x, it.y, 180f, 48f)) }
                surface.tokens.filter { "token:${it.id}" in memberIds && it.groupId !in lockedGroups }
                    .forEach { add(SelectionNode("token:${it.id}", it.x, it.y, 64f, 82f)) }
                surface.clocks.filter { "clock:${it.id}" in memberIds && it.groupId !in lockedGroups }
                    .forEach { add(SelectionNode("clock:${it.id}", it.x, it.y, 76f, 100f)) }
                surface.decks.forEach { deck ->
                    if ("deck:${deck.stackId}" in memberIds && !deck.isLocked && deck.groupId !in lockedGroups)
                        add(SelectionNode("deck:${deck.stackId}", deck.x, deck.y, 120f, 180f))
                    val discardX = deck.discardX ?: deck.x + 150f
                    val discardY = deck.discardY ?: deck.y
                    if ("discard:${deck.stackId}" in memberIds && deck.discardGroupId !in lockedGroups)
                        add(SelectionNode("discard:${deck.stackId}", discardX, discardY, 120f, 180f))
                }
            }
            if (action == PlaymatSelectionAction.ROTATE_CARDS || action == PlaymatSelectionAction.FLIP_CARDS) {
                val cardIds = movable.filter { it.id.startsWith("card:") }.mapTo(hashSetOf()) { it.id.removePrefix("card:").toLong() }
                return@updateCurrentActiveSurfaceWithHistory surface.copy(cards = surface.cards.map { card ->
                    if (card.cardId !in cardIds) card
                    else if (action == PlaymatSelectionAction.ROTATE_CARDS) card.copy(rotationDegrees = (card.rotationDegrees + 90) % 360)
                    else card.copy(isFaceUp = !card.isFaceUp)
                })
            }
            if (movable.size < 2) return@updateCurrentActiveSurfaceWithHistory surface

            val targets = movable.associate { it.id to (it.x to it.y) }.toMutableMap()
            when (action) {
                PlaymatSelectionAction.ALIGN_LEFT -> movable.forEach { targets[it.id] = movable.minOf { n -> n.x } to it.y }
                PlaymatSelectionAction.ALIGN_CENTER_X -> {
                    val center = movable.map { it.x + it.width / 2f }.average().toFloat()
                    movable.forEach { targets[it.id] = (center - it.width / 2f) to it.y }
                }
                PlaymatSelectionAction.ALIGN_RIGHT -> {
                    val right = movable.maxOf { it.x + it.width }
                    movable.forEach { targets[it.id] = (right - it.width) to it.y }
                }
                PlaymatSelectionAction.ALIGN_TOP -> movable.forEach { targets[it.id] = it.x to movable.minOf { n -> n.y } }
                PlaymatSelectionAction.ALIGN_CENTER_Y -> {
                    val center = movable.map { it.y + it.height / 2f }.average().toFloat()
                    movable.forEach { targets[it.id] = it.x to (center - it.height / 2f) }
                }
                PlaymatSelectionAction.ALIGN_BOTTOM -> {
                    val bottom = movable.maxOf { it.y + it.height }
                    movable.forEach { targets[it.id] = it.x to (bottom - it.height) }
                }
                PlaymatSelectionAction.DISTRIBUTE_HORIZONTAL -> {
                    val sorted = movable.sortedBy { it.x }
                    if (sorted.size >= 3) sorted.forEachIndexed { index, node ->
                        targets[node.id] = (sorted.first().x + (sorted.last().x - sorted.first().x) * index / sorted.lastIndex) to node.y
                    }
                }
                PlaymatSelectionAction.DISTRIBUTE_VERTICAL -> {
                    val sorted = movable.sortedBy { it.y }
                    if (sorted.size >= 3) sorted.forEachIndexed { index, node ->
                        targets[node.id] = node.x to (sorted.first().y + (sorted.last().y - sorted.first().y) * index / sorted.lastIndex)
                    }
                }
                else -> Unit
            }
            surface.copy(
                cards = surface.cards.map { it.moveTo(targets["card:${it.cardId}"]) },
                stickyNotes = surface.stickyNotes.map { it.moveTo(targets["note:${it.id}"]) },
                tableChips = surface.tableChips.map { it.moveTo(targets["chip:${it.id}"]) },
                tokens = surface.tokens.map { it.moveTo(targets["token:${it.id}"]) },
                clocks = surface.clocks.map { it.moveTo(targets["clock:${it.id}"]) },
                decks = surface.decks.map { deck ->
                    val deckPos = targets["deck:${deck.stackId}"]
                    val discardPos = targets["discard:${deck.stackId}"]
                    deck.copy(
                        x = deckPos?.first ?: deck.x,
                        y = deckPos?.second ?: deck.y,
                        discardX = discardPos?.first ?: deck.discardX,
                        discardY = discardPos?.second ?: deck.discardY
                    )
                }
            )
        }
    }

    fun canUndoPlaymatChange(): Boolean = playmatUndoHistory.isNotEmpty()

    fun canRedoPlaymatChange(): Boolean = playmatRedoHistory.isNotEmpty()

    fun undoPlaymatChange() {
        if (playmatUndoHistory.isEmpty()) return
        val previous = playmatUndoHistory.removeLast()
        findSurface(previous.id)?.let(playmatRedoHistory::addLast)
        applySpatialSnapshot(previous)
    }

    fun redoPlaymatChange() {
        if (playmatRedoHistory.isEmpty()) return
        val next = playmatRedoHistory.removeLast()
        findSurface(next.id)?.let(playmatUndoHistory::addLast)
        applySpatialSnapshot(next)
    }

    fun moveDiscardPile(stackId: Long, newX: Float, newY: Float) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val updated = surface.decks.map { deck ->
                if (deck.stackId == stackId) {
                    deck.copy(discardX = newX, discardY = newY)
                } else deck
            }
            surface.copy(decks = updated)
        }
    }

    fun drawFromPhysicalDeck(stackId: Long, targetX: Float, targetY: Float, isFaceUp: Boolean = true, slotTag: String? = null) {
        drawIntoSurface(stackId, targetX, targetY, faceUp = isFaceUp, slotTag = slotTag)
    }

    fun reshuffleDeck(stackId: Long) {
        recoverable("Reunir descartes del mazo") {
            _uiState.value.pile.filter { (it.originDeckId ?: it.stackId) == stackId }.forEach { deckDelegate.returnCardForNextTurn(it.id) }
            deckDelegate.shuffleForNextTurn(stackId)
        }
        val deckName = _uiState.value.deckNames[stackId] ?: "Mazo"
        _uiState.update { it.copy(snackbarMessage = "Descartes de \"$deckName\" barajados de vuelta al mazo") }
    }

    fun addDeckToPlaymat(stackId: Long, x: Float, y: Float) {
        updateCurrentActiveSurface { surface ->
            val filtered = surface.decks.filterNot { it.stackId == stackId }
            val newPlacement = PlaymatDeckPlacement(
                stackId = stackId,
                x = x,
                y = y,
                discardX = x + 150f,
                discardY = y
            )
            surface.copy(decks = filtered + newPlacement)
        }
    }

    fun removeDeckFromPlaymat(stackId: Long) {
        updateCurrentActiveSurface { surface ->
            surface.copy(decks = surface.decks.filterNot { it.stackId == stackId })
        }
    }

    fun setDeckVisibleOnPlaymat(stackId: Long, visible: Boolean) {
        updateCurrentActiveSurface { surface ->
            val existing = surface.decks.firstOrNull { it.stackId == stackId }
            if (existing != null) {
                surface.copy(decks = surface.decks.map {
                    if (it.stackId == stackId) it.copy(isVisibleOnPlaymat = visible) else it
                })
            } else {
                val index = surface.decks.size
                val (x, y) = defaultDeckGridPosition(index, maxOf(_uiState.value.deckRefs.size, index + 1))
                surface.copy(decks = surface.decks + PlaymatDeckPlacement(
                    stackId = stackId,
                    x = x,
                    y = y,
                    discardX = x + 150f,
                    discardY = y,
                    isVisibleOnPlaymat = visible
                ))
            }
        }
    }

    fun setDeckFavorite(stackId: Long, favorite: Boolean) {
        onGlobalDeckFavoriteChanged?.invoke(stackId, favorite)
        updateCurrentActiveSurface { surface ->
            val favorites = if (favorite) surface.favoriteDeckIds + stackId else surface.favoriteDeckIds - stackId
            surface.copy(favoriteDeckIds = favorites)
        }
    }

    fun syncFavoriteDecks(ids: Set<Long>) {
        val surfaces = _uiState.value.boardMemory.playmatSurfaces
        if (surfaces.none { it.favoriteDeckIds != ids }) return
        updateBoardMemory { memory -> memory.copy(playmatSurfaces = memory.playmatSurfaces.map { it.copy(favoriteDeckIds = ids) }) }
    }

    // --- Tokens de Personajes (PJ / PNJ) ---

    fun addTokenToPlaymat(
        name: String,
        imagePath: String? = null,
        npcId: Long? = null,
        x: Float,
        y: Float,
        maxHp: Int = 10,
        currentHp: Int = 10,
        tokenType: PlaymatTokenType = PlaymatTokenType.ALLY,
        ringColorHex: String = "#4CAF50"
    ) {
        val token = PlaymatTokenPlacement(
            id = UUID.randomUUID().toString(),
            npcId = npcId,
            name = name.trim().ifBlank { "Personaje" },
            imagePath = imagePath,
            x = x,
            y = y,
            maxHp = maxHp,
            currentHp = currentHp,
            tokenType = tokenType,
            ringColorHex = ringColorHex
        )
        updateCurrentActiveSurface { surface ->
            surface.copy(tokens = surface.tokens + token)
        }
        _uiState.update { it.copy(snackbarMessage = "Token '${token.name}' colocado en la mesa") }
    }

    fun moveToken(tokenId: String, newX: Float, newY: Float) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val updated = surface.tokens.map { token ->
                if (token.id == tokenId) token.copy(x = newX, y = newY) else token
            }
            surface.copy(tokens = updated)
        }
    }

    fun updateTokenHp(tokenId: String, newHp: Int) {
        var tokenFound: PlaymatTokenPlacement? = null
        var oldHp = 0
        updateCurrentActiveSurface { surface ->
            val updated = surface.tokens.map { token ->
                if (token.id == tokenId) {
                    tokenFound = token
                    oldHp = token.currentHp
                    val clampedHp = newHp.coerceIn(0, token.maxHp)
                    token.copy(currentHp = clampedHp)
                } else token
            }
            surface.copy(tokens = updated)
        }
        tokenFound?.let { token ->
            val clampedHp = newHp.coerceIn(0, token.maxHp)
            val delta = clampedHp - oldHp
            if (delta != 0) {
                onLogTokenHp?.invoke(token.name, delta, clampedHp, token.maxHp)
            }
        }
    }

    fun updateTokenType(tokenId: String, newType: PlaymatTokenType) {
        val newRingColor = when (newType) {
            PlaymatTokenType.ALLY -> "#4CAF50"
            PlaymatTokenType.NEUTRAL -> "#FFB300"
            PlaymatTokenType.ENEMY -> "#E53935"
        }
        updateCurrentActiveSurface { surface ->
            val updated = surface.tokens.map { token ->
                if (token.id == tokenId) {
                    token.copy(tokenType = newType, ringColorHex = newRingColor)
                } else token
            }
            surface.copy(tokens = updated)
        }
    }

    fun removeToken(tokenId: String) {
        updateCurrentActiveSurface { surface ->
            val tokenKey = "token_$tokenId"
            surface.copy(
                tokens = surface.tokens.filterNot { it.id == tokenId },
                connections = surface.connections.filterNot {
                    it.effectiveFromId == tokenKey || it.effectiveToId == tokenKey ||
                    it.fromEndpointId == tokenKey || it.toEndpointId == tokenKey
                }
            )
        }
        _uiState.update { it.copy(snackbarMessage = "Token retirado de la mesa") }
    }

    // --- Relojes de Progreso (Progress Clocks) ---

    fun addClockToPlaymat(
        title: String,
        totalSegments: Int,
        x: Float,
        y: Float,
        colorHex: String = "#E53935"
    ) {
        val clock = PlaymatClockPlacement(
            title = title.ifBlank { "Reloj de Tensión" },
            totalSegments = totalSegments.coerceIn(4, 8),
            filledSegments = 0,
            x = x,
            y = y,
            colorHex = colorHex
        )
        updateCurrentActiveSurface { surface ->
            surface.copy(clocks = surface.clocks + clock)
        }
        _uiState.update { it.copy(snackbarMessage = "Reloj '${clock.title}' añadido") }
    }

    fun updateClockProgress(clockId: String, filledSegments: Int) {
        var clockFound: PlaymatClockPlacement? = null
        updateCurrentActiveSurface { surface ->
            val updated = surface.clocks.map { clock ->
                if (clock.id == clockId) {
                    clockFound = clock
                    val clamped = filledSegments.coerceIn(0, clock.totalSegments)
                    clock.copy(filledSegments = clamped)
                } else clock
            }
            surface.copy(clocks = updated)
        }
        clockFound?.let { clock ->
            val clamped = filledSegments.coerceIn(0, clock.totalSegments)
            if (clamped != clock.filledSegments) {
                onLogClockProgress?.invoke(clock.title, clamped, clock.totalSegments)
            }
        }
    }

    fun moveClock(clockId: String, newX: Float, newY: Float) {
        updateCurrentActiveSurfaceWithHistory { surface ->
            val updated = surface.clocks.map { clock ->
                if (clock.id == clockId) clock.copy(x = newX, y = newY) else clock
            }
            surface.copy(clocks = updated)
        }
    }

    fun removeClock(clockId: String) {
        updateCurrentActiveSurface { surface ->
            val clockKey = "clock_$clockId"
            surface.copy(
                clocks = surface.clocks.filterNot { it.id == clockId },
                connections = surface.connections.filterNot {
                    it.effectiveFromId == clockKey || it.effectiveToId == clockKey ||
                    it.fromEndpointId == clockKey || it.toEndpointId == clockKey
                }
            )
        }
        _uiState.update { it.copy(snackbarMessage = "Reloj retirado de la mesa") }
    }

    // --- Hilos Narrativos / Conexiones de Investigación ---

    fun createConnection(
        fromEndpointId: String,
        toEndpointId: String,
        label: String = "",
        colorHex: String = "#E53935"
    ) {
        if (fromEndpointId == toEndpointId || fromEndpointId.isBlank() || toEndpointId.isBlank()) return
        updateCurrentActiveSurface { surface ->
            val alreadyExists = surface.connections.any {
                (it.effectiveFromId == fromEndpointId && it.effectiveToId == toEndpointId) ||
                (it.effectiveFromId == toEndpointId && it.effectiveToId == fromEndpointId)
            }
            if (alreadyExists) return@updateCurrentActiveSurface surface

            val fromCardId = if (fromEndpointId.startsWith("card_")) {
                fromEndpointId.removePrefix("card_").toLongOrNull() ?: 0L
            } else 0L
            val toCardId = if (toEndpointId.startsWith("card_")) {
                toEndpointId.removePrefix("card_").toLongOrNull() ?: 0L
            } else 0L

            val newConnection = PlaymatConnection(
                id = UUID.randomUUID().toString(),
                fromCardId = fromCardId,
                toCardId = toCardId,
                fromEndpointId = fromEndpointId,
                toEndpointId = toEndpointId,
                label = label.trim(),
                colorHex = colorHex
            )
            surface.copy(connections = surface.connections + newConnection)
        }
        _uiState.update { it.copy(snackbarMessage = "Hilos conectados") }
    }

    fun createConnection(
        fromCardId: Long,
        toCardId: Long,
        label: String = "",
        colorHex: String = "#E53935"
    ) {
        createConnection(
            fromEndpointId = "card_$fromCardId",
            toEndpointId = "card_$toCardId",
            label = label,
            colorHex = colorHex
        )
    }

    fun updateConnection(
        connectionId: String,
        label: String,
        colorHex: String
    ) {
        updateCurrentActiveSurface { surface ->
            val updated = surface.connections.map { conn ->
                if (conn.id == connectionId) {
                    conn.copy(label = label.trim(), colorHex = colorHex)
                } else conn
            }
            surface.copy(connections = updated)
        }
    }

    fun removeConnection(connectionId: String) {
        updateCurrentActiveSurface { surface ->
            surface.copy(connections = surface.connections.filterNot { it.id == connectionId })
        }
        _uiState.update { it.copy(snackbarMessage = "Conexión eliminada") }
    }

    // --- Fondos de Escena, Battlemaps y Cuadrícula Táctica (Fase 7) ---

    fun setBackgroundMap(
        uri: String?,
        preset: PlaymatAtmosphericPreset = PlaymatAtmosphericPreset.NONE
    ) {
        updateCurrentActiveSurface { surface ->
            surface.copy(
                customImageUri = uri,
                backgroundPreset = preset
            )
        }
        val msg = if (preset != PlaymatAtmosphericPreset.NONE) "Preset atmosférico aplicado" else if (uri != null) "Battlemap cargado" else "Fondo restablecido"
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun setBackgroundTransform(
        opacity: Float? = null,
        scale: Float? = null,
        x: Float? = null,
        y: Float? = null
    ) {
        updateCurrentActiveSurface { surface ->
            surface.copy(
                backgroundOpacity = opacity?.coerceIn(0.1f, 1.0f) ?: surface.backgroundOpacity,
                backgroundScale = scale?.coerceIn(0.2f, 5.0f) ?: surface.backgroundScale,
                backgroundX = x ?: surface.backgroundX,
                backgroundY = y ?: surface.backgroundY
            )
        }
    }

    fun toggleBackgroundLock() {
        updateCurrentActiveSurface { surface ->
            surface.copy(isBackgroundLocked = !surface.isBackgroundLocked)
        }
    }

    fun setGridConfig(
        gridType: PlaymatGridType,
        gridStyle: PlaymatGridStyle = PlaymatGridStyle.LINES,
        cellSizeDp: Float = 48f,
        snapToGrid: Boolean = false
    ) {
        updateCurrentActiveSurface { surface ->
            surface.copy(
                gridType = gridType,
                gridStyle = gridStyle,
                cellSizeDp = cellSizeDp.coerceIn(24f, 128f),
                snapToGrid = snapToGrid
            )
        }
    }

    fun toggleSnapToGrid() {
        updateCurrentActiveSurface { surface ->
            surface.copy(snapToGrid = !surface.snapToGrid)
        }
    }

    /**
     * Calcula la posición con snap magnético más cercana según el tipo de cuadrícula.
     */
    fun calculateSnappedPosition(x: Float, y: Float, gridType: PlaymatGridType, cellSize: Float): Pair<Float, Float> {
        if (gridType == PlaymatGridType.NONE || cellSize <= 0f) return Pair(x, y)
        return when (gridType) {
            PlaymatGridType.SQUARE -> {
                val snappedX = (kotlin.math.round(x / cellSize)) * cellSize
                val snappedY = (kotlin.math.round(y / cellSize)) * cellSize
                Pair(snappedX, snappedY)
            }
            PlaymatGridType.HEXAGONAL -> {
                val hexWidth = cellSize * 1.5f
                val hexHeight = cellSize * kotlin.math.sqrt(3.0).toFloat()
                val col = kotlin.math.round(x / hexWidth)
                val rowOffset = if ((col.toInt() % 2) != 0) hexHeight / 2f else 0f
                val row = kotlin.math.round((y - rowOffset) / hexHeight)
                Pair(col * hexWidth, (row * hexHeight) + rowOffset)
            }
            PlaymatGridType.NONE -> Pair(x, y)
        }
    }

    // --- Helpers privados ---

    private fun updateCurrentActiveSurfaceWithHistory(transform: (PlaymatSurface) -> PlaymatSurface) {
        val memory = _uiState.value.boardMemory
        val activeId = memory.activePlaymatSurfaceId ?: memory.playmatSurfaces.firstOrNull()?.id ?: return
        val before = memory.playmatSurfaces.firstOrNull { it.id == activeId } ?: return
        val updated = applyZoneRules(before, transform(before))
        val spatiallyChanged = before.cards != updated.cards || before.decks != updated.decks ||
            before.stickyNotes != updated.stickyNotes || before.tableChips != updated.tableChips ||
            before.tokens != updated.tokens || before.clocks != updated.clocks || before.zones != updated.zones || before.deckFrame != updated.deckFrame
        if (!spatiallyChanged) return

        playmatUndoHistory.addLast(before)
        if (playmatUndoHistory.size > MAX_PLAYMAT_HISTORY) playmatUndoHistory.removeFirst()
        playmatRedoHistory.clear()
        updateBoardMemory { latest ->
            latest.copy(playmatSurfaces = latest.playmatSurfaces.map { surface ->
                if (surface.id == activeId) updated else surface
            })
        }
    }

    private fun findSurface(surfaceId: String): PlaymatSurface? =
        _uiState.value.boardMemory.playmatSurfaces.firstOrNull { it.id == surfaceId }

    private fun applySpatialSnapshot(snapshot: PlaymatSurface) {
        val cards = snapshot.cards.associateBy { it.cardId }
        val decks = snapshot.decks.associateBy { it.stackId }
        val notes = snapshot.stickyNotes.associateBy { it.id }
        val chips = snapshot.tableChips.associateBy { it.id }
        val tokens = snapshot.tokens.associateBy { it.id }
        val clocks = snapshot.clocks.associateBy { it.id }
        updateBoardMemory { memory ->
            memory.copy(playmatSurfaces = memory.playmatSurfaces.map { current ->
                if (current.id != snapshot.id) return@map current
                current.copy(
                    deckFrame = snapshot.deckFrame,
                    cards = current.cards.map { item -> cards[item.cardId]?.let { item.copy(
                        x = it.x, y = it.y, rotationDegrees = it.rotationDegrees,
                        zIndex = it.zIndex, slotTag = it.slotTag, isFaceUp = it.isFaceUp, revealStage = it.revealStage
                    ) } ?: item },
                    decks = current.decks.map { item -> decks[item.stackId]?.let { item.copy(
                        x = it.x, y = it.y, discardX = it.discardX, discardY = it.discardY, isLocked = it.isLocked
                    ) } ?: item },
                    stickyNotes = current.stickyNotes.map { item -> notes[item.id]?.let { item.copy(x = it.x, y = it.y) } ?: item },
                    tableChips = current.tableChips.map { item -> chips[item.id]?.let { item.copy(x = it.x, y = it.y) } ?: item },
                    tokens = current.tokens.map { item -> tokens[item.id]?.let { item.copy(x = it.x, y = it.y) } ?: item },
                    clocks = current.clocks.map { item -> clocks[item.id]?.let { item.copy(x = it.x, y = it.y) } ?: item },
                    zones = snapshot.zones
                )
            })
        }
    }

    companion object {
        private const val MAX_PLAYMAT_HISTORY = 50
    }

    private fun updateCurrentActiveSurface(transform: (PlaymatSurface) -> PlaymatSurface) {
        val memory = _uiState.value.boardMemory
        val activeId = memory.activePlaymatSurfaceId
            ?: memory.playmatSurfaces.firstOrNull()?.id

        if (activeId == null) {
            val defaultSurface = PlaymatSurface(
                id = "surface_default_$sessionId",
                name = "Mesa Principal",
                backgroundTheme = PlaymatTheme.FELT_GREEN,
                template = PlaymatTemplateType.FREEFORM,
                cameraX = 0f,
                cameraY = 0f,
                cameraZoom = 1f
            )
            val updated = applyZoneRules(defaultSurface, transform(defaultSurface))
            updateBoardMemory {
                it.copy(
                    playmatSurfaces = listOf(updated),
                    activePlaymatSurfaceId = updated.id
                )
            }
            return
        }

        updateActiveSurface { surface ->
            if (surface.id == activeId) applyZoneRules(surface, transform(surface)) else surface
        }
    }

    private fun syncZoneMemberships(surface: PlaymatSurface): PlaymatSurface {
        if (surface.zones.isEmpty()) return surface.copy(zones = surface.zones.map { it.copy(memberIds = emptySet()) })
        val members = buildList {
            surface.cards.forEach { add("card:${it.cardId}" to (it.x + 60f to it.y + 90f)) }
            surface.stickyNotes.forEach { add("note:${it.id}" to (it.x + 60f to it.y + 50f)) }
            surface.tableChips.forEach { add("chip:${it.id}" to (it.x + 60f to it.y + 30f)) }
            surface.tokens.forEach { add("token:${it.id}" to (it.x + 32f to it.y + 32f)) }
            surface.clocks.forEach { add("clock:${it.id}" to (it.x + 40f to it.y + 40f)) }
            surface.decks.forEach { deck ->
                add("deck:${deck.stackId}" to (deck.x + 60f to deck.y + 90f))
                add("discard:${deck.stackId}" to ((deck.discardX ?: deck.x + 150f) + 60f to (deck.discardY ?: deck.y) + 90f))
            }
        }
        val zoneMembers = surface.zones.associate { it.id to mutableSetOf<String>() }
        members.forEach { (memberId, point) ->
            val (x, y) = point
            surface.zones.asReversed().firstOrNull { zone ->
                x >= zone.x && x <= zone.x + zone.width && y >= zone.y && y <= zone.y + zone.height
            }?.let { zoneMembers[it.id]?.add(memberId) }
        }
        return surface.copy(zones = surface.zones.map { zone ->
            zone.copy(memberIds = zoneMembers[zone.id].orEmpty())
        })
    }

    private fun updateActiveSurface(transform: (PlaymatSurface) -> PlaymatSurface) {
        updateBoardMemory { memory ->
            val updatedSurfaces = memory.playmatSurfaces.map(transform)
            memory.copy(playmatSurfaces = updatedSurfaces)
        }
    }
}

private fun defaultDeckGridPosition(index: Int, total: Int): Pair<Float, Float> =
    deckGridPosition(index, total, columns = minOf(3, total.coerceAtLeast(1)), centerX = 0f, centerY = 0f)

private fun deckGridPosition(
    index: Int,
    total: Int,
    columns: Int,
    centerX: Float,
    centerY: Float
): Pair<Float, Float> {
    val safeTotal = total.coerceAtLeast(1)
    val safeColumns = columns.coerceIn(1, safeTotal)
    val rows = (safeTotal + safeColumns - 1) / safeColumns
    val horizontalStep = 310f
    val verticalStep = 230f
    val groupWidth = (safeColumns - 1) * horizontalStep + 270f
    val groupHeight = (rows - 1) * verticalStep + 180f
    val column = index % safeColumns
    val row = index / safeColumns
    return Pair(
        centerX - groupWidth / 2f + column * horizontalStep,
        centerY - groupHeight / 2f + row * verticalStep
    )
}

private fun cardGridPosition(
    index: Int,
    total: Int,
    columns: Int,
    centerX: Float,
    centerY: Float
): Pair<Float, Float> {
    val safeTotal = total.coerceAtLeast(1)
    val safeColumns = columns.coerceIn(1, safeTotal)
    val rows = (safeTotal + safeColumns - 1) / safeColumns
    val horizontalStep = 150f
    val verticalStep = 205f
    val width = (safeColumns - 1) * horizontalStep + 120f
    val height = (rows - 1) * verticalStep + 180f
    return Pair(
        centerX - width / 2f + (index % safeColumns) * horizontalStep,
        centerY - height / 2f + (index / safeColumns) * verticalStep
    )
}

private data class SelectionNode(val id: String, val x: Float, val y: Float, val width: Float, val height: Float)

private fun PlaymatCardPlacement.moveTo(position: Pair<Float, Float>?) =
    position?.let { copy(x = it.first, y = it.second) } ?: this
private fun PlaymatStickyNote.moveTo(position: Pair<Float, Float>?) =
    position?.let { copy(x = it.first, y = it.second) } ?: this
private fun PlaymatTableChip.moveTo(position: Pair<Float, Float>?) =
    position?.let { copy(x = it.first, y = it.second) } ?: this
private fun PlaymatTokenPlacement.moveTo(position: Pair<Float, Float>?) =
    position?.let { copy(x = it.first, y = it.second) } ?: this
private fun PlaymatClockPlacement.moveTo(position: Pair<Float, Float>?) =
    position?.let { copy(x = it.first, y = it.second) } ?: this
