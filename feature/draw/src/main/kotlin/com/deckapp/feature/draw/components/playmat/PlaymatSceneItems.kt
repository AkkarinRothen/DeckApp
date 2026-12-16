package com.deckapp.feature.draw.components.playmat

import android.view.HapticFeedbackConstants
import androidx.compose.animation.*
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.deckapp.core.model.*
import com.deckapp.core.ui.util.toCoilModel
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Representación geométrica de una ranura dentro de una plantilla temática.
 */

/**
 * Silueta guía translúcida ("Ghost Preview") que muestra en tiempo real dónde encajará la pieza.
 */
@Composable
internal fun PlaymatGhostSilhouette(
    x: Float,
    y: Float,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    zoom: Float,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(8.dp),
    accentColor: Color = Color(0xFF00E5FF),
    label: String? = null
) {
    Box(
        modifier = Modifier
            .offset { IntOffset((x * zoom).roundToInt(), (y * zoom).roundToInt()) }
            .size(width, height)
            .border(
                width = 2.dp,
                color = accentColor.copy(alpha = 0.85f),
                shape = shape
            )
            .background(
                accentColor.copy(alpha = 0.15f),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = (12 * zoom.coerceIn(1f, 1.3f)).sp,
                    fontWeight = FontWeight.Bold
                ),
                color = accentColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(4.dp)
            )
        }
    }
}

