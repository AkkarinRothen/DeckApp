package com.deckapp.feature.draw.delegates

import com.deckapp.core.domain.repository.SessionRepository
import com.deckapp.core.model.*
import com.deckapp.feature.draw.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/**
 * Delegado encargado de toda la lógica del Workspace Bento (Tableros, bloques, vistas y grupos).
 * Extraído de SessionViewModel para reducir su complejidad y aislar la manipulación de la grilla.
 */
class BoardDelegate(
    private val sessionId: Long,
    private val _uiState: MutableStateFlow<SessionUiState>,
    private val scope: CoroutineScope,
    private val sessionRepository: SessionRepository,
    private val updateBoardMemory: ((BoardSessionMemory) -> BoardSessionMemory) -> Unit
) {
    private val noteWriteMutex = Mutex()

    init {
        // Inicializar bloques por defecto si el tablero está vacío
        if (_uiState.value.fullBoardItems.isEmpty()) {
            val defaultItems = listOf(
                SessionBoardItem(
                    sessionId = sessionId,
                    type = SessionBoardItemType.NOTES,
                    position = 0,
                    size = SessionBoardItemSize.M,
                    displayMode = "compact",
                    boardView = SessionBoardView.MAIN
                ),
                SessionBoardItem(
                    sessionId = sessionId,
                    type = SessionBoardItemType.TABLE,
                    position = 1,
                    size = SessionBoardItemSize.M,
                    displayMode = "live",
                    boardView = SessionBoardView.MAIN
                ),
                SessionBoardItem(
                    sessionId = sessionId,
                    type = SessionBoardItemType.COMBAT,
                    position = 2,
                    size = SessionBoardItemSize.L,
                    displayMode = "live",
                    boardView = SessionBoardView.MAIN
                ),
                SessionBoardItem(
                    sessionId = sessionId,
                    type = SessionBoardItemType.DICE,
                    position = 3,
                    size = SessionBoardItemSize.S,
                    boardView = SessionBoardView.MAIN
                ),
                SessionBoardItem(
                    sessionId = sessionId,
                    type = SessionBoardItemType.NPCS,
                    position = 4,
                    size = SessionBoardItemSize.M,
                    boardView = SessionBoardView.MAIN
                ),
                SessionBoardItem(
                    sessionId = sessionId,
                    type = SessionBoardItemType.MAP,
                    position = 5,
                    size = SessionBoardItemSize.L,
                    displayMode = "live",
                    boardView = SessionBoardView.MAIN
                )
            ).mapIndexed { index, item -> item.copy(id = -(index + 1L)) }
            _uiState.update { state ->
                state.copy(
                    fullBoardItems = defaultItems,
                    sessionBoardItems = defaultItems.forActiveBoardView(state.activeBoardView)
                )
            }
            updateBoardMemory { it.copy(boardItems = defaultItems, boardGroups = emptyList()) }
        }
    }

    private fun commitBoardState(
        items: List<SessionBoardItem>,
        groups: List<SessionBoardGroup> = _uiState.value.boardGroups,
        undoLabel: String? = null,
        snackbar: String? = null
    ) {
        val before = _uiState.value
        val history = if (undoLabel == null) before.boardMemory.boardUndoHistory else
            (before.boardMemory.boardUndoHistory + BoardUndoSnapshot(undoLabel, before.fullBoardItems, before.boardGroups)).takeLast(20)
        updateBoardMemory {
            it.copy(boardItems = items, boardGroups = groups, boardUndoHistory = history)
        }
        _uiState.update { state ->
            state.copy(
                fullBoardItems = items,
                sessionBoardItems = items.forActiveBoardView(state.activeBoardView),
                boardGroups = groups,
                snackbarMessage = snackbar ?: state.snackbarMessage
            )
        }
    }

    fun undoBoardChange() {
        val snapshot = _uiState.value.boardMemory.boardUndoHistory.lastOrNull() ?: return
        val history = _uiState.value.boardMemory.boardUndoHistory.dropLast(1)
        updateBoardMemory { it.copy(boardItems = snapshot.items, boardGroups = snapshot.groups, boardUndoHistory = history) }
        _uiState.update { state ->
            state.copy(
                fullBoardItems = snapshot.items,
                sessionBoardItems = snapshot.items.forActiveBoardView(state.activeBoardView),
                boardGroups = snapshot.groups,
                snackbarMessage = "Se deshizo: ${snapshot.label}"
            )
        }
    }

    fun moveBoardGroup(groupId: Long, direction: Int) {
        val groups = _uiState.value.boardGroups.filter { it.boardView == currentBoardView() }.sortedBy { it.position }.toMutableList()
        val index = groups.indexOfFirst { it.id == groupId }
        if (index < 0) return
        val target = (index + direction).coerceIn(0, groups.lastIndex)
        if (target == index) return
        val item = groups.removeAt(index)
        groups.add(target, item)
        val normalized = groups.mapIndexed { position, group -> group.copy(position = position) }
        val all = _uiState.value.boardGroups.filterNot { it.boardView == currentBoardView() } + normalized
        commitBoardState(_uiState.value.fullBoardItems, all, "reordenar grupos")
    }

    fun updateBlockNote(itemId: Long, content: String) {
        val item = _uiState.value.fullBoardItems.find { it.id == itemId } ?: return
        if (item.type != SessionBoardItemType.NOTES || item.sessionId != sessionId) return
        scope.launch {
            noteWriteMutex.lock()
            try {
                val updated = _uiState.value.fullBoardItems.map {
                    if (it.id == itemId) it.copy(noteContent = content, updatedAt = System.currentTimeMillis()) else it
                }
                commitBoardState(updated)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(snackbarMessage = "No se pudo guardar la nota del bloque") }
            } finally {
                noteWriteMutex.unlock()
            }
        }
    }

    fun addBoardBlock(
        type: SessionBoardItemType,
        resourceIdOverride: Long? = null,
        targetGroupId: Long? = null
    ) {
        scope.launch {
            val currentItems = currentBoardItems()
            val resourceId = resourceIdOverride ?: when (type) {
                SessionBoardItemType.TABLE -> {
                    val usedIds = currentItems
                        .filter { it.type == SessionBoardItemType.TABLE }
                        .mapNotNull { it.resourceId }
                        .toSet()
                    _uiState.value.tablesInSession.firstOrNull { it.id !in usedIds }?.id
                        ?: _uiState.value.allTables.firstOrNull { it.id !in usedIds }?.id
                }
                SessionBoardItemType.DECK -> {
                    val usedIds = currentItems
                        .filter { it.type == SessionBoardItemType.DECK }
                        .mapNotNull { it.resourceId }
                        .toSet()
                    _uiState.value.deckRefs.firstOrNull { it.stackId !in usedIds }?.stackId
                        ?: _uiState.value.allDecks.firstOrNull { it.id !in usedIds }?.id
                }
                SessionBoardItemType.CLOCK -> {
                    val usedIds = currentItems
                        .filter { it.type == SessionBoardItemType.CLOCK }
                        .mapNotNull { it.resourceId }
                        .toSet()
                    _uiState.value.tensionClocks.firstOrNull { it.id !in usedIds }?.id
                }
                SessionBoardItemType.WIKI_MAP -> {
                    val usedIds = currentItems
                        .filter { it.type == SessionBoardItemType.WIKI_MAP }
                        .mapNotNull { it.resourceId }
                        .toSet()
                    _uiState.value.wikiEntries.firstOrNull { it.id !in usedIds && !it.imagePath.isNullOrBlank() }?.id
                }
                SessionBoardItemType.MAP -> {
                    _uiState.value.linkedHexMapId ?: _uiState.value.allHexMaps.firstOrNull()?.id
                }
                SessionBoardItemType.MYTHIC -> {
                    _uiState.value.linkedMythicSession?.id ?: _uiState.value.allMythicSessions.firstOrNull()?.id
                }
                else -> null
            }

            val newItemId = (System.currentTimeMillis() % 1000000) + (_uiState.value.fullBoardItems.maxOfOrNull { it.id } ?: 0L) + 1L
            val item = SessionBoardItem(
                id = newItemId,
                sessionId = sessionId,
                type = type,
                resourceId = resourceId,
                position = currentItems.size,
                size = defaultBoardItemSize(type),
                displayMode = defaultBoardDisplayMode(type),
                boardView = currentBoardView(),
                groupId = targetGroupId
            )
            val updated = _uiState.value.fullBoardItems + item
            commitBoardState(updated, undoLabel = "agregar bloque")
        }
    }

    fun prepareSceneResources(scene: Scene) {
        scope.launch {
            val now = System.currentTimeMillis()
            val currentItems = currentBoardItems()
                .sortedWith(compareBy<SessionBoardItem> { it.position }.thenBy { it.id })
            val nextItems = currentItems.toMutableList()

            fun hasBlock(type: SessionBoardItemType, resourceId: Long? = null): Boolean =
                nextItems.any { item ->
                    item.type == type && (resourceId == null || item.resourceId == resourceId)
                }

            fun addBlock(
                type: SessionBoardItemType,
                resourceId: Long? = null,
                titleOverride: String? = null,
                size: SessionBoardItemSize = defaultBoardItemSize(type),
                displayMode: String? = defaultBoardDisplayMode(type)
            ) {
                if (hasBlock(type, resourceId)) return
                nextItems += SessionBoardItem(
                    id = System.currentTimeMillis() + nextItems.size,
                    sessionId = sessionId,
                    type = type,
                    resourceId = resourceId,
                    titleOverride = titleOverride,
                    position = nextItems.size,
                    size = size,
                    displayMode = displayMode,
                    boardView = currentBoardView()
                )
            }

            scene.linkedTableId?.let { tableId ->
                addBlock(
                    type = SessionBoardItemType.TABLE,
                    resourceId = tableId,
                    size = SessionBoardItemSize.M,
                    displayMode = "live"
                )
            }

            scene.linkedDeckId?.let { deckId ->
                addBlock(
                    type = SessionBoardItemType.DECK,
                    resourceId = deckId,
                    size = SessionBoardItemSize.M,
                    displayMode = "compact"
                )
            }

            if (nextItems.size == currentItems.size) {
                _uiState.update { it.copy(snackbarMessage = "La escena ya está preparada en la mesa") }
                return@launch
            }

            replaceCurrentBoardViewItems(nextItems, now)
            _uiState.update { it.copy(snackbarMessage = "Mesa preparada para: ${scene.title}") }
        }
    }

    fun togglePinBlock(itemId: Long, allBoardItems: List<SessionBoardItem> = _uiState.value.fullBoardItems) {
        val item = allBoardItems.find { it.id == itemId } ?: return
        val updatedItem = item.copy(isPinned = !item.isPinned)
        val updatedList = allBoardItems.map { if (it.id == itemId) updatedItem else it }
        _uiState.update { state ->
            state.copy(
                sessionBoardItems = updatedList.forActiveBoardView(state.activeBoardView),
                fullBoardItems = updatedList
            )
        }
        updateBoardMemory { it.copy(boardItems = updatedList) }
    }

    fun toggleCollapseBlock(itemId: Long, allBoardItems: List<SessionBoardItem> = _uiState.value.fullBoardItems) {
        val item = allBoardItems.find { it.id == itemId } ?: return
        val updatedItem = item.copy(isCollapsed = !item.isCollapsed)
        val updatedList = allBoardItems.map { if (it.id == itemId) updatedItem else it }
        _uiState.update { state ->
            state.copy(
                sessionBoardItems = updatedList.forActiveBoardView(state.activeBoardView),
                fullBoardItems = updatedList
            )
        }
        updateBoardMemory { it.copy(boardItems = updatedList) }
    }

    fun setAllBlocksCollapsedInView(
        boardView: SessionBoardView,
        collapsed: Boolean,
        sessionId: Long = this.sessionId,
        allBoardItems: List<SessionBoardItem> = _uiState.value.fullBoardItems
    ) {
        val updatedList = allBoardItems.map {
            if (it.boardView == boardView) it.copy(isCollapsed = collapsed) else it
        }
        _uiState.update { state ->
            state.copy(
                sessionBoardItems = updatedList.forActiveBoardView(state.activeBoardView),
                fullBoardItems = updatedList
            )
        }
        updateBoardMemory { it.copy(boardItems = updatedList) }
    }

    fun removeBoardBlock(itemId: Long) {
        scope.launch {
            val updated = _uiState.value.fullBoardItems.filterNot { it.id == itemId }
            commitBoardState(updated, undoLabel = "quitar bloque")
            normalizeBoardPositions()
        }
    }

    fun moveBoardBlock(itemId: Long, direction: Int) {
        scope.launch {
            val viewItems = currentBoardItems().toMutableList()
            val index = viewItems.indexOfFirst { it.id == itemId }
            if (index == -1) return@launch
            val targetIndex = (index + direction).coerceIn(0, viewItems.size - 1)
            if (index == targetIndex) return@launch
            val item = viewItems.removeAt(index)
            viewItems.add(targetIndex, item)
            replaceCurrentBoardViewItems(viewItems, undoLabel = "reordenar bloques")
        }
    }

    fun moveBoardBlockTo(itemId: Long, targetItemId: Long) {
        scope.launch {
            val viewItems = currentBoardItems().toMutableList()
            val fromIndex = viewItems.indexOfFirst { it.id == itemId }
            val toIndex = viewItems.indexOfFirst { it.id == targetItemId }
            if (fromIndex == -1 || toIndex == -1 || fromIndex == toIndex) return@launch
            val item = viewItems.removeAt(fromIndex)
            viewItems.add(toIndex, item)
            replaceCurrentBoardViewItems(viewItems, undoLabel = "reordenar bloques")
        }
    }

    fun setBoardBlockSize(itemId: Long, size: SessionBoardItemSize) {
        scope.launch {
            val updated = _uiState.value.fullBoardItems.map {
                if (it.id == itemId) it.copy(size = size, updatedAt = System.currentTimeMillis()) else it
            }
            commitBoardState(updated, undoLabel = "cambiar tamaño del bloque")
        }
    }

    fun setBoardBlockDisplayMode(itemId: Long, displayMode: String?) {
        scope.launch {
            val updated = _uiState.value.fullBoardItems.map {
                if (it.id == itemId) it.copy(displayMode = displayMode, updatedAt = System.currentTimeMillis()) else it
            }
            commitBoardState(updated, undoLabel = "cambiar vista del bloque")
        }
    }

    fun setBoardBlockTitleOverride(itemId: Long, titleOverride: String?) {
        scope.launch {
            val updated = _uiState.value.fullBoardItems.map {
                if (it.id == itemId) it.copy(titleOverride = titleOverride, updatedAt = System.currentTimeMillis()) else it
            }
            commitBoardState(updated, undoLabel = "renombrar bloque")
        }
    }

    fun setBoardBlockResourceId(itemId: Long, resourceId: Long?) {
        scope.launch {
            val updated = _uiState.value.fullBoardItems.map {
                if (it.id == itemId) it.copy(resourceId = resourceId, updatedAt = System.currentTimeMillis()) else it
            }
            commitBoardState(updated, undoLabel = "cambiar recurso del bloque")
        }
    }

    fun setActiveBoardView(view: SessionBoardView) {
        _uiState.update { state ->
            state.copy(
                activeBoardView = view,
                sessionBoardItems = state.fullBoardItems.forActiveBoardView(view)
            )
        }
    }

    fun duplicateBoardView(targetView: SessionBoardView) {
        scope.launch {
            val currentItems = currentBoardItems()
            val duplicated = currentItems.map { item ->
                item.copy(
                    id = System.currentTimeMillis() + (1..1000).random(),
                    boardView = targetView,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            }
            val filtered = _uiState.value.fullBoardItems.filterNot { it.boardView == targetView }
            val merged = filtered + duplicated
            commitBoardState(merged, undoLabel = "duplicar vista", snackbar = "Vista duplicada a ${boardViewLabel(targetView)}")
        }
    }

    fun updateBoardViewLabel(boardView: SessionBoardView, label: String) {
        val updatedLabels = _uiState.value.viewLabels.withLabel(boardView, label)
        _uiState.update { state ->
            state.copy(viewLabels = updatedLabels)
        }
    }

    fun updateBoardViewLabels(labels: SessionBoardViewLabels) {
        _uiState.update { state ->
            state.copy(viewLabels = labels)
        }
    }

    fun clearBoardView(boardView: SessionBoardView) {
        scope.launch {
            val filtered = _uiState.value.fullBoardItems.filterNot { it.boardView == boardView }
            val groups = _uiState.value.boardGroups.filterNot { it.boardView == boardView }
            commitBoardState(filtered, groups, "limpiar vista", "Vista ${boardViewLabel(boardView)} limpiada")
        }
    }

    fun applyBoardTemplate(template: SessionBoardTemplatePreset) {
        scope.launch {
            val specs = boardTemplateSpecs(template)
            val currentView = currentBoardView()
            val newItems = specs.mapIndexed { index, spec ->
                SessionBoardItem(
                    id = System.currentTimeMillis() + index,
                    sessionId = sessionId,
                    type = spec.type,
                    resourceId = spec.resourceId,
                    titleOverride = spec.titleOverride,
                    position = index,
                    size = spec.size,
                    displayMode = spec.displayMode,
                    boardView = currentView
                )
            }
            val filtered = _uiState.value.fullBoardItems.filterNot { it.boardView == currentView }
            val merged = filtered + newItems
            val templateLabel = when (template) {
                SessionBoardTemplatePreset.EXPLORATION -> "Exploración"
                SessionBoardTemplatePreset.NARRATIVE -> "Narrativa"
                SessionBoardTemplatePreset.COMBAT -> "Combate"
                SessionBoardTemplatePreset.CHOIR_EXPLORATION -> "Choir: Exploración"
                SessionBoardTemplatePreset.CHOIR_INCURSION -> "Choir: Incursión"
                SessionBoardTemplatePreset.CHOIR_COMBAT -> "Choir: Combate"
                SessionBoardTemplatePreset.CHOIR_SETTLEMENT -> "Choir: Asentamiento"
                SessionBoardTemplatePreset.SANDBOX_HEX_CRAWL -> "Sandbox: Hexágonos y Región"
                SessionBoardTemplatePreset.SANDBOX_URBAN -> "Sandbox: Asentamientos y Ciudad"
                SessionBoardTemplatePreset.SANDBOX_DUNGEON -> "Sandbox: Mazmorras y Guaridas"
                SessionBoardTemplatePreset.SANDBOX_FACTIONS_WIZARDRY -> "Sandbox: Facciones y Magia"
                else -> "Plantilla personalizada"
            }
            commitBoardState(merged, undoLabel = "aplicar plantilla $templateLabel", snackbar = "Plantilla $templateLabel aplicada")
        }
    }

    fun applySavedBoardTemplate(template: SavedBoardTemplate) {
        scope.launch {
            val view = currentBoardView()
            val now = System.currentTimeMillis()
            val oldGroups = _uiState.value.boardGroups.filterNot { it.boardView == view }
            val newGroups = template.groups.sortedBy { it.position }.mapIndexed { index, group ->
                SessionBoardGroup(
                    id = now + 10_000L + index,
                    sessionId = sessionId,
                    boardView = view,
                    name = group.name,
                    accentColorHex = group.accentColorHex,
                    iconName = group.iconName,
                    preferredLayoutMode = group.preferredLayoutMode,
                    position = index,
                    autoFilterType = group.autoFilterType
                )
            }
            val itemGroupIds = newGroups
            val newItems = template.items.sortedBy { it.position }.mapIndexed { index, item ->
                SessionBoardItem(
                    id = now + 20_000L + index,
                    sessionId = sessionId,
                    type = item.type,
                    resourceId = item.resourceId,
                    titleOverride = item.titleOverride,
                    position = index,
                    size = item.size,
                    displayMode = item.displayMode,
                    boardView = view,
                    groupId = item.groupIndex?.let { itemGroupIds.getOrNull(it)?.id }
                )
            }
            val mergedItems = _uiState.value.fullBoardItems.filterNot { it.boardView == view } + newItems
            val mergedGroups = oldGroups + newGroups
            commitBoardState(mergedItems, mergedGroups, "aplicar plantilla ${template.name}", "Plantilla ${template.name} aplicada")
        }
    }

    fun createBoardGroup(name: String, colorHex: String?, iconName: String?, notes: String?) {
        scope.launch {
            val newGroup = SessionBoardGroup(
                id = System.currentTimeMillis(),
                sessionId = sessionId,
                boardView = currentBoardView(),
                name = name,
                accentColorHex = colorHex,
                iconName = iconName,
                position = _uiState.value.boardGroups.size
            )
            commitBoardState(_uiState.value.fullBoardItems, _uiState.value.boardGroups + newGroup, "crear grupo")
        }
    }

    fun renameBoardGroup(groupId: Long, name: String, colorHex: String?, iconName: String?, notes: String?) {
        scope.launch {
            val updated = _uiState.value.boardGroups.map {
                if (it.id == groupId) it.copy(name = name, accentColorHex = colorHex, iconName = iconName) else it
            }
            commitBoardState(_uiState.value.fullBoardItems, updated, "editar grupo")
        }
    }

    fun setBoardGroupLayoutMode(groupId: Long, mode: SessionBoardLayoutMode) {
        val updated = _uiState.value.boardGroups.map { group ->
            if (group.id == groupId) group.copy(preferredLayoutMode = mode) else group
        }
        if (updated != _uiState.value.boardGroups) {
            commitBoardState(_uiState.value.fullBoardItems, updated, "cambiar vista de carpeta")
        }
    }

    fun deleteBoardGroup(groupId: Long) {
        scope.launch {
            val updatedGroups = _uiState.value.boardGroups.filterNot { it.id == groupId }
            val updatedItems = _uiState.value.fullBoardItems.map {
                if (it.groupId == groupId) it.copy(groupId = null) else it
            }
            commitBoardState(updatedItems, updatedGroups, "eliminar grupo")
        }
    }

    fun toggleBoardGroupCollapsed(groupId: Long, collapsed: Boolean) {
        val updated = _uiState.value.boardGroups.map {
            if (it.id == groupId) it.copy(isCollapsed = collapsed) else it
        }
        _uiState.update { state ->
            state.copy(boardGroups = updated)
        }
        updateBoardMemory { it.copy(boardGroups = updated) }
    }

    fun assignItemToGroup(itemId: Long, groupId: Long?) {
        scope.launch {
            val updated = _uiState.value.fullBoardItems.map {
                if (it.id == itemId) it.copy(groupId = groupId, updatedAt = System.currentTimeMillis()) else it
            }
            commitBoardState(updated, undoLabel = "mover bloque de grupo")
        }
    }

    fun mergeBoardItems(sourceId: Long, targetId: Long, onGroupCreated: (SessionBoardGroup) -> Unit) {
        scope.launch {
            val targetItem = _uiState.value.fullBoardItems.find { it.id == targetId } ?: return@launch
            val newGroupId = System.currentTimeMillis()
            val createdGroup = SessionBoardGroup(
                id = newGroupId,
                sessionId = sessionId,
                boardView = currentBoardView(),
                name = targetItem.titleOverride ?: "Grupo de bloques",
                position = _uiState.value.boardGroups.size
            )
            val updatedGroups = _uiState.value.boardGroups + createdGroup
            val updatedItems = _uiState.value.fullBoardItems.map {
                if (it.id == sourceId || it.id == targetId) it.copy(groupId = newGroupId, updatedAt = System.currentTimeMillis()) else it
            }
            commitBoardState(updatedItems, updatedGroups, "agrupar bloques")
            normalizeBoardPositions()
            onGroupCreated(createdGroup)
        }
    }

    private suspend fun normalizeBoardPositions() {
        val normalized = currentBoardItems()
            .sortedWith(compareBy<SessionBoardItem> { it.position }.thenBy { it.id })
            .mapIndexed { index, item ->
                item.copy(position = index, updatedAt = System.currentTimeMillis())
            }
        replaceCurrentBoardViewItems(normalized)
    }

    private fun currentBoardView(): SessionBoardView = _uiState.value.activeBoardView

    private fun currentBoardItems(): List<SessionBoardItem> = 
        _uiState.value.fullBoardItems.forActiveBoardView(currentBoardView())

    private suspend fun replaceCurrentBoardViewItems(
        items: List<SessionBoardItem>,
        timestamp: Long = System.currentTimeMillis(),
        undoLabel: String? = null
    ) {
        val activeView = currentBoardView()
        val merged = _uiState.value.fullBoardItems
            .filterNot { it.boardView == activeView }
            .plus(
                items.mapIndexed { index, item ->
                    item.copy(
                        position = index,
                        boardView = activeView,
                        updatedAt = timestamp
                    )
                }
            )
        commitBoardState(merged, undoLabel = undoLabel)
    }

    private fun boardViewLabel(boardView: SessionBoardView): String = when (boardView) {
        SessionBoardView.MAIN -> "Principal"
        SessionBoardView.EXPLORATION -> "Exploracion"
        SessionBoardView.NARRATIVE -> "Narrativa"
        SessionBoardView.COMBAT -> "Combate"
    }

    private fun defaultBoardItemSize(type: SessionBoardItemType): SessionBoardItemSize = when (type) {
        SessionBoardItemType.MAP,
        SessionBoardItemType.WIKI_MAP,
        SessionBoardItemType.MYTHIC,
        SessionBoardItemType.COMBAT,
        SessionBoardItemType.MICROSETTING -> SessionBoardItemSize.L
        SessionBoardItemType.DICE -> SessionBoardItemSize.S
        else -> SessionBoardItemSize.M
    }

    private fun defaultBoardDisplayMode(type: SessionBoardItemType): String? = when (type) {
        SessionBoardItemType.TABLE -> "live"
        SessionBoardItemType.NOTES -> "compact"
        SessionBoardItemType.MYTHIC -> "compact"
        SessionBoardItemType.MAP,
        SessionBoardItemType.WIKI_MAP -> "live"
        SessionBoardItemType.COMBAT -> "live"
        SessionBoardItemType.MICROSETTING -> "cluster"
        else -> null
    }

    private data class BoardTemplateSpec(
        val type: SessionBoardItemType,
        val size: SessionBoardItemSize,
        val displayMode: String? = null,
        val resourceId: Long? = null,
        val titleOverride: String? = null
    )

    private fun findChoirTableId(tableName: String): Long? {
        val candidates = (_uiState.value.tablesInSession + _uiState.value.allTables).distinctBy { it.id }
        return candidates.firstOrNull { it.name.equals(tableName, true) }?.id
            ?: candidates.firstOrNull { it.name.contains(tableName, true) || tableName.contains(it.name, true) }?.id
            ?: candidates.firstOrNull {
                val normT = tableName.lowercase()
                val normN = it.name.lowercase()
                normT.split(" ").filter { w -> w.length > 4 }.any { word -> word in normN }
            }?.id
    }

    private fun boardTemplateSpecs(template: SessionBoardTemplatePreset): List<BoardTemplateSpec> = when (template) {
        SessionBoardTemplatePreset.EXPLORATION -> listOf(
            BoardTemplateSpec(SessionBoardItemType.MAP, SessionBoardItemSize.L, "live"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live"),
            BoardTemplateSpec(SessionBoardItemType.NOTES, SessionBoardItemSize.M, "compact"),
            BoardTemplateSpec(SessionBoardItemType.REFERENCE, SessionBoardItemSize.M, "context"),
            BoardTemplateSpec(SessionBoardItemType.DICE, SessionBoardItemSize.S, null),
            BoardTemplateSpec(SessionBoardItemType.NPCS, SessionBoardItemSize.M, null)
        )
        SessionBoardTemplatePreset.NARRATIVE -> listOf(
            BoardTemplateSpec(SessionBoardItemType.NOTES, SessionBoardItemSize.L, "expanded"),
            BoardTemplateSpec(SessionBoardItemType.MYTHIC, SessionBoardItemSize.L, "compact"),
            BoardTemplateSpec(SessionBoardItemType.REFERENCE, SessionBoardItemSize.M, "context"),
            BoardTemplateSpec(SessionBoardItemType.NPCS, SessionBoardItemSize.M, null),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "quick"),
            BoardTemplateSpec(SessionBoardItemType.DICE, SessionBoardItemSize.S, null)
        )
        SessionBoardTemplatePreset.COMBAT -> listOf(
            BoardTemplateSpec(SessionBoardItemType.COMBAT, SessionBoardItemSize.L, "live"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live"),
            BoardTemplateSpec(SessionBoardItemType.DICE, SessionBoardItemSize.S, null),
            BoardTemplateSpec(SessionBoardItemType.NOTES, SessionBoardItemSize.M, "compact"),
            BoardTemplateSpec(SessionBoardItemType.NPCS, SessionBoardItemSize.M, null),
            BoardTemplateSpec(SessionBoardItemType.REFERENCE, SessionBoardItemSize.M, "search")
        )
        SessionBoardTemplatePreset.CHOIR_EXPLORATION -> listOf(
            BoardTemplateSpec(SessionBoardItemType.NOTES, SessionBoardItemSize.M, "compact", titleOverride = "Diario y Raciones"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Tipo de Punto"), "1. Generar Nuevo Punto (1d6)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Hitos en Ruinas"), "2a. Hito en Ruinas (si d6: 1-3)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Rasgos Naturales Apocalípticos"), "2b. Rasgo Natural (si d6: 4)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Consecuencias del Viaje por Mácula"), "2c. Viaje por Mácula (si d6: 5)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Encuentro en Incursión"), "3. Llegada y Encuentro (1d10: 1-5)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Supervivientes del Páramo"), "4. Supervivientes del Páramo"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Complicaciones de Escena"), "5. Complicaciones de Ruta")
        )
        SessionBoardTemplatePreset.CHOIR_INCURSION -> listOf(
            BoardTemplateSpec(SessionBoardItemType.CLOCK, SessionBoardItemSize.S, null, titleOverride = "Reloj de Incursión (15 Acciones)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Terreno Peligroso en Incursión"), "1. Terreno Peligroso"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Lugares en Ruinas y Hallazgos"), "2. Hallazgos y PdI"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Tabla de Rapiña (Scavenging)"), "3. Rapiña en el Nodo"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Tabla de Botín (Looting)"), "4. Botín y Reliquias"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Colapso Mental"), "5. Colapso Mental")
        )
        SessionBoardTemplatePreset.CHOIR_COMBAT -> listOf(
            BoardTemplateSpec(SessionBoardItemType.COMBAT, SessionBoardItemSize.L, "live", titleOverride = "Combate Táctico"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Terreno de Combate: Número de Elementos"), "1a. Elementos de Terreno"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Características de Terreno de Combate"), "1b. Rasgos de Terreno"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("IA Enemiga: Selección de Objetivo"), "2. IA: Selección de Objetivo"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Criaturas de la Carne"), "3. Amenazas de la Carne"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Heridas: Daño Contundente"), "4a. Heridas Contundentes"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Heridas: Cortante y Perforante"), "4b. Heridas Cortantes/Perforantes"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Heridas: Ácido y Carne"), "4c. Heridas Ácido/Carne")
        )
        SessionBoardTemplatePreset.CHOIR_SETTLEMENT -> listOf(
            BoardTemplateSpec(SessionBoardItemType.NOTES, SessionBoardItemSize.M, "expanded", titleOverride = "Recursos y Construcción"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Eventos de Asentamiento (Refugio)"), "1. Evento de Regreso (1d100)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Ciudadanos Notables del Refugio"), "2. Ciudadanos Notables"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Comercio de Recursos y Precios"), "3. Mercado y Precios"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("El Precio del Coro"), "4. El Precio del Coro"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Dones de los Deshechos"), "5. Dones de los Deshechos")
        )
        SessionBoardTemplatePreset.SANDBOX_HEX_CRAWL -> listOf(
            BoardTemplateSpec(SessionBoardItemType.NOTES, SessionBoardItemSize.M, "compact", titleOverride = "Notas del Mapa Hexagonal"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Tirada de Bioma Inicial"), "1. Bioma Inicial (d10)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Bioma de Hexágonos Siguientes"), "2. Hexágonos Adyacentes (d10)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Características y Puntos de Interés"), "3. Rasgo del Hexágono (d6)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Categoría Principal de Landmark"), "4. Tipo de Landmark (d6)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Encuentros Aleatorios Salvajes"), "5. Encuentro en el Páramo (2d6)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Eventos de Reino y Facciones"), "6. Evento de Reino (d12)")
        )
        SessionBoardTemplatePreset.SANDBOX_URBAN -> listOf(
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Presencia y Forma del Río"), "1. Curso de Agua (d6)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Tipo de Asentamiento Urbano"), "2. Tamaño y Puntos Focales (d6)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Punto Focal Principal"), "3. Punto Focal Principal (d8)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Categoría de Punto Focal Secundario"), "4. Punto Focal Secundario (d10)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Generador de Nombres de Asentamientos"), "5. Nombre del Asentamiento (d30)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Generador de Tabernas: Menú y Bebida"), "6. Taberna y Posada"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Escudos de Armas: Carga y Símbolo"), "7. Blasón y Heráldica")
        )
        SessionBoardTemplatePreset.SANDBOX_DUNGEON -> listOf(
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Corte Transversal y Arquitectura de Mazmorra"), "1. Disposición de Mazmorra (d6)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Generador de Secciones de Mazmorra"), "2. Habitaciones y Pasillos (d20)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Trampas de Mazmorra"), "3. Trampa Activa (d12)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Naturaleza de la Guarida"), "4. Naturaleza de la Guarida (d6)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Ubicación de la Guarida"), "5. Ubicación de la Guarida (d12)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Generador de Dragones: Color y Tipo"), "6. Guardián Épico")
        )
        SessionBoardTemplatePreset.SANDBOX_FACTIONS_WIZARDRY -> listOf(
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Rango de Nobleza y Tamaño del Dominio"), "1. Rango Nobiliario y Dominio (d20)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Respeto del Juramento Feudal"), "2. Lealtad Feudal (2d6)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Causa del Conflicto en Áreas Disputadas"), "3. Disputa Territorial (d10)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Sustantivo para Nombre de Torre"), "4a. Torre de Mago (Sustantivo d20)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Adjetivo Inicial para Nombre de Torre"), "4b. Torre de Mago (Adjetivo d20)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Complemento \"de...\" para Torre de Mago"), "4c. Torre de Mago (Complemento d20)"),
            BoardTemplateSpec(SessionBoardItemType.TABLE, SessionBoardItemSize.M, "live", findChoirTableId("Especie de Familiar"), "5. Familiar Arcano (d20)")
        )
        else -> listOf(
            BoardTemplateSpec(SessionBoardItemType.NOTES, SessionBoardItemSize.M, "compact")
        )
    }

    private fun List<SessionBoardItem>.forActiveBoardView(boardView: SessionBoardView): List<SessionBoardItem> =
        filter { it.boardView == boardView }
            .sortedWith(compareBy<SessionBoardItem> { it.position }.thenBy { it.id })
}
