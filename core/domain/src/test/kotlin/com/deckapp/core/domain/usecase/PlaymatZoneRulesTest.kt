package com.deckapp.core.domain.usecase

import com.deckapp.core.model.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class PlaymatZoneRulesTest {
    private val zone = PlaymatZone(id = "area", name = "Pistas", x = 0f, y = 0f,
        rules = PlaymatZoneRules(enterFaceDown = true, autoAlign = true, cardCapacity = 2))
    private fun card(id: Long, stage: Int = 1) = PlaymatCardPlacement(id, 20f, 20f, revealStage = stage)

    @Test fun enteringHidesAndAlignsButLaterRevealingDoesNotHideAgain() {
        val before = PlaymatSurface(zones = listOf(zone))
        val entered = PlaymatZoneRulesUseCase.apply(before, before.copy(cards = listOf(card(1), card(2)))).surface
        assertTrue(entered.cards.none { it.isFaceUp })
        assertNotEquals(entered.cards[0].x, entered.cards[1].x)
        val revealed = PlaymatZoneRulesUseCase.reveal(entered, zone.id, false)
        assertTrue(PlaymatZoneRulesUseCase.apply(entered, revealed).surface.cards.first().isFaceUp)
    }

    @Test fun overCapacityRejectsEntireBulkMoveAndPreservesOriginalLocations() {
        val before = PlaymatSurface(zones = listOf(zone), cards = listOf(card(1), card(2).copy(x = 900f), card(3).copy(x = 1000f)))
        val result = PlaymatZoneRulesUseCase.apply(before, before.copy(cards = listOf(card(1), card(2), card(3))))
        assertEquals("Pistas", result.fullZoneName)
        assertEquals(before, result.surface)
    }

    @Test fun revealsSmallestStageInPlacementOrderAndHonorsProtection() {
        val surface = PlaymatSurface(zones = listOf(zone), cards = listOf(card(1, 2), card(2, 1), card(3, 1), card(4, 1).copy(isPinned = true)).map { it.copy(isFaceUp = false) })
        val next = PlaymatZoneRulesUseCase.reveal(surface, zone.id, false)
        assertEquals(listOf(2L), next.cards.filter { it.isFaceUp }.map { it.cardId })
        val stage = PlaymatZoneRulesUseCase.reveal(surface, zone.id, true)
        assertEquals(listOf(2L, 3L), stage.cards.filter { it.isFaceUp }.map { it.cardId })
    }

    @Test fun topmostZoneOwnsCardsAndLockedGroupsAreNotRevealed() {
        val top = zone.copy(id = "top", rules = PlaymatZoneRules())
        val surface = PlaymatSurface(zones = listOf(zone, top), cards = listOf(card(1).copy(isFaceUp = false, clusterId = "locked")),
            groups = listOf(PlaymatElementGroup(id = "locked", name = "Secreto", isLocked = true)))
        assertEquals("top", PlaymatZoneRulesUseCase.zoneFor(surface, surface.cards.single())?.id)
        assertEquals(surface, PlaymatZoneRulesUseCase.reveal(surface, "area", true))
        assertEquals(surface, PlaymatZoneRulesUseCase.reveal(surface, "top", true))
    }

    @Test fun autoAlignmentPreservesPinnedCardsAndExpandsHeightForNewRows() {
        val tall = zone.copy(width = 220f, rules = zone.rules.copy(cardCapacity = null))
        val before = PlaymatSurface(zones = listOf(tall), cards = listOf(card(1).copy(isPinned = true)))
        val after = PlaymatZoneRulesUseCase.apply(before, before.copy(cards = before.cards + listOf(card(2), card(3), card(4)))).surface
        assertEquals(before.cards.first(), after.cards.first())
        assertTrue(after.zones.single().height > tall.height)
        assertTrue(after.cards.all { PlaymatZoneRulesUseCase.zoneFor(after, it)?.id == tall.id })
    }

    @Test fun tableResultsStayBelowAlignedCardsAndInsideTheArea() {
        val before = PlaymatSurface(zones = listOf(zone.copy(rules = zone.rules.copy(cardCapacity = null))))
        val candidate = before.copy(cards = listOf(card(1), card(2), card(3), card(4)),
            tableChips = listOf(PlaymatTableChip(tableId = 5, tableName = "Pistas", rollResultText = "Llave", x = 20f, y = 20f)))
        val arranged = PlaymatZoneRulesUseCase.apply(before, candidate).surface
        assertTrue(arranged.tableChips.single().y > arranged.cards.maxOf { it.y + 180f })
        assertTrue(arranged.tableChips.single().y + 30f < arranged.zones.single().height)
    }

    @Test fun expandingAreaCannotAbsorbAnExtraCardOverItsCapacity() {
        val narrow = zone.copy(width = 220f)
        val before = PlaymatSurface(zones = listOf(narrow), cards = listOf(card(1), card(3).copy(y = 310f)))
        val result = PlaymatZoneRulesUseCase.apply(before, before.copy(cards = before.cards + card(2)))
        assertEquals("Pistas", result.fullZoneName)
        assertEquals(before, result.surface)
    }

    @Test fun oldJsonGetsDefaultsAndNewRulesRecipesAndSourcesRoundTrip() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val legacy = json.decodeFromString<PlaymatSurface>("""{"name":"Vieja","zones":[{"name":"Zona","x":0.0,"y":0.0}],"cards":[{"cardId":1,"x":1.0,"y":1.0}]}""")
        assertEquals(PlaymatZoneRules(), legacy.zones.single().rules)
        assertEquals(1, legacy.cards.single().revealStage)
        assertTrue(legacy.generators.isEmpty())
        val recipe = PlaymatGeneratorRecipe(name = "Semilla", steps = listOf(PlaymatGeneratorStep("Lugar", PlaymatGeneratorStepType.DRAW_CARD, 2)))
        val origin = PlaymatGeneratorOrigin("run", recipe.id, recipe.name, 1, "Lugar", 2, "Lugares")
        val current = legacy.copy(generators = listOf(recipe), zones = listOf(zone), cards = listOf(card(1).copy(generatorOrigin = origin)))
        assertEquals(current, json.decodeFromString<PlaymatSurface>(json.encodeToString(current)))
    }
}
