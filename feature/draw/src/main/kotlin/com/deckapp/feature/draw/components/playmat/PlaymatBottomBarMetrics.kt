package com.deckapp.feature.draw.components.playmat

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Altura base de un Material3 NavigationBar (sin insets). */
internal val PlaymatBottomBarBaseHeight: Dp = 80.dp

/**
 * Altura real de la barra inferior del playmat: 80 dp + inset de navegación
 * (barra de gestos o botones). Única fuente de verdad para paneles flotantes,
 * zonas muertas de gestos y la propia barra.
 */
@Composable
internal fun playmatBottomBarHeight(oneHand: Boolean = false): Dp {
    val density = LocalDensity.current
    val inset = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    return (if (oneHand) 92.dp else PlaymatBottomBarBaseHeight) + inset
}
