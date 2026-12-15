package com.deckapp.feature.draw.components.playmat

import com.deckapp.core.model.PlaymatCardPlacement
import com.deckapp.core.model.PlaymatDeckPlacement
import com.deckapp.core.model.PlaymatSurface
import com.deckapp.core.model.PlaymatZone
import com.deckapp.feature.draw.model.state.PlaymatArrangement
import com.deckapp.feature.draw.model.state.PlaymatArrangementRequest
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaymatArrangementPlannerTest {
    @Test
    fun densityScalingKeepsCardsApartAndDockedDecksDoNotBlockTheCenter() {
        val surface = PlaymatSurface(
            decks = listOf(PlaymatDeckPlacement(7, 100f, 100f)),
            cards = listOf(PlaymatCardPlacement(11, 0f, 0f), PlaymatCardPlacement(12, 0f, 0f)))
        val plan = planPlaymatArrangement(surface, PlaymatArrangementRequest(
            deckIds = emptyList(), cardIds = listOf(11, 12), mode = PlaymatArrangement.GRID,
            preserveProtected = true, centerX = 400f, centerY = 400f, deckColumns = 1, cardColumns = 2,
            viewportWorldWidth = 600f, viewportWorldHeight = 600f, pieceScale = 2f))
        assertTrue(plan.itemCount == 2)
        val left = plan.cards.getValue(11L); val right = plan.cards.getValue(12L)
        assertTrue(right.first >= left.first + 120f * 2f)
        plan.cards.values.forEach { (x, y) ->
            assertTrue(x >= 100f && x + 240f <= 700f)
            assertTrue(y >= 100f && y + 360f <= 700f)
        }
    }

    @Test
    fun arrangementInsideZoneKeepsDeckDiscardAndCardsWithinArea() {
        val zone = PlaymatZone(name = "Escena", x = 100f, y = 100f, width = 700f, height = 520f)
        val surface = PlaymatSurface(
            zones = listOf(zone),
            decks = listOf(PlaymatDeckPlacement(stackId = 7L, x = 0f, y = 0f)),
            cards = listOf(PlaymatCardPlacement(cardId = 11L, x = 0f, y = 0f))
        )
        val request = PlaymatArrangementRequest(
            deckIds = listOf(7L),
            cardIds = listOf(11L),
            mode = PlaymatArrangement.GRID,
            preserveProtected = true,
            centerX = zone.x + zone.width / 2f,
            centerY = zone.y + zone.height / 2f,
            deckColumns = 1,
            cardColumns = 1,
            targetZoneId = zone.id
        )

        val plan = planPlaymatArrangement(surface, request)
        assertTrue("both pieces should fit in the area", plan.itemCount == 2)
        val deck = plan.decks.getValue(7L)
        val card = plan.cards.getValue(11L)
        assertInside(zone, deck.first, deck.second, 270f, 180f)
        assertInside(zone, card.first, card.second, 120f, 180f)
    }

    @Test
    fun arrangementRespectsVisibleViewportBounds() {
        val surface = PlaymatSurface(
            cards = listOf(
                PlaymatCardPlacement(cardId = 11L, x = -1000f, y = -1000f),
                PlaymatCardPlacement(cardId = 12L, x = -800f, y = -1000f)
            )
        )
        val request = PlaymatArrangementRequest(
            deckIds = emptyList(),
            cardIds = listOf(11L, 12L),
            mode = PlaymatArrangement.GRID,
            preserveProtected = true,
            centerX = 500f,
            centerY = 600f,
            deckColumns = 1,
            cardColumns = 2,
            viewportWorldWidth = 320f,
            viewportWorldHeight = 320f
        )

        val plan = planPlaymatArrangement(surface, request)
        assertTrue(plan.itemCount == 2)
        plan.cards.values.forEach { (x, y) ->
            assertTrue(x >= 340f && x + 120f <= 660f)
            assertTrue(y >= 440f && y + 180f <= 760f)
        }
    }

    private fun assertInside(zone: PlaymatZone, x: Float, y: Float, width: Float, height: Float) {
        assertTrue(x >= zone.x && x + width <= zone.x + zone.width)
        assertTrue(y >= zone.y && y + height <= zone.y + zone.height)
    }
}
