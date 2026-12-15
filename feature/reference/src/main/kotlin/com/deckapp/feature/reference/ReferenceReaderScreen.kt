package com.deckapp.feature.reference

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deckapp.core.domain.repository.ReferenceRepository
import com.deckapp.core.model.ReferenceTable
import com.deckapp.core.model.SystemRule
import com.deckapp.core.ui.components.MarkdownText
import com.deckapp.core.ui.components.ComfortReadingDialog
import com.deckapp.core.ui.components.ReadingPage
import com.deckapp.feature.reference.components.ReferenceTableGrid
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReferenceReadingState(val table: ReferenceTable? = null, val rule: SystemRule? = null, val loading: Boolean = true, val error: String? = null)

@HiltViewModel
class ReferenceReaderViewModel @Inject constructor(private val repository: ReferenceRepository) : ViewModel() {
    private val state = MutableStateFlow(ReferenceReadingState())
    val uiState = state.asStateFlow()
    private var loadJob: Job? = null
    fun load(id: Long, isRule: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val current = state.value
            val sameResource = if (isRule) current.rule?.id == id else current.table?.id == id
            state.value = if (sameResource) current.copy(error = null) else ReferenceReadingState()
            try {
                val table = if (isRule) null else repository.getReferenceTableWithRows(id)
                val rule = if (isRule) repository.getRuleById(id) else null
                state.value = ReferenceReadingState(table, rule, loading = false, error = if (table == null && rule == null) "Este contenido ya no está disponible." else null)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { state.value = ReferenceReadingState(loading = false, error = "No se pudo abrir el contenido.") }
        }
    }
    fun togglePinned() = viewModelScope.launch {
        val current = state.value
        current.table?.let { table ->
            repository.updateTablePinned(table.id, !table.isPinned)
            state.value = current.copy(table = table.copy(isPinned = !table.isPinned))
        }
        current.rule?.let { rule ->
            repository.updateRulePinned(rule.id, !rule.isPinned)
            state.value = current.copy(rule = rule.copy(isPinned = !rule.isPinned))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReferenceReaderScreen(id: Long, isRule: Boolean, onBack: () -> Unit, onEdit: () -> Unit, viewModel: ReferenceReaderViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showComfortReading by androidx.compose.runtime.saveable.rememberSaveable(id, isRule) { mutableStateOf(false) }
    if (showComfortReading) {
        val pages = state.rule?.let { listOf(ReadingPage("rule:${it.id}", it.title, it.content)) }
            ?: state.table?.let { table ->
                listOf(ReadingPage("intro", table.name, table.description)) + table.rows.mapIndexed { index, row ->
                    ReadingPage("row:$index", "${table.name} · fila ${index + 1}", row.cells.mapIndexed { col, text ->
                        "**${table.columns.getOrNull(col)?.header.orEmpty()}**\n\n$text"
                    }.joinToString("\n\n"))
                }
            }.orEmpty()
        ComfortReadingDialog(pages, onDismiss = { showComfortReading = false })
    }
    LaunchedEffect(id, isRule) { viewModel.load(id, isRule) }
    Scaffold(topBar = {
        TopAppBar(title = { Text(state.rule?.title ?: state.table?.name ?: "Consulta") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") } },
            actions = {
                if (state.table != null || state.rule != null) {
                    IconButton(onClick = { showComfortReading = true }) { Icon(Icons.Default.MenuBook, "Lectura cómoda") }
                    val pinned = state.table?.isPinned ?: state.rule?.isPinned ?: false
                    IconButton(onClick = { viewModel.togglePinned() }) { Icon(if (pinned) Icons.Default.PushPin else Icons.Default.StarBorder, if (pinned) "Quitar de favoritos" else "Fijar en favoritos") }
                    TextButton(onClick = onEdit) { Icon(Icons.Default.Edit, null); Spacer(Modifier.width(4.dp)); Text("Editar") }
                }
            })
    }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.error != null -> Text(state.error.orEmpty(), Modifier.padding(24.dp))
                state.table != null -> Column(Modifier.fillMaxSize().padding(16.dp)) {
                    val table = state.table!!
                    Text("${table.gameSystem} · ${table.category}", style = MaterialTheme.typography.labelLarge)
                    if (table.description.isNotBlank()) MarkdownText(table.description, Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState()).padding(vertical = 8.dp))
                    ReferenceTableGrid(table, Modifier.weight(1f))
                }
                state.rule != null -> Column(Modifier.widthIn(max = 760.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val rule = state.rule!!
                    Text("${rule.gameSystem} · ${rule.category}", style = MaterialTheme.typography.labelLarge)
                    MarkdownText(rule.content)
                }
            }
        }
    }
}
