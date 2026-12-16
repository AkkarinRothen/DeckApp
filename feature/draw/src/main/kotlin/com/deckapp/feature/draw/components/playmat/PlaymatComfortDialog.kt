package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.deckapp.core.model.Card
import com.deckapp.core.model.PlaymatSurface
import com.deckapp.feature.draw.model.state.PlaymatActions
import com.deckapp.feature.draw.model.state.PlaymatTurnRequest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaymatComfortDialog(surface: PlaymatSurface, pile: List<Card>, actions: PlaymatActions,
    zoom: Float, preparing: Boolean, onZoom: (Float) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("playmat_turn_options", 0) }
    var returnCards by rememberSaveable(surface.id) { mutableStateOf(preferences.getBoolean("${surface.id}.cards", false)) }
    var recycle by rememberSaveable(surface.id) { mutableStateOf(preferences.getBoolean("${surface.id}.discards", false)) }
    var clearResults by rememberSaveable(surface.id) { mutableStateOf(preferences.getBoolean("${surface.id}.results", false)) }
    LaunchedEffect(surface.id, returnCards, recycle, clearResults) {
        preferences.edit().putBoolean("${surface.id}.cards", returnCards).putBoolean("${surface.id}.discards", recycle)
            .putBoolean("${surface.id}.results", clearResults).apply()
    }
    var review by remember { mutableStateOf<PlaymatTurnRequest?>(null) }
    val lockedGroups = surface.groups.filter { it.isLocked }.mapTo(hashSetOf()) { it.id }
    val movableCards = surface.cards.filter { !it.isPinned && it.clusterId !in lockedGroups }.mapTo(hashSetOf()) { it.cardId }
    val deckIds = surface.decks.filter { it.isVisibleOnPlaymat }.mapTo(hashSetOf()) { it.stackId }
    val discards = pile.filter { (it.originDeckId ?: it.stackId) in deckIds }.mapTo(hashSetOf()) { it.id }
    val results = surface.tableChips.filter { it.groupId !in lockedGroups }.mapTo(hashSetOf()) { it.id }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().imePadding().heightIn(max = 600.dp).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Mesa y turnos", style = MaterialTheme.typography.headlineSmall)
            Text("Destino de nuevas piezas", style = MaterialTheme.typography.titleMedium)
            Text("Las cartas robadas con un toque, notas y resultados usan este destino. Arrastrar siempre respeta dónde soltás la pieza.", style = MaterialTheme.typography.bodySmall)
            var choosingDestination by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { choosingDestination = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("${surface.zones.firstOrNull { it.id == surface.defaultDestinationZoneId }?.name ?: "Posición habitual"} · Cambiar destino")
                }
                DropdownMenu(expanded = choosingDestination, onDismissRequest = { choosingDestination = false }) {
                    DropdownMenuItem(text = { Text("Posición habitual") }, onClick = { actions.onSetDefaultDestination(null); choosingDestination = false })
                    surface.zones.forEach { zone -> DropdownMenuItem(text = { Text(zone.name) }, onClick = { actions.onSetDefaultDestination(zone.id); choosingDestination = false }) }
                }
            }
            HorizontalDivider()
            Text("Pantalla de este dispositivo", style = MaterialTheme.typography.titleMedium)
            Text("El zoom, el tamaño de las piezas y los paneles se recuerdan en este dispositivo, por orientación. La distribución de la partida se conserva.", style = MaterialTheme.typography.bodySmall)
            Text("Tamaño de piezas / zoom · ${(zoom * 100).toInt()} %")
            Slider(value = zoom.coerceIn(0.4f, 2.5f), onValueChange = onZoom, valueRange = 0.4f..2.5f)
            val interaction = LocalPlaymatOptions.current
            val updateInteraction = LocalPlaymatOptionsUpdater.current
            Text("Controles al alcance de la mano", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(interaction.controlsOnLeft, { updateInteraction(interaction.copy(controlsOnLeft = true)) }, label = { Text("Izquierda") }, modifier = Modifier.heightIn(min = 48.dp))
                FilterChip(!interaction.controlsOnLeft, { updateInteraction(interaction.copy(controlsOnLeft = false)) }, label = { Text("Derecha") }, modifier = Modifier.heightIn(min = 48.dp))
            }
            Text("Cambia el orden de los accesos del celular y el lado del panel en tablet.", style = MaterialTheme.typography.bodySmall)
            TurnOption("Modo una mano (celular)", interaction.oneHand, true) { updateInteraction(interaction.copy(oneHand = it)) }
            Text("La barra y sus paneles se acercan al lado del pulgar y crecen. En la mesa, doble toque voltea la carta y mantener presionado abre sus acciones.", style = MaterialTheme.typography.bodySmall)
            TurnOption("Reducir movimiento", interaction.reduceMotion, true) { updateInteraction(interaction.copy(reduceMotion = it)) }
            if (interaction.systemReduceMotion) Text("Las animaciones del sistema están apagadas: la mesa también las reduce.", style = MaterialTheme.typography.bodySmall)
            TurnOption("Alto contraste en cartas y selección", interaction.highContrast, true) { updateInteraction(interaction.copy(highContrast = it)) }
            TurnOption("Ahorrar efectos durante la partida", interaction.batterySaver, true) { updateInteraction(interaction.copy(batterySaver = it)) }
            TurnOption("Proteger la distribución de la mesa", interaction.protectedTable, true) { updateInteraction(interaction.copy(protectedTable = it)) }
            TurnOption("Mostrar guías al acomodar", interaction.alignmentGuides, true) { updateInteraction(interaction.copy(alignmentGuides = it)) }
            TurnOption("Ajustar a las guías automáticamente", interaction.magneticGuides, interaction.alignmentGuides) { updateInteraction(interaction.copy(magneticGuides = it)) }
            Text("Tamaño de nombres y cantidades · ${(interaction.labelScale * 100).toInt()} %")
            Slider(interaction.labelScale, { updateInteraction(interaction.copy(labelScale = it)) }, valueRange = 1f..1.8f)
            Text("Atajos de este dispositivo · elegí hasta tres", style = MaterialTheme.typography.titleMedium)
            playmatQuickActionLabels.forEach { (key, label) ->
                TurnOption(label, key in interaction.quickActions, key in interaction.quickActions || interaction.quickActions.size < 3) {
                    updateInteraction(interaction.copy(quickActions = if (it) interaction.quickActions + key else interaction.quickActions - key))
                }
            }
            HorizontalDivider()
            Text("Preparar próximo turno", style = MaterialTheme.typography.titleMedium)
            Text("Elegí qué reunir en esta mesa. Las cartas y resultados de grupos bloqueados quedan en su lugar.", style = MaterialTheme.typography.bodySmall)
            TurnOption("Devolver ${movableCards.size} cartas de la mesa a sus mazos", returnCards, !preparing && movableCards.isNotEmpty()) { returnCards = it }
            TurnOption("Reunir ${discards.size} descartes de los mazos visibles", recycle, !preparing && discards.isNotEmpty()) { recycle = it }
            TurnOption("Limpiar ${results.size} resultados de tablas", clearResults, !preparing && results.isNotEmpty()) { clearResults = it }
            Button(onClick = { review = PlaymatTurnRequest(surface.id, if (returnCards) movableCards else emptySet(), if (recycle) discards else emptySet(), if (clearResults) results else emptySet()) },
                enabled = !preparing && ((returnCards && movableCards.isNotEmpty()) || (recycle && discards.isNotEmpty()) || (clearResults && results.isNotEmpty())), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if (preparing) "Preparando…" else "Revisar cambios") }
            if (preparing) Text("Podés cerrar este panel mientras termina la preparación.", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Cerrar") }
        }
    }
    review?.let { request ->
        AlertDialog(onDismissRequest = { review = null }, title = { Text("Revisar próximo turno") },
            text = { Text("Se devolverán ${request.returnCardIds.size} cartas, se reunirán ${request.discardCardIds.size} descartes y se quitarán ${request.clearResultIds.size} resultados. Los mazos afectados se barajarán. Se guardará un punto en Atajos → Recuperar antes de empezar.") },
            confirmButton = { TextButton(onClick = { review = null; actions.onPrepareNextTurn(request) }) { Text("Preparar") } },
            dismissButton = { TextButton(onClick = { review = null }) { Text("Cancelar") } })
    }
}

@Composable
private fun TurnOption(text: String, checked: Boolean, enabled: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChecked), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
