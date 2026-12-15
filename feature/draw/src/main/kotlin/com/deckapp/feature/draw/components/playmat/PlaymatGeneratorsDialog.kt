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
internal fun PlaymatGeneratorsDialog(surface: PlaymatSurface, actions: PlaymatActions, centerX: Float, centerY: Float, onDismiss: () -> Unit) {
    var editing by remember { mutableStateOf<PlaymatGeneratorRecipe?>(null) }
    var deleting by remember { mutableStateOf<PlaymatGeneratorRecipe?>(null) }
    val busy = actions.automationBusy()
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Generadores combinados") }, text = {
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Una receta ejecuta sus pasos en orden. Si un mazo se agota, conserva lo creado y se detiene. Antes de empezar guarda un punto de recuperación.")
            if (surface.generators.isEmpty()) Text("Creá una receta con mazos de la sesión y tablas de la biblioteca.")
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            surface.generators.forEach { recipe ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(recipe.name, style = MaterialTheme.typography.titleSmall)
                        Text(recipe.steps.joinToString(" → ") { it.label.ifBlank { "Paso" } }, style = MaterialTheme.typography.bodySmall)
                        Text(recipe.destinationZoneId?.let { id -> surface.zones.firstOrNull { it.id == id }?.name ?: "Área eliminada" } ?: "Centro visible", style = MaterialTheme.typography.labelSmall)
                        Row {
                            TextButton(onClick = { actions.onRunGenerator(recipe.id, centerX - 180f, centerY - 100f) }, enabled = !busy) { Text("Generar") }
                            TextButton(onClick = { editing = recipe }, enabled = !busy) { Text("Editar") }
                            TextButton(onClick = { deleting = recipe }, enabled = !busy) { Text("Eliminar") }
                        }
                    }
                }
            }
            val origins = surface.cards.mapNotNull { it.generatorOrigin } + surface.tableChips.mapNotNull { it.generatorOrigin }
            origins.groupBy { it.runId }.entries.sortedByDescending { it.value.first().createdAt }.take(5).forEach { (runId, runOrigins) ->
                HorizontalDivider()
                Text(runOrigins.first().recipeName, style = MaterialTheme.typography.titleSmall)
                surface.cards.filter { it.generatorOrigin?.runId == runId }.sortedBy { it.generatorOrigin?.stepNumber }.forEach { card ->
                    val origin = card.generatorOrigin!!
                    Text(origin.stepNumber.toString()+". "+origin.stepLabel+" · Mazo: "+origin.resourceName+" · "+(if (card.isFaceUp) "Carta #"+card.cardId else "Carta oculta")+" · etapa "+card.revealStage, style = MaterialTheme.typography.bodySmall)
                }
                surface.tableChips.filter { it.generatorOrigin?.runId == runId }.sortedBy { it.generatorOrigin?.stepNumber }.forEach { chip ->
                    val origin = chip.generatorOrigin!!
                    Text(origin.stepNumber.toString()+". "+origin.stepLabel+" · Tabla: "+origin.resourceName+": "+chip.rollResultText, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }, confirmButton = { TextButton(onClick = { editing = PlaymatGeneratorRecipe(name = "", steps = emptyList()) }, enabled = !busy) { Text("Nueva receta") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } })
    editing?.let { recipe -> PlaymatGeneratorEditor(recipe, surface, actions, onDismiss = { editing = null }, onSave = { actions.onSaveGenerator(it); editing = null }) }
    deleting?.let { recipe -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Eliminar receta") },
        text = { Text("Se elimina "+recipe.name+". Los resultados ya creados se conservan.") },
        confirmButton = { TextButton(onClick = { actions.onDeleteGenerator(recipe.id); deleting = null }) { Text("Eliminar") } },
        dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } }) }
}

