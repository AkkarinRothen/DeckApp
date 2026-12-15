package com.deckapp.feature.draw.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun BoardBlockHeader(
    meta: BoardBlockMeta,
    accent: Color,
    isEditing: Boolean,
    isPinned: Boolean,
    isCollapsed: Boolean,
    isSaving: Boolean,
    showSubtitle: Boolean,
    compactTitle: Boolean = false,
    onTitleClick: (() -> Unit)? = null,
    onExpand: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleCollapse: () -> Unit,
    onConfigure: () -> Unit,
    onRemove: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val directCollapse = maxWidth >= 320.dp && !compactTitle
        if (compactTitle) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val titleModifier = if (!isEditing && onTitleClick != null) {
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onTitleClick)
                } else Modifier.fillMaxWidth()
                Text(
                    text = meta.title,
                    modifier = titleModifier,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    softWrap = true,
                    maxLines = Int.MAX_VALUE,
                    overflow = TextOverflow.Clip
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    StatusIcons(isSaving, isPinned, accent)
                    if (isEditing) {
                        Icon(Icons.Default.DragHandle, "Arrastrar para reordenar", modifier = Modifier.size(20.dp))
                    }
                    BoardBlockOverflowMenu(
                        title = meta.title,
                        isEditing = isEditing,
                        isPinned = isPinned,
                        isCollapsed = isCollapsed,
                        onExpand = onExpand,
                        onTogglePin = onTogglePin,
                        onToggleCollapse = onToggleCollapse,
                        onConfigure = onConfigure,
                        onRemove = onRemove
                    )
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(meta.icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                val titleColModifier = if (!isEditing && onTitleClick != null) {
                    Modifier
                        .weight(1f)
                        .clickable(onClick = onTitleClick)
                } else Modifier.weight(1f)
                Column(titleColModifier) {
                    Text(meta.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (showSubtitle && meta.subtitle.isNotBlank()) {
                        Text(meta.subtitle, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (isSaving) Icon(Icons.Default.CloudSync, "Guardando", modifier = Modifier.size(16.dp))
                if (isPinned) Icon(Icons.Default.PushPin, "Bloque fijado", tint = accent, modifier = Modifier.size(16.dp))
                if (isEditing) Icon(Icons.Default.DragHandle, "Arrastrar para reordenar", modifier = Modifier.size(20.dp))
                if (!isEditing && directCollapse) {
                    IconButton(onClick = onToggleCollapse, modifier = Modifier.size(48.dp)) {
                        Icon(if (isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                            contentDescription = if (isCollapsed) "Expandir bloque" else "Contraer bloque")
                    }
                }
                BoardBlockOverflowMenu(
                    title = meta.title,
                    isEditing = isEditing,
                    isPinned = isPinned,
                    isCollapsed = isCollapsed,
                    onExpand = onExpand,
                    onTogglePin = onTogglePin,
                    onToggleCollapse = onToggleCollapse,
                    onConfigure = onConfigure,
                    onRemove = onRemove
                )
            }
        }
    }
}

@Composable
private fun BoardBlockOverflowMenu(
    title: String,
    isEditing: Boolean,
    isPinned: Boolean,
    isCollapsed: Boolean,
    onExpand: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleCollapse: () -> Unit,
    onConfigure: () -> Unit,
    onRemove: () -> Unit
) {
    var menuExpanded by remember(title) { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.MoreVert, contentDescription = "Acciones de $title")
        }
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
            if (!isEditing) {
                DropdownMenuItem(text = { Text(if (isCollapsed) "Expandir contenido" else "Contraer contenido") },
                    leadingIcon = { Icon(if (isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess, contentDescription = null) },
                    onClick = { menuExpanded = false; onToggleCollapse() })
                DropdownMenuItem(text = { Text("Ampliar bloque") },
                    leadingIcon = { Icon(Icons.Default.OpenInFull, contentDescription = null) },
                    onClick = { menuExpanded = false; onExpand() })
            }
            DropdownMenuItem(text = { Text(if (isPinned) "Desfijar bloque" else "Fijar bloque") },
                leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null) },
                onClick = { menuExpanded = false; onTogglePin() })
            DropdownMenuItem(text = { Text("Configurar bloque") },
                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                onClick = { menuExpanded = false; onConfigure() })
            if (isEditing) {
                DropdownMenuItem(text = { Text("Quitar de la mesa", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null) },
                    onClick = { menuExpanded = false; onRemove() })
            }
        }
    }
}

@Composable
private fun StatusIcons(isSaving: Boolean, isPinned: Boolean, accent: Color) {
    if (isSaving) Icon(Icons.Default.CloudSync, "Guardando", modifier = Modifier.size(16.dp))
    if (isPinned) Icon(Icons.Default.PushPin, "Bloque fijado", tint = accent, modifier = Modifier.size(16.dp))
}