@Composable
internal fun PlaymatCardItem(
    placement: PlaymatCardPlacement,
    card: Card,
    backImage: String?,
    isSelected: Boolean,
    isConnectingSource: Boolean = false,
    isMovementEnabled: Boolean = true,
    zoom: Float,
    cameraX: Float,
    cameraY: Float,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    onCameraPanBy: (Float, Float) -> Unit,
    onCardDragPreviewChanged: (PlaymatCardDragPreview?) -> Unit,
    templateSlots: List<TemplateSlotDef>,
    snapToGrid: Boolean = false,
    gridType: PlaymatGridType = PlaymatGridType.NONE,
    cellSizeDp: Float = 48f,
    decks: List<PlaymatDeckPlacement> = emptyList(),
    dropSurface: PlaymatSurface = PlaymatSurface(decks = decks),
    onDropConfirmed: (String) -> Unit = {},
    onCardClick: () -> Unit,
    onCardDoubleTap: () -> Unit = {},
    onCardLongPress: () -> Unit = onCardClick,
    onMove: (cardId: Long, finalX: Float, finalY: Float, slotTag: String?) -> Unit,
    onHoverSlotChanged: (String?) -> Unit,
    onReturnToDeck: (Long) -> Unit = {},
    onDiscardCard: (Long) -> Unit = {},
    onDropTargetHoverChanged: (deckId: Long?, isDiscard: Boolean) -> Unit = { _, _ -> },
    flashOnArrival: Boolean = false,
    isCovered: Boolean = false,
    lowDetail: Boolean = false,
    onBringToFront: () -> Unit = {},
    onStackSuggested: (movedCardId: Long, targetCardId: Long) -> Unit = { _, _ -> }
) {
    val view = LocalView.current
    val quietEffects = LocalPlaymatOptions.current.quietEffects
    val highContrast = LocalPlaymatOptions.current.highContrast
    // Destello breve cuando la carta llega a la mesa o cambia de lugar por otra via (robo, acomodo, deshacer).
    val isDraggingForFlash = remember { mutableStateOf(false) }
    val arrivalFlash = remember(placement.cardId) { androidx.compose.animation.core.Animatable(0f) }
    var arrivalSeenPosition by remember(placement.cardId) { mutableStateOf<Pair<Float, Float>?>(null) }
    LaunchedEffect(placement.cardId, placement.x, placement.y) {
        val previous = arrivalSeenPosition
        arrivalSeenPosition = placement.x to placement.y
        val arrived = previous == null && flashOnArrival
        val movedExternally = previous != null && previous != (placement.x to placement.y) && !isDraggingForFlash.value
        if ((arrived || movedExternally) && !quietEffects) {
            arrivalFlash.snapTo(1f)
            arrivalFlash.animateTo(0f, tween(1100))
        }
    }
    val gestureEnvironment = LocalPlaymatGestureEnvironment.current
    val deckFrame = LocalPlaymatDeckFrame.current
    var lastTapUptime by remember(placement.cardId) { mutableLongStateOf(0L) }
    val doubleTapTimeout = androidx.compose.ui.platform.LocalViewConfiguration.current.doubleTapTimeoutMillis
    val width = 120.dp * zoom
    val height = 180.dp * zoom

    var localX by remember(placement.cardId, placement.x) { mutableFloatStateOf(placement.x) }
    var localY by remember(placement.cardId, placement.y) { mutableFloatStateOf(placement.y) }
    var isDragging by remember { mutableStateOf(false) }
    var dragCoordinates by remember(placement.cardId) { mutableStateOf<LayoutCoordinates?>(null) }
    val latestDragCoordinates = rememberUpdatedState(dragCoordinates)

    // Física de inclinación dinámica ("tilt") proporcional a la velocidad del arrastre
    var tiltZ by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    var tiltX by remember { mutableFloatStateOf(0f) }

    val animatedTiltZ by animateFloatAsState(
        targetValue = if (isDragging && !quietEffects) tiltZ else 0f,
        animationSpec = if (quietEffects) snap() else spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "cardTiltZ"
    )
    val animatedTiltY by animateFloatAsState(
        targetValue = if (isDragging && !quietEffects) tiltY else 0f,
        animationSpec = if (quietEffects) snap() else spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "cardTiltY"
    )
    val animatedTiltX by animateFloatAsState(
        targetValue = if (isDragging && !quietEffects) tiltX else 0f,
        animationSpec = if (quietEffects) snap() else spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "cardTiltX"
    )

    LaunchedEffect(placement.x, placement.y) {
        if (!isDragging) {
            localX = placement.x
            localY = placement.y
        }
    }

    val animatedRotation by animateFloatAsState(
        targetValue = placement.rotationDegrees.toFloat(),
        animationSpec = if (quietEffects) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "cardRotation"
    )

    val animatedFlipRotation by animateFloatAsState(
        targetValue = if (placement.isFaceUp) 0f else 180f,
        animationSpec = if (quietEffects) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "cardFlipRotation"
    )

    val density = LocalDensity.current

    // Detección de ranura más cercana de la plantilla
    val currentNearestSlot = remember(localX, localY, isDragging, templateSlots) {
        if (!isDragging || templateSlots.isEmpty()) null
        else {
            val snapThreshold = 60f
            templateSlots.find { slot ->
                hypot(slot.x - localX, slot.y - localY) <= snapThreshold
            }
        }
    }

    LaunchedEffect(currentNearestSlot) {
        onHoverSlotChanged(currentNearestSlot?.tag)
    }

    // Detección de zonas de soltado inteligentes (Mazo original o Pila de descarte)
    val originStackId = remember(card) { card.originDeckId ?: card.stackId }
    val originDeck = remember(decks, originStackId) { decks.firstOrNull { it.stackId == originStackId } }

    val cardCenterX = localX + 60f
    val cardCenterY = localY + 90f

    val intent = if (isDragging) deckFrame?.hover?.takeIf { deckFrame.hoverCardId == card.id }
        ?: resolvePlaymatDrop(dropSurface, card, cardCenterX, cardCenterY) else null
    val isOverDeck = intent?.kind == PlaymatDropKind.DECK
    val isOverDiscard = intent?.kind == PlaymatDropKind.DISCARD
    LaunchedEffect(isOverDeck, isOverDiscard, originStackId) {
        if (isDragging) {
            onDropTargetHoverChanged(
                if (isOverDeck || isOverDiscard) originStackId else null,
                isOverDiscard
            )
        }
    }

    // Coordenadas de silueta guía (Ghost Preview) si hay acople
    val ghostPreview = remember(isDragging, isOverDeck, isOverDiscard, currentNearestSlot, snapToGrid, gridType, cellSizeDp, localX, localY) {
        if (!isDragging || isOverDeck || isOverDiscard) null
        else if (currentNearestSlot != null) {
            Triple(currentNearestSlot.x, currentNearestSlot.y, currentNearestSlot.label)
        } else if (snapToGrid && gridType != PlaymatGridType.NONE && cellSizeDp > 0f) {
            val snappedX = round(localX / cellSizeDp) * cellSizeDp
            val snappedY = round(localY / cellSizeDp) * cellSizeDp
            Triple(snappedX, snappedY, null)
        } else null
    }

    val elevation by animateDpAsState(
        targetValue = if (isDragging && !quietEffects) 24.dp else if (isSelected) 14.dp else 6.dp,
        animationSpec = if (quietEffects) snap() else tween(180),
        label = "cardElevation"
    )

    val scale by animateFloatAsState(
        targetValue = if (isOverDeck || isOverDiscard) 0.96f else if (isDragging) 1.05f else 1.0f,
        animationSpec = if (quietEffects) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "cardScale"
    )

    // Lectura de pista / señal activa de la carta
    val cueText = remember(card, placement.rotationDegrees) {
        card.activeZone?.text?.ifBlank { null }
            ?: card.faces.firstOrNull()?.zones?.firstOrNull()?.text?.ifBlank { null }
            ?: card.title
    }

    // Renderizar silueta guía ("Ghost Preview") debajo de la carta en movimiento
    if (ghostPreview != null) {
        PlaymatGhostSilhouette(
            x = ghostPreview.first,
            y = ghostPreview.second,
            width = width,
            height = height,
            zoom = zoom,
            shape = RoundedCornerShape(8.dp),
            accentColor = if (currentNearestSlot != null) Color(0xFF00E5FF) else MaterialTheme.colorScheme.primary,
            label = ghostPreview.third
        )
    }

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (localX * zoom).roundToInt(),
                    (localY * zoom).roundToInt()
                )
            }
            .size(width, height)
            .zIndex(if (isDragging) 1_000_000f else placement.zIndex.toFloat())
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = animatedRotation + animatedTiltZ
                rotationY = animatedFlipRotation + animatedTiltY
                rotationX = animatedTiltX
                cameraDistance = 14f * density.density
            }
            .onGloballyPositioned { dragCoordinates = it }
            .playmatPieceDrag(
                id = "card:${placement.cardId}", x = placement.x, y = placement.y,
                enabled = isMovementEnabled && !placement.isPinned,
                onDragging = { dragging ->
                    isDragging = dragging
                    isDraggingForFlash.value = dragging
                    if (!dragging) {
                        deckFrame?.clearHover()
                        tiltX = 0f; tiltY = 0f; tiltZ = 0f
                        onCardDragPreviewChanged(null)
                        onDropTargetHoverChanged(null, false)
                        onHoverSlotChanged(null)
                    }
                },
                onPreview = { x, y -> localX = x; localY = y },
                onPointer = { pointer, position ->
                    deckFrame?.updateHover(card, pointer)
                    onCardDragPreviewChanged(PlaymatCardDragPreview(placement.cardId,
                        pointer.x - gestureEnvironment.bounds.left, pointer.y - gestureEnvironment.bounds.top,
                        position.x + 60f, position.y + 90f))
                },
                onCommit = { x, y ->
                    val intent = deckFrame?.hover?.takeIf { deckFrame.hoverCardId == card.id }
                        ?: resolvePlaymatDrop(dropSurface, card, x + 60f, y + 90f)
                    when (intent.kind) {
                        PlaymatDropKind.DECK -> onReturnToDeck(placement.cardId)
                        PlaymatDropKind.DISCARD -> onDiscardCard(placement.cardId)
                        PlaymatDropKind.TABLE -> {
                            val nearest = templateSlots.minByOrNull { hypot(it.x - x, it.y - y) }
                                ?.takeIf { hypot(it.x - x, it.y - y) <= 60f }
                            val snap = snapToGrid && gridType != PlaymatGridType.NONE && cellSizeDp > 0f
                            val finalX = nearest?.x ?: if (snap) round(x / cellSizeDp) * cellSizeDp else x
                            val finalY = nearest?.y ?: if (snap) round(y / cellSizeDp) * cellSizeDp else y
                            localX = finalX; localY = finalY
                            onMove(placement.cardId, finalX, finalY, nearest?.tag)
                            if (nearest == null) {
                                findStackTarget(dropSurface, placement.cardId, finalX + 60f, finalY + 90f)
                                    ?.let { onStackSuggested(placement.cardId, it) }
                            }
                        }
                    }
                    onDropConfirmed(intent.label)
                },
                onTap = {
                    val now = android.os.SystemClock.uptimeMillis()
                    if (lastTapUptime > 0 && now - lastTapUptime <= doubleTapTimeout) {
                        lastTapUptime = 0L; onCardDoubleTap()
                    } else { lastTapUptime = now; onCardClick() }
                },
                onLongPress = onCardLongPress
            )
            .shadow(
                elevation = if (lowDetail && !isDragging && !isSelected) 0.dp else elevation,
                shape = RoundedCornerShape(8.dp)
            )
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = if (isOverDeck || isOverDiscard) 3.5.dp
                    else if (currentNearestSlot != null) 3.dp
                    else if (isConnectingSource) 3.dp
                    else if (isSelected) (if (highContrast) 4.5.dp else 2.5.dp)
                    else if (highContrast) 2.dp
                    else 1.dp,
                color = if (isOverDeck) Color(0xFF00E5FF)
                    else if (isOverDiscard) Color(0xFFFF5252)
                    else if (currentNearestSlot != null) Color(0xFF00E5FF)
                    else if (isConnectingSource) Color(0xFFE53935)
                    else if (isSelected) MaterialTheme.colorScheme.primary
                    else if (highContrast) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(8.dp)
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "Carta ${card.title}"
                stateDescription = buildString {
                    append(if (placement.isFaceUp) "boca arriba" else "boca abajo")
                    if (isSelected) append(", seleccionada")
                    if (placement.isPinned) append(", fija")
                }
            }
            .drawWithContent {
                drawContent()
                val flash = arrivalFlash.value
                if (flash > 0.01f) {
                    val stroke = 5.dp.toPx()
                    drawRoundRect(
                        color = Color(0xFFFFD54F).copy(alpha = flash),
                        topLeft = androidx.compose.ui.geometry.Offset(stroke / 2f, stroke / 2f),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(stroke)
                    )
                }
            }
    ) {
        val isShowingBack = animatedFlipRotation > 90f
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (isShowingBack) {
                        rotationY = 180f // Compensar reflejo para que la imagen o texto del reverso no se inviertan
                    }
                }
        ) {
            if (zoom < 0.28f) {
                Box(Modifier.fillMaxSize().background(if (isShowingBack) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                    Icon(if (isShowingBack) Icons.Default.Style else Icons.Default.CropPortrait,
                        if (isShowingBack) "Carta boca abajo" else card.title, tint = MaterialTheme.colorScheme.primary)
                }
            } else if (!isShowingBack) {
                // Frente de la carta
                val frontImage = card.faces.firstOrNull()?.imagePath ?: card.faces.firstOrNull()?.reversedImagePath
                if (frontImage != null) {
                    AsyncImage(
                        model = frontImage.toCoilModel(),
                        contentDescription = card.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = card.title,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = card.faces.firstOrNull()?.name ?: "Frente",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Banner inferior translúcido para lectura rápida de la pista activa
                if (!cueText.isNullOrBlank() && !(lowDetail && !isSelected)) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter),
                        color = Color.Black.copy(alpha = 0.75f)
                    ) {
                        Text(
                            text = cueText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = (12 * zoom.coerceIn(1f, 1.3f)).sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
            } else {
                // Reverso de la carta
                if (backImage != null) {
                    AsyncImage(
                        model = backImage.toCoilModel(),
                        contentDescription = "Reverso",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Style,
                            contentDescription = "Reverso",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }
        }

        // Carta tapada por otra: insignia tocable para traerla al frente
        if (isCovered && zoom >= 0.28f && !isDragging) {
            Box(
                Modifier.align(Alignment.TopEnd).size(48.dp)
                    .clickable(onClickLabel = "Traer carta al frente", onClick = onBringToFront),
                contentAlignment = Alignment.Center
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiary, shadowElevation = 2.dp) {
                    Icon(Icons.Default.FlipToFront, contentDescription = "Carta tapada: traer al frente",
                        tint = MaterialTheme.colorScheme.onTertiary, modifier = Modifier.padding(4.dp).size(16.dp))
                }
            }
        }

        // Indicador visual luminoso al sobrevolar una zona de soltado inteligente
        if (isOverDeck || isOverDiscard) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isOverDeck) Color(0xDD004D40) else Color(0xDD8B0000),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = if (isOverDeck) Icons.Default.Layers else Icons.Default.DeleteSweep,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isOverDeck) "Devolver al mazo" else "Descartar",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Renderiza el fondo del tapete con texturas de casino/taberna y rejilla de puntos.
 */
@Composable
internal fun PlaymatBackground(theme: PlaymatTheme) {
    val (primaryColor, secondaryColor) = when (theme) {
        PlaymatTheme.FELT_GREEN -> Color(0xFF1B4D3E) to Color(0xFF0F2E25)
        PlaymatTheme.FELT_RED -> Color(0xFF6B1D2F) to Color(0xFF3F101B)
        PlaymatTheme.RUSTIC_WOOD -> Color(0xFF3E2723) to Color(0xFF261715)
        PlaymatTheme.PARCHMENT_LEATHER -> Color(0xFFD7CCC8) to Color(0xFFA1887F)
        PlaymatTheme.DARK_MINIMAL -> Color(0xFF1A1A22) to Color(0xFF101016)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(primaryColor, secondaryColor),
                    radius = 1600f
                )
            )
    ) {
        // Microrejilla de puntos sutiles
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 48.dp.toPx()
            val dotRadius = 1.2.dp.toPx()
            val dotColor = Color.White.copy(alpha = 0.08f)

            var x = 0f
            while (x < size.width) {
                var y = 0f
                while (y < size.height) {
                    drawCircle(color = dotColor, radius = dotRadius, center = Offset(x, y))
                    y += step
                }
                x += step
            }
        }
    }
}

