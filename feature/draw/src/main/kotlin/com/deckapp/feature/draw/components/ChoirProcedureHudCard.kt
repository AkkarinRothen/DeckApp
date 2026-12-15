package com.deckapp.feature.draw.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.deckapp.core.domain.usecase.ChoirProcedureCatalog
import com.deckapp.core.domain.usecase.ChoirGuideStep
import com.deckapp.core.model.ChoirGuideMemory
import com.deckapp.core.model.ChoirProcedure
import com.deckapp.core.model.RandomTable
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoirProcedureHudCard(
    memory: ChoirGuideMemory,
    allTables: List<RandomTable>,
    onSelectProcedure: (ChoirProcedure) -> Unit,
    onAdjustDay: (Int) -> Unit,
    onAdjustTurn: (Int) -> Unit,
    onAdjustIncursionActions: (Int) -> Unit,
    onResolveAction: (actionId: String, revision: Long) -> Unit,
    onRoll: () -> Unit,
    onDraftRoll: (String) -> Unit,
    onOpenTable: (RandomTable) -> Unit,
    onOpenTableByName: (String) -> Unit,
    onOpenFullGuide: () -> Unit,
    onApplyBoardTemplate: (com.deckapp.feature.draw.SessionBoardTemplatePreset) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    var offsetX by rememberSaveable { mutableFloatStateOf(0f) }
    var offsetY by rememberSaveable { mutableFloatStateOf(0f) }

    val step: ChoirGuideStep? = remember(memory.progress, memory.anguishChecks, memory.revision) {
        ChoirProcedureCatalog.current(memory)
    }
    val activeProcedure = memory.progress.active ?: ChoirProcedure.EXPLORATION
    val day = memory.progress.day
    val turnsSpent = memory.progress.turnsSpent
    val incursionActions = memory.progress.incursionActions
    val hasAnguish = memory.anguishChecks.isNotEmpty()

    val turnName = when (turnsSpent) {
        0 -> "Madrugada"
        1 -> "Mañana"
        2 -> "Tarde"
        3 -> "Atardecer"
        4 -> "Noche"
        else -> "Turno $turnsSpent"
    }

    Box(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
    ) {
        if (!isExpanded) {
            // Pill / Capsule compact status
            Surface(
                onClick = { isExpanded = true },
                shape = CircleShape,
                color = if (hasAnguish) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (hasAnguish) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                tonalElevation = 6.dp,
                shadowElevation = 4.dp,
                border = BorderStroke(
                    1.dp,
                    if (hasAnguish) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            offsetX += dragAmount.x
                            offsetY += dragAmount.y
                        }
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (hasAnguish) Icons.Default.Warning else Icons.Default.Explore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (hasAnguish) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = when {
                            hasAnguish -> "¡Prueba de Angustia!"
                            activeProcedure == ChoirProcedure.EXPLORATION -> "Día $day · $turnName ($turnsSpent/4)"
                            activeProcedure == ChoirProcedure.INCURSION -> "Incursión · $incursionActions/15 acc."
                            else -> ChoirProcedureCatalog.info(activeProcedure).title
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = Icons.Default.OpenInFull,
                        contentDescription = "Expandir procedimiento",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        } else {
            // Full expanded operational HUD card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier
                    .widthIn(min = 320.dp, max = 380.dp)
                    .animateContentSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Drag handle & top bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    offsetX += dragAmount.x
                                    offsetY += dragAmount.y
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 28.dp, height = 4.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.outlineVariant)
                                )
                                Text(
                                    text = "Procedimiento",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Full guide button
                        IconButton(
                            onClick = onOpenFullGuide,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = "Manual completo",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.width(4.dp))

                        // Collapse button
                        IconButton(
                            onClick = { isExpanded = false },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.CloseFullscreen,
                                contentDescription = "Minimizar",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Quick Phase Selector Chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            ChoirProcedure.EXPLORATION to "Explorar",
                            ChoirProcedure.INCURSION to "Incursión",
                            ChoirProcedure.COMBAT to "Combate",
                            ChoirProcedure.SETTLEMENT to "Refugio"
                        ).forEach { (proc, label) ->
                            val isSelected = activeProcedure == proc
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectProcedure(proc) },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }

                    // Button to apply phase board template
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                val preset = when (activeProcedure) {
                                    ChoirProcedure.EXPLORATION -> com.deckapp.feature.draw.SessionBoardTemplatePreset.CHOIR_EXPLORATION
                                    ChoirProcedure.INCURSION, ChoirProcedure.INCURSION_SETUP -> com.deckapp.feature.draw.SessionBoardTemplatePreset.CHOIR_INCURSION
                                    ChoirProcedure.COMBAT, ChoirProcedure.AFTERMATH -> com.deckapp.feature.draw.SessionBoardTemplatePreset.CHOIR_COMBAT
                                    ChoirProcedure.SETTLEMENT, ChoirProcedure.SETTLEMENT_SETUP -> com.deckapp.feature.draw.SessionBoardTemplatePreset.CHOIR_SETTLEMENT
                                    else -> com.deckapp.feature.draw.SessionBoardTemplatePreset.CHOIR_EXPLORATION
                                }
                                onApplyBoardTemplate(preset)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(
                                Icons.Default.DashboardCustomize,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Disponer mesa para esta fase",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Live Interactive Counters
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (activeProcedure == ChoirProcedure.EXPLORATION) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    // Day control
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Día:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.width(4.dp))
                                        IconButton(onClick = { onAdjustDay(-1) }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Default.Remove, contentDescription = "Día -1", modifier = Modifier.size(14.dp))
                                        }
                                        Text("$day", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        IconButton(onClick = { onAdjustDay(1) }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Default.Add, contentDescription = "Día +1", modifier = Modifier.size(14.dp))
                                        }
                                    }

                                    // Turn control
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Turno:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.width(4.dp))
                                        IconButton(onClick = { onAdjustTurn(-1) }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Default.Remove, contentDescription = "Turno -1", modifier = Modifier.size(14.dp))
                                        }
                                        Text("$turnsSpent/4", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        IconButton(onClick = { onAdjustTurn(1) }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Default.Add, contentDescription = "Turno +1", modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = turnName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (turnsSpent >= 4) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = MaterialTheme.colorScheme.errorContainer
                                        ) {
                                            Text(
                                                "¡Anochece! Acampar",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            } else if (activeProcedure == ChoirProcedure.INCURSION || activeProcedure == ChoirProcedure.INCURSION_SETUP) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Reloj Incursión:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { onAdjustIncursionActions(-1) }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Default.Remove, contentDescription = "Acción -1", modifier = Modifier.size(14.dp))
                                        }
                                        Text(
                                            text = "$incursionActions/15 acciones",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (incursionActions <= 3) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                        )
                                        IconButton(onClick = { onAdjustIncursionActions(1) }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Default.Add, contentDescription = "Acción +1", modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = ChoirProcedureCatalog.info(activeProcedure).summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Active Step Content
                    if (step != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = step.instruction,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )

                            // Step Actions
                            if (step.actions.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    step.actions.forEach { action ->
                                        FilledTonalButton(
                                            onClick = { onResolveAction(action.id, memory.revision) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            if (step.die != null && action.id.contains("roll", true)) {
                                                Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                            }
                                            Text(action.label, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }

                        // Linked Tables Chips
                        if (step.tables.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Casino,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Tablas del procedimiento:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    step.tables.forEach { tableName ->
                                        SuggestionChip(
                                            onClick = { onOpenTableByName(tableName) },
                                            label = {
                                                Text(
                                                    tableName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            icon = {
                                                Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(12.dp))
                                            },
                                            modifier = Modifier.height(28.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
