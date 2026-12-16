package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deckapp.core.model.PLAYMAT_STATUS_PRESETS
import com.deckapp.core.model.PlaymatStatusChip
import kotlin.math.roundToInt

private fun chipColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFFB0BEC5))

/** Ficha de estado arrastrable: toque = +1, pulsación larga = -1 (a 0 desaparece). */
@Composable
internal fun PlaymatStatusChipItem(
    chip: PlaymatStatusChip,
    zoom: Float,
    onMove: (Float, Float) -> Unit,
    onAdjust: (Int) -> Unit,
    onDelete: () -> Unit
) {
    var localX by remember(chip.id, chip.x) { mutableFloatStateOf(chip.x) }
    var localY by remember(chip.id, chip.y) { mutableFloatStateOf(chip.y) }
    var isDragging by remember { mutableStateOf(false) }
    val color = chipColor(chip.colorHex)

    Row(
        modifier = Modifier
            .offset { IntOffset((localX * zoom).roundToInt(), (localY * zoom).roundToInt()) }
            .shadow(if (isDragging) 12.dp else 3.dp, CircleShape)
            .background(color.copy(alpha = 0.92f), CircleShape)
            .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
            .playmatPieceDrag(
                id = "status:${chip.id}", x = chip.x, y = chip.y,
                onDragging = { isDragging = it },
                onPreview = { x, y -> localX = x; localY = y },
                onCommit = { x, y -> localX = x; localY = y; onMove(x, y) },
                onTap = { onAdjust(1) },
                onLongPress = { onAdjust(-1) }
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(chip.emoji, fontSize = 18.sp)
        Text(chip.label, color = Color(0xFF1B1B1F), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
        Text(
            "×${chip.count}",
            color = Color(0xFF1B1B1F), fontWeight = FontWeight.Bold, fontSize = 15.sp
        )
    }
}

/** Selector de fichas rápidas. */
@Composable
internal fun PlaymatStatusChipPicker(
    onPick: (PlaymatStatusChip) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fichas de estado") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Toca una ficha para soltarla en la mesa. Luego: toque = +1, mantener = −1.",
                    style = MaterialTheme.typography.bodySmall
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 260.dp)
                ) {
                    items(PLAYMAT_STATUS_PRESETS, key = { it.label }) { preset ->
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .background(chipColor(preset.colorHex).copy(alpha = 0.25f), RoundedCornerShape(24.dp))
                                .border(1.dp, chipColor(preset.colorHex), RoundedCornerShape(24.dp))
                                .clickable { onPick(preset) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(preset.emoji, fontSize = 18.sp)
                            Text(preset.label, maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}

/** Medidor global de tensión: suma de las fichas marcadas como tensión. */
@Composable
internal fun PlaymatTensionMeter(total: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = Color(0xFF14151B).copy(alpha = 0.88f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF8A65))
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Default.Bolt, null, tint = Color(0xFFFF8A65), modifier = Modifier.size(18.dp))
            Text("Tensión $total", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}
