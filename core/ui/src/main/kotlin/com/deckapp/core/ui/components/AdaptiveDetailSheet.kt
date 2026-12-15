package com.deckapp.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Bottom sheet on phones and a readable side panel on large screens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveDetailSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    content: @Composable ColumnScope.() -> Unit
) {
    val configuration = LocalConfiguration.current
    val wide = configuration.screenWidthDp >= 840 && configuration.screenHeightDp >= 480
    if (!wide) {
        ModalBottomSheet(onDismissRequest = onDismissRequest, sheetState = sheetState, content = content)
    } else {
        Dialog(onDismissRequest = onDismissRequest,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight().clickable(onClick = onDismissRequest))
                Surface(Modifier.width((configuration.screenWidthDp * 0.52f).dp.coerceIn(420.dp, 640.dp)).fillMaxHeight()) {
                    Column(Modifier.safeDrawingPadding()) {
                        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Detalle", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = onDismissRequest, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.Close, "Cerrar detalle") }
                        }
                        HorizontalDivider()
                        Column(Modifier.weight(1f).fillMaxWidth(), content = content)
                    }
                }
            }
        }
    }
}
