package com.deckapp.feature.draw.components.playmat

import com.deckapp.core.model.PlaymatTemplateType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaymatTableTemplatesTest {
    private val combat = PlaymatTableTemplates.builtIn.first { it.id == "builtin_combat" }

    @Test fun `incluye combate, exploracion y tarot de cinco cartas`() {
        assertEquals(listOf("Combate", "Exploración", "Tarot de 5 cartas"), PlaymatTableTemplates.builtIn.map { it.name })
        assertEquals(PlaymatTemplateType.ORACLE_CROSS, PlaymatTableTemplates.builtIn.last().slotTemplate)
    }

    @Test fun `los mazos de la sesion ocupan los lugares en orden y sobrantes se ignoran`() {
        val surface = PlaymatTableTemplates.instantiate(combat, listOf(7L, 8L, 9L))
        assertEquals(listOf(7L, 8L), surface.decks.map { it.stackId })
        assertEquals(combat.deckSlots[0].x, surface.decks[0].x, 0f)
        assertEquals(combat.deckSlots[0].x + 150f, surface.decks[0].discardX!!, 0f)
    }

    @Test fun `con menos mazos que lugares solo se colocan los existentes`() {
        assertEquals(1, PlaymatTableTemplates.instantiate(combat, listOf(7L)).decks.size)
        assertTrue(PlaymatTableTemplates.instantiate(combat, emptyList()).decks.isEmpty())
    }

    @Test fun `la mesa nueva trae areas, fichas y relojes`() {
        val surface = PlaymatTableTemplates.instantiate(combat, emptyList())
        assertEquals(combat.zones.map { it.name }, surface.zones.map { it.name })
        assertEquals(combat.tokens.size, surface.tokens.size)
        assertEquals(combat.clocks.size, surface.clocks.size)
        assertTrue(surface.tokens.all { it.currentHp == it.maxHp })
    }

    @Test fun `guardar una mesa y reaplicarla conserva la distribucion`() {
        val original = PlaymatTableTemplates.instantiate(combat, listOf(1L, 2L))
        val saved = PlaymatTableTemplates.fromSurface(original, "Mi combate")
        val again = PlaymatTableTemplates.instantiate(saved, listOf(5L, 6L))
        assertEquals("Mi combate", again.name)
        assertEquals(original.zones.map { it.name to it.x }, again.zones.map { it.name to it.x })
        assertEquals(original.decks.map { it.x to it.y }, again.decks.map { it.x to it.y })
        assertEquals(listOf(5L, 6L), again.decks.map { it.stackId })
    }
}
