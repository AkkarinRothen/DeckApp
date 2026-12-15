package com.deckapp.feature.draw.components.playmat

import com.deckapp.core.model.Card
import com.deckapp.core.model.PlaymatCardPlacement
import com.deckapp.core.model.PlaymatSurface
import org.junit.Assert.*
import org.junit.Test

class PlaymatCardVisibilityTest {
    @Test fun tableFaceControlsReadingWithoutRevealingPrivateHandCards() {
        val hidden = Card(id = 7, stackId = 1, originDeckId = 1, title = "Secreto", faces = emptyList(), isRevealed = false)
        assertFalse(playmatCardFaceVisible(PlaymatSurface(), hidden))
        assertTrue(playmatCardFaceVisible(PlaymatSurface(cards = listOf(PlaymatCardPlacement(7, 0f, 0f, isFaceUp = true))), hidden))
        assertFalse(playmatCardFaceVisible(PlaymatSurface(cards = listOf(PlaymatCardPlacement(7, 0f, 0f, isFaceUp = false))), hidden.copy(isRevealed = true)))
    }
}