/**
 * Renderiza siluetas punteadas magnéticas según la plantilla activa.
 */
@Composable
internal fun PlaymatTemplateSilhouettes(
    template: PlaymatTemplateType,
    zoom: Float,
    highlightedSlotTag: String? = null
) {
    val slots = remember(template) { getTemplateSlots(template) }
    if (slots.isEmpty()) return

    val slotW = 120.dp * zoom
    val slotH = 180.dp * zoom

    slots.forEach { slot ->
        val isHighlighted = slot.tag == highlightedSlotTag
        TemplateSlot(
            x = slot.x * zoom,
            y = slot.y * zoom,
            width = slotW,
            height = slotH,
            label = slot.label,
            isHighlighted = isHighlighted
        )
    }
}

@Composable
private fun TemplateSlot(
    x: Float,
    y: Float,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    label: String,
    isHighlighted: Boolean = false
) {
    Box(
        modifier = Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .size(width, height)
            .border(
                width = if (isHighlighted) 2.5.dp else 1.5.dp,
                color = if (isHighlighted) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                shape = RoundedCornerShape(8.dp)
            )
            .background(
                if (isHighlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                else Color.White.copy(alpha = 0.04f),
                RoundedCornerShape(8.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isHighlighted) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f),
            fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(4.dp)
        )
    }
}

