package com.deckapp.feature.draw.components.playmat

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deckapp.core.model.PlaymatDeckPlacement
import com.deckapp.core.model.PlaymatGridType
import com.deckapp.core.ui.util.toCoilModel
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Renderizado de un mazo físico en el tapete 2D con efecto de pila 3D y extracción gestual.
 */
@Composable
fun PlaymatDeckItem(
    placement: PlaymatDeckPlacement,
    deckName: String,
    availableCount: Int,
    totalCount: Int,
    backImage: String?,
    zoom: Float,
    templateSlots: List<TemplateSlotDef>,
    isGroupLocked: Boolean = false,
    isDropTargetHovered: Boolean = false,
    snapToGrid: Boolean = false,
    gridType: PlaymatGridType = PlaymatGridType.NONE,
    cellSizeDp: Float = 48f,
    onTapDraw: () -> Unit,
    onDragDrawCardToPlaymat: (targetX: Float, targetY: Float, slotTag: String?) -> Unit,
    onMoveDeck: (newX: Float, newY: Float) -> Unit,
    onHoverSlotChanged: (String?) -> Unit,
    onShuffleDeck: () -> Unit,
    onTogglePositionLock: () -> Unit = {},
    onDrawPointer: (androidx.compose.ui.geometry.Offset?, androidx.compose.ui.geometry.Offset?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val quietEffects = LocalPlaymatOptions.current.quietEffects
    val width = 120.dp * zoom
    val height = 180.dp * zoom

    var localDeckX by remember(placement.stackId, placement.x) { mutableFloatStateOf(placement.x) }
    var localDeckY by remember(placement.stackId, placement.y) { mutableFloatStateOf(placement.y) }
    var isMovingDeck by remember { mutableStateOf(false) }
    var dragCoordinates by remember(placement.stackId) { mutableStateOf<LayoutCoordinates?>(null) }
    val latestDragCoordinates = rememberUpdatedState(dragCoordinates)

    LaunchedEffect(placement.x, placement.y) {
        if (!isMovingDeck) {
            localDeckX = placement.x
            localDeckY = placement.y
        }
    }

    var isDraggingCardOut by remember { mutableStateOf(false) }
    var draggedCardX by remember { mutableFloatStateOf(placement.x) }
    var draggedCardY by remember { mutableFloatStateOf(placement.y) }
    var showContextMenu by remember { mutableStateOf(false) }

    // Física de inclinación al robar arrastrando desde el mazo
    var cardTiltZ by remember { mutableFloatStateOf(0f) }
    var cardTiltY by remember { mutableFloatStateOf(0f) }
    var cardTiltX by remember { mutableFloatStateOf(0f) }

    val animatedCardTiltZ by animateFloatAsState(
        targetValue = if (isDraggingCardOut && !quietEffects) cardTiltZ else 0f,
        animationSpec = if (quietEffects) snap() else spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "deckCardTiltZ"
    )
    val animatedCardTiltY by animateFloatAsState(
        targetValue = if (isDraggingCardOut && !quietEffects) cardTiltY else 0f,
        animationSpec = if (quietEffects) snap() else spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "deckCardTiltY"
    )
    val animatedCardTiltX by animateFloatAsState(
        targetValue = if (isDraggingCardOut && !quietEffects) cardTiltX else 0f,
        animationSpec = if (quietEffects) snap() else spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "deckCardTiltX"
    )

    val currentNearestSlot = remember(draggedCardX, draggedCardY, isDraggingCardOut, templateSlots) {
        if (!isDraggingCardOut || templateSlots.isEmpty()) null
        else {
            val snapThreshold = 60f
            templateSlots.find { slot ->
                hypot(slot.x - draggedCardX, slot.y - draggedCardY) <= snapThreshold
            }
        }
    }

    LaunchedEffect(currentNearestSlot) {
        if (isDraggingCardOut) {
            onHoverSlotChanged(currentNearestSlot?.tag)
        }
    }

    val layerCount = remember(availableCount) { playmatStackLayers(availableCount) }
    val isRunningLow = remember(availableCount, totalCount) { isDeckRunningLow(availableCount, totalCount) }
    val stackDensity = androidx.compose.ui.platform.LocalDensity.current.density

    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    (localDeckX * zoom).roundToInt(),
                    (localDeckY * zoom).roundToInt()
                )
            }
            .size(width, height)
    ) {
        // Capas inferiores para generar relieve de mazo físico 3D
        for (i in layerCount downTo 1) {
            val layerOffsetPx = playmatStackLayerOffsetPx(i, zoom, stackDensity)
            Box(
                modifier = Modifier
                    .offset { IntOffset(layerOffsetPx.roundToInt(), layerOffsetPx.roundToInt()) }
                    .size(width, height)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1E1E24).copy(alpha = 0.5f))
                    .border(
                        width = 1.dp,
                        color = Color.Black.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(8.dp)
                    )
            )
        }

        // Mazo superior interactivo
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .shadow(elevation = if (isDropTargetHovered) 18.dp else 10.dp, shape = RoundedCornerShape(8.dp))
                .border(
                    width = if (isDropTargetHovered) 3.5.dp else 2.dp,
                    color = if (isDropTargetHovered) Color(0xFF00E5FF) else MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                )
                .clip(RoundedCornerShape(8.dp))
                .onGloballyPositioned { dragCoordinates = it }
                .playmatPieceDrag(
                    id = "draw:${placement.stackId}", x = placement.x, y = placement.y,
                    enabled = availableCount > 0,
                    onDragging = { value -> isDraggingCardOut = value; if (!value) { onHoverSlotChanged(null); onDrawPointer(null, null) } },
                    onPreview = { x, y -> draggedCardX = x; draggedCardY = y },
                    onPointer = onDrawPointer,
                    onTap = { if (availableCount > 0) onTapDraw() else showContextMenu = true },
                    onLongPress = { showContextMenu = true },
                    onCommit = { x, y ->
                        val nearest = templateSlots.minByOrNull { hypot(it.x - x, it.y - y) }?.takeIf { hypot(it.x - x, it.y - y) <= 60f }
                        val snap = snapToGrid && gridType != PlaymatGridType.NONE && cellSizeDp > 0f
                        onDragDrawCardToPlaymat(nearest?.x ?: if (snap) round(x / cellSizeDp) * cellSizeDp else x,
                            nearest?.y ?: if (snap) round(y / cellSizeDp) * cellSizeDp else y, nearest?.tag)
                    }
                ),
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (availableCount > 0) {
                    if (backImage != null) {
                        AsyncImage(
                            model = backImage.toCoilModel(),
                            contentDescription = deckName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.colorScheme.secondaryContainer
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Style,
                                contentDescription = null,
                                modifier = Modifier.size(36.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f)
                            )
                        }
                    }
                } else {
                    // Mazo vacío
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.HourglassEmpty,
                                contentDescription = "Agotado",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Agotado",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Cabecera superior con nombre del mazo
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    color = Color.Black.copy(alpha = 0.68f)
                ) {
                    Text(
                        text = deckName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = (12 * zoom.coerceIn(1f, 1.25f)).sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }

                Box(
                    Modifier.align(Alignment.TopEnd).size(48.dp).playmatPieceDrag(
                        id = "deck:${placement.stackId}", x = placement.x, y = placement.y,
                        enabled = !placement.isLocked && !isGroupLocked,
                        onDragging = { isMovingDeck = it },
                        onPreview = { x, y -> localDeckX = x; localDeckY = y },
                        onCommit = { x, y -> onMoveDeck(x, y) },
                        onTap = { showContextMenu = true }
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(if (placement.isLocked) Icons.Default.Lock else Icons.Default.DragHandle,
                        if (placement.isLocked) "Posición bloqueada; podés seguir robando cartas" else "Mover mazo",
                        tint = Color.White.copy(alpha = 0.86f), modifier = Modifier.size(18.dp))
                }
                // Badge inferior con cantidad de cartas
                Surface(
                    shape = CircleShape,
                    color = when {
                        availableCount <= 0 -> MaterialTheme.colorScheme.error
                        isRunningLow -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "$availableCount",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold),
                        color = if (isRunningLow) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(min = 28.dp).padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }

                // Botón menú contextual rápido (esquina inferior izquierda)
                IconButton(
                    onClick = { showContextMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Opciones de mazo",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Halo de absorción luminoso cuando una carta se arrastra sobre este mazo
                if (isDropTargetHovered) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF00E5FF).copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xCC004D40)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerticalAlignBottom,
                                contentDescription = "Devolver al mazo",
                                tint = Color(0xFF00E5FF),
                                modifier = Modifier.padding(8.dp).size(24.dp)
                            )
                        }
                    }
                }
            }
        }

        // Menú desplegable contextual del mazo
        DropdownMenu(
            expanded = showContextMenu,
            onDismissRequest = { showContextMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text(if (placement.isLocked) "Desbloquear posición" else "Bloquear solo la posición") },
                leadingIcon = { Icon(if (placement.isLocked) Icons.Default.LockOpen else Icons.Default.Lock, null) },
                onClick = { showContextMenu = false; onTogglePositionLock() }
            )
            DropdownMenuItem(
                text = { Text("Barajar mazo") },
                leadingIcon = { Icon(Icons.Default.Shuffle, null) },
                onClick = {
                    showContextMenu = false
                    onShuffleDeck()
                }
            )
            DropdownMenuItem(
                text = { Text("Robar carta") },
                leadingIcon = { Icon(Icons.Default.Add, null) },
                enabled = availableCount > 0,
                onClick = {
                    showContextMenu = false
                    onTapDraw()
                }
            )
        }
    }

    // Silueta guía fantasma para la carta que se está robando si hay ranura o cuadrícula
    if (isDraggingCardOut) {
        val ghostX = currentNearestSlot?.x ?: if (snapToGrid && gridType != PlaymatGridType.NONE && cellSizeDp > 0f) {
            round(draggedCardX / cellSizeDp) * cellSizeDp
        } else null
        val ghostY = currentNearestSlot?.y ?: if (snapToGrid && gridType != PlaymatGridType.NONE && cellSizeDp > 0f) {
            round(draggedCardY / cellSizeDp) * cellSizeDp
        } else null

        if (ghostX != null && ghostY != null) {
            PlaymatGhostSilhouette(
                x = ghostX,
                y = ghostY,
                width = width,
                height = height,
                zoom = zoom,
                shape = RoundedCornerShape(8.dp),
                accentColor = if (currentNearestSlot != null) Color(0xFF00E5FF) else MaterialTheme.colorScheme.primary,
                label = currentNearestSlot?.label
            )
        }

        // Carta flotante proyectada con física de inclinación dinámica
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (draggedCardX * zoom).roundToInt(),
                        (draggedCardY * zoom).roundToInt()
                    )
                }
                .size(width, height)
                .graphicsLayer {
                    scaleX = 1.05f
                    scaleY = 1.05f
                    rotationZ = animatedCardTiltZ
                    rotationY = animatedCardTiltY
                    rotationX = animatedCardTiltX
                }
                .shadow(elevation = 20.dp, shape = RoundedCornerShape(8.dp))
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(
                    width = if (currentNearestSlot != null) 3.dp else 1.5.dp,
                    color = if (currentNearestSlot != null) Color(0xFF00E5FF) else MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(8.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (backImage != null) {
                AsyncImage(
                    model = backImage.toCoilModel(),
                    contentDescription = "Robando...",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Style,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
