package com.deckapp.core.domain.usecase

import app.cash.turbine.test
import com.deckapp.core.domain.repository.*
import com.deckapp.core.model.*
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class QuickAccessTest {
    @Test
    fun `equal table ids from different libraries remain distinct and transferable`() = runTest {
        val references = mockk<ReferenceRepository>()
        val manuals = mockk<ManualRepository>()
        val npcs = mockk<NpcRepository>()
        val wiki = mockk<WikiRepository>()
        val cards = mockk<CardRepository>()
        val tables = mockk<TableRepository>()
        every { references.searchReferenceTables("noche*") } returns flowOf(listOf(ReferenceTable(id = 42, name = "Noche de consulta")))
        every { references.searchSystemRules(any()) } returns flowOf(emptyList())
        every { manuals.getAllManuals() } returns flowOf(emptyList())
        every { npcs.getAllNpcs() } returns flowOf(emptyList())
        every { wiki.searchEntries(any()) } returns flowOf(emptyList())
        every { cards.searchCards(any()) } returns flowOf(emptyList())
        every { tables.searchTables("noche") } returns flowOf(listOf(RandomTable(id = 42, name = "Noche aleatoria")))

        val results = GlobalSearchUseCase(references, manuals, npcs, wiki, cards, tables)("noche").first()
        assertEquals(2, results.size)
        assertEquals(setOf(GlobalSearchResultType.TABLE, GlobalSearchResultType.RANDOM_TABLE), results.map { it.type }.toSet())
        val random = results.single { it.type == GlobalSearchResultType.RANDOM_TABLE }
        assertEquals(random, Json.decodeFromString<SearchResult>(Json.encodeToString(random)))
    }

    @Test
    fun `home favorites react to unpinning and removal without mixing equal ids`() = runTest {
        val cards = mockk<CardRepository>()
        val tables = mockk<TableRepository>()
        val references = mockk<ReferenceRepository>()
        val settings = mockk<SettingsRepository>()
        val decks = MutableStateFlow(listOf(CardStack(id = 1, name = "Mazo", type = StackType.DECK)))
        val random = MutableStateFlow(listOf(RandomTable(id = 1, name = "Tabla", isPinned = true)))
        every { cards.getAllDecks() } returns decks
        every { tables.getAllTables() } returns random
        every { references.getAllReferenceTables() } returns flowOf(listOf(ReferenceTable(id = 1, name = "Referencia", isPinned = true)))
        every { references.getAllSystemRules() } returns flowOf(emptyList())
        every { settings.observeFavoriteDeckIds() } returns flowOf(setOf(1L, 999L))

        ObserveHomeFavoritesUseCase(cards, tables, references, settings)().test {
            assertEquals(setOf(HomeFavoriteKind.DECK, HomeFavoriteKind.RANDOM_TABLE, HomeFavoriteKind.REFERENCE_TABLE), awaitItem().map { it.kind }.toSet())
            random.value = random.value.map { it.copy(isPinned = false) }
            assertFalse(awaitItem().any { it.kind == HomeFavoriteKind.RANDOM_TABLE })
            decks.value = emptyList()
            assertEquals(listOf(HomeFavoriteKind.REFERENCE_TABLE), awaitItem().map { it.kind })
            cancelAndIgnoreRemainingEvents()
        }
    }
}
