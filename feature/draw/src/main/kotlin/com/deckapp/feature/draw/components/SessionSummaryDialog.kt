package com.deckapp.feature.draw.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun SessionSummaryDialog(
    sessionId: Long,
    sessionName: String,
    createDraft: suspend () -> String,
    onSaveDraft: (String) -> Unit,
    onFinish: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by rememberSaveable(sessionId) { mutableStateOf("") }
    var isLoading by remember(sessionId) { mutableStateOf(true) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(draft.toByteArray(Charsets.UTF_8))
                } ?: error("No se pudo abrir el archivo elegido.")
            }.onSuccess {
                onSaveDraft(draft)
                exportMessage = "Resumen exportado como Markdown."
            }.onFailure { error ->
                exportMessage = "No se pudo exportar: ${error.localizedMessage ?: "error de escritura"}"
            }
        }
    }

    LaunchedEffect(sessionId) {
        draft = createDraft()
        isLoading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Resumen de sesión") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Revisá y editá el borrador. La bitácora original permanece intacta.")
                if (isLoading) {
                    CircularProgressIndicator()
                    Text("Preparando borrador desde las notas y la actividad…")
                } else {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it; exportMessage = null },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp),
                        label = { Text("Resumen en Markdown") },
                        minLines = 10
                    )
                }
                exportMessage?.let { Text(it, style = androidx.compose.material3.MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val safeName = sessionName.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifBlank { "sesion" }
                            exportLauncher.launch("${safeName}_resumen.md")
                        },
                        enabled = !isLoading && draft.isNotBlank()
                    ) { Text("Exportar .md") }
                }
                TextButton(onClick = { onFinish(null) }, enabled = !isLoading) {
                    Text("Cerrar sin resumen")
                }
            }
        },
        confirmButton = {
            Button(onClick = { onFinish(draft) }, enabled = !isLoading && draft.isNotBlank()) {
                Text("Guardar y cerrar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Volver") } }
    )
}
