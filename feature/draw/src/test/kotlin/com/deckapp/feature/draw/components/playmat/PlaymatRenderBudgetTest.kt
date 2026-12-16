package com.deckapp.feature.draw.components.playmat

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaymatRenderBudgetTest {
    @Test fun quantizeExpandsOutward() {
        val q = quantizeWorldBounds(Rect(-10f, 5f, 130f, 250f), 128f)
        assertEquals(Rect(-128f, 0f, 256f, 256f), q)
    }

    @Test fun sameBoundsWithinStepAreEqual() {
        assertEquals(quantizeWorldBounds(Rect(1f, 1f, 100f, 100f)), quantizeWorldBounds(Rect(5f, 9f, 110f, 120f)))
    }

    @Test fun lowDetailRules() {
        assertTrue(playmatLowDetail(61, 1f))
        assertTrue(playmatLowDetail(5, 0.3f))
        assertFalse(playmatLowDetail(5, 1f))
    }
}
