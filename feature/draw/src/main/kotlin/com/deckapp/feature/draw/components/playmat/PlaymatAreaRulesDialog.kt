package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deckapp.core.model.*
import com.deckapp.feature.draw.model.state.PlaymatActions

@Composable
internal fun PlaymatAreaRulesDialog(surface: PlaymatSurface, zone: PlaymatZone, selected: Set<String>,
    labels: Map<String, String>, actions: PlaymatActions, onDismiss: () -> Unit) {
    var faceDown by remember(zone.id) { mutableStateOf(zone.rules.enterFaceDown) }
    var align by remember(zone.id) { mutableStateOf(zone.rules.autoAlign) }
    var capacity by remember(zone.id) { mutableStateOf(zone.rules.cardCapacity?.toString() ?: "") }
    var stageText by remember(zone.id) { mutableStateOf("1") }
    val cards = surface.cards.filter { "card:"+it.cardId in zone.memberIds }
    val selectedCards = cards.filter { "card:"+it.cardId in selected }.map { it.cardId }.toSet()
    val validCapacity = capacity.isBlank() || (capacity.toIntOrNull()?.let { it in maxOf(1, cards.size)..999 } == true)
    val hidden = cards.count { !it.isFaceUp }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Reglas · "+zone.name) }, text = {
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Las reglas de entrada se aplican a cartas nuevas; no vuelven a ocultar las que revelás.", style = MaterialTheme.typography.bodySmall)
            Row { Checkbox(checked = faceDown, enabled = !zone.isLocked, onCheckedChange = { faceDown = it }); Text("Entrar boca abajo", Modifier.padding(top = 12.dp)) }
            Row { Checkbox(checked = align, enabled = !zone.isLocked, onCheckedChange = { align = it }); Text("Alinear al entrar o salir", Modifier.padding(top = 12.dp)) }
            OutlinedTextField(value = capacity, onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) capacity = it },
                label = { Text("Máximo de cartas") }, supportingText = { Text(if (validCapacity) "Vacío: sin límite. Actuales: "+cards.size else "Debe permitir las cartas actuales (1–999).") },
                enabled = !zone.isLocked, isError = !validCapacity, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Revelado progresivo · "+hidden+" ocultas", style = MaterialTheme.typography.titleSmall)
            Text("Se revela primero la etapa menor; dentro de cada etapa se conserva el orden de colocación.", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { actions.onRevealZone(zone.id, false) }, enabled = hidden > 0 && !zone.isLocked, modifier = Modifier.fillMaxWidth()) { Text("Revelar próxima carta") }
            OutlinedButton(onClick = { actions.onRevealZone(zone.id, true) }, enabled = hidden > 0 && !zone.isLocked, modifier = Modifier.fillMaxWidth()) { Text("Revelar próxima etapa") }
            OutlinedTextField(value = stageText, onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) stageText = it }, label = { Text("Etapa (1–99)") }, singleLine = true)
            OutlinedButton(onClick = { actions.onPrepareZoneReveal(zone.id, selectedCards, stageText.toInt()) },
                enabled = !zone.isLocked && cards.isNotEmpty() && stageText.toIntOrNull()?.let { it in 1..99 } == true,
                modifier = Modifier.fillMaxWidth()) {
                Text(if (selectedCards.isEmpty()) "Ocultar todas y asignar etapa" else "Ocultar selección y asignar etapa")
            }
            Text("Se respetan cartas fijadas y grupos bloqueados. Podés deshacer el revelado o la preparación.", style = MaterialTheme.typography.bodySmall)
            cards.forEach { card ->
                val protected = card.isPinned || surface.groups.any { it.id == card.clusterId && it.isLocked }
                TextButton(onClick = { actions.onFlipCard(card.cardId) }, enabled = !zone.isLocked && !protected, modifier = Modifier.fillMaxWidth()) {
                    Text("Etapa "+card.revealStage+" · "+(if (card.isFaceUp) labels["card:"+card.cardId] ?: "Carta" else "Carta oculta")+" · "+(if (card.isFaceUp) "Ocultar" else "Revelar"))
                }
            }
        }
    }, confirmButton = { TextButton(onClick = { actions.onSetZoneRules(zone.id, PlaymatZoneRules(faceDown, align, capacity.toIntOrNull())); onDismiss() }, enabled = validCapacity && !zone.isLocked) { Text("Guardar reglas") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } })
}
