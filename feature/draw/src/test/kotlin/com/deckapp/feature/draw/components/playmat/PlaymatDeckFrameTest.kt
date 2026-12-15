package com.deckapp.feature.draw.components.playmat

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.deckapp.core.model.*
import org.junit.Assert.*
import org.junit.Test

class PlaymatDeckFrameTest {
    @Test fun initialViewIncludesAreasButIgnoresDecksStoredFarAway() {
        val surface = PlaymatSurface(decks = listOf(PlaymatDeckPlacement(7, -10000f, -10000f)),
            cards = listOf(PlaymatCardPlacement(42, 150f, 250f)),
            zones = listOf(PlaymatZone(name = "En juego", x = 100f, y = 200f, width = 240f, height = 280f)))
        val (cameraX, cameraY, zoom) = initialFrameCamera(surface, 500f, 700f, 2f)!!
        assertTrue(zoom > 0.4f)
        assertTrue(100f * zoom + cameraX >= 0f)
        assertTrue((100f + 480f) * zoom + cameraX <= 500f)
        assertTrue(200f * zoom + cameraY >= 0f)
        assertTrue((200f + 560f) * zoom + cameraY <= 700f)
    }
    @Test fun newDecksGetAnEdgeAndRemovedDecksLeaveTheOrder() {
        val surface = PlaymatSurface(deckFrame = PlaymatDeckFrame(order = listOf(3, 99, 1, 3)),
            decks = (1L..5L).map { PlaymatDeckPlacement(stackId = it, x = 0f, y = 0f) })
        assertEquals(listOf(3L, 1L, 2L, 4L, 5L), orderedFrameDeckIds(surface))
        assertEquals(PlaymatDeckEdge.TOP, frameDeckEdges(surface)[3L])
        assertEquals(PlaymatDeckEdge.TOP, frameDeckEdges(surface)[5L])
        val assigned = surface.copy(deckFrame = surface.deckFrame.copy(edges = mapOf(3L to PlaymatDeckEdge.RIGHT)))
        assertEquals(PlaymatDeckEdge.RIGHT, frameDeckEdges(assigned)[3L])
    }

    @Test fun dropsOnlyAcceptTheCardsOwnDeckAndUseWindowCoordinates() {
        val runtime = PlaymatDeckFrameRuntime().apply {
            enabled = true
            targets[7L to PlaymatDropKind.DECK] = Rect(10f, 200f, 100f, 280f)
            targets[7L to PlaymatDropKind.DISCARD] = Rect(100f, 200f, 148f, 280f)
            targets[8L to PlaymatDropKind.DISCARD] = Rect(150f, 200f, 198f, 280f)
        }
        val card = Card(id = 42, stackId = 1, originDeckId = 7, title = "Carta", faces = emptyList())
        assertEquals(PlaymatDropKind.DECK, runtime.target(card, Offset(50f, 240f))?.kind)
        assertEquals(PlaymatDropKind.DISCARD, runtime.target(card, Offset(124f, 240f))?.kind)
        assertNull(runtime.target(card, Offset(170f, 240f)))
        assertNull(runtime.target(card, Offset(124f, 300f)))
        runtime.enabled = false
        assertNull(runtime.target(card, Offset(124f, 240f)))
    }

    @Test fun drawingCompensatesShelfOffsetCameraZoomAndDensity() {
        val runtime = PlaymatDeckFrameRuntime().apply {
            canvasBounds = Rect(100f, 300f, 700f, 1200f)
            camera = Offset(-40f, 60f)
            zoom = 0.5f
            pieceScale = 2f
        }
        assertEquals(Offset(560f, 300f), runtime.worldPosition(Offset(400f, 600f)))
    }
}
