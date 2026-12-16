package com.deckapp.feature.draw.components.playmat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaymatStackLookTest {
    @Test fun layersGrowWithCount() {
        assertEquals(0, playmatStackLayers(0))
        assertEquals(1, playmatStackLayers(1))
        assertEquals(2, playmatStackLayers(5))
        assertEquals(4, playmatStackLayers(20))
        assertEquals(6, playmatStackLayers(80))
    }

    @Test fun offsetHasMinimumAtLowZoom() {
        assertEquals(3f, playmatStackLayerOffsetPx(1, 0.1f, 2f), 0.001f)
        assertEquals(10f, playmatStackLayerOffsetPx(1, 2f, 2f), 0.001f)
    }

    @Test fun lowStockWarning() {
        assertTrue(isDeckRunningLow(2, 54))
        assertTrue(isDeckRunningLow(10, 54))
        assertFalse(isDeckRunningLow(30, 54))
        assertFalse(isDeckRunningLow(0, 54))
    }
}
