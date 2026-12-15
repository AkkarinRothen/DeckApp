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
import com.deckapp.core.model.PlaymatCameraBookmark
import com.deckapp.core.model.PlaymatSurface
import com.deckapp.feature.draw.model.state.PlaymatActions

@Composable
internal fun PlaymatCameraViewsDialog(
    surface: PlaymatSurface,
    actions: PlaymatActions,
    cameraX: Float,
    cameraY: Float,
    cameraZoom: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    onApply: (Float, Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vistas guardadas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Guarda un encuadre para volver a una escena sin mover sus piezas.", style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, Modifier.weight(1f), singleLine = true, label = { Text("Nombre") }, placeholder = { Text("Personajes") })
                    IconButton(onClick = {
                        actions.onSaveCameraBookmark(
                            name,
                            (viewportWidth / 2f - cameraX) / cameraZoom,
                            (viewportHeight / 2f - cameraY) / cameraZoom,
                            cameraZoom
                        )
                        name = ""
                    }) { Icon(Icons.Default.Save, "Guardar vista") }
                }
                if (surface.cameraBookmarks.isEmpty()) Text("Todavía no guardaste vistas.")
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(surface.cameraBookmarks, key = PlaymatCameraBookmark::id) { bookmark ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CenterFocusStrong, null, tint = MaterialTheme.colorScheme.primary)
                            TextButton(onClick = {
                                val zoom = bookmark.zoom.coerceIn(0.4f, 2.5f)
                                onApply(
                                    viewportWidth / 2f - bookmark.worldCenterX * zoom,
                                    viewportHeight / 2f - bookmark.worldCenterY * zoom,
                                    zoom
                                )
                                onDismiss()
                            }, modifier = Modifier.weight(1f)) {
                                Column(horizontalAlignment = Alignment.Start) {
                                    Text(bookmark.name, maxLines = 1)
                                    Text("Zoom ${"%.1f".format(bookmark.zoom)}×", style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { actions.onDeleteCameraBookmark(bookmark.id) }) {
                                Icon(Icons.Default.DeleteOutline, "Eliminar ${bookmark.name}")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}
