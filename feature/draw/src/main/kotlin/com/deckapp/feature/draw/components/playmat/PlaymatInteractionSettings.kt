package com.deckapp.feature.draw.components.playmat

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext

internal data class PlaymatInteractionOptions(
    val controlsOnLeft: Boolean = false,
    val reduceMotion: Boolean = false,
    val batterySaver: Boolean = false,
    val protectedTable: Boolean = false,
    val alignmentGuides: Boolean = true,
    val magneticGuides: Boolean = false,
    val labelScale: Float = 1f,
    val quickActions: List<String> = listOf("draw", "undo", "search"),
    val oneHand: Boolean = false,
    val highContrast: Boolean = false,
    /** El sistema tiene las animaciones apagadas (Ajustes > Accesibilidad); no se guarda. */
    val systemReduceMotion: Boolean = false
) { val quietEffects get() = reduceMotion || batterySaver || systemReduceMotion }

/** True si el usuario desactivo las animaciones del sistema (escala de animacion 0). */
internal fun systemAnimationsDisabled(context: Context): Boolean = try {
    android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
} catch (_: Exception) { false }

internal val LocalPlaymatOptions = staticCompositionLocalOf { PlaymatInteractionOptions() }
internal val LocalPlaymatOptionsUpdater = staticCompositionLocalOf<(PlaymatInteractionOptions) -> Unit> { {} }

@Composable
internal fun rememberPlaymatInteractionOptions(): Pair<PlaymatInteractionOptions, (PlaymatInteractionOptions) -> Unit> {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("playmat_interaction", Context.MODE_PRIVATE) }
    var options by remember { mutableStateOf(PlaymatInteractionOptions(preferences.getBoolean("left", false),
        preferences.getBoolean("motion", false), preferences.getBoolean("battery", false),
        preferences.getBoolean("protected", false), preferences.getBoolean("guides", true),
        preferences.getBoolean("magnet", false), preferences.getFloat("labels", 1f).coerceIn(1f, 1.8f),
        preferences.getString("quick", "draw,undo,search").orEmpty().split(',').filter { it in playmatQuickActionLabels }.take(3),
        oneHand = preferences.getBoolean("onehand", false), highContrast = preferences.getBoolean("contrast", false),
        systemReduceMotion = systemAnimationsDisabled(context))) }
    return options to { updated ->
        options = updated
        preferences.edit().putBoolean("left", updated.controlsOnLeft).putBoolean("motion", updated.reduceMotion)
            .putBoolean("battery", updated.batterySaver).putBoolean("protected", updated.protectedTable)
            .putBoolean("guides", updated.alignmentGuides).putBoolean("magnet", updated.magneticGuides)
            .putBoolean("onehand", updated.oneHand).putBoolean("contrast", updated.highContrast).putFloat("labels", updated.labelScale).putString("quick", updated.quickActions.joinToString(",")).apply()
    }
}

internal data class PlaymatGestureEnvironment(
    val camera: Offset = Offset.Zero,
    val zoom: Float = 1f,
    val bounds: Rect = Rect.Zero,
    val panBy: (Float, Float) -> Unit = { _, _ -> }
)
internal val LocalPlaymatGestureEnvironment = staticCompositionLocalOf { PlaymatGestureEnvironment() }
internal val LocalPlaymatGestureEpoch = staticCompositionLocalOf { 0 }
