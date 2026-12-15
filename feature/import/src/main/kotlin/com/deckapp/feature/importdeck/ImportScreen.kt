package com.deckapp.feature.importdeck

import com.deckapp.core.ui.components.DeckCard
import com.deckapp.core.ui.components.DeckButton
import com.deckapp.core.ui.components.DeckOutlinedButton

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deckapp.core.model.*
import com.deckapp.core.ui.components.ErrorCard
import com.deckapp.core.ui.components.PdfThumbnailBrowser
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    onBack: () -> Unit,
    onImportSuccess: (deckId: Long) -> Unit,
    viewModel: DeckImportViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose {
            viewModel.clearPreviews()
        }
    }

    LaunchedEffect(uiState.importedDeckId) {
        uiState.importedDeckId?.let { onImportSuccess(it) }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? -> uri?.let { viewModel.onFolderSelected(it) } }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> uri?.let { viewModel.onPdfSelected(it) } }

    val multiplePdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> viewModel.onPdfsSelected(uris) }

    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> uri?.let { viewModel.onZipSelected(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Importar mazo") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (uiState.phase) {
                DeckImportPhase.SELECT_SOURCE -> SourceSelectionPhase(
                    recentPdfs = uiState.recentPdfs,
                    browsedPdfs = uiState.browsedPdfs,
                    onRenderThumbnail = { viewModel.renderThumbnail(it) },
                    onSelectFolder = {
                        viewModel.selectSource(DeckImportSource.FOLDER)
                        folderPickerLauncher.launch(null)
                    },
                    onSelectPdf = {
                        viewModel.selectSource(DeckImportSource.PDF)
                        pdfPickerLauncher.launch(arrayOf("application/pdf"))
                    },
                    onSelectMultiplePdfs = {
                        viewModel.selectSource(DeckImportSource.PDF)
                        multiplePdfPickerLauncher.launch(arrayOf("application/pdf"))
                    },
                    onSelectZip = {
                        viewModel.selectSource(DeckImportSource.ZIP)
                        zipPickerLauncher.launch(arrayOf("application/zip"))
                    },
                    onOpenFolder = {
                        folderPickerLauncher.launch(null)
                    },
                    onPdfSelectedFromBrowser = { uri ->
                        viewModel.onPdfSelected(uri)
                    }
                )

                DeckImportPhase.CONFIGURE -> ConfigurePhase(
                    uiState = uiState,
                    onDeckNameChange = { viewModel.updateDeckName(it) },
                    onContentModeChange = { viewModel.updateDefaultContentMode(it) },
                    onPdfLayoutModeChange = { viewModel.updatePdfLayoutMode(it) },
                    onPdfGridColsChange = { viewModel.updatePdfGridCols(it) },
                    onPdfGridRowsChange = { viewModel.updatePdfGridRows(it) },
                    onPdfSkipPagesChange = { viewModel.updatePdfSkipPages(it) },
                    onPdfStartPageChange = { viewModel.updatePdfStartPage(it) },
                    onPdfEndPageChange = { viewModel.updatePdfEndPage(it) },
                    onResetPdfPageRange = { viewModel.resetPdfPageRange() },
                    onApplyPdfTemplate = { viewModel.applyPdfTemplate(it) },
                    onSavePdfTemplate = viewModel::saveCurrentPdfTemplate,
                    onDeletePdfTemplate = viewModel::deleteSavedPdfTemplate,
                    onPdfAutoTrimCellsChange = { viewModel.updatePdfAutoTrimCells(it) },
                    onPdfSplitRatioChange = { viewModel.updatePdfSplitRatio(it) },
                    // Para PDF → vista previa antes de importar
                    // Para carpeta → importar directo
                    onPreview = { viewModel.generatePreview() },
                    onStartImport = { viewModel.startImport() }
                )

                DeckImportPhase.PREVIEW -> PreviewPhase(
                    bitmaps = uiState.previewCardBitmaps,
                    isLoading = uiState.isGeneratingPreview,
                    pageCount = uiState.pdfPageCount,
                    startPage = uiState.pdfStartPage,
                    endPage = uiState.pdfEndPage ?: (if (uiState.pdfPageCount > 0) uiState.pdfPageCount else 1),
                    gridCols = uiState.pdfGridCols,
                    gridRows = uiState.pdfGridRows,
                    layoutMode = uiState.pdfLayoutMode,
                    estimatedCards = viewModel.calculateEstimatedCards(uiState),
                    batchCount = uiState.batchPdfUris.size,
                    onConfirm = { viewModel.startImport() },
                    onBack = { viewModel.backToConfigure() }
                )

                DeckImportPhase.IMPORTING -> ImportingPhase(
                    progress = uiState.importProgress,
                    cardCount = uiState.importedCardCount,
                    totalCount = uiState.totalItemsToImport
                )

                DeckImportPhase.SUCCESS -> SuccessPhase(
                    cardCount = uiState.importedCardCount,
                    deckName = uiState.deckName,
                    deckCount = uiState.importedDeckCount,
                    failedFiles = uiState.failedFiles
                )
            }

            // Tarjeta de error con botón copiar
            uiState.errorMessage?.let { msg ->
                ErrorCard(
                    message = msg,
                    onDismiss = { viewModel.clearError() }
                )
            }
        }
    }
}

