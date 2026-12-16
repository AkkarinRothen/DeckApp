package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deckapp.core.model.PlaymatSurface
import com.deckapp.feature.draw.model.state.PlaymatActions

@Composable
internal fun PlaymatLayoutsDialog(
    surface: PlaymatSurface,
    actions: PlaymatActions,
    sessionDeckIds: List<Long> = emptyList(),
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var showTemplates by remember { mutableStateOf(false) }
    if (showTemplates) PlaymatTableTemplatesDialog(
        surface = surface,
        sessionDeckCount = sessionDeckIds.size,
        onApply = { template -> actions.onApplyTableTemplate(PlaymatTableTemplates.instantiate(template, sessionDeckIds)); onDismiss() },
        onDismiss = { showTemplates = false }
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Disposiciones guardadas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Guarda la posición actual de las piezas para recuperarla durante la partida.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = { showTemplates = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(Icons.Default.GridView, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Plantillas de mesa (Combate, Exploración, Tarot…)")
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("Nombre") },
                        placeholder = { Text("Exploración") }
                    )
                    IconButton(onClick = {
                        actions.onSavePlaymatLayout(newName)
                        newName = ""
                    }) {
                        Icon(Icons.Default.Save, contentDescription = "Guardar disposición")
                    }
                }
                if (surface.savedLayouts.isEmpty()) Text("Todavía no guardaste disposiciones.")
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(surface.savedLayouts, key = { it.id }) { layout ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DashboardCustomize, null, tint = MaterialTheme.colorScheme.primary)
                            TextButton(onClick = {
                                actions.onApplyPlaymatLayout(layout.id)
                                onDismiss()
                            }, modifier = Modifier.weight(1f)) {
                                Column(horizontalAlignment = Alignment.Start) {
                                    Text(layout.name, maxLines = 1)
                                    Text("${layout.positions.size} piezas guardadas", style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { actions.onDeletePlaymatLayout(layout.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Eliminar ${layout.name}")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}
