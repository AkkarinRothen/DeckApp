package com.deckapp.feature.draw.components.playmat

import com.deckapp.core.model.PlaymatCardPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaymatCardLayersTest {
    @Test fun detectsCoveredCard() {
        val cards = listOf(
            PlaymatCardPlacement(1, 0f, 0f, zIndex = 1),
            PlaymatCardPlacement(2, 10f, 10f, zIndex = 2),
            PlaymatCardPlacement(3, 500f, 0f, zIndex = 3)
        )
        assertEquals(setOf(1L), coveredCardIds(cards))
    }

    @Test fun smallOverlapIsNotCovered() {
        val cards = listOf(PlaymatCardPlacement(1, 0f, 0f, zIndex = 1), PlaymatCardPlacement(2, 100f, 160f, zIndex = 2))
        assertEquals(emptySet<Long>(), coveredCardIds(cards))
    }

    @Test fun layerIndexes() {
        val cards = listOf(PlaymatCardPlacement(1, 0f, 0f, zIndex = 1), PlaymatCardPlacement(2, 0f, 0f, zIndex = 5))
        assertEquals(6, nextLayerZIndex(cards, 1, true))
        assertNull(nextLayerZIndex(cards, 2, true))
        assertEquals(0, nextLayerZIndex(cards, 2, false))
        assertNull(nextLayerZIndex(cards, 1, false))
    }
}