@Composable
internal fun PlaymatStickyNoteItem(
    note: PlaymatStickyNote,
    zoom: Float,
    isMovementEnabled: Boolean = true,
    snapToGrid: Boolean = false,
    gridType: PlaymatGridType = PlaymatGridType.NONE,
    cellSizeDp: Float = 48f,
    onDelete: () -> Unit,
    onMove: (Float, Float) -> Unit
) {
    val view = LocalView.current
    val quietEffects = LocalPlaymatOptions.current.quietEffects
    var localX by remember(note.id, note.x) { mutableFloatStateOf(note.x) }
    var localY by remember(note.id, note.y) { mutableFloatStateOf(note.y) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(note.x, note.y) {
        if (!isDragging) {
            localX = note.x
            localY = note.y
        }
    }

    val elevation by animateDpAsState(
        targetValue = if (isDragging && !quietEffects) 14.dp else 4.dp,
        animationSpec = if (quietEffects) snap() else tween(180),
        label = "noteElevation"
    )

    val scale by animateFloatAsState(
        targetValue = if (isDragging && !quietEffects) 1.04f else 1.0f,
        animationSpec = if (quietEffects) snap() else tween(180),
        label = "noteScale"
    )

    // Ghost Preview si se ajusta a la cuadrícula
    if (isDragging && snapToGrid && gridType != PlaymatGridType.NONE && cellSizeDp > 0f) {
        val snappedX = round(localX / cellSizeDp) * cellSizeDp
        val snappedY = round(localY / cellSizeDp) * cellSizeDp
        PlaymatGhostSilhouette(
            x = snappedX,
            y = snappedY,
            width = (100.dp * zoom).coerceAtLeast(56.dp),
            height = (100.dp * zoom).coerceAtLeast(56.dp),
            zoom = 1f,
            shape = RoundedCornerShape(4.dp),
            accentColor = Color(0xFFFFD54F)
        )
    }

    Surface(
        modifier = Modifier
            .offset {
                IntOffset(
                    (localX * zoom).roundToInt(),
                    (localY * zoom).roundToInt()
                )
            }
            .size((100.dp * zoom).coerceAtLeast(56.dp), (100.dp * zoom).coerceAtLeast(56.dp))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .playmatPieceDrag(
                id = "note:${note.id}", x = note.x, y = note.y, enabled = isMovementEnabled,
                onDragging = { dragging -> isDragging = dragging;  },
                onPreview = { x, y -> localX = x; localY = y },

                onCommit = { x, y ->
                    val snap = snapToGrid && gridType != PlaymatGridType.NONE && cellSizeDp > 0f
                    val finalX = if (snap) round(x / cellSizeDp) * cellSizeDp else x
                    val finalY = if (snap) round(y / cellSizeDp) * cellSizeDp else y
                    localX = finalX; localY = finalY
                    onMove(finalX, finalY)
                }
            )
            .shadow(elevation, RoundedCornerShape(4.dp)),
        color = Color(0xFFFFF59D),
        shape = RoundedCornerShape(4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = note.text,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = (11 * zoom).sp,
                    color = Color(0xFF212121)
                ),
                maxLines = 5,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(20.dp)
                    .align(Alignment.End)
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Borrar nota",
                    tint = Color.Black.copy(alpha = 0.4f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
internal fun PlaymatTableChipItem(
    chip: PlaymatTableChip,
    zoom: Float,
    isMovementEnabled: Boolean = true,
    snapToGrid: Boolean = false,
    gridType: PlaymatGridType = PlaymatGridType.NONE,
    cellSizeDp: Float = 48f,
    onMove: (Float, Float) -> Unit = { _, _ -> }
) {
    val view = LocalView.current
    val quietEffects = LocalPlaymatOptions.current.quietEffects
    var localX by remember(chip.id, chip.x) { mutableFloatStateOf(chip.x) }
    var localY by remember(chip.id, chip.y) { mutableFloatStateOf(chip.y) }
    var isDragging by remember(chip.id) { mutableStateOf(false) }

    LaunchedEffect(chip.x, chip.y) {
        if (!isDragging) { localX = chip.x; localY = chip.y }
    }

    val elevation by animateDpAsState(
        targetValue = if (isDragging && !quietEffects) 10.dp else 3.dp,
        animationSpec = if (quietEffects) snap() else tween(180),
        label = "chipElevation"
    )

    val scale by animateFloatAsState(
        targetValue = if (isDragging && !quietEffects) 1.05f else 1.0f,
        animationSpec = if (quietEffects) snap() else tween(180),
        label = "chipScale"
    )

    // Ghost Preview si se ajusta a la cuadrícula
    if (isDragging && snapToGrid && gridType != PlaymatGridType.NONE && cellSizeDp > 0f) {
        val snappedX = round(localX / cellSizeDp) * cellSizeDp
        val snappedY = round(localY / cellSizeDp) * cellSizeDp
        PlaymatGhostSilhouette(
            x = snappedX,
            y = snappedY,
            width = (110.dp * zoom).coerceAtLeast(80.dp),
            height = (36.dp * zoom).coerceAtLeast(48.dp),
            zoom = 1f,
            shape = RoundedCornerShape(12.dp),
            accentColor = MaterialTheme.colorScheme.tertiary
        )
    }

    Surface(
        modifier = Modifier
            .offset {
                IntOffset(
                    (localX * zoom).roundToInt(),
                    (localY * zoom).roundToInt()
                )
            }
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .playmatPieceDrag(
                id = "chip:${chip.id}", x = chip.x, y = chip.y, enabled = isMovementEnabled,
                onDragging = { dragging -> isDragging = dragging;  },
                onPreview = { x, y -> localX = x; localY = y },

                onCommit = { x, y ->
                    val snap = snapToGrid && gridType != PlaymatGridType.NONE && cellSizeDp > 0f
                    val finalX = if (snap) round(x / cellSizeDp) * cellSizeDp else x
                    val finalY = if (snap) round(y / cellSizeDp) * cellSizeDp else y
                    localX = finalX; localY = finalY
                    onMove(finalX, finalY)
                }
            )
            .shadow(elevation, RoundedCornerShape(12.dp)),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Casino,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "${chip.tableName}: ${chip.rollResultText}",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

/**
 * Sobrecarga retrocompatible de [PlaymatCanvasView] para preservar compatibilidad con código existente.
 */

