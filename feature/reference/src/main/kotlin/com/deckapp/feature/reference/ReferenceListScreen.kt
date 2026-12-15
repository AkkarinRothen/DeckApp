package com.deckapp.feature.reference

import com.deckapp.core.ui.components.DeckTextButton

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.rememberLazyListState
import com.deckapp.core.ui.components.ContextualHelpCard
import com.deckapp.core.ui.components.HelpTopic
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deckapp.core.model.Manual
import com.deckapp.feature.reference.components.*
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReferenceListScreen(
    onNavigateBack: () -> Unit,
    onEditTable: (Long) -> Unit,
    onEditRule: (Long) -> Unit,
    onOpenManual: (Long) -> Unit,
    onNewTable: () -> Unit,
    onNewRule: () -> Unit,
    onOpenTable: (Long) -> Unit,
    onOpenRule: (Long) -> Unit,
    viewModel: ReferenceListViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var isSearching by rememberSaveable { mutableStateOf(false) }
    var actionId by rememberSaveable { mutableStateOf<Long?>(null) }
    var actionIsRule by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var deleteManualId by rememberSaveable { mutableStateOf<Long?>(null) }
    val tableListState = rememberLazyListState()
    val ruleListState = rememberLazyListState()
    val manualListState = rememberLazyListState()
    val selectedTable = uiState.tables.firstOrNull { it.id == actionId && !actionIsRule }
    val selectedRule = uiState.rules.firstOrNull { it.id == actionId && actionIsRule }
    val selectedName = selectedTable?.name ?: selectedRule?.title
    if (actionId != null && selectedName != null) {
        val id = actionId!!
        if (confirmDelete) {
            AlertDialog(onDismissRequest = { confirmDelete = false },
                title = { Text("¿Eliminar $selectedName?") },
                text = { Text("Esta acción elimina el contenido de la biblioteca.") },
                confirmButton = { TextButton(onClick = {
                    if (actionIsRule) viewModel.deleteRule(id) else viewModel.deleteTable(id)
                    confirmDelete = false; actionId = null
                }) { Text("Eliminar") } },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } })
        } else {
            ModalBottomSheet(onDismissRequest = { actionId = null }) {
                Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    Text(selectedName, style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { actionId = null; if (actionIsRule) onOpenRule(id) else onOpenTable(id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Ver contenido") }
                    TextButton(onClick = { actionId = null; if (actionIsRule) onEditRule(id) else onEditTable(id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Editar") }
                    TextButton(onClick = {
                        val isRule = actionIsRule
                        actionId = null
                        scope.launch {
                            try {
                                val text = viewModel.textForSharing(id, isRule)
                                if (text != null) context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text)
                                }, "Compartir contenido"))
                                else snackbar.showSnackbar("Este contenido ya no está disponible.")
                            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                            catch (_: Exception) { snackbar.showSnackbar("No se pudo compartir el contenido.") }
                        }
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Compartir") }
                    val pinned = selectedRule?.isPinned ?: selectedTable?.isPinned ?: false
                    TextButton(onClick = {
                        if (actionIsRule) viewModel.togglePinnedRule(id, !pinned) else viewModel.togglePinnedTable(id, !pinned)
                        actionId = null
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if (pinned) "Quitar de favoritos" else "Añadir a favoritos") }
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }

    uiState.manuals.firstOrNull { it.id == deleteManualId }?.let { manual ->
        AlertDialog(onDismissRequest = { deleteManualId = null },
            title = { Text("¿Quitar ${manual.title}?") },
            text = { Text("Se quitará de la biblioteca. El archivo PDF se conserva.") },
            confirmButton = { TextButton(onClick = { viewModel.deleteManual(manual); deleteManualId = null }) { Text("Quitar") } },
            dismissButton = { TextButton(onClick = { deleteManualId = null }) { Text("Cancelar") } })
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            uri?.let {
                // Por ahora usamos el nombre del archivo como título
                viewModel.addManual(it.lastPathSegment ?: "Manual", it.toString(), "General")
            }
        }
    )

    if (uiState.showStarterPackDialog) {
        StarterPackDialog(
            packs = uiState.availablePacks,
            onDismiss = { viewModel.setShowStarterPackDialog(false) },
            onInstall = viewModel::installPack,
            onRemove = viewModel::removePack
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    if (isSearching) {
                        TextField(
                            value = uiState.searchQuery,
                            onValueChange = viewModel::onSearchQueryChanged,
                            placeholder = { Text("Buscar...") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent
                            )
                        )
                    } else {
                        Text("Referencias")
                    }
                },
                navigationIcon = {
                    IconButton(onClick = if (isSearching) { { isSearching = false; viewModel.onSearchQueryChanged("") } } else onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                    }
                },
                actions = {
                    IconButton(onClick = { isSearching = !isSearching }) {
                        Icon(Icons.Default.Search, contentDescription = "Buscar")
                    }
                    IconButton(onClick = { viewModel.setShowStarterPackDialog(true) }) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "Packs de inicio")
                    }
                }
            )
        },
        floatingActionButton = {
            if (uiState.activePage == 2) {
                FloatingActionButton(onClick = { pdfLauncher.launch(arrayOf("application/pdf")) }) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = "Añadir manual")
                }
            } else {
                ReferenceSpeedDial(
                    onNewTableClick = onNewTable,
                    onNewRuleClick = onNewRule
                )
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            ContextualHelpCard(HelpTopic.CONSULT, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            SystemFilterBar(
                availableSystems = uiState.availableSystems,
                activeFilters = uiState.activeSystemFilters,
                onToggleFilter = viewModel::toggleSystemFilter
            )

            TabRow(selectedTabIndex = uiState.activePage) {
                Tab(
                    selected = uiState.activePage == 0,
                    onClick = { viewModel.setPage(0) },
                    text = { Text("Tablas") }
                )
                Tab(
                    selected = uiState.activePage == 1,
                    onClick = { viewModel.setPage(1) },
                    text = { Text("Reglas") }
                )
                Tab(
                    selected = uiState.activePage == 2,
                    onClick = { viewModel.setPage(2) },
                    text = { Text("Manuales") }
                )
            }

            if (uiState.isLoading) {
                CircularProgressIndicator(Modifier.padding(24.dp))
            } else when (uiState.activePage) {
                0 -> LazyColumn(
                    state = tableListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.tables, key = { it.id }) { table ->
                        ReferenceTableCard(
                            table = table,
                            onClick = { onOpenTable(table.id) },
                            onLongClick = { actionIsRule = false; actionId = table.id },
                            onOptions = { actionIsRule = false; actionId = table.id }
                        )
                    }
                }
                1 -> LazyColumn(
                    state = ruleListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.rules, key = { it.id }) { rule ->
                        SystemRuleCard(
                            rule = rule,
                            onClick = { onOpenRule(rule.id) },
                            onLongClick = { actionIsRule = true; actionId = rule.id },
                            onOptions = { actionIsRule = true; actionId = rule.id }
                        )
                    }
                }
                2 -> LazyColumn(
                    state = manualListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.manuals.isEmpty()) {
                        item {
                            Text(
                                "No has añadido manuales todavía. Pulsa el botón + para añadir un archivo PDF.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(uiState.manuals, key = { it.id }) { manual ->
                        ManualItemCard(
                            manual = manual,
                            onClick = { onOpenManual(manual.id) },
                            onDelete = { deleteManualId = manual.id }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualItemCard(
    manual: Manual,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.PictureAsPdf,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(manual.title, style = MaterialTheme.typography.titleMedium)
                Text(manual.gameSystem, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
fun StarterPackDialog(
    packs: List<StarterPackInfo>,
    onDismiss: () -> Unit,
    onInstall: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Packs de Inicio") },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                item {
                    Text("Añade tablas y reglas predefinidas para sistemas populares.")
                    Spacer(Modifier.height(16.dp))
                }
                items(packs) { pack ->
                    PackItem(pack.displayName, pack.assetName, pack.isInstalled, onInstall, onRemove)
                }
            }
        },
        confirmButton = {
            DeckTextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@Composable
fun PackItem(
    name: String,
    assetName: String,
    isInstalled: Boolean,
    onInstall: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    ListItem(
        headlineContent = { Text(name) },
        supportingContent = { Text(if (isInstalled) "Instalado" else "Disponible") },
        trailingContent = {
            Row {
                if (isInstalled) {
                    IconButton(onClick = { onRemove(assetName) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Quitar", tint = MaterialTheme.colorScheme.error)
                    }
                    DeckTextButton(onClick = { onInstall(assetName) }) { Text("Actualizar") }
                } else {
                    DeckTextButton(onClick = { onInstall(assetName) }) { Text("Instalar") }
                }
            }
        }
    )
}
