package com.deckapp.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun PrimaryNavigation(selected: Int, rail: Boolean, onSelect: (Int) -> Unit) {
    val labels = listOf("Jugar", "Mazos", "Tablas", "Más")
    val icons = listOf(Icons.Default.PlayArrow, Icons.Default.Style, Icons.Default.TableChart, Icons.Default.MoreHoriz)
    if (rail) {
        NavigationRail(Modifier.fillMaxHeight().width(96.dp)) {
            Spacer(Modifier.height(16.dp))
            labels.forEachIndexed { index, label ->
                NavigationRailItem(selected == index, { onSelect(index) },
                    icon = { Icon(icons[index], null) }, label = { Text(label) }, alwaysShowLabel = true)
            }
        }
    } else {
        NavigationBar {
            labels.forEachIndexed { index, label ->
                NavigationBarItem(selected == index, { onSelect(index) },
                    icon = { Icon(icons[index], null) }, label = { Text(label) }, alwaysShowLabel = true)
            }
        }
    }
}

internal enum class MoreDestination { SEARCH, REFERENCES, NPCS, WIKI, MAPS, ENCOUNTERS, MYTHIC, DICE, IMPORT, NOTE, HELP, SETTINGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppMoreSheet(onDismiss: () -> Unit, onSelect: (MoreDestination) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text("Herramientas y biblioteca", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(20.dp))
            val options = listOf(
                Triple(MoreDestination.SEARCH, "Buscar en toda la app", Icons.Default.Search),
                Triple(MoreDestination.REFERENCES, "Referencias y manuales", Icons.AutoMirrored.Filled.MenuBook),
                Triple(MoreDestination.NPCS, "Personajes", Icons.Default.People),
                Triple(MoreDestination.WIKI, "Wiki", Icons.Default.Public),
                Triple(MoreDestination.MAPS, "Mapas", Icons.Default.Map),
                Triple(MoreDestination.ENCOUNTERS, "Encuentros", Icons.Default.SportsMartialArts),
                Triple(MoreDestination.MYTHIC, "Mythic", Icons.Default.AutoAwesome),
                Triple(MoreDestination.DICE, "Dados", Icons.Default.Casino),
                Triple(MoreDestination.NOTE, "Nota rápida", Icons.Default.EditNote),
                Triple(MoreDestination.IMPORT, "Importar mazos", Icons.Default.FileDownload),
                Triple(MoreDestination.HELP, "Guía de uso", Icons.Default.HelpOutline),
                Triple(MoreDestination.SETTINGS, "Ajustes", Icons.Default.Settings)
            )
            options.forEach { (destination, label, icon) ->
                ListItem(headlineContent = { Text(label) }, leadingContent = { Icon(icon, null) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onDismiss(); onSelect(destination) })
            }
        }
    }
}
