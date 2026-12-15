package com.deckapp.feature.draw.components.playmat

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.abs

internal val playmatQuickActionLabels = linkedMapOf("draw" to "Robar", "discard" to "Descartar",
    "move" to "Mover a…", "undo" to "Deshacer", "search" to "Buscar", "recover" to "Recuperar")

@Stable
internal class PlaymatQolRuntime {
    var overlappingIds by mutableStateOf(emptyList<Long>())
    var browseIds by mutableStateOf(emptyList<Long>())
    var movingMembers by mutableStateOf(emptySet<String>())
    var readerBounds by mutableStateOf(Rect.Zero)
    var actionsBounds by mutableStateOf(Rect.Zero)
    var groupedMembers: Map<String, Set<String>> = emptyMap()
    var guideX by mutableStateOf<Float?>(null)
    var guideY by mutableStateOf<Float?>(null)
    var equalSpacing by mutableStateOf(false)
    var entries by mutableStateOf(emptyList<PlaymatSpatialIndex.Entry>())
    val cardBounds = mutableMapOf<String, Rect>()
    val pieceSizes = mutableMapOf<String, Size>()
    var interceptTap: (String, Offset) -> Boolean = { _, _ -> false }
    fun clearGuides() { guideX = null; guideY = null; equalSpacing = false }
}

internal val LocalPlaymatQol = staticCompositionLocalOf { PlaymatQolRuntime() }

internal data class PlaymatGuideResult(val position: Offset, val x: Float?, val y: Float?, val equalSpacing: Boolean)

/** Compare like edges/centers and equal gaps; use a screen-sized tolerance at any zoom. */
internal fun findPlaymatGuides(id: String, position: Offset, entries: List<PlaymatSpatialIndex.Entry>, tolerance: Float): PlaymatGuideResult {
    val own = entries.firstOrNull { it.id == id } ?: return PlaymatGuideResult(position, null, null, false)
    val others = entries.filter { it.id != id }
    val width = own.bounds.width; val height = own.bounds.height
    data class Match(val delta: Float, val line: Float)
    fun nearest(horizontal: Boolean): Match? {
        val size = if (horizontal) width else height
        val origin = if (horizontal) position.x else position.y
        return others.flatMap { other ->
            val start = if (horizontal) other.bounds.left else other.bounds.top
            val end = if (horizontal) other.bounds.right else other.bounds.bottom
            listOf(Match(start - origin, start), Match((start + end) / 2f - origin - size / 2f, (start + end) / 2f), Match(end - origin - size, end))
        }.filter { abs(it.delta) <= tolerance }.minByOrNull { abs(it.delta) }
    }
    val mx = nearest(true); val my = nearest(false)
    val proposed = Rect(position.x, position.y, position.x + width, position.y + height)
    val sameRow = others.filter { it.bounds.top < proposed.bottom && it.bounds.bottom > proposed.top }
    val left = sameRow.filter { it.bounds.right <= proposed.left }.maxByOrNull { it.bounds.right }
    val right = sameRow.filter { it.bounds.left >= proposed.right }.minByOrNull { it.bounds.left }
    val equalX = if (left != null && right != null && right.bounds.left - left.bounds.right >= width)
        ((left.bounds.right + right.bounds.left - width) / 2f).takeIf { abs(it - position.x) <= tolerance } else null
    val sameColumn = others.filter { it.bounds.left < proposed.right && it.bounds.right > proposed.left }
    val top = sameColumn.filter { it.bounds.bottom <= proposed.top }.maxByOrNull { it.bounds.bottom }
    val bottom = sameColumn.filter { it.bounds.top >= proposed.bottom }.minByOrNull { it.bounds.top }
    val equalY = if (top != null && bottom != null && bottom.bounds.top - top.bounds.bottom >= height)
        ((top.bounds.bottom + bottom.bounds.top - height) / 2f).takeIf { abs(it - position.y) <= tolerance } else null
    return PlaymatGuideResult(Offset(equalX ?: (position.x + (mx?.delta ?: 0f)), equalY ?: (position.y + (my?.delta ?: 0f))),
        mx?.line, my?.line, equalX != null || equalY != null)
}
