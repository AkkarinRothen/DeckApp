package com.deckapp.feature.tables

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TableReaderScreen(tableId: Long, sessionId: Long?, onBack: () -> Unit, onEdit: () -> Unit, viewModel: TablesViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(tableId, sessionId) { viewModel.setSessionId(sessionId); viewModel.openTableForReading(tableId) }
    LaunchedEffect(state.activeTable?.id, sessionId) { if (state.activeTable != null && sessionId != null) viewModel.loadRecentResults(sessionId) }
    LaunchedEffect(state.snackbarMessage) { state.snackbarMessage?.let { snackbar.showSnackbar(it); viewModel.clearSnackbar() } }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Consultar tabla") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") } },
            actions = {
                state.activeTable?.let { table ->
                    val pinned = state.tables.firstOrNull { it.id == table.id }?.isPinned ?: table.isPinned
                    IconButton(onClick = { viewModel.togglePin(table.copy(isPinned = pinned)) }) {
                        Icon(if (pinned) Icons.Default.PushPin else Icons.Default.StarBorder, if (pinned) "Quitar de favoritos" else "Fijar en favoritos")
                    }
                }
            })
    }, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            when {
                state.tableReaderLoading -> CircularProgressIndicator()
                state.tableReaderError != null -> Text(state.tableReaderError.orEmpty(), Modifier.padding(24.dp))
                state.activeTable != null -> {
                    val table = state.activeTable!!
                    TableDetailSheet(table = table, lastResult = state.lastResult?.takeIf { it.tableId == table.id },
                        recentResults = state.recentResults, batchResults = state.lastBatchResults,
                        isRolling = state.isRolling, autoRollOnOpen = false, embedded = true,
                        onRoll = { count -> viewModel.rollTable(table.id, sessionId, count) }, onEdit = onEdit,
                        onSendToNotes = if (sessionId != null) { name, text -> viewModel.logRollToNotes(name, text) } else null,
                        onSelectEntry = if (sessionId != null) { index, die -> viewModel.selectTableEntry(table.id, index, sessionId, die) } else null,
                        onDismiss = onBack)
                }
            }
        }
    }
}
