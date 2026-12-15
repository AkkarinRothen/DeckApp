package com.deckapp.feature.draw.delegates

import com.deckapp.core.model.*
import com.deckapp.feature.draw.SessionUiState
import com.deckapp.feature.draw.model.state.*
import io.mockk.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaymatAutomationTest {
    private val decks = mockk<SessionDeckDelegate>(relaxed = true)
    private val area = PlaymatZone(id = "area", name = "Pistas", x = 0f, y = 0f, rules = PlaymatZoneRules(enterFaceDown = true, autoAlign = true, cardCapacity = 3))
    private val recipe = PlaymatGeneratorRecipe(id = "recipe", name = "Semilla", destinationZoneId = area.id, steps = listOf(
        PlaymatGeneratorStep("Lugar", PlaymatGeneratorStepType.DRAW_CARD, 1, 1),
        PlaymatGeneratorStep("Conflicto", PlaymatGeneratorStepType.ROLL_TABLE, 2),
        PlaymatGeneratorStep("Personaje", PlaymatGeneratorStepType.DRAW_CARD, 1, 2)))
    private fun state(recipe: PlaymatGeneratorRecipe = this.recipe, zone: PlaymatZone = area) = MutableStateFlow(SessionUiState(
        sessionId = 42, decks = DecksUiState(deckRefs = listOf(SessionDeckRef(42, 1)), deckNames = mapOf(1L to "Mundo")),
        resources = ResourcesSessionUiState(allTables = listOf(RandomTable(id = 2, name = "Conflictos"))),
        boardMemory = BoardSessionMemory(playmatSurfaces = listOf(PlaymatSurface(id = "table", zones = listOf(zone), generators = listOf(recipe))), activePlaymatSurfaceId = "table")))

    @Test fun recipeRunsMixedStepsInOrderAndPreservesSourcesAndRevealStages() = runTest {
        val ui = state()
        coEvery { decks.capturePlaymatCards() } returns emptyList()
        coEvery { decks.drawCardForPlaymat(1) } returnsMany listOf(Card(id = 10, stackId = 1, originDeckId = 1, title = "A", faces = listOf(CardFace("Frente"))), Card(id = 11, stackId = 1, originDeckId = 1, title = "B", faces = listOf(CardFace("Frente"))))
        val delegate = PlaymatDelegate(42, ui, this, { transform -> ui.value = ui.value.copy(boardMemory = transform(ui.value.boardMemory)) }, decks,
            rollGeneratorTable = { TableRollResult(tableId = 2, tableName = "Conflictos", sessionId = 42, rollValue = 1, resolvedText = "Deuda") })
        delegate.runGenerator(recipe.id, 0f, 0f)
        advanceUntilIdle()
        val surface = ui.value.activePlaymatSurface
        assertEquals(listOf(10L, 11L), surface.cards.map { it.cardId })
        assertTrue(surface.cards.none { it.isFaceUp })
        assertEquals(listOf(1, 2), surface.cards.map { it.revealStage })
        assertEquals("Deuda", surface.tableChips.single().rollResultText)
        assertEquals(1, surface.cards.first().generatorOrigin?.stepNumber)
        assertEquals(3, surface.cards.last().generatorOrigin?.stepNumber)
        assertEquals(2, surface.tableChips.single().generatorOrigin?.stepNumber)
        assertEquals(surface.cards.first().generatorOrigin?.runId, surface.tableChips.single().generatorOrigin?.runId)
        assertEquals("Mundo", surface.cards.first().generatorOrigin?.resourceName)
        assertEquals(1, ui.value.boardMemory.playmatRecoveryPoints.size)
        assertFalse(delegate.automationBusy())
    }

    @Test fun fullAreaRejectsRecipeBeforeDrawingOrRolling() = runTest {
        val ui = state(zone = area.copy(rules = area.rules.copy(cardCapacity = 1)))
        val delegate = PlaymatDelegate(42, ui, this, { transform -> ui.value = ui.value.copy(boardMemory = transform(ui.value.boardMemory)) }, decks,
            rollGeneratorTable = { error("Must not roll") })
        delegate.runGenerator(recipe.id, 0f, 0f)
        advanceUntilIdle()
        coVerify(exactly = 0) { decks.drawCardForPlaymat(any()) }
        assertTrue(ui.value.boardMemory.playmatRecoveryPoints.isEmpty())
    }

    @Test fun exhaustedDeckStopsLaterStepsAndKeepsPartialResultsAndRecovery() = runTest {
        val ui = state()
        coEvery { decks.capturePlaymatCards() } returns emptyList()
        coEvery { decks.drawCardForPlaymat(1) } returnsMany listOf(Card(id = 10, stackId = 1, originDeckId = 1, title = "A", faces = listOf(CardFace("Frente"))), null)
        val delegate = PlaymatDelegate(42, ui, this, { transform -> ui.value = ui.value.copy(boardMemory = transform(ui.value.boardMemory)) }, decks,
            rollGeneratorTable = { TableRollResult(tableId = 2, tableName = "Conflictos", sessionId = 42, rollValue = 1, resolvedText = "Deuda") })
        delegate.runGenerator(recipe.id, 0f, 0f)
        advanceUntilIdle()
        assertEquals(1, ui.value.activePlaymatSurface.cards.size)
        assertEquals(1, ui.value.activePlaymatSurface.tableChips.size)
        assertTrue(ui.value.snackbarMessage.orEmpty().contains("2 de 3"))
        assertEquals(1, ui.value.boardMemory.playmatRecoveryPoints.size)
        assertFalse(delegate.automationBusy())
    }

    @Test fun revealAndRulesCanBeUndoneWithoutLosingRecipe() = runTest {
        val ui = state()
        val delegate = PlaymatDelegate(42, ui, this, { transform -> ui.value = ui.value.copy(boardMemory = transform(ui.value.boardMemory)) }, decks)
        delegate.placeCardOnPlaymat(10, 20f, 20f)
        assertFalse(ui.value.activePlaymatSurface.cards.single().isFaceUp)
        delegate.revealZone(area.id, true)
        assertTrue(ui.value.activePlaymatSurface.cards.single().isFaceUp)
        delegate.undoPlaymatChange()
        assertFalse(ui.value.activePlaymatSurface.cards.single().isFaceUp)
        assertEquals(recipe, ui.value.activePlaymatSurface.generators.single())
        delegate.redoPlaymatChange()
        assertTrue(ui.value.activePlaymatSurface.cards.single().isFaceUp)
    }

    @Test fun generatorKeepsOriginalSurfaceWhenUserSwitchesDuringDraw() = runTest {
        val ui = state()
        coEvery { decks.capturePlaymatCards() } returns emptyList()
        coEvery { decks.drawCardForPlaymat(1) } coAnswers {
            ui.value = ui.value.copy(boardMemory = ui.value.boardMemory.copy(
                playmatSurfaces = ui.value.boardMemory.playmatSurfaces.let { surfaces ->
                    if (surfaces.any { it.id == "other" }) surfaces else surfaces + PlaymatSurface(id = "other") },
                activePlaymatSurfaceId = "other"))
            Card(id = if (ui.value.boardMemory.playmatSurfaces.first().cards.isEmpty()) 10 else 11, stackId = 1, originDeckId = 1, title = "A", faces = listOf(CardFace("Frente")))
        }
        val delegate = PlaymatDelegate(42, ui, this, { transform -> ui.value = ui.value.copy(boardMemory = transform(ui.value.boardMemory)) }, decks,
            rollGeneratorTable = { TableRollResult(tableId = 2, tableName = "Conflictos", sessionId = 42, rollValue = 1, resolvedText = "Deuda") })
        delegate.runGenerator(recipe.id, 0f, 0f)
        delegate.runGenerator(recipe.id, 0f, 0f) // Repeated taps are ignored while busy.
        advanceUntilIdle()
        assertTrue(ui.value.activePlaymatSurface.cards.isEmpty())
        assertEquals(2, ui.value.boardMemory.playmatSurfaces.first().cards.size)
        coVerify(exactly = 2) { decks.drawCardForPlaymat(1) }
    }

    @Test fun filledDestinationDoesNotConsumePhysicalDraw() = runTest {
        val ui = state(zone = area.copy(rules = area.rules.copy(cardCapacity = 1)))
        val delegate = PlaymatDelegate(42, ui, this, { transform -> ui.value = ui.value.copy(boardMemory = transform(ui.value.boardMemory)) }, decks)
        delegate.placeCardOnPlaymat(10, 20f, 20f)
        delegate.drawFromPhysicalDeck(1, 20f, 20f)
        advanceUntilIdle()
        coVerify(exactly = 0) { decks.drawCardForPlaymat(any()) }
        assertEquals(1, ui.value.activePlaymatSurface.cards.size)
    }
}
