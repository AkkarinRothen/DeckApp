package com.deckapp.feature.draw.components.playmat

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaymatCameraFitTest {
    @Test fun fitsWideContentByWidth() {
        val fit = fitCameraToBounds(Rect(0f, 0f, 1000f, 200f), 500f, 500f, padding = 0f)!!
        assertEquals(0.5f, fit.zoom, 0.001f)
        assertEquals(500f * fit.zoom + fit.cameraX, 250f, 0.01f)
    }

    @Test fun centersContent() {
        val fit = fitCameraToBounds(Rect(100f, 100f, 300f, 300f), 400f, 400f, padding = 0f)!!
        assertEquals(200f * fit.zoom + fit.cameraX, 200f, 0.01f)
        assertEquals(200f * fit.zoom + fit.cameraY, 200f, 0.01f)
    }

    @Test fun respectsInsetsAndMaxZoom() {
        val fit = fitCameraToBounds(Rect(0f, 0f, 10f, 10f), 400f, 400f, insetTop = 100f, insetBottom = 100f, padding = 0f)!!
        assertEquals(1.5f, fit.zoom, 0.001f)
        // centro vertical del area util = 200
        assertEquals(5f * fit.zoom + fit.cameraY, 200f, 0.01f)
    }

    @Test fun emptyViewportReturnsNull() {
        assertNull(fitCameraToBounds(Rect(0f, 0f, 10f, 10f), 50f, 50f, padding = 40f))
    }
}
