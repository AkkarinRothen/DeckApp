package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.deckapp.core.model.Card
import com.deckapp.core.ui.components.MarkdownText
import com.deckapp.core.ui.util.toCoilModel

internal fun readablePlaymatCard(state: PlaymatOverlayState, card: Card): Boolean =
    playmatCardFaceVisible(state.activeSurface, card)

/** Once placed, the face on the table is authoritative; private hand cards use their reveal state. */
internal fun playmatCardFaceVisible(surface: com.deckapp.core.model.PlaymatSurface, card: Card): Boolean =
    surface.cards.firstOrNull { it.cardId == card.id }?.isFaceUp ?: card.isRevealed

@Composable
private fun PlaymatReadingCard(state: PlaymatOverlayState, card: Card, modifier: Modifier = Modifier) {
    val readable = readablePlaymatCard(state, card)
    val face = card.faces.getOrNull(card.currentFaceIndex) ?: card.faces.firstOrNull()
    val image = if (readable) face?.imagePath ?: face?.reversedImagePath else state.deckBackImages[card.originDeckId ?: card.stackId]
    var zoom by remember(card.id, readable) { mutableFloatStateOf(1f) }
    var pan by remember(card.id, readable) { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { scale, delta, _ ->
        zoom = (zoom * scale).coerceIn(1f, 5f)
        pan = if (zoom > 1f) pan + delta else Offset.Zero
    }
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (readable) card.title else "Carta boca abajo", style = MaterialTheme.typography.titleLarge)
        image?.let {
            Box(Modifier.fillMaxWidth().height(240.dp).clipToBounds().transformable(transform)) {
                AsyncImage(it.toCoilModel(), if (readable) card.title else "Reverso",
                    Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y }, contentScale = ContentScale.Fit)
            }
            if (zoom > 1f) TextButton(onClick = { zoom = 1f; pan = Offset.Zero }) { Text("Restablecer imagen") }
        }
        if (readable) {
            val text = face?.zones.orEmpty().map { it.text }.filter(String::isNotBlank).joinToString("\n\n").ifBlank { card.dmNotes.orEmpty() }
            MarkdownText(text.ifBlank { "Sin texto adicional. Podés ampliar la imagen con dos dedos." })
        } else Text("El contenido permanece oculto hasta que reveles la carta.")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaymatOverlapSheet(state: PlaymatOverlayState, onRead: (Long) -> Unit) {
    val qol = LocalPlaymatQol.current
    val ids = qol.overlappingIds.filter { it in state.cardsById }
    if (ids.isEmpty()) return
    ModalBottomSheet(onDismissRequest = { qol.overlappingIds = emptyList() }) {
        Column(Modifier.fillMaxWidth().heightIn(max = 600.dp).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${ids.size} cartas en este lugar", style = MaterialTheme.typography.headlineSmall)
            Text("Elegí una para seleccionarla o recorré la pila sin desplegarla.")
            ids.forEach { id -> state.cardsById[id]?.let { card ->
                val readable = readablePlaymatCard(state, card)
                val image = if (readable) card.faces.getOrNull(card.currentFaceIndex)?.let { it.imagePath ?: it.reversedImagePath } else state.deckBackImages[card.originDeckId ?: card.stackId]
                Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 2.dp) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(image?.toCoilModel(), if (readable) card.title else "Reverso", Modifier.size(48.dp, 68.dp), contentScale = ContentScale.Fit)
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(if (readable) card.title else "Carta boca abajo")
                            Row {
                                TextButton(onClick = { state.actions.onSelectCard(id); qol.overlappingIds = emptyList() }) { Text("Seleccionar") }
                                TextButton(onClick = { qol.browseIds = ids; qol.overlappingIds = emptyList(); onRead(id) }) { Text("Leer") }
                            }
                        }
                    }
                }
            } }
            TextButton(onClick = { qol.overlappingIds = emptyList() }) { Text("Cerrar") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaymatMobileReader(state: PlaymatOverlayState, initialId: Long, onClose: () -> Unit) {
    val qol = LocalPlaymatQol.current
    val group = state.activeSurface.groups.firstOrNull { "card:$initialId" in it.memberIds }
    val pages = (qol.browseIds.takeIf { initialId in it } ?: group?.memberIds?.mapNotNull { it.removePrefix("card:").toLongOrNull() }
        ?: (state.activeSurface.cards.map { it.cardId } + state.hand.map { it.id })).filter { it in state.cardsById }.distinct()
    var currentId by rememberSaveable(initialId) { mutableLongStateOf(initialId) }
    val index = pages.indexOf(currentId).coerceAtLeast(0)
    val card = state.cardsById[currentId] ?: return
    var moving by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Lectura de cartas", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onClose) { Text("Cerrar") }
            }
            key(card.id) { PlaymatReadingCard(state, card, Modifier.weight(1f).fillMaxWidth()) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { currentId = pages[index - 1] }, enabled = index > 0) { Text("Anterior") }
                Text("${index + 1}/${pages.size}")
                TextButton(onClick = { currentId = pages[index + 1] }, enabled = index < pages.lastIndex) { Text("Siguiente") }
            }
            Row(Modifier.fillMaxWidth().navigationBarsPadding(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { moving = true }) { Text("Mover a…") }
                TextButton(onClick = { state.actions.onSelectCard(card.id); onClose() }, enabled = state.activeSurface.cards.any { it.cardId == card.id }) { Text("Seleccionar") }
                TextButton(onClick = { state.actions.onCardDetailClick(card.id); onClose() }, enabled = readablePlaymatCard(state, card)) { Text("Ficha") }
            }
        }
    }
    if (moving) PlaymatMoveDestinationSheet(state, setOf("card:${card.id}"), onDismiss = { moving = false; onClose() })
}