@Composable
private fun SourceSelectionPhase(
    recentPdfs: List<Pair<Uri, String>>,
    browsedPdfs: List<Pair<Uri, String>>,
    onRenderThumbnail: suspend (Uri) -> Bitmap?,
    onSelectFolder: () -> Unit,
    onSelectPdf: () -> Unit,
    onSelectMultiplePdfs: () -> Unit,
    onSelectZip: () -> Unit,
    onOpenFolder: () -> Unit,
    onPdfSelectedFromBrowser: (Uri) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("¿Desde dónde importás el mazo?", style = MaterialTheme.typography.titleMedium)
        
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedCard(
                onClick = onSelectFolder,
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.FolderOpen, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                    Text("Carpeta", style = MaterialTheme.typography.labelMedium)
                }
            }
            
            OutlinedCard(
                onClick = onSelectPdf,
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.PictureAsPdf, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(32.dp))
                    Text("PDF", style = MaterialTheme.typography.labelMedium)
                }
            }

            OutlinedCard(
                onClick = onSelectZip,
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.Inventory2, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(32.dp))
                    Text("ZIP", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        DeckOutlinedButton(onClick = onSelectMultiplePdfs, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.PictureAsPdf, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Importar varios PDFs con la misma plantilla")
        }

        PdfThumbnailBrowser(
            recentPdfs = recentPdfs,
            browsedPdfs = browsedPdfs,
            onRenderPage = onRenderThumbnail,
            onPdfSelected = onPdfSelectedFromBrowser,
            onOpenFolder = onOpenFolder
        )
    }
}

