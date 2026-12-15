package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deckapp.core.ui.components.ContextualHelpCard
import com.deckapp.core.ui.components.HelpTopic
import com.deckapp.core.model.PlaymatSurface
import com.deckapp.feature.draw.model.state.PlaymatActions

@Composable
internal fun PlaymatZonesDialog(
    surface: PlaymatSurface,
    actions: PlaymatActions,
    selectedMemberIds: Set<String>,
    memberLabels: Map<String, String>,
    centerX: Float,
    centerY: Float,
    onFocus: (Float, Float) -> Unit,
    onFocusMember: (String) -> Unit,
    onMoveSelectionIntoZone: (com.deckapp.core.model.PlaymatZone) -> Unit,
    onMoveSelectionOutOfZone: (com.deckapp.core.model.PlaymatZone) -> Unit,
    onArrangeZone: (com.deckapp.core.model.PlaymatZone) -> Unit,
    onSelectZoneMembers: (Set<String>) -> Unit = {},
    onDismiss: () -> Unit
) {
    var rulesZoneId by remember { mutableStateOf<String?>(null) }
    var showGenerators by remember { mutableStateOf(false) }
    var editingZoneId by remember { mutableStateOf<String?>(null) }
    var editName by remember { mutableStateOf("") }
    var showCreateZoneDialog by remember { mutableStateOf(false) }
    var createFromSelection by remember { mutableStateOf(false) }
    var selectedPurpose by remember { mutableStateOf("En juego") }
    var customPurpose by remember { mutableStateOf("") }
    var purposeMenuExpanded by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Zonas de la mesa") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ContextualHelpCard(HelpTopic.AREAS)
                OutlinedButton(onClick = { showGenerators = true }, modifier = Modifier.fillMaxWidth()) { Text("Generadores combinados") }
                if (surface.zones.isEmpty()) Text("Todavía no hay zonas.", modifier = Modifier.padding(vertical = 8.dp))
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(surface.zones, key = { it.id }) { zone ->
                        var colorMenu by remember { mutableStateOf(false) }
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CropFree, null, tint = MaterialTheme.colorScheme.primary)
                                TextButton(onClick = { onFocus(zone.x + zone.width / 2f, zone.y + zone.height / 2f) }, modifier = Modifier.weight(1f)) {
                                    Text("${zone.name} · ${zone.memberIds.size}", maxLines = 1)
                                }
                                IconButton(onClick = { actions.onTogglePlaymatZoneLock(zone.id) }) {
                                    Icon(if (zone.isLocked) Icons.Default.Lock else Icons.Default.LockOpen, contentDescription = if (zone.isLocked) "Desbloquear zona" else "Bloquear zona")
                                }
                                Box {
                                    IconButton(onClick = { colorMenu = true }) {
                                        Icon(Icons.Default.Palette, contentDescription = "Cambiar color")
                                    }
                                    DropdownMenu(expanded = colorMenu, onDismissRequest = { colorMenu = false }) {
                                        listOf("#42A5F5", "#66BB6A", "#FFA726", "#EF5350", "#AB47BC").forEach { color ->
                                            DropdownMenuItem(
                                                text = { Text(when (color) {
                                                    "#42A5F5" -> "Azul"; "#66BB6A" -> "Verde"; "#FFA726" -> "Naranja"; "#EF5350" -> "Rojo"; else -> "Violeta"
                                                }) },
                                                leadingIcon = { Icon(Icons.Default.Circle, null, tint = androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(color))) },
                                                onClick = { actions.onSetPlaymatZoneColor(zone.id, color); colorMenu = false }
                                            )
                                        }
                                    }
                                }
                                IconButton(onClick = { editingZoneId = zone.id; editName = zone.name }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Renombrar ${zone.name}")
                                }
                                IconButton(onClick = { actions.onDeletePlaymatZone(zone.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Eliminar ${zone.name}")
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = zone.moveContentsWithZone,
                                    enabled = !zone.isLocked,
                                    onCheckedChange = { actions.onSetPlaymatZoneMoveContents(zone.id, it) }
                                )
                                Text("Mover su contenido al desplazarla", style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(onClick = { actions.onSetDefaultDestination(if (surface.defaultDestinationZoneId == zone.id) null else zone.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                Text(if (surface.defaultDestinationZoneId == zone.id) "Destino actual · volver a posición habitual" else "Usar como destino de nuevas piezas")
                            }
                            OutlinedButton(
                                onClick = { onArrangeZone(zone) },
                                enabled = zone.memberIds.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.GridView, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Ordenar aquí · ${zone.memberIds.size}")
                            }
                            TextButton(onClick = { onSelectZoneMembers(zone.memberIds) }, enabled = zone.memberIds.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                Text("Seleccionar todas las piezas de esta área")
                            }
                            if (selectedMemberIds.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { onMoveSelectionIntoZone(zone) },
                                    enabled = !zone.isLocked,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.MoveDown, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Llevar selección a esta área")
                                }
                                if (zone.memberIds.any { it in selectedMemberIds }) {
                                    OutlinedButton(
                                        onClick = { onMoveSelectionOutOfZone(zone) },
                                        enabled = !zone.isLocked,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.RemoveCircleOutline, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Sacar selección del área")
                                    }
                                }
                            }
                            OutlinedButton(onClick = { rulesZoneId = zone.id }, modifier = Modifier.fillMaxWidth()) { Text("Reglas y revelado progresivo") }
                            var showMembers by remember(zone.id) { mutableStateOf(false) }
                            TextButton(onClick = { showMembers = !showMembers }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (showMembers) "Ocultar piezas" else "Ver piezas (${zone.memberIds.size})")
                            }
                            if (showMembers) {
                                Column(Modifier.heightIn(max = 150.dp).verticalScroll(rememberScrollState())) {
                                    zone.memberIds.sorted().forEach { memberId ->
                                        TextButton(onClick = { onFocusMember(memberId) }, modifier = Modifier.fillMaxWidth()) {
                                            Text(memberLabels[memberId] ?: memberId, maxLines = 1)
                                        }
                                    }
                                    if (zone.memberIds.isEmpty()) Text("Área vacía", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { actions.onTransformPlaymatSelection(zone.memberIds, com.deckapp.feature.draw.model.state.PlaymatSelectionAction.ALIGN_LEFT) },
                                    enabled = !zone.isLocked && zone.memberIds.size > 1,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Icon(Icons.Default.Straighten, null); Spacer(Modifier.width(6.dp)); Text("Alinear") }
                                OutlinedButton(
                                    onClick = { actions.onTransformPlaymatSelection(zone.memberIds, com.deckapp.feature.draw.model.state.PlaymatSelectionAction.DISTRIBUTE_HORIZONTAL) },
                                    enabled = !zone.isLocked && zone.memberIds.size > 2,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Icon(Icons.Default.SwapHoriz, null); Spacer(Modifier.width(6.dp)); Text("Repartir ↔") }
                                OutlinedButton(
                                    onClick = { actions.onTransformPlaymatSelection(zone.memberIds, com.deckapp.feature.draw.model.state.PlaymatSelectionAction.DISTRIBUTE_VERTICAL) },
                                    enabled = !zone.isLocked && zone.memberIds.size > 2,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Icon(Icons.Default.SwapVert, null); Spacer(Modifier.width(6.dp)); Text("Repartir ↕") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { selectedPurpose = "En juego"; customPurpose = ""; createFromSelection = true; showCreateZoneDialog = true }) {
                    Icon(Icons.Default.SelectAll, null); Spacer(Modifier.width(4.dp)); Text("Desde selección")
                }
                TextButton(onClick = { selectedPurpose = "En juego"; customPurpose = ""; createFromSelection = false; showCreateZoneDialog = true }) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Nueva área")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
    if (showCreateZoneDialog) AlertDialog(
        onDismissRequest = { showCreateZoneDialog = false },
        title = { Text(if (createFromSelection) "Área desde selección" else "Nueva área") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Elegí un propósito; después podés cambiar el nombre.", style = MaterialTheme.typography.bodySmall)
                Box {
                    OutlinedButton(onClick = { purposeMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (selectedPurpose == "Personalizada") "Nombre personalizado" else selectedPurpose, Modifier.weight(1f))
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(expanded = purposeMenuExpanded, onDismissRequest = { purposeMenuExpanded = false }) {
                        listOf("Mazos", "En juego", "Pendientes", "Personajes", "Personalizada").forEach { purpose ->
                            DropdownMenuItem(text = { Text(purpose) }, onClick = { selectedPurpose = purpose; purposeMenuExpanded = false })
                        }
                    }
                }
                if (selectedPurpose == "Personalizada") {
                    OutlinedTextField(value = customPurpose, onValueChange = { customPurpose = it }, label = { Text("Nombre del área") }, singleLine = true)
                }
                if (createFromSelection) Text("${selectedMemberIds.size} piezas seleccionadas", style = MaterialTheme.typography.labelMedium)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !createFromSelection || selectedMemberIds.isNotEmpty(),
                onClick = {
                    val name = if (selectedPurpose == "Personalizada") customPurpose.trim() else selectedPurpose
                    if (name.isNotBlank()) {
                        if (createFromSelection) actions.onCreatePlaymatZoneFromSelection(name, selectedMemberIds)
                        else actions.onCreatePlaymatZone(name, centerX - 260f, centerY - 170f)
                        showCreateZoneDialog = false
                    }
                }
            ) { Text("Crear") }
        },
        dismissButton = { TextButton(onClick = { showCreateZoneDialog = false }) { Text("Cancelar") } }
    )
    surface.zones.firstOrNull { it.id == rulesZoneId }?.let { zone ->
        PlaymatAreaRulesDialog(surface, zone, selectedMemberIds, memberLabels, actions) { rulesZoneId = null }
    }
    if (showGenerators) PlaymatGeneratorsDialog(surface, actions, centerX, centerY) { showGenerators = false }
    val zoneToRename = surface.zones.firstOrNull { it.id == editingZoneId }
    if (zoneToRename != null) AlertDialog(
        onDismissRequest = { editingZoneId = null },
        title = { Text("Renombrar zona") },
        text = { OutlinedTextField(value = editName, onValueChange = { editName = it }, singleLine = true, label = { Text("Nombre") }) },
        confirmButton = { TextButton(onClick = {
            actions.onRenamePlaymatZone(zoneToRename.id, editName)
            editingZoneId = null
        }, enabled = editName.isNotBlank()) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = { editingZoneId = null }) { Text("Cancelar") } }
    )
}
