package com.deckapp.feature.tables

import com.deckapp.core.ui.components.DeckButton
import com.deckapp.core.ui.components.DeckOutlinedButton
import com.deckapp.core.ui.components.ComfortReadingDialog
import com.deckapp.core.ui.components.ReadingPage

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsMartialArts
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.deckapp.core.model.RandomTable
import com.deckapp.core.model.TableRollMode
import com.deckapp.core.model.TableRollResult
import com.deckapp.core.ui.components.PaperSurface
import com.deckapp.core.ui.components.paperBackground
import com.deckapp.core.ui.components.ThemeChapterHeader
import com.deckapp.core.ui.components.categoryEmblem
import com.deckapp.feature.tables.components.TableEntriesPreview
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * BottomSheet de resultado de tirada para una tabla aleatoria.
 *
 * Muestra:
 * - Número del dado + resultado resuelto del último tiro
 * - Botón "Tirar de nuevo"
 * - Historial de los últimos 5 resultados en esta sesión
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TableDetailSheet(
    table: RandomTable,
    lastResult: TableRollResult?,
    recentResults: List<TableRollResult>,
    batchResults: List<TableRollResult> = emptyList(),
    isRolling: Boolean,
    autoRollOnOpen: Boolean = false,
    onRoll: (Int) -> Unit,
    onExport: (() -> Unit)? = null,
    onEdit: () -> Unit = {},
    onSelectEntry: ((Int, Int?) -> Unit)? = null,
    onSendToNotes: ((tableName: String, resultText: String) -> Unit)? = null,
    allTables: List<RandomTable> = emptyList(),
    onSwitchTable: ((Long) -> Unit)? = null,
    embedded: Boolean = false,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showComfortReading by androidx.compose.runtime.saveable.rememberSaveable(table.id) { mutableStateOf(false) }
    if (showComfortReading) {
        val pages = listOf(ReadingPage("intro", table.name, table.description)) + table.entries.mapIndexed { index, entry ->
            ReadingPage("entry:$index", "${table.name} · ${entry.minRoll}–${entry.maxRoll}", entry.text)
        }
        ComfortReadingDialog(pages, onDismiss = { showComfortReading = false })
    }
    var revealKey by remember(table.id) { mutableIntStateOf(0) }
    var rollingIndex by remember(table.id) { mutableStateOf<Int?>(null) }
    var manualDie by androidx.compose.runtime.saveable.rememberSaveable(table.id) { mutableStateOf("") }
    var manualError by remember(table.id) { mutableStateOf<String?>(null) }
    var rollCount by androidx.compose.runtime.saveable.rememberSaveable(table.id) { mutableIntStateOf(1) }
    var headerMenuExpanded by remember { mutableStateOf(false) }
    var previousResult by remember(table.id) { mutableStateOf(lastResult) }
    val clipboardManager = LocalClipboardManager.current
    val sceneSteps = remember { mutableStateListOf<SceneChainStep>() }
    var activePhase by remember(table.id) { mutableStateOf(detectTablePhase(table)) }

    LaunchedEffect(revealKey) {
        if (revealKey > 0 && table.entries.isNotEmpty()) {
            repeat(12) { step ->
                rollingIndex = (step * table.entries.size / 12).coerceAtMost(table.entries.lastIndex)
                delay(60)
            }
            rollingIndex = null
        }
    }
    LaunchedEffect(table.id, autoRollOnOpen) {
        if (autoRollOnOpen) { revealKey++; onRoll(1) }
    }

    LaunchedEffect(lastResult, isRolling) {
        if (!isRolling) {
            if (lastResult != null && lastResult != previousResult) {
                val lastStep = sceneSteps.lastOrNull()
                val isDuplicate = lastStep != null &&
                    lastStep.tableId == lastResult.tableId &&
                    lastStep.rollValue == lastResult.rollValue &&
                    lastStep.resolvedText == lastResult.resolvedText
                if (!isDuplicate) {
                    sceneSteps.add(
                        SceneChainStep(
                            tableId = lastResult.tableId,
                            tableName = table.name,
                            rollValue = lastResult.rollValue,
                            resolvedText = lastResult.resolvedText,
                            timestamp = lastResult.timestamp
                        )
                    )
                }
            }
            previousResult = lastResult
        }
    }

    val sisterTables = remember(allTables, activePhase, table.id) {
        if (allTables.isEmpty()) emptyList()
        else if (activePhase == TablePhase.ALL) {
            allTables.filter { it.id != table.id }
        } else {
            allTables.filter { candidate ->
                candidate.id != table.id && detectTablePhase(candidate) == activePhase
            }
        }
    }

    TableDetailContainer(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        embedded = embedded
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .paperBackground(tintColor = MaterialTheme.colorScheme.surface, alpha = 0.06f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Cabecera compacta con menú de administración secundario
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ThemeChapterHeader(table.name, Modifier.weight(1f), categoryEmblem(table.category))
                Box {
                    IconButton(onClick = { headerMenuExpanded = true }) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Opciones",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = headerMenuExpanded,
                        onDismissRequest = { headerMenuExpanded = false }
                    ) {
                        DropdownMenuItem(text = { Text("Lectura cómoda") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, null) },
                            onClick = { headerMenuExpanded = false; showComfortReading = true })
                        DropdownMenuItem(
                            text = { Text("Editar tabla") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = { headerMenuExpanded = false; onEdit() }
                        )
                        if (onExport != null) DropdownMenuItem(
                            text = { Text("Exportar tabla") },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                            onClick = { headerMenuExpanded = false; onExport() }
                        )
                    }
                }
            }
            Text(
                text = buildString {
                    if (table.tags.isNotEmpty()) {
                        append(table.tags.joinToString("  ·  ") {
                            it.name.removeSuffix(".json").replace("_", " ")
                        })
                        append("  ·  ")
                    }
                    append(table.rollFormula)
                    append("  ·  ${table.entries.size} entradas")
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(24.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            Spacer(Modifier.height(16.dp))

            if (onSelectEntry != null) {
                Text("Modo manual: consulta la tabla y toca la fila obtenida con tus dados.",
                    style = MaterialTheme.typography.bodySmall)
                if (table.rollMode == TableRollMode.RANGE && table.entries.any { it.minRoll != it.maxRoll }) {
                    OutlinedTextField(value = manualDie, onValueChange = { value ->
                        if (value.all(Char::isDigit)) { manualDie = value; manualError = null }
                    }, label = { Text("Número del dado para rangos (si corresponde)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                manualError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            TableEntriesPreview(table, if (isRolling) null else lastResult?.rollValue,
                onSelectEntry = onSelectEntry?.let { select -> { entryIndex ->
                    val entry = table.entries[entryIndex]
                    val die = manualDie.toIntOrNull()
                    if (table.rollMode == TableRollMode.RANGE && entry.minRoll != entry.maxRoll && die == null)
                        manualError = "Escribe el número del dado para este rango."
                    else if (table.rollMode == TableRollMode.RANGE && die != null && die !in entry.minRoll..entry.maxRoll)
                        manualError = "El dado no pertenece a la fila elegida."
                    else { manualError = null; select(entryIndex, die) }
                } }, rollingIndex = rollingIndex, revealKey = revealKey,
                selectedEntryIndex = lastResult?.selectedEntryIndex)

            Spacer(Modifier.height(16.dp))
            PaperSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                textureAlpha = 0.04f
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text("Tirada", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item { Text("Cantidad", style = MaterialTheme.typography.labelMedium) }
                        items(listOf(1, 3, 5, 10)) { count ->
                            FilterChip(
                                selected = rollCount == count,
                                onClick = { rollCount = count },
                                label = { Text("$count") }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    DeckButton(onClick = { revealKey++; onRoll(rollCount) }, enabled = !isRolling,
                        modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (rollCount == 1) {
                            if (lastResult == null) "Tirar" else "Tirar de nuevo"
                        } else "Tirar × $rollCount")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            DeckOutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Cerrar") }

            // Resultado principal
            AnimatedContent(
                targetState = if (isRolling) "rolling" else lastResult?.resolvedText ?: "—",
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "roll_result"
            ) { text ->
                if (isRolling) {
                    CircularProgressIndicator(modifier = Modifier.size(48.dp))
                } else if (lastResult != null) {
                    PaperSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        textureAlpha = 0.04f
                    ) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("RESULTADO DE LA TIRADA", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(12.dp))
                            // Dado
                            PaperSurface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = lastResult.rollValue.toString(),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center
                            )

                            // Detección inteligente de sub-tabla enlazada
                            val linkedTable = remember(text, allTables, table.id, table.entries, lastResult?.rollValue) {
                                if (allTables.isEmpty() || text == "—") null
                                else {
                                    // 1. Enlace directo desde el entry resuelto si tiene subTableId o subTableRef
                                    val currentRoll = lastResult?.rollValue
                                    val entry = if (currentRoll != null) {
                                        table.entries.firstOrNull { e ->
                                            val min = e.minRoll ?: 0
                                            val max = e.maxRoll ?: min
                                            currentRoll in min..max
                                        }
                                    } else {
                                        table.entries.firstOrNull { it.text.equals(text, ignoreCase = true) }
                                    }
                                    val fromEntry = entry?.subTableId?.let { id ->
                                        allTables.firstOrNull { it.id == id && it.id != table.id }
                                    } ?: entry?.subTableRef?.let { ref ->
                                        allTables.firstOrNull { it.name.contains(ref, ignoreCase = true) && it.id != table.id }
                                    }

                                    fromEntry ?: allTables.firstOrNull { candidate ->
                                        candidate.id != table.id && (
                                            text.contains(candidate.name, ignoreCase = true) ||
                                            (candidate.name.contains("(") && text.contains(candidate.name.substringBefore("(").trim(), ignoreCase = true)) ||
                                            (candidate.name.length > 5 && text.contains(candidate.name.removePrefix("Tabla de ").trim(), ignoreCase = true))
                                        )
                                    } ?: run {
                                        val lower = text.lowercase()
                                        when {
                                            lower.contains("hito ruinoso") || lower.contains("hitos en ruinas") ->
                                                allTables.firstOrNull { it.name.contains("Hitos en Ruinas", ignoreCase = true) && it.id != table.id }
                                            lower.contains("característica natural") || lower.contains("caracteristica natural") || lower.contains("rasgos naturales") ->
                                                allTables.firstOrNull { it.name.contains("Rasgos Naturales", ignoreCase = true) && it.id != table.id }
                                            lower.contains("área de corrupción") || lower.contains("area de corrupcion") || lower.contains("mácula") || lower.contains("macula") ->
                                                allTables.firstOrNull { (it.name.contains("Viaje por Mácula", ignoreCase = true) || it.name.contains("Corrupción", ignoreCase = true)) && it.id != table.id }
                                            lower.contains("criaturas de la carne") ->
                                                allTables.firstOrNull { it.name.contains("Criaturas de la Carne", ignoreCase = true) && it.id != table.id }
                                            lower.contains("sirvientes del coro") ->
                                                allTables.firstOrNull { it.name.contains("Sirvientes del Coro", ignoreCase = true) && it.id != table.id }
                                            lower.contains("supervivientes") ->
                                                allTables.firstOrNull { it.name.contains("Supervivientes del Páramo", ignoreCase = true) && it.id != table.id }
                                            else -> null
                                        }
                                    }
                                }
                            }

                            if (linkedTable != null && onSwitchTable != null) {
                                Spacer(Modifier.height(10.dp))
                                ElevatedButton(
                                    onClick = { onSwitchTable(linkedTable.id) },
                                    colors = ButtonDefaults.elevatedButtonColors(
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "🎲 Continuar en: ${linkedTable.name}",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            } else if (text.contains("Bifurcación", ignoreCase = true) || text.contains("Bifurcacion", ignoreCase = true)) {
                                Spacer(Modifier.height(10.dp))
                                ElevatedButton(
                                    onClick = { revealKey++; onRoll(1) },
                                    colors = ButtonDefaults.elevatedButtonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "🎲 Tirar camino conectado (1d6)",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }

                            val manualRef = remember(text, table.description) {
                                val src = when {
                                    text.contains("Manual:", ignoreCase = true) || text.contains("Ver en manual", ignoreCase = true) -> text
                                    table.description.contains("Manual:", ignoreCase = true) || table.description.contains("Ver en manual", ignoreCase = true) -> table.description
                                    else -> null
                                }
                                src?.let {
                                    val regex = Regex("""(?:📖\s*)?(?:Ver en manual:\s*|Manual:\s*)([^·\n]+)""", RegexOption.IGNORE_CASE)
                                    regex.find(it)?.groupValues?.get(1)?.trim()
                                }
                            }

                            if (manualRef != null) {
                                Spacer(Modifier.height(8.dp))
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.MenuBook,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = "📖 Referencia: $manualRef",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }

                            if (onSendToNotes != null) {
                                Spacer(Modifier.height(12.dp))
                                OutlinedButton(
                                    onClick = { onSendToNotes(table.name, text) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Registrar en Diario")
                                }
                            }
                        }
                    }
                } else {
                    // Estado inicial (sin tirada)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.Casino,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Pulsa para tirar",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Cadena de la Escena Acumulada
            if (sceneSteps.size >= 2) {
                Spacer(Modifier.height(16.dp))
                PaperSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    textureAlpha = 0.05f
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Cadena de la Escena (${sceneSteps.size} tiradas)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            TextButton(
                                onClick = { sceneSteps.clear() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Limpiar", style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        sceneSteps.forEachIndexed { index, step ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "${index + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${step.tableName} [Dado: ${step.rollValue}]",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = step.resolvedText,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            if (index < sceneSteps.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        val compiledSummary = remember(sceneSteps.toList()) {
                            buildString {
                                appendLine("### Escena: ${table.name}")
                                sceneSteps.forEachIndexed { idx, s ->
                                    appendLine("${idx + 1}. **${s.tableName}** [${s.rollValue}]: ${s.resolvedText}")
                                }
                            }.trim()
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onSendToNotes != null) {
                                OutlinedButton(
                                    onClick = { onSendToNotes("Escena: ${table.name}", compiledSummary) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Registrar Escena", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            IconButton(
                                onClick = { clipboardManager.setText(AnnotatedString(compiledSummary)) }
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copiar resumen",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (batchResults.size > 1) {
                Spacer(Modifier.height(12.dp))
                PaperSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    textureAlpha = 0.04f
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text("Resultados de esta tanda (${batchResults.size})", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        batchResults.forEachIndexed { index, result ->
                            Text(
                                "${index + 1}. [${result.rollValue}] ${result.resolvedText}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            // Historial de tiradas de esta sesión
            if (recentResults.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Historial de esta sesión",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(recentResults) { result ->
                        HistoryRow(result)
                    }
                }
            }

            // Selector de Fases y Tablas Hermanas
            if (allTables.isNotEmpty() && onSwitchTable != null) {
                Spacer(Modifier.height(20.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Fases y Tablas Relacionadas",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${sisterTables.size} disponibles",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(8.dp))

                // Selector de Fases
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(TablePhase.values()) { phase ->
                        FilterChip(
                            selected = activePhase == phase,
                            onClick = { activePhase = phase },
                            leadingIcon = {
                                Icon(phase.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(phase.title, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Tablas Hermanas de la Fase
                if (sisterTables.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(sisterTables) { sister ->
                            AssistChip(
                                onClick = { onSwitchTable(sister.id) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Casino,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                },
                                label = {
                                    Text(
                                        text = sister.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                } else {
                    Text(
                        text = "No hay otras tablas en esta fase.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TableDetailContainer(onDismissRequest: () -> Unit, sheetState: SheetState, embedded: Boolean, content: @Composable ColumnScope.() -> Unit) {
    if (embedded) Column(Modifier.fillMaxSize(), content = content)
    else com.deckapp.core.ui.components.AdaptiveDetailSheet(onDismissRequest, sheetState, content)
}

@Composable
private fun HistoryRow(result: TableRollResult) {
    val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault())
        .format(Date(result.timestamp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(28.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = result.rollValue.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        Text(
            text = result.resolvedText,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = timeStr,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

data class SceneChainStep(
    val tableId: Long,
    val tableName: String,
    val rollValue: Int,
    val resolvedText: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class TablePhase(val title: String, val icon: ImageVector, val keywords: List<String>) {
    INCURSION("Incursión", Icons.Default.Explore, listOf("incursión", "incursion", "botín", "botin", "rapiña", "rapina", "saqueo", "lugar", "terreno peligroso")),
    COMBAT("Combate", Icons.Default.SportsMartialArts, listOf("combate", "ia enemiga", "herida", "heridas", "objetivo", "daño", "precisión")),
    EXPLORATION("Viaje", Icons.Default.Terrain, listOf("viaje", "hito", "rasgo", "mácula", "macula", "corrupción", "corrupcion", "encuentro", "tipo de punto", "punto")),
    SETTLEMENT("Asentamiento", Icons.Default.Home, listOf("asentamiento", "refugio", "comercio", "superviviente", "notable")),
    ORACLE("Oráculo/Misión", Icons.Default.AutoAwesome, listOf("empresa", "gancho", "desarrollo", "tensión", "clímax", "oráculo", "oraculo", "acción", "tema", "significancia", "interés", "reacción", "pnj")),
    ALL("Todas", Icons.Default.List, emptyList())
}

private fun detectTablePhase(table: RandomTable): TablePhase {
    val text = "${table.name} ${table.category} ${table.description}".lowercase()
    return when {
        TablePhase.INCURSION.keywords.any { text.contains(it) } -> TablePhase.INCURSION
        TablePhase.COMBAT.keywords.any { text.contains(it) } -> TablePhase.COMBAT
        TablePhase.EXPLORATION.keywords.any { text.contains(it) } -> TablePhase.EXPLORATION
        TablePhase.SETTLEMENT.keywords.any { text.contains(it) } -> TablePhase.SETTLEMENT
        TablePhase.ORACLE.keywords.any { text.contains(it) } -> TablePhase.ORACLE
        else -> TablePhase.ALL
    }
}