@Composable
private fun PlaymatGeneratorEditor(recipe: PlaymatGeneratorRecipe, surface: PlaymatSurface, actions: PlaymatActions,
    onDismiss: () -> Unit, onSave: (PlaymatGeneratorRecipe) -> Unit) {
    var name by remember(recipe.id) { mutableStateOf(recipe.name) }
    var steps by remember(recipe.id) { mutableStateOf(recipe.steps) }
    var destination by remember(recipe.id) { mutableStateOf(recipe.destinationZoneId) }
    var faceDown by remember(recipe.id) { mutableStateOf(recipe.cardsFaceDown) }
    var label by remember { mutableStateOf("") }
    var stageText by remember { mutableStateOf("1") }
    var type by remember { mutableStateOf(PlaymatGeneratorStepType.DRAW_CARD) }
    var resourceId by remember { mutableStateOf<Long?>(null) }
    val resources = if (type == PlaymatGeneratorStepType.DRAW_CARD) actions.generatorDecks() else actions.generatorTables()
    val invalidSteps = steps.any { it.resourceId !in (if (it.type == PlaymatGeneratorStepType.DRAW_CARD) actions.generatorDecks() else actions.generatorTables()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Receta combinada") }, text = {
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre") }, singleLine = true)
            GeneratorResourcePicker("Destino", destination ?: "", mapOf("" to "Centro visible") + surface.zones.associate { it.id to it.name }) { destination = it.ifBlank { null } }
            Row { Checkbox(checked = faceDown, onCheckedChange = { faceDown = it }); Text("Preparar cartas boca abajo", Modifier.padding(top = 12.dp)) }
            steps.forEachIndexed { index, step ->
                OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(8.dp)) {
                    val source = (if (step.type == PlaymatGeneratorStepType.DRAW_CARD) actions.generatorDecks() else actions.generatorTables())[step.resourceId] ?: "Recurso eliminado"
                    Text((index + 1).toString()+". "+step.label+" · "+source+if (step.type == PlaymatGeneratorStepType.DRAW_CARD) " · etapa "+step.revealStage else "")
                    Row {
                        TextButton(onClick = { steps = steps.toMutableList().also { val previous = it[index - 1]; it[index - 1] = step; it[index] = previous } }, enabled = index > 0) { Text("Subir") }
                        TextButton(onClick = { steps = steps.toMutableList().also { val next = it[index + 1]; it[index + 1] = step; it[index] = next } }, enabled = index < steps.lastIndex) { Text("Bajar") }
                        TextButton(onClick = { steps = steps.filterIndexed { i, _ -> i != index } }) { Text("Quitar") }
                    }
                } }
            }
            if (invalidSteps) Text("Quitá o reemplazá los recursos que ya no están disponibles.", color = MaterialTheme.colorScheme.error)
            HorizontalDivider()
            Text("Añadir paso · máximo 20", style = MaterialTheme.typography.titleSmall)
            Row {
                FilterChip(selected = type == PlaymatGeneratorStepType.DRAW_CARD, onClick = { type = PlaymatGeneratorStepType.DRAW_CARD; resourceId = null }, label = { Text("Robar carta") })
                Spacer(Modifier.width(8.dp))
                FilterChip(selected = type == PlaymatGeneratorStepType.ROLL_TABLE, onClick = { type = PlaymatGeneratorStepType.ROLL_TABLE; resourceId = null }, label = { Text("Tirar tabla") })
            }
            GeneratorResourcePicker("Recurso", resourceId?.toString() ?: "", resources.mapKeys { it.key.toString() }) { resourceId = it.toLongOrNull() }
            if (resources.isEmpty()) Text(if (type == PlaymatGeneratorStepType.DRAW_CARD) "Añadí un mazo a la sesión." else "No hay tablas disponibles.")
            OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Función: lugar, personaje, conflicto…") }, singleLine = true)
            if (type == PlaymatGeneratorStepType.DRAW_CARD) OutlinedTextField(value = stageText, onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) stageText = it }, label = { Text("Etapa de revelado (1–99)") }, singleLine = true)
            OutlinedButton(onClick = {
                val id = resourceId ?: return@OutlinedButton
                steps = steps + PlaymatGeneratorStep(label.trim().ifBlank { resources[id] ?: "Paso" }, type, id, stageText.toIntOrNull() ?: 1)
                label = ""
            }, enabled = steps.size < 20 && resourceId in resources.keys && (type == PlaymatGeneratorStepType.ROLL_TABLE || stageText.toIntOrNull()?.let { it in 1..99 } == true)) { Text("Añadir paso") }
        }
    }, confirmButton = { TextButton(onClick = { onSave(recipe.copy(name = name.trim(), steps = steps, destinationZoneId = destination, cardsFaceDown = faceDown)) },
        enabled = name.isNotBlank() && steps.isNotEmpty() && !invalidSteps && (destination == null || surface.zones.any { it.id == destination })) { Text("Guardar receta") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}

@Composable
private fun GeneratorResourcePicker(label: String, value: String, choices: Map<String, String>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) { Text(choices[value] ?: "Elegir…") }
        if (expanded) {
            OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Buscar") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Column(Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                choices.filterValues { it.contains(search, ignoreCase = true) }.forEach { (id, name) ->
                    TextButton(onClick = { onSelect(id); expanded = false; search = "" }, modifier = Modifier.fillMaxWidth()) { Text(name) }
                }
            }
        }
    }
}
