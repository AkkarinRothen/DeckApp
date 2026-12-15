package com.deckapp.feature.draw.components.playmat

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.*
import org.junit.Test

class PlaymatGuidesTest {
    private fun piece(id: String, x: Float, y: Float) = PlaymatSpatialIndex.Entry(
        PlaymatSpatialIndex.Kind.CARD, id, Rect(x, y, x + 120f, y + 180f), 0)

    @Test fun alignsNearestEdgeWithinScreenTolerance() {
        val result = findPlaymatGuides("moving", Offset(204f, 500f),
            listOf(piece("moving", 0f, 0f), piece("fixed", 200f, 0f)), 8f)
        assertEquals(200f, result.position.x, 0.001f)
        assertEquals(500f, result.position.y, 0.001f)
        assertEquals(200f, result.x!!, 0.001f)
        assertNull(result.y)
    }

    @Test fun offersEqualSpacingBetweenNeighborsWithoutMovingThoseNeighbors() {
        val entries = listOf(piece("moving", 1000f, 1000f), piece("left", 0f, 0f), piece("right", 400f, 0f))
        val result = findPlaymatGuides("moving", Offset(203f, 0f), entries, 8f)
        assertTrue(result.equalSpacing)
        assertEquals(200f, result.position.x, 0.001f)
        assertEquals(0f, entries[1].bounds.left, 0.001f)
        assertEquals(400f, entries[2].bounds.left, 0.001f)
    }

    @Test fun leavesDistantPiecesUnsnapped() {
        val result = findPlaymatGuides("moving", Offset(360f, 400f),
            listOf(piece("moving", 0f, 0f), piece("fixed", 200f, 0f)), 8f)
        assertEquals(Offset(360f, 400f), result.position)
        assertNull(result.x); assertNull(result.y); assertFalse(result.equalSpacing)
    }
}
