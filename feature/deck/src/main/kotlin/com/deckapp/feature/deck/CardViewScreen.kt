package com.deckapp.feature.deck

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.view.WindowManager
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.deckapp.core.model.CardContentMode
import com.deckapp.core.model.CardFace
import com.deckapp.core.model.ContentZone
import com.deckapp.core.ui.components.MarkdownText
import com.deckapp.core.ui.components.ComfortReadingDialog
import com.deckapp.core.ui.components.ReadingPage
import com.deckapp.core.ui.components.MarkdownToolbar
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.material.icons.filled.Check
import java.io.File
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun CardViewScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: CardViewViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val readingCards by viewModel.readingCards.collectAsStateWithLifecycle()
    var showComfortReading by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (showComfortReading && uiState.card != null) {
        val pages = readingCards.ifEmpty { listOf(uiState.card!!) }.filter { it.isRevealed }.map { card ->
            ReadingPage(card.id.toString(), card.title,
                card.activeFace.zones.joinToString("\n\n") { it.text },
                if (card.isReversed) card.activeFace.reversedImagePath ?: card.activeFace.imagePath else card.activeFace.imagePath)
        }
        ComfortReadingDialog(pages, uiState.card!!.id.toString(), onDismiss = { showComfortReading = false })
    }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var isSharingImage by remember { mutableStateOf(false) }

    // Estado local: cuadrante seleccionado en modo FOUR_QUADRANT
    var selectedQuadrant by remember { mutableIntStateOf(-1) }
    // V-6: modo "ver todas las caras"
    var showAllFaces by remember { mutableStateOf(false) }
    // V-7: modo brújula para FOUR_EDGE_CUES
    var showCompass by remember { mutableStateOf(false) }
    // Sprint 15: Sheet de notas
    var showNotesSheet by remember { mutableStateOf(false) }
    var showOptionPicker by remember { mutableStateOf(false) }
    
    // Resetear al cambiar de carta o de cara
    LaunchedEffect(uiState.card?.id, uiState.card?.currentFaceIndex) {
        selectedQuadrant = -1
    }

    var showPlayerView by remember { mutableStateOf(false) }
    if (showPlayerView && uiState.card != null) {
        PlayerViewOverlay(
            face = uiState.card!!.activeFace,
            cardTitle = uiState.card!!.title,
            rotationZ = uiState.card!!.currentRotation.toFloat(),
            onDismiss = { showPlayerView = false }
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(uiState.card?.title ?: "") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    uiState.card?.let { card ->
                        if (card.activeFace.contentMode == CardContentMode.TOP_BOTTOM_SPLIT ||
                            card.activeFace.contentMode == CardContentMode.FOUR_EDGE_CUES ||
                            card.activeFace.contentMode == CardContentMode.REVERSIBLE) {
                            IconButton(onClick = { showOptionPicker = true }) {
                                Icon(Icons.Default.Casino, contentDescription = "Elegir o tirar una opción")
                            }
                        }
                        // V-6: toggle "ver todas las caras"
                        if (card.faces.size > 1) {
                            IconButton(onClick = { showAllFaces = !showAllFaces; showCompass = false }) {
                                Icon(
                                    Icons.Default.ViewStream,
                                    contentDescription = "Ver todas las caras",
                                    tint = if (showAllFaces) MaterialTheme.colorScheme.primary
                                           else LocalContentColor.current
                                )
                            }
                        }
                        // V-7: toggle brújula FOUR_EDGE_CUES
                        if (card.activeFace.contentMode == CardContentMode.FOUR_EDGE_CUES) {
                            IconButton(onClick = { showCompass = !showCompass; showAllFaces = false }) {
                                Icon(
                                    Icons.Default.Explore,
                                    contentDescription = "Vista brújula",
                                    tint = if (showCompass) MaterialTheme.colorScheme.primary
                                           else LocalContentColor.current
                                )
                            }
                            if (!showCompass) {
                                IconButton(onClick = { viewModel.rotateToNextOption() }) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Rotar orientación (90°)")
                                }
                            }
                        } else if (card.activeFace.contentMode == CardContentMode.TOP_BOTTOM_SPLIT ||
                            card.activeFace.contentMode == CardContentMode.REVERSIBLE) {
                            IconButton(onClick = { viewModel.rotateToNextOption() }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Rotar orientación (180°)")
                            }
                        }
                        // Botón de Revelar/Ocultar (Sprint 26)
                        IconButton(onClick = { viewModel.toggleRevealed() }) {
                            Icon(
                                imageVector = if (card.isRevealed) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = if (card.isRevealed) "Ocultar a jugadores" else "Revelar a jugadores",
                                tint = if (card.isRevealed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }

                        IconButton(
                            enabled = card.isRevealed && !card.activeFace.imagePath.isNullOrBlank() && !isSharingImage,
                            onClick = {
                                coroutineScope.launch {
                                    isSharingImage = true
                                    runCatching { createCardFaceShareUri(context, card) }
                                        .onSuccess { imageUri ->
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "image/jpeg"
                                                putExtra(Intent.EXTRA_STREAM, imageUri)
                                                clipData = ClipData.newUri(context.contentResolver, card.title, imageUri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            runCatching {
                                                context.startActivity(
                                                    Intent.createChooser(sendIntent, "Compartir imagen de carta")
                                                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                )
                                            }.onFailure {
                                                snackbarHostState.showSnackbar("No se pudo abrir una aplicación para compartir.")
                                            }
                                        }
                                        .onFailure {
                                            snackbarHostState.showSnackbar("No se pudo preparar la imagen de la carta.")
                                        }
                                    isSharingImage = false
                                }
                            }
                        ) {
                            if (isSharingImage) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = if (card.isRevealed) "Compartir imagen de la cara activa" else "Revela la carta para compartirla"
                                )
                            }
                        }

                        // Botón de Notas (Sprint 15)
                        IconButton(onClick = { showNotesSheet = true }) {
                            val hasNotes = !card.dmNotes.isNullOrBlank()
                            Icon(
                                imageVector = if (hasNotes) Icons.AutoMirrored.Filled.StickyNote2 else Icons.Default.Edit,
                                contentDescription = "Notas del DM",
                                tint = if (hasNotes) MaterialTheme.colorScheme.tertiary else LocalContentColor.current
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        when {
            uiState.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            uiState.card == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Carta no encontrada")
            }

            else -> {
                val card = uiState.card!!
                val face = card.activeFace
                val isFlippable = face.contentMode == CardContentMode.DOUBLE_SIDED_FULL
                        && card.faces.size > 1

                // Animación 3D de flip (B-2/B-3)
                val rotation by animateFloatAsState(
                    targetValue = if (card.isRevealed) 0f else 180f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessLow
                    ),
                    label = "card-flip-rotation"
                )

                // Animación de rotación 2D sobre eje Z para cartas multi-orientación
                val zRotation by animateFloatAsState(
                    targetValue = card.currentRotation.toFloat(),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessLow
                    ),
                    label = "card-z-rotation"
                )

                when {
                    showAllFaces -> AllFacesView(
                        card = card,
                        modifier = Modifier.fillMaxSize().padding(padding)
                    )
                    showCompass && face.contentMode == CardContentMode.FOUR_EDGE_CUES -> {
                        FourEdgeCompassView(
                            face = face,
                            activeRotation = card.currentRotation,
                            onZoneTap = { viewModel.setRotation(it) },
                            modifier = Modifier.fillMaxSize().padding(padding)
                        )
                    }
                    else -> Column(modifier = Modifier.fillMaxSize().padding(padding)) {

                    TextButton(onClick = { showComfortReading = true }, enabled = card.isRevealed,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Lectura cómoda · anterior / siguiente") }

                    // ── Área de imagen ────────────────────────────────────────────
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(16.dp)
                            .graphicsLayer {
                                rotationY = rotation
                                cameraDistance = 12f * density
                            }
                    ) {
                        // Si la rotación pasa de 90, mostramos el reverso
                        if (rotation <= 90f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(12.dp))
                            ) {
                                if (isFlippable) {
                                    AnimatedContent(
                                        targetState = card.currentFaceIndex,
                                        transitionSpec = {
                                            if (targetState > initialState)
                                                (slideInHorizontally { it } + fadeIn()) togetherWith
                                                        (slideOutHorizontally { -it } + fadeOut())
                                            else
                                                (slideInHorizontally { -it } + fadeIn()) togetherWith
                                                        (slideOutHorizontally { it } + fadeOut())
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                        label = "card-face-flip"
                                    ) { faceIndex ->
                                    CardFaceImage(
                                        face = card.faces.getOrElse(faceIndex) { card.faces.first() },
                                        title = card.title,
                                        rotationZ = zRotation
                                    )
                                }
                            } else {
                                CardFaceImage(face = face, title = card.title, rotationZ = zRotation)

                                // Chip flotante con la opción/orientación activa
                                val orientationLabel = when (face.contentMode) {
                                    CardContentMode.FOUR_EDGE_CUES -> when (((card.currentRotation % 360) + 360) % 360) {
                                        0 -> "Sur (0°)"
                                        90 -> "Oeste (90°)"
                                        180 -> "Norte (180°)"
                                        270 -> "Este (270°)"
                                        else -> "Sur"
                                    }
                                    CardContentMode.TOP_BOTTOM_SPLIT -> if (card.currentRotation == 180) "Superior (180°)" else "Inferior (0°)"
                                    CardContentMode.REVERSIBLE -> if (card.currentRotation == 180 || card.isReversed) "Invertida (180°)" else "Derecho (0°)"
                                    else -> null
                                }

                                if (orientationLabel != null) {
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = 10.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                                        shadowElevation = 4.dp
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Explore,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = orientationLabel + (card.activeZone?.text?.takeIf { it.isNotBlank() }?.let { " · ${it.take(24)}" } ?: ""),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                if (face.contentMode == CardContentMode.TOP_BOTTOM_SPLIT) {
                                    HorizontalDivider(
                                        modifier = Modifier.align(Alignment.Center),
                                        thickness = 2.dp,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                    )
                                }
                                if (face.contentMode == CardContentMode.FOUR_QUADRANT) {
                                    FourQuadrantOverlay(
                                        selectedQuadrant = selectedQuadrant,
                                        onQuadrantSelected = { q ->
                                            selectedQuadrant = if (selectedQuadrant == q) -1 else q
                                        }
                                    )
                                }
                            }
                            }
                        } else {
                            // Reverso de la carta (Face Down)
                            CardBackView(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { this.rotationY = 180f } // Invertir para que se vea bien
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                    }

                    // ── Panel de zonas ────────────────────────────────────────────
                    // Solo visible si está revelada
                    AnimatedVisibility(
                        visible = card.isRevealed,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column {
                            when (face.contentMode) {
                                CardContentMode.TOP_BOTTOM_SPLIT -> TopBottomZonePanel(
                                    zones = face.zones,
                                    selectedIndex = if (card.currentRotation == 180) 1 else 0
                                )
                                CardContentMode.FOUR_QUADRANT -> FourQuadrantZonePanel(
                                    zones = face.zones, selectedQuadrant = selectedQuadrant
                                )
                                else -> {
                                    val activeZone = card.activeZone
                                    if (activeZone != null && activeZone.text.isNotBlank()) {
                                        GenericZonePanel(
                                            zone = activeZone,
                                            contentMode = face.contentMode,
                                            isReversed = card.isReversed,
                                            currentRotation = card.currentRotation,
                                            onToggleReversed = { viewModel.toggleReversed() }
                                        )
                                    }
                                }
                            }

                            // ── V-5: Tira de miniaturas de caras ──────────────────────────
                            if (card.faces.size > 1) {
                                FaceStrip(
                                    card = card,
                                    onFaceSelected = { viewModel.jumpToFace(it) },
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                    
                    if (!card.isRevealed) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Esta carta está oculta para los jugadores.\nPulsa el ojo para revelarla.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.outline,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

    if (showNotesSheet && uiState.card != null) {
        CardNotesBottomSheet(
            notes = uiState.card?.dmNotes ?: "",
            isSaving = uiState.isSavingNotes,
            onNotesChange = { viewModel.updateNotes(it) },
            onDismiss = { showNotesSheet = false }
        )
    }
    if (showOptionPicker && uiState.card != null) {
        val card = uiState.card!!
        val mode = card.activeFace.contentMode
        val fourOptions = mode == CardContentMode.FOUR_EDGE_CUES
        val labels = when (mode) {
            CardContentMode.FOUR_EDGE_CUES -> listOf("Sur", "Oeste", "Norte", "Este")
            CardContentMode.TOP_BOTTOM_SPLIT -> listOf("Inferior", "Superior")
            CardContentMode.REVERSIBLE -> listOf("Derecho", "Invertido")
            else -> listOf("Opción 1", "Opción 2")
        }
        fun choose(index: Int) {
            viewModel.setRotation(if (fourOptions) index * 90 else index * 180)
            showCompass = false
            showOptionPicker = false
        }
        AlertDialog(
            onDismissRequest = { showOptionPicker = false },
            title = { Text("Opciones de la carta") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Elegí una pista o resolvela al azar con dados. La imagen girará con animación suave a la orientación elegida.")
                    labels.forEachIndexed { index, label ->
                        OutlinedButton(onClick = { choose(index) }, modifier = Modifier.fillMaxWidth()) {
                            val text = card.activeFace.zones.getOrNull(index)?.text.orEmpty()
                            Text(if (text.isBlank()) label else "$label · $text", maxLines = 2)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { choose(labels.indices.random()) }) { Text("Tirar d${labels.size}") }
            },
            dismissButton = {
                TextButton(onClick = { showOptionPicker = false }) { Text("Cerrar") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardNotesBottomSheet(
    notes: String,
    isSaving: Boolean,
    onNotesChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    
    // Usamos TextFieldValue para soportar el toolbar de Markdown con gestión de cursor
    var textFieldValue by remember { 
        mutableStateOf(TextFieldValue(notes)) 
    }
    
    // Sincronizar cambios hacia el ViewModel con debounce
    LaunchedEffect(textFieldValue.text) {
        if (textFieldValue.text != notes) {
            onNotesChange(textFieldValue.text)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 48.dp)
        ) {
            // Cabecera con estado de guardado
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.StickyNote2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "Notas Privadas",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )

                // Indicador de sincronización (Sprint 16)
                AnimatedVisibility(
                    visible = isSaving,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Guardando...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                if (!isSaving && notes.isNotBlank()) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Guardado",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                }
            }
            
            Spacer(Modifier.height(16.dp))
            
            // Toolbar de Markdown integrado (Sprint 16)
            MarkdownToolbar(
                value = textFieldValue,
                onValueChange = { textFieldValue = it },
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            )

            Spacer(Modifier.height(8.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 150.dp, max = 300.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                OutlinedTextField(
                    value = textFieldValue,
                    onValueChange = { textFieldValue = it },
                    modifier = Modifier.fillMaxSize(),
                    placeholder = { Text("Anotaciones para esta carta...") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    )
                )
            }
            
            Spacer(Modifier.height(16.dp))
            
            if (textFieldValue.text.isNotBlank()) {
                Text(
                    "Vista previa",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Box(Modifier.padding(16.dp)) {
                        MarkdownText(markdown = textFieldValue.text)
                    }
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Modo "Mostrar a jugador"
// ──────────────────────────────────────────────────────────────────────────────

/**
 * Overlay full-screen que oculta toda la UI del DM.
 * Activa brillo máximo mientras está visible; lo restaura al cerrarse.
 * Tocar en cualquier lugar cierra el modo.
 */
@Composable
private fun PlayerViewOverlay(
    face: CardFace,
    cardTitle: String,
    rotationZ: Float = 0f,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val window = (context as? Activity)?.window

    DisposableEffect(Unit) {
        val lp = window?.attributes
        lp?.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
        window?.attributes = lp
        onDispose {
            val p = window?.attributes
            p?.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window?.attributes = p
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        val imagePath = face.imagePath
        if (imagePath != null) {
            AsyncImage(
                model = com.deckapp.core.ui.util.toCoilModel(imagePath),
                contentDescription = cardTitle,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { this.rotationZ = rotationZ },
                contentScale = ContentScale.Fit
            )
        } else {
            Text(
                cardTitle,
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(32.dp)
            )
        }
        // Indicador sutil de toque
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 40.dp),
            color = Color.Black.copy(alpha = 0.5f),
            shape = RoundedCornerShape(50)
        ) {
            Text(
                "Tocar para cerrar",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// V-5 — Tira de miniaturas de caras
// ──────────────────────────────────────────────────────────────────────────────

@Composable
private fun FaceStrip(
    card: com.deckapp.core.model.Card,
    onFaceSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(card.faces) { index, face ->
            val isActive = index == card.currentFaceIndex
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(56.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .then(
                        if (isActive) Modifier.border(
                            2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp)
                        ) else Modifier
                    )
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onFaceSelected(index) },
                contentAlignment = Alignment.Center
            ) {
                if (face.imagePath != null) {
                    coil.compose.AsyncImage(
                        model = com.deckapp.core.ui.util.toCoilModel(face.imagePath),
                        contentDescription = face.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text(
                        text = (index + 1).toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isActive) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// V-6 — Modo referencia: todas las caras en columna
// ──────────────────────────────────────────────────────────────────────────────

@Composable
private fun AllFacesView(
    card: com.deckapp.core.model.Card,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        itemsIndexed(card.faces) { index, face ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Cara ${index + 1}: ${face.name}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    CardFaceImage(face = face, title = card.title)
                }
                if (index < card.faces.size - 1) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// V-7 — Vista brújula para FOUR_EDGE_CUES
// ──────────────────────────────────────────────────────────────────────────────

@Composable
private fun FourEdgeCompassView(
    face: com.deckapp.core.model.CardFace,
    activeRotation: Int,
    onZoneTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    // zones[0]=Norte (rot 0), zones[1]=Este (rot 90), zones[2]=Sur (rot 180), zones[3]=Oeste (rot 270)
    val labels = listOf("N", "E", "S", "O")
    val rotations = listOf(0, 90, 180, 270)

    Column(
        modifier = modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Norte
        CompassZoneChip(
            text = face.zones.getOrNull(0)?.text ?: "",
            label = "Norte",
            isActive = activeRotation == 0,
            onClick = { onZoneTap(0) },
            modifier = Modifier.fillMaxWidth(0.7f)
        )

        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Oeste
            CompassZoneChip(
                text = face.zones.getOrNull(3)?.text ?: "",
                label = "Oeste",
                isActive = activeRotation == 270,
                onClick = { onZoneTap(270) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )

            // Imagen central con rotación activa
            Box(
                modifier = Modifier
                    .weight(2f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
            ) {
                CardFaceImage(face = face, title = "", rotationZ = activeRotation.toFloat())
            }

            // Este
            CompassZoneChip(
                text = face.zones.getOrNull(1)?.text ?: "",
                label = "Este",
                isActive = activeRotation == 90,
                onClick = { onZoneTap(90) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }

        // Sur
        CompassZoneChip(
            text = face.zones.getOrNull(2)?.text ?: "",
            label = "Sur",
            isActive = activeRotation == 180,
            onClick = { onZoneTap(180) },
            modifier = Modifier.fillMaxWidth(0.7f)
        )
    }
}

@Composable
private fun CompassZoneChip(
    text: String,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (isActive) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = if (isActive) 4.dp else 0.dp
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isActive) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (text.isNotBlank()) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                    maxLines = 4,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Subcomponentes privados
// ──────────────────────────────────────────────────────────────────────────────

/** Imagen de una cara de la carta con soporte para rotación física. Placeholder con iniciales si no hay imagen. */
@Composable
private fun CardFaceImage(
    face: CardFace,
    title: String,
    rotationZ: Float = 0f,
    modifier: Modifier = Modifier.fillMaxSize()
) {
    val imagePath = face.imagePath
    if (imagePath != null) {
        AsyncImage(
            model = com.deckapp.core.ui.util.toCoilModel(imagePath),
            contentDescription = title,
            modifier = modifier.graphicsLayer { this.rotationZ = rotationZ },
            contentScale = ContentScale.Fit
        )
    } else {
        Box(
            modifier = modifier
                .graphicsLayer { this.rotationZ = rotationZ }
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = title.take(2).uppercase(),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Overlay 2×2 semitransparente para [CardContentMode.FOUR_QUADRANT].
 * Índices: 0=NO, 1=NE, 2=SO, 3=SE.
 */
@Composable
private fun FourQuadrantOverlay(
    selectedQuadrant: Int,
    onQuadrantSelected: (Int) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            QuadrantCell(0, selectedQuadrant, primary, Modifier.weight(1f).fillMaxHeight(), onQuadrantSelected)
            VerticalDivider(color = primary.copy(alpha = 0.4f))
            QuadrantCell(1, selectedQuadrant, primary, Modifier.weight(1f).fillMaxHeight(), onQuadrantSelected)
        }
        HorizontalDivider(color = primary.copy(alpha = 0.4f))
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            QuadrantCell(2, selectedQuadrant, primary, Modifier.weight(1f).fillMaxHeight(), onQuadrantSelected)
            VerticalDivider(color = primary.copy(alpha = 0.4f))
            QuadrantCell(3, selectedQuadrant, primary, Modifier.weight(1f).fillMaxHeight(), onQuadrantSelected)
        }
    }
}

@Composable
private fun QuadrantCell(
    index: Int,
    selectedQuadrant: Int,
    primaryColor: Color,
    modifier: Modifier,
    onSelect: (Int) -> Unit
) {
    val isSelected = selectedQuadrant == index
    Box(
        modifier = modifier
            .background(if (isSelected) primaryColor.copy(alpha = 0.25f) else Color.Transparent)
            .clickable { onSelect(index) },
        contentAlignment = Alignment.TopStart
    ) {
        if (isSelected) {
            Box(
                modifier = Modifier
                    .padding(6.dp)
                    .size(8.dp)
                    .background(primaryColor, CircleShape)
            )
        }
    }
}

/** Panel de zona para FOUR_QUADRANT: muestra el texto del cuadrante seleccionado. */
@Composable
private fun FourQuadrantZonePanel(zones: List<ContentZone>, selectedQuadrant: Int) {
    val quadrantLabels = listOf("Noroeste", "Noreste", "Suroeste", "Sureste")
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (selectedQuadrant == -1) {
                Text(
                    text = "Toca un cuadrante para ver su contenido",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                val zone = zones.getOrNull(selectedQuadrant)
                Text(
                    text = quadrantLabels.getOrElse(selectedQuadrant) { "Zona" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                if (zone != null && zone.text.isNotBlank()) {
                    MarkdownText(
                        markdown = zone.text,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .heightIn(max = 160.dp)
                    )
                }
            }
        }
    }
}

/** Panel de dos zonas para [CardContentMode.TOP_BOTTOM_SPLIT]. */
@Composable
private fun TopBottomZonePanel(zones: List<ContentZone>, selectedIndex: Int) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val labels = listOf("Inferior", "Superior")
            zones.take(2).forEachIndexed { i, zone ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        color = if (i == selectedIndex) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                text = labels.getOrElse(i) { "Zona ${i + 1}" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (zone.text.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                MarkdownText(
                                    markdown = zone.text,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .heightIn(max = 120.dp),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
            }
        }
    }
}

/**
 * Panel genérico para IMAGE_WITH_TEXT, REVERSIBLE, FOUR_EDGE_CUES,
 * LEFT_RIGHT_SPLIT e IMAGE_ONLY con texto.
 */
@Composable
private fun GenericZonePanel(
    zone: ContentZone,
    contentMode: CardContentMode,
    isReversed: Boolean,
    currentRotation: Int,
    onToggleReversed: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(modifier = Modifier.padding(16.dp)) {

            // REVERSIBLE: toggle derecho/invertido
            if (contentMode == CardContentMode.REVERSIBLE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    FilterChip(
                        selected = !isReversed,
                        onClick = { if (isReversed) onToggleReversed() },
                        label = { Text("Derecho") }
                    )
                    Spacer(Modifier.width(8.dp))
                    FilterChip(
                        selected = isReversed,
                        onClick = { if (!isReversed) onToggleReversed() },
                        label = { Text("Invertido") }
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            // FOUR_EDGE_CUES: etiqueta de dirección activa
            if (contentMode == CardContentMode.FOUR_EDGE_CUES) {
                Text(
                    text = when (((currentRotation % 360) + 360) % 360) {
                        0 -> "Sur"; 90 -> "Oeste"; 180 -> "Norte"; else -> "Este"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
            }

            MarkdownText(
                markdown = zone.text,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(max = 200.dp)
            )
        }
    }
}

/** Componente para el reverso de la carta (Face Down) */
@Composable
private fun CardBackView(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            )
            .border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Default.VisibilityOff,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "FACE DOWN",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}
