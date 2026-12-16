package com.deckapp.feature.draw.components.playmat

import com.deckapp.core.model.PlaymatCardPlacement
import com.deckapp.core.model.PlaymatSurface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaymatStackSuggestionTest {
    private fun surface(vararg cards: PlaymatCardPlacement) = PlaymatSurface(cards = cards.toList())

    @Test fun picksNearestCardWithinDistance() {
        val s = surface(
            PlaymatCardPlacement(1, 0f, 0f), PlaymatCardPlacement(2, 20f, 10f), PlaymatCardPlacement(3, 500f, 500f)
        )
        assertEquals(2L, findStackTarget(s, 1, 80f, 100f))
    }

    @Test fun ignoresSelfPinnedAndFar() {
        val s = surface(PlaymatCardPlacement(1, 0f, 0f), PlaymatCardPlacement(2, 0f, 0f, isPinned = true), PlaymatCardPlacement(3, 400f, 0f))
        assertNull(findStackTarget(s, 1, 60f, 90f))
    }
}