@Composable
private fun ConfigurePhase(
    uiState: DeckImportUiState,
    onDeckNameChange: (String) -> Unit,
    onContentModeChange: (CardContentMode) -> Unit,
    onPdfLayoutModeChange: (PdfLayoutMode) -> Unit,
    onPdfGridColsChange: (Int) -> Unit,
    onPdfGridRowsChange: (Int) -> Unit,
    onPdfSkipPagesChange: (Int) -> Unit,
    onPdfStartPageChange: (Int) -> Unit,
    onPdfEndPageChange: (Int?) -> Unit,
    onResetPdfPageRange: () -> Unit,
    onApplyPdfTemplate: (PdfGridTemplate) -> Unit,
    onSavePdfTemplate: (String) -> Unit,
    onDeletePdfTemplate: (String) -> Unit,
    onPdfAutoTrimCellsChange: (Boolean) -> Unit,
    onPdfSplitRatioChange: (Float) -> Unit,
    onPreview: () -> Unit,
    onStartImport: () -> Unit
) {
    var showSaveTemplateDialog by rememberSaveable { mutableStateOf(false) }
    var newTemplateName by rememberSaveable { mutableStateOf("") }
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                if (uiState.batchPdfUris.size > 1) "Importación por lote" else "Paso final: Nombre del mazo",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            if (uiState.batchPdfUris.size > 1) {
                Text(
                    "Se crearán ${uiState.batchPdfUris.size} mazos, uno por archivo, usando los mismos ajustes de importación.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                OutlinedTextField(
                    value = uiState.deckName,
                    onValueChange = onDeckNameChange,
                    label = { Text("Nombre del mazo") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }
    }

    // PDF layout config
    if (uiState.source == DeckImportSource.PDF) {
        HorizontalDivider()

        // Advertencia de almacenamiento si queda poco espacio
        uiState.storageWarning?.let { warning ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = "Alerta",
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        warning,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        // Plantillas rápidas de rejilla
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    "Plantillas rápidas de rejilla",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(PDF_PRESET_TEMPLATES) { template ->
                    val isSelected = uiState.selectedTemplateId == template.id
                    FilterChip(
                        selected = isSelected,
                        onClick = { onApplyPdfTemplate(template) },
                        label = { Text(template.name) },
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(14.dp)) }
                        } else null
                    )
                }
            }
            if (uiState.savedPdfTemplates.isNotEmpty()) {
                Text("Mis plantillas", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(uiState.savedPdfTemplates, key = { it.id }) { template ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(
                                selected = uiState.selectedTemplateId == template.id,
                                onClick = { onApplyPdfTemplate(template) },
                                label = { Text(template.name) }
                            )
                            IconButton(onClick = { onDeletePdfTemplate(template.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Eliminar ${template.name}")
                            }
                        }
                    }
                }
            }
            TextButton(onClick = { newTemplateName = ""; showSaveTemplateDialog = true }) {
                Icon(Icons.Default.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Guardar estos ajustes como plantilla")
            }
        }

        Text("Layout del PDF", style = MaterialTheme.typography.labelLarge)

        uiState.pdfPreviewBitmap?.let { bitmap ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Preview PDF",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
                
                if (uiState.pdfLayoutMode == PdfLayoutMode.SIDE_BY_SIDE) {
                    // Dibujar línea de corte vertical
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val lineX = size.width * uiState.pdfSideBySideSplitRatio
                        drawLine(
                            color = Color.Red,
                            start = androidx.compose.ui.geometry.Offset(lineX, 0f),
                            end = androidx.compose.ui.geometry.Offset(lineX, size.height),
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                        )
                    }
                }
            }
        }

        val pdfLayouts = listOf(
            PdfLayoutMode.ALTERNATING_PAGES to Triple(
                "Páginas alternadas",
                "Pág 1=frente, pág 2=dorso, pág 3=frente…",
                "2 caras por carta"
            ),
            PdfLayoutMode.SIDE_BY_SIDE to Triple(
                "Imagen | Descripción (mismo lado)",
                "Izquierda=imagen, derecha=texto/stats",
                "2 caras — ideal para NPCs, bestiarios"
            ),
            PdfLayoutMode.GRID to Triple(
                "Grilla N×M por página",
                "Print-and-play estándar, varias cartas por página",
                "1 cara por carta"
            ),
            PdfLayoutMode.FIRST_HALF_FRONTS to Triple(
                "Primera mitad frentes, segunda dorsos",
                "Págs 1..N=frentes, págs N+1..2N=dorsos",
                "2 caras por carta"
            )
        )
        pdfLayouts.forEach { (mode, info) ->
            val (title, subtitle, badge) = info
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                RadioButton(
                    selected = uiState.pdfLayoutMode == mode,
                    onClick = { onPdfLayoutModeChange(mode) }
                )
                Column(modifier = Modifier.weight(1f).padding(top = 12.dp)) {
                    Text(title, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (uiState.pdfLayoutMode == mode) {
                        Spacer(Modifier.height(2.dp))
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        // Grilla disponible en todos los modos — el significado varía por modo
        Spacer(Modifier.height(4.dp))
        val gridHint = when (uiState.pdfLayoutMode) {
            PdfLayoutMode.GRID ->
                "Cartas por página: ${uiState.pdfGridCols} × ${uiState.pdfGridRows} = ${uiState.pdfGridCols * uiState.pdfGridRows} cartas/pág"
            PdfLayoutMode.SIDE_BY_SIDE ->
                "Pares por página: ${uiState.pdfGridCols} × ${uiState.pdfGridRows} = ${uiState.pdfGridCols * uiState.pdfGridRows} cartas/pág"
            PdfLayoutMode.ALTERNATING_PAGES ->
                "Cartas por página-par: ${uiState.pdfGridCols} × ${uiState.pdfGridRows} = ${uiState.pdfGridCols * uiState.pdfGridRows} cartas/pág"
            PdfLayoutMode.FIRST_HALF_FRONTS ->
                "Cartas por página: ${uiState.pdfGridCols} × ${uiState.pdfGridRows} = ${uiState.pdfGridCols * uiState.pdfGridRows} cartas/pág"
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(
                value = uiState.pdfGridCols,
                onValueChange = onPdfGridColsChange,
                label = "Columnas",
                modifier = Modifier.weight(1f)
            )
            NumberField(
                value = uiState.pdfGridRows,
                onValueChange = onPdfGridRowsChange,
                label = "Filas",
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            gridHint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(Modifier.height(8.dp))

        // Selector de rango de páginas ergonómico
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Rango de páginas a procesar",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (uiState.pdfPageCount > 0) {
                        TextButton(
                            onClick = onResetPdfPageRange,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("Todas (1..${uiState.pdfPageCount})", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NumberField(
                        value = uiState.pdfStartPage,
                        onValueChange = onPdfStartPageChange,
                        label = "Desde pág.",
                        modifier = Modifier.weight(1f),
                        min = 1
                    )
                    NumberField(
                        value = uiState.pdfEndPage ?: (if (uiState.pdfPageCount > 0) uiState.pdfPageCount else 1),
                        onValueChange = onPdfEndPageChange,
                        label = "Hasta pág.",
                        modifier = Modifier.weight(1f),
                        min = 1
                    )
                }

                val start = uiState.pdfStartPage
                val end = uiState.pdfEndPage ?: uiState.pdfPageCount
                if (end > 0 && start > end) {
                    Text(
                        "La página inicial no puede ser mayor que la página final.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    val totalRange = if (end > 0) (end - start + 1).coerceAtLeast(0) else 0
                    Text(
                        "Páginas $start a $end ($totalRange pág${if (totalRange != 1) "s" else ""}) seleccionadas para extracción.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text("Recortar bordes blancos", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Elimina el espacio sobrante alrededor de cada carta",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = uiState.pdfAutoTrimCells,
                onCheckedChange = onPdfAutoTrimCellsChange
            )
        }

        if (uiState.pdfLayoutMode == PdfLayoutMode.SIDE_BY_SIDE) {
            Spacer(Modifier.height(8.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Calibrar punto de corte", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${(uiState.pdfSideBySideSplitRatio * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = uiState.pdfSideBySideSplitRatio,
                    onValueChange = onPdfSplitRatioChange,
                    valueRange = 0.15f..0.85f,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Ajustá esta línea si el frente y el dorso no están centrados (por márgenes o gutters).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Content mode for all cards in deck
    HorizontalDivider()
    Text("Tipo de contenido", style = MaterialTheme.typography.labelLarge)

    // Para layouts de 2 caras, ofrecer opciones de cara doble; para grilla, solo de 1 cara.
    val isTwoFaceLayout = uiState.source == DeckImportSource.PDF &&
            uiState.pdfLayoutMode != PdfLayoutMode.GRID

    val contentModes = if (isTwoFaceLayout) {
        listOf(
            CardContentMode.DOUBLE_SIDED_FULL to "Dos caras completas" to
                "Tocá la carta para girarla y ver la otra cara",
            CardContentMode.IMAGE_ONLY to "Solo cara delantera" to
                "Ignora el dorso, solo importa la imagen frontal",
            CardContentMode.REVERSIBLE to "Reversible (tarot / oracle)" to
                "Misma imagen, texto derecho e invertido"
        )
    } else {
        listOf(
            CardContentMode.IMAGE_ONLY to "Solo imagen" to
                "Imagen full-screen con pinch-zoom",
            CardContentMode.IMAGE_WITH_TEXT to "1 opción (imagen + texto)" to
                "Una pista por carta; podés completar su texto al editarla",
            CardContentMode.TOP_BOTTOM_SPLIT to "2 opciones (arriba / abajo)" to
                "Cada carta ofrece dos resultados; podés elegir uno o tirarlo al azar",
            CardContentMode.FOUR_EDGE_CUES to "4 opciones (orientaciones)" to
                "Cada carta ofrece cuatro pistas; podés elegir una o tirarla al azar",
            CardContentMode.REVERSIBLE to "Reversible (tarot / oracle)" to
                "Misma imagen, texto derecho e invertido"
        )
    }
    contentModes.forEach { (modeAndLabel, description) ->
        val (mode, label) = modeAndLabel
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            RadioButton(
                selected = uiState.defaultContentMode == mode,
                onClick = { onContentModeChange(mode) }
            )
            Column(modifier = Modifier.weight(1f).padding(top = 12.dp)) {
                Text(label, style = MaterialTheme.typography.bodyMedium)
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (uiState.source == DeckImportSource.PDF) {
        // PDF: primero previsualizar, luego confirmar
        val lastPage = uiState.pdfEndPage ?: uiState.pdfPageCount
        val validRange = uiState.pdfPageCount <= 0 ||
            (uiState.pdfStartPage in 1..uiState.pdfPageCount && lastPage in uiState.pdfStartPage..uiState.pdfPageCount)
        DeckButton(
            onClick = onPreview,
            modifier = Modifier.fillMaxWidth(),
            enabled = validRange && (uiState.deckName.isNotBlank() || uiState.batchPdfUris.isNotEmpty())
        ) {
            Text(if (uiState.batchPdfUris.size > 1) "Vista previa del primero" else "Vista previa")
        }
    } else {
        // Carpeta: importar directamente
        DeckButton(
            onClick = onStartImport,
            modifier = Modifier.fillMaxWidth(),
            enabled = uiState.deckName.isNotBlank() || uiState.batchPdfUris.isNotEmpty()
        ) {
            Text("Importar")
        }
    }

    if (showSaveTemplateDialog) {
        AlertDialog(
            onDismissRequest = { showSaveTemplateDialog = false },
            title = { Text("Guardar plantilla PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTemplateName,
                        onValueChange = { newTemplateName = it.take(40) },
                        label = { Text("Nombre") },
                        singleLine = true
                    )
                    Text(
                        "Se guardarán el formato, la grilla, el rango de páginas, el recorte y el modo de contenido en este dispositivo.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onSavePdfTemplate(newTemplateName); showSaveTemplateDialog = false },
                    enabled = newTemplateName.isNotBlank()
                ) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { showSaveTemplateDialog = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun PreviewPhase(
    bitmaps: List<android.graphics.Bitmap>,
    isLoading: Boolean,
    pageCount: Int,
    startPage: Int,
    endPage: Int,
    gridCols: Int,
    gridRows: Int,
    layoutMode: PdfLayoutMode,
    estimatedCards: Int,
    batchCount: Int,
    onConfirm: () -> Unit,
    onBack: () -> Unit
) {
    val totalRange = (endPage - startPage + 1).coerceAtLeast(0)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Vista previa de cartas", style = MaterialTheme.typography.titleMedium)

        val previewNote = when {
            batchCount > 1 -> "La vista previa corresponde al primer PDF. Se importarán $batchCount archivos con esta misma configuración; el rango de páginas se ajustará a cada documento."
            layoutMode == PdfLayoutMode.SIDE_BY_SIDE ->
                "Páginas $startPage a $endPage ($totalRange pág${if (totalRange != 1) "s" else ""}). Pares frente/dorso. ~$estimatedCards cartas estimadas."
            else ->
                "Páginas $startPage a $endPage ($totalRange pág${if (totalRange != 1) "s" else ""}). Mostrando las primeras ${bitmaps.size} de ~$estimatedCards cartas estimadas."
        }
        Text(
            previewNote,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (isLoading) {
            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator()
                    Text("Generando previsualización…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else if (bitmaps.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                Text("No se pudieron generar previsualizaciones.", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(2.dp)
            ) {
                itemsIndexed(bitmaps) { _, bitmap ->
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.7f)
                            .clip(RoundedCornerShape(4.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        // Acciones
        DeckButton(
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading
        ) {
            Text(if (batchCount > 1) "Importar $batchCount PDFs" else "Importar ($estimatedCards cartas aprox.)")
        }
        DeckOutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Ajustar configuración")
        }
    }
}

/**
 * Campo numérico sin interferencia durante la escritura.
 *
 * Problema que resuelve: si al borrar el campo queda "0" y el cursor está antes
 * del cero, escribir "2" produce "20". La solución es permitir el campo vacío
 * mientras el usuario escribe y validar solo al perder el foco.
 *
 * Comportamiento:
 * - Mientras el campo tiene foco: acepta cualquier secuencia de dígitos (incluso vacío)
 * - Llama [onValueChange] en cada cambio válido (≥1) para actualizar el hint en tiempo real
 * - Al perder foco: si está vacío o < 1, lo normaliza a 1
 * - [value] externo solo sincroniza el display si difiere del texto actual parseado
 *   (evita resetear mientras el usuario está escribiendo)
 */
@Composable
private fun NumberField(
    value: Int,
    onValueChange: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    min: Int = 1
) {
    var text by remember { mutableStateOf(value.toString()) }
    var hasFocus by remember { mutableStateOf(false) }

    // Sincronizar con cambios externos solo cuando el campo no tiene foco
    LaunchedEffect(value) {
        if (!hasFocus && text.toIntOrNull() != value) {
            text = value.toString()
        }
    }

    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            // Solo dígitos; campo puede quedar vacío mientras se escribe
            val digits = raw.filter { it.isDigit() }
            text = digits
            val parsed = digits.toIntOrNull()
            if (parsed != null && parsed >= min) onValueChange(parsed)
        },
        label = { Text(label) },
        modifier = modifier.onFocusChanged { focusState ->
            hasFocus = focusState.isFocused
            if (!focusState.isFocused) {
                // Al salir: normalizar a mínimo [min] y limpiar ceros iniciales
                val parsed = text.toIntOrNull()?.coerceAtLeast(min) ?: min
                text = parsed.toString()
                onValueChange(parsed)
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

@Composable
private fun ImportingPhase(progress: Float, cardCount: Int, totalCount: Int) {
    Box(Modifier.fillMaxWidth().height(250.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(64.dp),
                strokeWidth = 6.dp
            )
            Text("Procesando mazo...", style = MaterialTheme.typography.titleMedium)

            val progressText = if (totalCount > 0) {
                "Carta $cardCount de $totalCount"
            } else {
                "$cardCount cartas procesadas"
            }

            Text(
                progressText,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(0.7f).clip(RoundedCornerShape(4.dp))
            )

            Text(
                "Esto puede tardar unos segundos según el tamaño del archivo.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun SuccessPhase(cardCount: Int, deckName: String, deckCount: Int = 1, failedFiles: List<String> = emptyList()) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(if (deckCount > 1) "$deckCount mazos importados" else "Mazo importado", style = MaterialTheme.typography.headlineSmall)
        Text(
            if (deckCount > 1) "$cardCount cartas en total" else "\"$deckName\" — $cardCount cartas",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary
        )
        if (failedFiles.isNotEmpty()) {
            DeckCard(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "${failedFiles.size} archivo${if (failedFiles.size != 1) "s" else ""} no se pudo importar:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    failedFiles.forEach { name ->
                        Text(
                            "• $name",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}
