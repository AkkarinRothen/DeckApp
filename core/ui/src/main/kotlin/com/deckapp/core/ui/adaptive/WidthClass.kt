package com.deckapp.core.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalConfiguration

/**
 * Clasificación de ancho de ventana (mismos cortes que Material WindowSizeClass)
 * sin añadir dependencias. Única fuente de verdad para decisiones adaptativas.
 */
@Immutable
enum class WidthClass {
    /** < 600dp: móvil en vertical. */
    COMPACT,
    /** 600–839dp: móvil grande en horizontal / tablet pequeña. */
    MEDIUM,
    /** ≥ 840dp: tablet / horizontal ancho. */
    EXPANDED;

    val isCompact: Boolean get() = this == COMPACT

    companion object {
        fun fromDp(widthDp: Int): WidthClass = when {
            widthDp < 600 -> COMPACT
            widthDp < 840 -> MEDIUM
            else -> EXPANDED
        }
    }
}

@Composable
fun rememberWidthClass(): WidthClass = WidthClass.fromDp(LocalConfiguration.current.screenWidthDp)