@Composable
internal fun PlaymatTabletReader(state: PlaymatOverlayState, availableWidth: Float, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val qol = LocalPlaymatQol.current
    var pinned by rememberSaveable(state.activeSurface.id) { mutableStateOf(emptyList<Long>()) }
    var widthFraction by rememberSaveable { mutableFloatStateOf(0.42f) }
    val ids = (pinned.filter { it in state.cardsById } + listOfNotNull(state.selectedCard?.id)).distinct().takeLast(2)
    if (ids.isEmpty()) { qol.readerBounds = Rect.Zero; return }
    DisposableEffect(Unit) { onDispose { qol.readerBounds = Rect.Zero } }
    Surface(modifier.width((availableWidth * widthFraction).coerceAtLeast(280f).dp).fillMaxHeight(0.72f)
        .onGloballyPositioned { qol.readerBounds = Rect(it.positionInWindow(), androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())) },
        shape = MaterialTheme.shapes.large, tonalElevation = 8.dp, shadowElevation = 8.dp) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (ids.size == 2) "Comparar cartas" else "Lectura fija", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { pinned = emptyList(); onClose() }) { Text("Cerrar") }
            }
            Slider(widthFraction, onValueChange = { widthFraction = it }, valueRange = 0.35f..0.68f)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ids.forEach { id -> state.cardsById[id]?.let { card -> key(id) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        PlaymatReadingCard(state, card, Modifier.weight(1f).fillMaxWidth())
                        TextButton(onClick = { pinned = if (id in pinned) pinned - id else (pinned + id).takeLast(2) }) {
                            Text(if (id in pinned) "Soltar fijación" else "Fijar para comparar")
                        }
                        TextButton(onClick = { state.actions.onCardDetailClick(id) }, enabled = readablePlaymatCard(state, card)) { Text("Ficha completa") }
                    }
                } } }
            }
            if (pinned.isNotEmpty() && ids.size == 1) Text("Tocá otra carta en la mesa para compararlas.", style = MaterialTheme.typography.labelMedium)
        }
    }
}
