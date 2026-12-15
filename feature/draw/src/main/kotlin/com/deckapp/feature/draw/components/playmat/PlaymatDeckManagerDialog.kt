package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import com.deckapp.core.model.PlaymatDeckPlacement
import com.deckapp.core.model.PlaymatElementGroup
import com.deckapp.core.model.SessionDeckRef
import com.deckapp.core.model.PlaymatZone
import com.deckapp.feature.draw.model.state.PlaymatArrangement
import com.deckapp.feature.draw.model.state.PlaymatArrangementScope
import com.deckapp.feature.draw.model.state.PlaymatArrangementOrder

internal enum class DeckManagerWindowClass { COMPACT, MEDIUM, EXPANDED }

/** Responsive deck library: a bottom sheet on compact windows and a persistent side panel on wide ones. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaymatDeckManagerDialog(
    deckRefs: List<SessionDeckRef>,
    deckNames: Map<Long, String>,
    deckCardCounts: Map<Long, Int>,
    placements: List<PlaymatDeckPlacement>,
    placedCardCount: Int,
    favoriteDeckIds: Set<Long>,
    groups: List<PlaymatElementGroup>,
    zones: List<PlaymatZone>,
    selectedMemberIds: Set<String>,
    openArrangementOnLaunch: Boolean = false,
    resources: List<PlaymatSearchResult>,
    windowClass: DeckManagerWindowClass,
    onSetVisible: (Long, Boolean) -> Unit,
    onSetFavorite: (Long, Boolean) -> Unit,
    onReorderDecks: (List<Long>) -> Unit,
    onArrangePlaymat: (PlaymatArrangementScope, String?, PlaymatArrangement, PlaymatArrangementOrder, Boolean) -> Unit,
    onFocusResource: (PlaymatSearchResult) -> Unit,
    onQuickAction: (PlaymatSearchResult) -> Unit,
    onCreateGroupForDeck: (String, Long) -> Unit,
    onAssignDeckToGroup: (Long, String?) -> Unit,
    onManageGroups: () -> Unit,
    onDismiss: () -> Unit
) {
    if (windowClass != DeckManagerWindowClass.COMPACT) {
        val panelWidth = if (windowClass == DeckManagerWindowClass.EXPANDED) 380.dp else 320.dp
        Box(Modifier.fillMaxSize()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp, top = 58.dp, bottom = 12.dp)
                    .width(panelWidth)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                tonalElevation = 8.dp,
                shadowElevation = 8.dp
            ) {
                DeckLibraryContent(
                    deckRefs = deckRefs,
                    deckNames = deckNames,
                    deckCardCounts = deckCardCounts,
                    placements = placements,
                    placedCardCount = placedCardCount,
                    favoriteDeckIds = favoriteDeckIds,
                    groups = groups,
                    zones = zones,
                    selectedMemberIds = selectedMemberIds,
                    openArrangementOnLaunch = openArrangementOnLaunch,
                    resources = resources,
                    onSetVisible = onSetVisible,
                    onSetFavorite = onSetFavorite,
                    onReorderDecks = onReorderDecks,
                    onArrangePlaymat = onArrangePlaymat,
                    onFocusResource = onFocusResource,
                    onQuickAction = onQuickAction,
                    onCreateGroupForDeck = onCreateGroupForDeck,
                    onAssignDeckToGroup = onAssignDeckToGroup,
                    onManageGroups = onManageGroups,
                    onDismiss = onDismiss,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    } else {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            DeckLibraryContent(
                deckRefs = deckRefs,
                deckNames = deckNames,
                deckCardCounts = deckCardCounts,
                placements = placements,
                placedCardCount = placedCardCount,
                favoriteDeckIds = favoriteDeckIds,
                groups = groups,
                zones = zones,
                selectedMemberIds = selectedMemberIds,
                openArrangementOnLaunch = openArrangementOnLaunch,
                resources = resources,
                onSetVisible = onSetVisible,
                onSetFavorite = onSetFavorite,
                onReorderDecks = onReorderDecks,
                onArrangePlaymat = onArrangePlaymat,
                onFocusResource = onFocusResource,
                onQuickAction = onQuickAction,
                onCreateGroupForDeck = onCreateGroupForDeck,
                onAssignDeckToGroup = onAssignDeckToGroup,
                onManageGroups = onManageGroups,
                onDismiss = onDismiss,
                modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp).padding(bottom = 12.dp)
            )
        }
    }
}

@Composable
private fun DeckLibraryContent(
    deckRefs: List<SessionDeckRef>,
    deckNames: Map<Long, String>,
    deckCardCounts: Map<Long, Int>,
    placements: List<PlaymatDeckPlacement>,
    placedCardCount: Int,
    favoriteDeckIds: Set<Long>,
    groups: List<PlaymatElementGroup>,
    zones: List<PlaymatZone>,
    selectedMemberIds: Set<String>,
    openArrangementOnLaunch: Boolean,
    resources: List<PlaymatSearchResult>,
    onSetVisible: (Long, Boolean) -> Unit,
    onSetFavorite: (Long, Boolean) -> Unit,
    onReorderDecks: (List<Long>) -> Unit,
    onArrangePlaymat: (PlaymatArrangementScope, String?, PlaymatArrangement, PlaymatArrangementOrder, Boolean) -> Unit,
    onFocusResource: (PlaymatSearchResult) -> Unit,
    onQuickAction: (PlaymatSearchResult) -> Unit,
    onCreateGroupForDeck: (String, Long) -> Unit,
    onAssignDeckToGroup: (Long, String?) -> Unit,
    onManageGroups: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    val deckFrame = LocalPlaymatDeckFrame.current
    var selectedGroupId by remember(groups) { mutableStateOf<String?>(null) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var showResources by remember { mutableStateOf(false) }
    var showArrangeDialog by remember { mutableStateOf(openArrangementOnLaunch) }
    var preserveProtected by remember { mutableStateOf(true) }
    var arrangement by remember { mutableStateOf(PlaymatArrangement.GRID) }
    var arrangementScope by remember { mutableStateOf(PlaymatArrangementScope.ALL) }
    var arrangementOrder by remember { mutableStateOf(PlaymatArrangementOrder.MANUAL) }
    var selectedZoneId by remember(zones) { mutableStateOf(zones.firstOrNull()?.id) }
    var zoneMenuExpanded by remember { mutableStateOf(false) }
    var selectedResourceKind by remember { mutableStateOf(PlaymatSearchKind.ALL) }
    var collapsedGroupIds by remember(groups.map { it.id }) { mutableStateOf(emptySet<String>()) }
    var deckOrder by remember(deckRefs, deckNames) {
        mutableStateOf(deckRefs.distinctBy { it.stackId }.sortedWith(
            compareBy<SessionDeckRef> { it.sortOrder }.thenBy { deckNames[it.stackId].orEmpty().lowercase() }
        ).map { it.stackId })
    }
    val latestDeckOrder = rememberUpdatedState(deckOrder)
    var draggingDeckId by remember { mutableStateOf<Long?>(null) }
    var dragRemainderPx by remember { mutableFloatStateOf(0f) }
    var groupMenuDeckId by remember { mutableStateOf<Long?>(null) }
    var createGroupDeckId by remember { mutableStateOf<Long?>(null) }
    var newGroupName by remember { mutableStateOf("") }
    val density = LocalDensity.current
    val placementByDeck = remember(placements) { placements.associateBy { it.stackId } }
    val sortedDecks = remember(deckRefs, deckNames, deckOrder) {
        val refsById = deckRefs.distinctBy { it.stackId }.associateBy { it.stackId }
        val ordered = deckOrder.mapNotNull(refsById::get)
        (ordered + deckRefs.distinctBy { it.stackId }.filter { it.stackId !in deckOrder })
    }
    val groupIdsByDeck = remember(groups) {
        groups.flatMap { group -> group.memberIds.mapNotNull { memberId ->
            memberId.removePrefix("deck:").toLongOrNull()?.let { it to group.id }
        } }.groupBy({ it.first }, { it.second })
    }
    val filteredDecks = remember(sortedDecks, query, selectedGroupId, groupIdsByDeck, favoritesOnly, favoriteDeckIds) {
        sortedDecks.filter { ref ->
            val matchesText = query.isBlank() || deckNames[ref.stackId].orEmpty().contains(query.trim(), ignoreCase = true)
            val memberships = groupIdsByDeck[ref.stackId].orEmpty()
            val matchesFavorite = !favoritesOnly || ref.stackId in favoriteDeckIds
            val matchesGroup = when (selectedGroupId) {
                null -> true
                UNGROUPED_FILTER -> memberships.isEmpty()
                else -> selectedGroupId in memberships
            }
            matchesText && matchesGroup && matchesFavorite
        }
    }
    val deckSections = remember(filteredDecks, favoritesOnly, groups, groupIdsByDeck) {
        if (favoritesOnly) {
            listOf(DeckSection(FAVORITES_SECTION, "Favoritos", filteredDecks))
        } else {
            val grouped = groups.mapNotNull { group ->
                val members = filteredDecks.filter { group.id in groupIdsByDeck[it.stackId].orEmpty() }
                if (members.isEmpty()) null else DeckSection(group.id, group.name, members, group.isHidden)
            }
            val ungrouped = filteredDecks.filter { groupIdsByDeck[it.stackId].isNullOrEmpty() }
            grouped + if (ungrouped.isNotEmpty()) listOf(DeckSection(UNGROUPED_FILTER, "Sin grupo", ungrouped)) else emptyList()
        }
    }
    val visibleCount = sortedDecks.count { placementByDeck[it.stackId]?.isVisibleOnPlaymat ?: true }
    val activeFavoriteCount = sortedDecks.count { it.stackId in favoriteDeckIds }
    val visibleFilteredCount = filteredDecks.count { placementByDeck[it.stackId]?.isVisibleOnPlaymat ?: true }
    val canReorder = query.isBlank() && !favoritesOnly && filteredDecks.size > 1
    val filteredResources = remember(resources, query, selectedResourceKind) {
        filterPlaymatSearchResults(resources, query, selectedResourceKind)
    }
    val hiddenGroupIds = remember(groups) { groups.filter { it.isHidden }.mapTo(hashSetOf()) { it.id } }
    val arrangeableDeckIds = remember(sortedDecks, placementByDeck, groupIdsByDeck, hiddenGroupIds, deckFrame?.enabled) {
        sortedDecks.map { it.stackId }.filter { stackId ->
            placementByDeck[stackId]?.let { it.isVisibleOnPlaymat } == true &&
                groupIdsByDeck[stackId].orEmpty().none { it in hiddenGroupIds }
        }.takeUnless { deckFrame?.enabled == true }.orEmpty()
    }
    val arrangeableCardIds = remember(resources) {
        resources.filter { it.kind == PlaymatSearchKind.CARD && it.position != null }
            .mapNotNull { it.id.substringAfter(':').toLongOrNull() }.toSet()
    }
    val selectionHasArrangeablePieces = remember(selectedMemberIds, arrangeableDeckIds, arrangeableCardIds) {
        selectedMemberIds.any { memberId ->
            (memberId.startsWith("deck:") && memberId.substringAfter(':').toLongOrNull()?.let { it in arrangeableDeckIds } == true) ||
                (memberId.startsWith("card:") && memberId.substringAfter(':').toLongOrNull()?.let { it in arrangeableCardIds } == true)
        }
    }
    val arrangeableZones = remember(zones, arrangeableDeckIds, arrangeableCardIds) {
        zones.filter { zone -> zone.memberIds.any { memberId ->
            (memberId.startsWith("deck:") && memberId.substringAfter(':').toLongOrNull()?.let { it in arrangeableDeckIds } == true) ||
                (memberId.startsWith("card:") && memberId.substringAfter(':').toLongOrNull()?.let { it in arrangeableCardIds } == true)
        } }
    }

    if (createGroupDeckId != null) {
        AlertDialog(
            onDismissRequest = { createGroupDeckId = null },
            title = { Text("Crear grupo para mazo") },
            text = {
                OutlinedTextField(
                    value = newGroupName,
                    onValueChange = { newGroupName = it },
                    label = { Text("Nombre del grupo") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val deckId = createGroupDeckId
                    if (deckId != null && newGroupName.isNotBlank()) {
                        onCreateGroupForDeck(newGroupName.trim(), deckId)
                        selectedGroupId = null
                        newGroupName = ""
                        createGroupDeckId = null
                    }
                }) { Text("Crear") }
            },
            dismissButton = { TextButton(onClick = { createGroupDeckId = null }) { Text("Cancelar") } }
        )
    }

    if (showArrangeDialog) {
        val selectedZone = arrangeableZones.firstOrNull { it.id == selectedZoneId }
        val canArrange = when (arrangementScope) {
            PlaymatArrangementScope.ALL -> arrangeableDeckIds.isNotEmpty() || arrangeableCardIds.isNotEmpty()
            PlaymatArrangementScope.DECKS -> arrangeableDeckIds.isNotEmpty()
            PlaymatArrangementScope.CARDS -> arrangeableCardIds.isNotEmpty()
            PlaymatArrangementScope.SELECTION -> selectionHasArrangeablePieces
            PlaymatArrangementScope.ZONE -> selectedZone != null
        }
        AlertDialog(
            onDismissRequest = { showArrangeDialog = false },
            title = { Text("Ordenar mesa") },
            text = {
                Column(
                    Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (deckFrame != null) OutlinedButton(onClick = { onDismiss(); deckFrame.configure() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Dashboard, null)
                        Text("Organizar mazos en los bordes", Modifier.padding(start = 8.dp))
                    }
                    Text("Elegí qué piezas acomodar. Las que no entren en el alcance conservan su posición y sirven de obstáculo.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ArrangementScopeOption("Toda la mesa", "Mazos y cartas", arrangementScope == PlaymatArrangementScope.ALL,
                        arrangeableDeckIds.isNotEmpty() || arrangeableCardIds.isNotEmpty()) { arrangementScope = PlaymatArrangementScope.ALL }
                    ArrangementScopeOption("Solo mazos", "Con sus descartes", arrangementScope == PlaymatArrangementScope.DECKS,
                        arrangeableDeckIds.isNotEmpty()) { arrangementScope = PlaymatArrangementScope.DECKS }
                    ArrangementScopeOption("Solo cartas", "$placedCardCount cartas desplegadas", arrangementScope == PlaymatArrangementScope.CARDS,
                        arrangeableCardIds.isNotEmpty()) { arrangementScope = PlaymatArrangementScope.CARDS }
                    ArrangementScopeOption("Selección actual", "Cartas y mazos seleccionados", arrangementScope == PlaymatArrangementScope.SELECTION,
                        selectionHasArrangeablePieces) { arrangementScope = PlaymatArrangementScope.SELECTION }
                    ArrangementScopeOption("Contenido de un área", "Acomodar dentro de sus límites", arrangementScope == PlaymatArrangementScope.ZONE,
                        arrangeableZones.isNotEmpty()) { arrangementScope = PlaymatArrangementScope.ZONE }
                    if (arrangementScope == PlaymatArrangementScope.ZONE) {
                        Box {
                            OutlinedButton(onClick = { zoneMenuExpanded = true }, enabled = arrangeableZones.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.CropFree, null)
                                Spacer(Modifier.width(8.dp))
                                Text(selectedZone?.let { "${it.name} · ${it.memberIds.size}" } ?: "Elegir área", Modifier.weight(1f), maxLines = 1)
                                Icon(Icons.Default.ArrowDropDown, null)
                            }
                            DropdownMenu(expanded = zoneMenuExpanded, onDismissRequest = { zoneMenuExpanded = false }) {
                                arrangeableZones.forEach { zone ->
                                    DropdownMenuItem(
                                        text = { Text("${zone.name} · ${zone.memberIds.size}") },
                                        onClick = { selectedZoneId = zone.id; zoneMenuExpanded = false }
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 2.dp))
                    Text("Distribución", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        arrangementOptions(arrangementScope).forEach { mode ->
                            ArrangementModeOption(mode, arrangement == mode) { arrangement = mode }
                        }
                    }
                    Text("Orden dentro de cada grupo", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ArrangementOrderOption("Manual", arrangementOrder == PlaymatArrangementOrder.MANUAL) { arrangementOrder = PlaymatArrangementOrder.MANUAL }
                        ArrangementOrderOption("Nombre", arrangementOrder == PlaymatArrangementOrder.NAME) { arrangementOrder = PlaymatArrangementOrder.NAME }
                        ArrangementOrderOption("Tipo", arrangementOrder == PlaymatArrangementOrder.TYPE) { arrangementOrder = PlaymatArrangementOrder.TYPE }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = preserveProtected, onCheckedChange = { preserveProtected = it })
                        Column {
                            Text("Respetar elementos protegidos")
                            Text("Mazos bloqueados, cartas fijadas y grupos bloqueados.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canArrange,
                    onClick = {
                        onArrangePlaymat(
                            arrangementScope,
                            selectedZoneId,
                            arrangement,
                            arrangementOrder,
                            preserveProtected
                        )
                        showArrangeDialog = false
                    }
                ) { Text("Ordenar") }
            },
            dismissButton = { TextButton(onClick = { showArrangeDialog = false }) { Text("Cancelar") } }
        )
    }

    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Mazos y recursos", style = MaterialTheme.typography.titleLarge)
                Text("$visibleCount de ${sortedDecks.size} mazos visibles en la mesa", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onManageGroups) {
                Icon(Icons.Default.FolderOpen, contentDescription = "Organizar grupos")
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Cerrar biblioteca")
            }
        }
        if (deckFrame != null) OutlinedButton(onClick = { onDismiss(); deckFrame.configure() }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Dashboard, null)
            Text("Organizar mazos en los bordes", Modifier.padding(start = 8.dp))
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            label = { Text("Buscar") }
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !showResources,
                onClick = { showResources = false },
                label = { Text("Mazos · ${sortedDecks.size}") },
                leadingIcon = { Icon(Icons.Default.Style, null) }
            )
            FilterChip(
                selected = showResources,
                onClick = { showResources = true },
                label = { Text("Piezas · ${resources.size}") },
                leadingIcon = { Icon(Icons.Default.Category, null) }
            )
        }
        if (showResources) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PlaymatSearchKind.values().forEach { kind ->
                    FilterChip(
                        selected = selectedResourceKind == kind,
                        onClick = { selectedResourceKind = kind },
                        label = { Text(kind.label) }
                    )
                }
            }
        }
        if (!showResources) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selectedGroupId == null, onClick = { selectedGroupId = null }, label = { Text("Todos") })
            groups.forEach { group ->
                val count = group.memberIds.count { member -> member.startsWith("deck:") }
                FilterChip(
                    selected = selectedGroupId == group.id,
                    onClick = { selectedGroupId = if (selectedGroupId == group.id) null else group.id },
                    label = { Text("${group.name} · $count") },
                    leadingIcon = { Icon(if (group.isHidden) Icons.Default.VisibilityOff else Icons.Default.Folder, null, Modifier.size(16.dp)) }
                )
            }
            FilterChip(
                selected = selectedGroupId == UNGROUPED_FILTER,
                onClick = { selectedGroupId = if (selectedGroupId == UNGROUPED_FILTER) null else UNGROUPED_FILTER },
                label = { Text("Sin grupo") }
            )
            FilterChip(
                selected = favoritesOnly,
                onClick = { favoritesOnly = !favoritesOnly },
                label = { Text("Favoritos · $activeFavoriteCount") },
                leadingIcon = { Icon(if (favoritesOnly) Icons.Default.Star else Icons.Default.StarBorder, null, Modifier.size(16.dp)) }
            )
        }
        }
        if (!showResources && deckRefs.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text("No hay mazos vinculados a esta sesión.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (!showResources) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${filteredDecks.size} mazos", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = { filteredDecks.forEach { onSetVisible(it.stackId, true) } }) { Text("Mostrar") }
                TextButton(onClick = { filteredDecks.forEach { onSetVisible(it.stackId, false) } }) { Text("Ocultar") }
            }
            OutlinedButton(
                onClick = { showArrangeDialog = true },
                enabled = arrangeableDeckIds.isNotEmpty() || placedCardCount > 0,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.GridView, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Ordenar mesa")
            }
            Text(if (deckFrame?.enabled == true) "El asa ordena esta lista. Organizar mazos en los bordes cambia el borde y el orden de las bandejas."
                else "El asa cambia el orden de esta lista; no mueve los mazos en la mesa. Para cambiar su posición, pulsa Enfocar y arrastra la esquina del mazo. Limpia la búsqueda para reordenar la lista.",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                deckSections.forEach { section ->
                    item(key = "deck-section:${section.id}") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth().clickable {
                                collapsedGroupIds = if (section.id in collapsedGroupIds) collapsedGroupIds - section.id else collapsedGroupIds + section.id
                            }
                        ) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    when {
                                        section.isHidden -> Icons.Default.VisibilityOff
                                        section.id == FAVORITES_SECTION -> Icons.Default.Star
                                        else -> Icons.Default.Folder
                                    },
                                    null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("${section.title} · ${section.decks.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Icon(if (section.id in collapsedGroupIds) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                    contentDescription = if (section.id in collapsedGroupIds) "Expandir ${section.title}" else "Plegar ${section.title}")
                            }
                        }
                    }
                    if (section.id !in collapsedGroupIds) items(section.decks, key = { it.stackId }) { ref ->
                    val visible = placementByDeck[ref.stackId]?.isVisibleOnPlaymat ?: true
                    val count = deckCardCounts[ref.stackId] ?: 0
                    val memberships = groupIdsByDeck[ref.stackId].orEmpty()
                    val groupLabel = memberships.firstOrNull()?.let { id -> groups.firstOrNull { it.id == id }?.name }
                        ?: if (memberships.isEmpty()) "Sin grupo" else "${memberships.size} grupos"
                    Surface(shape = RoundedCornerShape(14.dp), color = if (draggingDeckId == ref.stackId)
                        MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onSetVisible(ref.stackId, !visible) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.DragIndicator,
                                contentDescription = if (canReorder) "Arrastrar para reordenar" else "Reordena desde Todos",
                                tint = if (canReorder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(48.dp).pointerInput(ref.stackId, section.id, canReorder) {
                                    if (canReorder) detectDragGesturesAfterLongPress(
                                        onDragStart = { draggingDeckId = ref.stackId; dragRemainderPx = 0f },
                                        onDragEnd = {
                                            draggingDeckId = null
                                            dragRemainderPx = 0f
                                            onReorderDecks(latestDeckOrder.value)
                                        },
                                        onDragCancel = { draggingDeckId = null; dragRemainderPx = 0f },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragRemainderPx += dragAmount.y
                                            val rowStep = with(density) { 76.dp.toPx() }
                                            val direction = if (dragRemainderPx > 0f) 1 else -1
                                            var workingOrder = latestDeckOrder.value
                                            while (kotlin.math.abs(dragRemainderPx) >= rowStep) {
                                                val sectionIds = section.decks.map { it.stackId }.toSet()
                                                val sectionOrder = workingOrder.filter { it in sectionIds }
                                                val from = sectionOrder.indexOf(ref.stackId)
                                                val to = (from + direction).coerceIn(0, sectionOrder.lastIndex)
                                                if (from != to) {
                                                    val movedSection = sectionOrder.toMutableList().also { order ->
                                                        val moved = order.removeAt(from)
                                                        order.add(to, moved)
                                                    }
                                                    val globalPositions = workingOrder.indices.filter { workingOrder[it] in sectionIds }
                                                    workingOrder = workingOrder.toMutableList().also { order ->
                                                        globalPositions.forEachIndexed { index, globalIndex ->
                                                            order[globalIndex] = movedSection[index]
                                                        }
                                                    }
                                                    deckOrder = workingOrder
                                                }
                                                dragRemainderPx -= direction * rowStep
                                            }
                                        }
                                    )
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Default.Style, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(deckNames[ref.stackId] ?: "Mazo", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                Text("$groupLabel · $count cartas", style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            IconButton(onClick = { onSetFavorite(ref.stackId, ref.stackId !in favoriteDeckIds) }) {
                                Icon(
                                    if (ref.stackId in favoriteDeckIds) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = if (ref.stackId in favoriteDeckIds) "Quitar de favoritos" else "Agregar a favoritos",
                                    tint = if (ref.stackId in favoriteDeckIds) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box {
                                IconButton(onClick = { groupMenuDeckId = ref.stackId }) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = "Mover a un grupo")
                                }
                                DropdownMenu(
                                    expanded = groupMenuDeckId == ref.stackId,
                                    onDismissRequest = { groupMenuDeckId = null }
                                ) {
                                    Text("Mover a grupo", Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    groups.forEach { group ->
                                        DropdownMenuItem(
                                            text = { Text(group.name) },
                                            leadingIcon = { Icon(Icons.Default.Folder, null) },
                                            trailingIcon = if (group.id in memberships) {{ Icon(Icons.Default.Check, null) }} else null,
                                            onClick = {
                                                onAssignDeckToGroup(ref.stackId, group.id)
                                                groupMenuDeckId = null
                                            }
                                        )
                                    }
                                    if (groups.isEmpty()) {
                                        DropdownMenuItem(text = { Text("Sin grupos todavía") }, onClick = { groupMenuDeckId = null }, enabled = false)
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Quitar de los grupos") },
                                        leadingIcon = { Icon(Icons.Default.FolderOff, null) },
                                        onClick = { onAssignDeckToGroup(ref.stackId, null); groupMenuDeckId = null }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Crear grupo con este mazo…") },
                                        leadingIcon = { Icon(Icons.Default.CreateNewFolder, null) },
                                        onClick = {
                                            groupMenuDeckId = null
                                            newGroupName = ""
                                            createGroupDeckId = ref.stackId
                                        }
                                    )
                                }
                            }
                            Icon(
                                if (visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = if (visible) "Visible en mesa" else "Oculto",
                                tint = if (visible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Checkbox(checked = visible, onCheckedChange = { onSetVisible(ref.stackId, it) })
                        }
                    }
                    }
                }
                if (filteredDecks.isEmpty()) item {
                    Text("No hay mazos en este grupo con ese nombre.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            Text("${filteredResources.size} piezas · toca para enfocar", style = MaterialTheme.typography.labelLarge)
            LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                groups.forEach { group ->
                    val groupResources = filteredResources.filter { group.id in it.groupIds }
                    val totalGroupResources = resources.count { group.id in it.groupIds }
                    val groupSearchResult = resources.firstOrNull { it.id == "group:${group.id}" }
                    item(key = "group-header:${group.id}") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth().clickable {
                                collapsedGroupIds = if (group.id in collapsedGroupIds) collapsedGroupIds - group.id else collapsedGroupIds + group.id
                            }
                        ) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (group.isHidden) Icons.Default.VisibilityOff else Icons.Default.Folder, null)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(group.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(
                                        (if (totalGroupResources == 0) "Vacío · 0 recursos" else "${groupResources.size}/$totalGroupResources recursos") + if (group.isHidden) " · oculto" else "",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                if (groupSearchResult != null) {
                                    IconButton(onClick = { onFocusResource(groupSearchResult) }) {
                                        Icon(Icons.Default.CenterFocusStrong, contentDescription = "Enfocar grupo")
                                    }
                                }
                                Icon(if (group.id in collapsedGroupIds) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                    contentDescription = if (group.id in collapsedGroupIds) "Expandir grupo" else "Plegar grupo")
                            }
                        }
                    }
                    if (group.id !in collapsedGroupIds) {
                        items(groupResources, key = { "resource:${group.id}:${it.id}" }) { result ->
                            PlaymatResourceRow(result, onFocusResource, onQuickAction, Modifier.padding(start = 12.dp))
                        }
                    }
                }
                val ungroupedResources = filteredResources.filter { it.groupIds.isEmpty() }
                item(key = "ungrouped-header") {
                    Surface(
                        shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().clickable {
                            collapsedGroupIds = if (UNGROUPED_FILTER in collapsedGroupIds) collapsedGroupIds - UNGROUPED_FILTER else collapsedGroupIds + UNGROUPED_FILTER
                        }
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.FolderOpen, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Sin grupo · ${ungroupedResources.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            Icon(if (UNGROUPED_FILTER in collapsedGroupIds) Icons.Default.ExpandMore else Icons.Default.ExpandLess, null)
                        }
                    }
                }
                if (UNGROUPED_FILTER !in collapsedGroupIds) {
                    items(ungroupedResources, key = { "resource:ungrouped:${it.id}" }) { result ->
                        PlaymatResourceRow(result, onFocusResource, onQuickAction, Modifier.padding(start = 12.dp))
                    }
                }
                if (filteredResources.isEmpty()) item {
                    Text("No se encontraron piezas.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ArrangementScopeOption(
    title: String,
    detail: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick, enabled = enabled)
        Column {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f))
            Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ArrangementModeOption(mode: PlaymatArrangement, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val selectedInk = MaterialTheme.colorScheme.primary
    val normalInk = MaterialTheme.colorScheme.onSurfaceVariant
    val selectedBackground = MaterialTheme.colorScheme.secondaryContainer
    val normalBackground = MaterialTheme.colorScheme.surfaceContainerLow
    val selectedOutline = MaterialTheme.colorScheme.primary
    val normalOutline = MaterialTheme.colorScheme.outlineVariant
    Column(
        Modifier.width(88.dp)
            .clip(shape)
            .background(if (selected) selectedBackground else normalBackground)
            .border(1.dp, if (selected) selectedOutline else normalOutline, shape)
            .clickable(onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(Modifier.fillMaxWidth().height(38.dp)) {
            val color = if (selected) selectedInk else normalInk
            val stroke = Stroke(width = 2.dp.toPx())
            fun card(x: Float, y: Float, width: Float, height: Float, angle: Float = 0f) {
                rotate(angle, pivot = Offset(x + width / 2f, y + height / 2f)) {
                    drawRoundRect(color, Offset(x, y), Size(width, height), CornerRadius(3.dp.toPx()), style = stroke)
                }
            }
            when (mode) {
                PlaymatArrangement.ROW -> {
                    val w = size.width * 0.2f; val h = size.height * 0.78f
                    repeat(3) { card(size.width * (0.04f + it * 0.31f), (size.height - h) / 2f, w, h) }
                }
                PlaymatArrangement.COLUMN -> {
                    val w = size.width * 0.32f; val h = size.height * 0.32f
                    repeat(3) { card((size.width - w) / 2f, size.height * (0.02f + it * 0.32f), w, h) }
                }
                PlaymatArrangement.FAN -> {
                    val w = size.width * 0.28f; val h = size.height * 0.7f
                    listOf(-22f, 0f, 22f).forEachIndexed { i, angle -> card(size.width * (0.18f + i * 0.2f), size.height * 0.15f, w, h, angle) }
                }
                PlaymatArrangement.DECK_WITH_DISCARD -> {
                    val w = size.width * 0.3f; val h = size.height * 0.7f
                    card(size.width * 0.16f, size.height * 0.15f, w, h)
                    card(size.width * 0.54f, size.height * 0.15f, w, h)
                }
                PlaymatArrangement.GRID -> {
                    val w = size.width * 0.2f; val h = size.height * 0.34f
                    repeat(6) { card(size.width * (0.07f + (it % 3) * 0.31f), size.height * (0.08f + (it / 3) * 0.48f), w, h) }
                }
            }
        }
        Text(
            when (mode) {
                PlaymatArrangement.GRID -> "Ajustar al espacio"
                PlaymatArrangement.ROW -> "En filas"
                PlaymatArrangement.COLUMN -> "En columnas"
                PlaymatArrangement.FAN -> "Cartas abiertas"
                PlaymatArrangement.DECK_WITH_DISCARD -> "Mazos + descarte"
            },
            style = MaterialTheme.typography.labelMedium,
            maxLines = 2,
            minLines = 2
        )
    }
}

@Composable
private fun ArrangementOrderOption(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

private fun arrangementOptions(scope: PlaymatArrangementScope): List<PlaymatArrangement> = when (scope) {
    PlaymatArrangementScope.DECKS -> listOf(PlaymatArrangement.GRID, PlaymatArrangement.ROW, PlaymatArrangement.COLUMN, PlaymatArrangement.DECK_WITH_DISCARD)
    PlaymatArrangementScope.CARDS -> listOf(PlaymatArrangement.GRID, PlaymatArrangement.ROW, PlaymatArrangement.COLUMN, PlaymatArrangement.FAN)
    else -> listOf(PlaymatArrangement.GRID, PlaymatArrangement.ROW, PlaymatArrangement.COLUMN, PlaymatArrangement.FAN, PlaymatArrangement.DECK_WITH_DISCARD)
}

private const val UNGROUPED_FILTER = "__ungrouped__"
private const val FAVORITES_SECTION = "__favorites__"

private data class DeckSection(
    val id: String,
    val title: String,
    val decks: List<SessionDeckRef>,
    val isHidden: Boolean = false
)

@Composable
private fun PlaymatResourceRow(
    result: PlaymatSearchResult,
    onFocusResource: (PlaymatSearchResult) -> Unit,
    onQuickAction: (PlaymatSearchResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val hidden = result.hiddenGroupIds.isNotEmpty()
    val canFocus = result.position != null || result.focusGroupId != null
    Surface(
        shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(resourceIcon(result.kind), null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(result.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Text(
                    "${result.kind.itemLabel} · ${result.context}" + if (hidden) " · En grupo oculto" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (hidden) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
            TextButton(onClick = { onFocusResource(result) }, enabled = canFocus) {
                val inFrame = LocalPlaymatDeckFrame.current?.enabled == true && result.kind in setOf(PlaymatSearchKind.DECK, PlaymatSearchKind.DISCARD)
                Text(if (inFrame) "Ver borde" else if (hidden) "Mostrar y enfocar" else "Enfocar", maxLines = 1)
            }
            if (!hidden && canFocus && result.kind in setOf(PlaymatSearchKind.CARD, PlaymatSearchKind.DECK, PlaymatSearchKind.DISCARD)) {
                IconButton(onClick = { onQuickAction(result) }) {
                    Icon(
                        when (result.kind) {
                            PlaymatSearchKind.CARD -> Icons.Default.OpenInNew
                            PlaymatSearchKind.DECK -> Icons.Default.AddCard
                            else -> Icons.Default.Cached
                        },
                        contentDescription = when (result.kind) {
                            PlaymatSearchKind.CARD -> "Abrir detalle"
                            PlaymatSearchKind.DECK -> "Robar carta"
                            else -> "Reintegrar descarte"
                        }
                    )
                }
            }
        }
    }
}

private fun resourceIcon(kind: PlaymatSearchKind) = when (kind) {
    PlaymatSearchKind.CARD -> Icons.Default.Style
    PlaymatSearchKind.DECK, PlaymatSearchKind.DISCARD -> Icons.Default.Layers
    PlaymatSearchKind.TOKEN -> Icons.Default.Person
    PlaymatSearchKind.CLOCK -> Icons.Default.HourglassTop
    PlaymatSearchKind.NOTE -> Icons.Default.StickyNote2
    PlaymatSearchKind.RESULT -> Icons.Default.TableChart
    PlaymatSearchKind.GROUP -> Icons.Default.Folder
    PlaymatSearchKind.CONNECTION -> Icons.Default.Share
    PlaymatSearchKind.ALL -> Icons.Default.Category
}
