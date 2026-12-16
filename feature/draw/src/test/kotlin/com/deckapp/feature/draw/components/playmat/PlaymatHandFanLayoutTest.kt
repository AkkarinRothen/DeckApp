package com.deckapp.feature.draw.components.playmat

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaymatHandFanLayoutTest {
    @Test fun `pocas cartas no se solapan`() {
        assertEquals(110f, PlaymatHandFanLayout.step(3, 100f, 1000f, 10f, 20f), 0.01f)
    }

    @Test fun `muchas cartas se solapan para caber`() {
        val step = PlaymatHandFanLayout.step(9, 100f, 500f, 10f, 20f)
        assertEquals(50f, step, 0.01f)
        assertEquals(500f, PlaymatHandFanLayout.totalWidth(9, 100f, step), 0.01f)
    }

    @Test fun `la separacion nunca baja del minimo`() {
        assertEquals(20f, PlaymatHandFanLayout.step(30, 100f, 300f, 10f, 20f), 0.01f)
    }

    @Test fun `indexAt devuelve la carta bajo el dedo y se limita a los extremos`() {
        assertEquals(0, PlaymatHandFanLayout.indexAt(-50f, 5, 100f, 40f, 0f))
        assertEquals(2, PlaymatHandFanLayout.indexAt(85f, 5, 100f, 40f, 0f))
        assertEquals(4, PlaymatHandFanLayout.indexAt(900f, 5, 100f, 40f, 0f))
    }
}
