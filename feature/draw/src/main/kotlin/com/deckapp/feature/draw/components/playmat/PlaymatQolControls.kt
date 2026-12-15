package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import com.deckapp.core.model.*
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaymatQolControls(state: PlaymatOverlayState,
    onQuickDraw: () -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    val options = LocalPlaymatOptions.current
    val update = LocalPlaymatOptionsUpdater.current
    val actions = state.actions
    val qol = LocalPlaymatQol.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    var moving by rememberSaveable(state.activeSurface.id) { mutableStateOf(false) }
    var history by rememberSaveable { mutableStateOf(false) }
    var restoreId by rememberSaveable { mutableStateOf<String?>(null) }
    val members = if (state.isGroupSelectionMode) state.selectedGroupMemberIds else buildSet {
        state.selectedCardPlacement?.let { add("card:${it.cardId}") }
        state.selectedTokenId?.let { add("token:$it") }
        state.selectedClockId?.let { add("clock:$it") }
    }
    DisposableEffect(qol) { onDispose { qol.actionsBounds = Rect.Zero } }
    Surface(modifier.onGloballyPositioned { qol.actionsBounds = Rect(it.positionInWindow(), Size(it.size.width.toFloat(), it.size.height.toFloat())) }, shape = MaterialTheme.shapes.large, tonalElevation = 4.dp) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                if (options.protectedTable) actions.onSetPlaymatPreparationMode(true)
                update(options.copy(protectedTable = !options.protectedTable))
            }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (options.protectedTable) "🔒 Acomodar" else "Proteger mesa")
            }
            if (members.isNotEmpty()) TextButton(onClick = { moving = true }, enabled = !state.isPreparingTurn) { Text("Mover a…") }
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Menos" else "Atajos") }
            if (expanded) {
                options.quickActions.forEach { key -> TextButton(onClick = {
                    when (key) {
                        "draw" -> onQuickDraw()
                        "search" -> onSearch()
                        "move" -> moving = true
                        "discard" -> actions.onSendCardsTo(members.mapNotNull { it.takeIf { it.startsWith("card:") }?.substringAfter(':')?.toLongOrNull() }.toSet(), true)
                        "undo" -> actions.onUndoPlaymatChange()
                        "recover" -> history = true
                    }
                }, enabled = !state.isPreparingTurn && when (key) {
                    "move" -> members.isNotEmpty(); "discard" -> members.any { it.startsWith("card:") }
                    "undo" -> actions.canUndoPlaymatChange(); else -> true
                }) { Text(playmatQuickActionLabels[key].orEmpty()) } }
                if ("recover" !in options.quickActions) TextButton(onClick = { history = true }) { Text("Recuperar") }
            }
        }
    }
    if (moving) PlaymatMoveDestinationSheet(state, members, onDismiss = { moving = false })
    if (qol.movingMembers.isNotEmpty()) PlaymatMoveDestinationSheet(state, qol.movingMembers, onDismiss = { qol.movingMembers = emptySet() })
    if (history) ModalBottomSheet(onDismissRequest = { history = false }) {
        Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Recuperar mesa", style = MaterialTheme.typography.headlineSmall)
            Text("Cada punto conserva las mesas, mano, descartes y orden de los mazos de esta sesión. Recuperarlo reemplaza esos estados por los guardados.")
            Button(onClick = actions.onCreateRecoveryPoint, enabled = !state.isPreparingTurn, modifier = Modifier.fillMaxWidth()) { Text("Guardar punto ahora") }
            val points = state.recoveryPoints
            if (points.isEmpty()) Text("Los puntos aparecerán al devolver cartas, reunir descartes o preparar un turno.")
            points.forEach { point -> OutlinedButton(onClick = { restoreId = point.id }, enabled = !state.isPreparingTurn, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Column(Modifier.fillMaxWidth()) {
                    Text(point.label)
                    Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(point.timestamp)), style = MaterialTheme.typography.labelMedium)
                }
            } }
            TextButton(onClick = { history = false }) { Text("Cerrar") }
        }
    }
    state.recoveryPoints.firstOrNull { it.id == restoreId }?.let { point ->
        AlertDialog(onDismissRequest = { restoreId = null }, title = { Text("¿Recuperar este punto?") },
            text = { Text("${point.label}. Se restaurarán ${point.surfaces.size} mesas y el estado de ${point.cardStates.size} cartas. Antes se guardará otro punto con el estado actual.") },
            confirmButton = { TextButton(onClick = { actions.onRestoreRecoveryPoint(point.id); restoreId = null; history = false }) { Text("Recuperar") } },
            dismissButton = { TextButton(onClick = { restoreId = null }) { Text("Cancelar") } })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaymatMoveDestinationSheet(state: PlaymatOverlayState, members: Set<String>, onDismiss: () -> Unit) {
    val cards = members.filter { it.startsWith("card:") }.mapNotNull { it.substringAfter(':').toLongOrNull() }.toSet()
    fun move(x: Float, y: Float) {
        state.actions.onMoveMembersTo(members, x, y)
        cards.filter { id -> state.activeSurface.cards.none { it.cardId == id } }.forEachIndexed { index, id ->
            state.actions.onPlaceCardOnPlaymat(id, x - 60f + index * 24f, y - 90f)
        }
        onDismiss()
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Mover ${members.size} piezas a…", style = MaterialTheme.typography.headlineSmall)
            Text("Se conservan las posiciones relativas. Las piezas bloqueadas permanecen en su lugar.")
            Button(onClick = { move((state.canvasBoundsInWindow.width / 2f - state.cameraX) / state.cameraZoom,
                (state.canvasBoundsInWindow.height * 0.4f - state.cameraY) / state.cameraZoom) }, modifier = Modifier.fillMaxWidth()) { Text("Centro de la pantalla") }
            state.activeSurface.zones.asReversed().forEach { zone ->
                OutlinedButton(onClick = { move(zone.x + zone.width / 2f, zone.y + zone.height / 2f) }, modifier = Modifier.fillMaxWidth()) { Text("Área: ${zone.name}") }
            }
            if (cards.isNotEmpty()) {
                OutlinedButton(onClick = { state.actions.onSendCardsTo(cards, false); onDismiss() }, modifier = Modifier.fillMaxWidth()) { Text("Mano · ${cards.size} cartas") }
                OutlinedButton(onClick = { state.actions.onSendCardsTo(cards, true); onDismiss() }, modifier = Modifier.fillMaxWidth()) { Text("Descartes · ${cards.size} cartas") }
            }
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    }
}
