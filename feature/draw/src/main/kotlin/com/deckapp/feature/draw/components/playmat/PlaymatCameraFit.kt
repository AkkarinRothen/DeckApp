package com.deckapp.feature.draw.components.playmat

import androidx.compose.ui.geometry.Rect
import com.deckapp.core.model.PlaymatSurface
import kotlin.math.min

/** Resultado de encuadre: posicion de camara en pixeles y zoom. */
internal data class PlaymatCameraFit(val cameraX: Float, val cameraY: Float, val zoom: Float)

/**
 * Rectangulo (en coordenadas del mundo) que envuelve las piezas del tapete.
 * Con [onlyIds] se limita a esas piezas (ids "card:1", "token:x"...); null o vacio = todo el tapete.
 */
internal fun playmatContentBounds(surface: PlaymatSurface, onlyIds: Set<String>? = null): Rect? {
    val entries = PlaymatSpatialIndex(surface).entries
        .filter { onlyIds.isNullOrEmpty() || it.id in onlyIds }
    if (entries.isEmpty()) return null
    return Rect(
        entries.minOf { it.bounds.left }, entries.minOf { it.bounds.top },
        entries.maxOf { it.bounds.right }, entries.maxOf { it.bounds.bottom }
    )
}

/**
 * Calcula zoom y camara para que [bounds] quepa en el area util del viewport (descontando los
 * margenes de barras). El zoom se limita a [minZoom]..[maxZoom]; una sola carta no se agranda de mas.
 */
internal fun fitCameraToBounds(
    bounds: Rect,
    viewportWidth: Float,
    viewportHeight: Float,
    insetTop: Float = 0f,
    insetBottom: Float = 0f,
    padding: Float = 48f,
    minZoom: Float = 0.1f,
    maxZoom: Float = 1.5f
): PlaymatCameraFit? {
    val usableWidth = viewportWidth - padding * 2f
    val usableHeight = viewportHeight - insetTop - insetBottom - padding * 2f
    if (usableWidth <= 0f || usableHeight <= 0f || bounds.width <= 0f || bounds.height <= 0f) return null
    val zoom = min(usableWidth / bounds.width, usableHeight / bounds.height).coerceIn(minZoom, maxZoom)
    val centerX = bounds.center.x
    val centerY = bounds.center.y
    return PlaymatCameraFit(
        cameraX = viewportWidth / 2f - centerX * zoom,
        cameraY = insetTop + (viewportHeight - insetTop - insetBottom) / 2f - centerY * zoom,
        zoom = zoom
    )
}
