package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deckapp.feature.draw.model.state.PlaymatSelectionAction

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun PlaymatCompactControls(
    handCount: Int,
    handExpanded: Boolean,
    selectionMode: Boolean,
    selectedPieceCount: Int,
    canCreatePile: Boolean,
    onTransformSelected: (PlaymatSelectionAction) -> Unit,
    onCreateGroup: () -> Unit,
    onCreatePile: () -> Unit,
    onMoveTo: () -> Unit,
    selectedCardId: Long?,
    selectedCardTitle: String?,
    onToggleHand: () -> Unit,
    onOpenDecks: () -> Unit,
    onArrange: () -> Unit,
    isPreparationMode: Boolean,
    onTogglePreparationMode: () -> Unit,
    onToggleSelection: () -> Unit,
    onRotate: () -> Unit,
    onFlip: () -> Unit,
    onCardToFront: () -> Unit = {},
    onCardToBack: () -> Unit = {},
    onInspect: () -> Unit,
    onReturnToHand: () -> Unit,
    onDiscard: () -> Unit,
    onSearch: () -> Unit,
    onGroups: () -> Unit,
    onZones: () -> Unit,
    onLayouts: () -> Unit,
    onCameraViews: () -> Unit,
    onFitContent: () -> Unit = {},
    onComfortSettings: () -> Unit,
    onMinimap: () -> Unit,
    onQuickDraw: () -> Unit,
    onStickyNote: () -> Unit,
    onTokens: () -> Unit,
    onClock: () -> Unit,
    onDice: () -> Unit,
    onRuler: () -> Unit,
    onSessionDrawer: () -> Unit,
    onZen: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showMore by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showSelectionActions by remember { mutableStateOf(false) }
    var showHelp by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (showHelp) PlaymatHelpDialog(onDismiss = { showHelp = false })

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val options = LocalPlaymatOptions.current
    val oneHand = options.oneHand
    // Modo una mano: barra y paneles se recogen hacia el lado del pulgar (mismo lado que "Controles al alcance").
    val thumbAlignment = if (options.controlsOnLeft) Alignment.BottomStart else Alignment.BottomEnd
    val panelMaxWidth = if (oneHand) 340.dp else 520.dp
    val alwaysShowNavLabels = oneHand || maxWidth >= 390.dp
    val barHeight = playmatBottomBarHeight(oneHand)
    if (selectionMode && selectedPieceCount == 0) {
        Surface(Modifier.align(if (oneHand) thumbAlignment else Alignment.BottomCenter).padding(bottom = barHeight + 8.dp).widthIn(max = panelMaxWidth).fillMaxWidth(),
            shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Tocá las piezas para seleccionarlas", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = { showHelp = true }, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.HelpOutline, "Ayuda de selección") }
            }
        }
    }
    if (selectionMode && selectedPieceCount > 0) {
        Surface(
            modifier = Modifier.align(if (oneHand) thumbAlignment else Alignment.BottomCenter).padding(bottom = barHeight + 8.dp).widthIn(max = panelMaxWidth).fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
            tonalElevation = 8.dp,
            shadowElevation = 8.dp
        ) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$selectedPieceCount piezas", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 8.dp))
                FilledTonalButton(onClick = onMoveTo, modifier = Modifier.heightIn(min = 48.dp)) { Text("Mover a…") }
                Spacer(Modifier.width(6.dp))
                Box {
                    FilledTonalButton(onClick = { showSelectionActions = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Default.Tune, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Alinear y girar")
                    }
                    DropdownMenu(expanded = showSelectionActions, onDismissRequest = { showSelectionActions = false }) {
                        listOf(
                            PlaymatSelectionAction.ALIGN_LEFT to "Alinear a la izquierda",
                            PlaymatSelectionAction.ALIGN_CENTER_X to "Centrar horizontalmente",
                            PlaymatSelectionAction.ALIGN_RIGHT to "Alinear a la derecha",
                            PlaymatSelectionAction.ALIGN_TOP to "Alinear arriba",
                            PlaymatSelectionAction.ALIGN_CENTER_Y to "Centrar verticalmente",
                            PlaymatSelectionAction.ALIGN_BOTTOM to "Alinear abajo",
                            PlaymatSelectionAction.DISTRIBUTE_HORIZONTAL to "Repartir horizontalmente",
                            PlaymatSelectionAction.DISTRIBUTE_VERTICAL to "Repartir verticalmente",
                            PlaymatSelectionAction.ROTATE_CARDS to "Girar cartas 90°",
                            PlaymatSelectionAction.FLIP_CARDS to "Voltear cartas"
                        ).forEach { (action, title) ->
                            DropdownMenuItem(text = { Text(title) }, onClick = {
                                onTransformSelected(action)
                                showSelectionActions = false
                            })
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                FilledTonalButton(onClick = onCreateGroup, modifier = Modifier.heightIn(min = 48.dp)) { Text("Agrupar") }
                if (canCreatePile) {
                    Spacer(Modifier.width(4.dp))
                    FilledTonalIconButton(onClick = onCreatePile, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Layers, contentDescription = "Apilar cartas")
                    }
                }
            }
        }
    }
    if (selectedCardId != null) {
        Surface(
            modifier = Modifier
                .align(if (oneHand) thumbAlignment else Alignment.BottomCenter)
                .padding(bottom = if (selectionMode && selectedPieceCount > 0) barHeight + 64.dp else barHeight + 8.dp)
                .widthIn(max = panelMaxWidth)
                .fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
            tonalElevation = 8.dp,
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    selectedCardTitle.orEmpty().ifBlank { "Carta" },
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    modifier = Modifier.widthIn(max = 110.dp).padding(horizontal = 6.dp)
                )
                FilledTonalButton(onClick = onMoveTo, modifier = Modifier.heightIn(min = 48.dp)) { Text("Mover a…") }
                CompactAction(Icons.Default.RotateRight, "Girar carta", onRotate)
                CompactAction(Icons.Default.Flip, "Voltear carta", onFlip)
                CompactAction(Icons.Default.FlipToFront, "Traer carta al frente", onCardToFront)
                CompactAction(Icons.Default.FlipToBack, "Enviar carta al fondo", onCardToBack)
                CompactAction(Icons.Default.ZoomIn, "Ver carta completa", onInspect)
                CompactAction(Icons.Default.PanTool, "Mandar a la mano", onReturnToHand)
                CompactAction(Icons.Default.DeleteOutline, "Descartar carta", onDiscard)
            }
        }
    }

    NavigationBar(
        modifier = Modifier.align(if (oneHand) thumbAlignment else Alignment.BottomCenter).widthIn(max = panelMaxWidth).fillMaxWidth()
            .let { if (oneHand) it.height(barHeight) else it },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
        tonalElevation = 8.dp,
        windowInsets = WindowInsets.navigationBars
    ) {
        val entries = listOf(
            Triple("Mano", Icons.Default.PanTool, onToggleHand),
            Triple("Mazos", Icons.Default.Style, onOpenDecks),
            Triple("Acomodar", Icons.Default.AutoFixHigh, onArrange),
            Triple(if (selectionMode) "Listo" else "Seleccionar", if (selectionMode) Icons.Default.Close else Icons.Default.SelectAll, onToggleSelection),
            Triple("Más", Icons.Default.MoreHoriz, { showMore = true })
        )
        val ordered = if (LocalPlaymatOptions.current.controlsOnLeft) entries else entries.asReversed()
        ordered.forEach { (label, icon, action) ->
            NavigationBarItem(selected = when (label) { "Mano" -> handExpanded; "Listo" -> true; "Más" -> showMore; else -> false },
                onClick = action, icon = {
                    BadgedBox(badge = { if (label == "Mano" && handCount > 0) Badge { Text(handCount.toString()) } }) { Icon(icon, label) }
                }, label = { Text(label, maxLines = 1) }, alwaysShowLabel = alwaysShowNavLabels)
        }
    }
    }

    if (showMore) {
        ModalBottomSheet(onDismissRequest = { showMore = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)
            ) {
                Text("Herramientas del tapete", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                MoreItem(Icons.Default.HelpOutline, "Guía del playmat") { showMore = false; showHelp = true }
                MoreItem(Icons.Default.Settings, "Mesa y turnos · destino y pantalla") { showMore = false; onComfortSettings() }
                MoreItem(Icons.Default.Search, "Buscar piezas") { showMore = false; onSearch() }
                MoreItem(Icons.Default.FolderCopy, "Grupos") { showMore = false; onGroups() }
                MoreItem(Icons.Default.CropFree, "Zonas") { showMore = false; onZones() }
                MoreItem(Icons.Default.DashboardCustomize, "Disposiciones y plantillas") { showMore = false; onLayouts() }
                MoreItem(Icons.Default.FitScreen, "Encuadrar todo / selección") { showMore = false; onFitContent() }
                MoreItem(Icons.Default.CenterFocusStrong, "Vistas guardadas") { showMore = false; onCameraViews() }
                MoreItem(
                    if (isPreparationMode) Icons.Default.PlayArrow else Icons.Default.Build,
                    if (isPreparationMode) "Pasar a Jugar" else "Volver a Preparar"
                ) { showMore = false; onTogglePreparationMode() }
                MoreItem(Icons.Default.Explore, "Vista general") { showMore = false; onMinimap() }
                MoreItem(Icons.Default.AutoAwesome, "Robo rápido") { showMore = false; onQuickDraw() }
                MoreItem(Icons.Default.NoteAdd, "Añadir nota") { showMore = false; onStickyNote() }
                MoreItem(Icons.Default.PersonAdd, "Añadir ficha") { showMore = false; onTokens() }
                MoreItem(Icons.Default.Timelapse, "Añadir reloj") { showMore = false; onClock() }
                MoreItem(Icons.Default.Casino, "Dados") { showMore = false; onDice() }
                MoreItem(Icons.Default.Straighten, "Regla") { showMore = false; onRuler() }
                MoreItem(Icons.Default.Menu, "Panel de sesión") { showMore = false; onSessionDrawer() }
                MoreItem(Icons.Default.Fullscreen, "Modo inmersivo") { showMore = false; onZen() }
            }
        }
    }
}

@Composable
private fun CompactAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(if (LocalPlaymatOptions.current.oneHand) 56.dp else 48.dp)) {
        Icon(icon, contentDescription = label)
    }
}

@Composable
private fun MoreItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick),
        trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
    )
}
