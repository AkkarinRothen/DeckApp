package com.deckapp.feature.deck

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deckapp.core.model.Card
import com.deckapp.core.model.CardAspectRatio
import com.deckapp.core.ui.components.CardThumbnail
import com.deckapp.core.ui.components.MarkdownText

@Composable
internal fun DeckCardDetailPane(card: Card, aspectRatio: CardAspectRatio, onOpen: () -> Unit, onClose: () -> Unit) {
    Surface(Modifier.width(320.dp).fillMaxHeight(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(card.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.Close, "Plegar detalle") }
            }
            CardThumbnail(card = card, height = 280.dp, showTitle = false, aspectRatio = aspectRatio)
            card.faces.getOrNull(card.currentFaceIndex)?.let { face ->
                if (card.faces.size > 1) Text(face.name, style = MaterialTheme.typography.labelLarge)
                face.zones.filter { it.text.isNotBlank() }.forEach { zone -> MarkdownText(markdown = zone.text) }
            }
            Button(onClick = onOpen, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Abrir carta completa") }
        }
    }
}
