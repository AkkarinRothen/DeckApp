package com.deckapp.core.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.deckapp.core.ui.theme.LocalGeneralPreferences
import com.deckapp.core.ui.util.toCoilModel

data class ReadingPage(val id: String, val title: String, val text: String, val imagePath: String? = null)

/** Local reading preferences never alter the resource or the shared game. */
@Composable
fun ComfortReadingDialog(pages: List<ReadingPage>, initialPageId: String? = null, onDismiss: () -> Unit) {
    if (pages.isEmpty()) return
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("comfortable_reading", 0) }
    var scale by remember { mutableFloatStateOf(preferences.getFloat("scale", 1.2f).coerceIn(0.9f, 2f)) }
    var pageId by rememberSaveable { mutableStateOf(initialPageId ?: pages.first().id) }
    val index = pages.indexOfFirst { it.id == pageId }.coerceAtLeast(0)
    val page = pages[index]
    val generalPreferences = LocalGeneralPreferences.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Lectura cómoda", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onDismiss) { Text("Cerrar") }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Texto ${(scale * 100).toInt()} %", style = MaterialTheme.typography.labelLarge)
                    Slider(value = scale, onValueChange = { scale = it }, onValueChangeFinished = {
                        preferences.edit().putFloat("scale", scale).apply()
                    }, valueRange = 0.9f..2f, modifier = Modifier.weight(1f))
                }
                HorizontalDivider()
                key(page.id) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(page.title, style = MaterialTheme.typography.headlineSmall)
                        page.imagePath?.let { path ->
                            var imageZoom by remember { mutableFloatStateOf(1f) }
                            var imagePan by remember { mutableStateOf(Offset.Zero) }
                            val transform = rememberTransformableState { zoomChange, panChange, _ ->
                                imageZoom = (imageZoom * zoomChange).coerceIn(1f, 5f)
                                imagePan = if (imageZoom > 1f) imagePan + panChange else Offset.Zero
                            }
                            Text("Pellizcá la imagen para ampliar", style = MaterialTheme.typography.labelMedium)
                            Box(Modifier.fillMaxWidth().height(360.dp).clipToBounds().transformable(transform)) {
                                AsyncImage(path.toCoilModel(), page.title, Modifier.fillMaxSize().graphicsLayer {
                                    scaleX = imageZoom; scaleY = imageZoom
                                    translationX = imagePan.x; translationY = imagePan.y
                                }, contentScale = ContentScale.Fit)
                            }
                            if (imageZoom > 1f) TextButton(onClick = { imageZoom = 1f; imagePan = Offset.Zero }) { Text("Restablecer imagen") }
                        }
                        CompositionLocalProvider(LocalGeneralPreferences provides generalPreferences.copy(textScale = generalPreferences.textScale * scale)) {
                            MarkdownText(page.text.ifBlank { if (page.imagePath != null) "El contenido está en la imagen. Podés ampliarla con dos dedos." else "No hay texto adicional." })
                        }
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().navigationBarsPadding(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { pageId = pages[index - 1].id }, enabled = index > 0, modifier = Modifier.heightIn(min = 48.dp)) { Text("Anterior") }
                    Text("${index + 1} / ${pages.size}", style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { pageId = pages[index + 1].id }, enabled = index < pages.lastIndex, modifier = Modifier.heightIn(min = 48.dp)) { Text("Siguiente") }
                }
            }
        }
    }
}
