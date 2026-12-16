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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.deckapp.core.model.PlaymatSurface
import com.deckapp.core.model.PlaymatTableTemplate

@Composable
internal fun PlaymatTableTemplatesDialog(
    surface: PlaymatSurface,
    sessionDeckCount: Int,
    onApply: (PlaymatTableTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val store = remember(context) { PlaymatTableTemplateStore(context) }
    var custom by remember { mutableStateOf(store.load()) }
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Plantillas de mesa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Al elegir una se crea una mesa nueva con áreas, fichas y relojes ya puestos. Los mazos de la sesión ocupan los lugares en orden ($sessionDeckCount en esta sesión). Tu mesa actual no se toca.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(PlaymatTableTemplates.builtIn + custom, key = { it.id }) { template ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { onApply(template); onDismiss() }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                                    Text(template.name + if (template.builtIn) "" else " · propia", maxLines = 1)
                                    Text(
                                        if (template.description.isNotBlank()) template.description
                                        else "${template.zones.size} áreas · ${template.deckSlots.size} mazos · ${template.tokens.size} fichas · ${template.clocks.size} relojes",
                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3
                                    )
                                }
                            }
                            if (!template.builtIn) IconButton(onClick = { custom = store.delete(template.id) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Eliminar ${template.name}")
                            }
                        }
                    }
                }
                HorizontalDivider()
                Text("Guardar esta mesa como plantilla", style = MaterialTheme.typography.titleSmall)
                Text("Guarda áreas, lugares de mazo, fichas y relojes (no las cartas).", style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, modifier = Modifier.weight(1f), singleLine = true,
                        label = { Text("Nombre") }, placeholder = { Text(surface.name) })
                    IconButton(onClick = {
                        custom = store.save(PlaymatTableTemplates.fromSurface(surface, name.ifBlank { surface.name }))
                        name = ""
                    }, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.Save, contentDescription = "Guardar plantilla") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}
