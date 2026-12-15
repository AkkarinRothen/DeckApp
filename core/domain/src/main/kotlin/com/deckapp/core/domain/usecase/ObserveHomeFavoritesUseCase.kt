package com.deckapp.core.domain.usecase

import com.deckapp.core.domain.repository.*
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

enum class HomeFavoriteKind { DECK, RANDOM_TABLE, REFERENCE_TABLE, RULE }
data class HomeFavorite(val id: Long, val title: String, val kind: HomeFavoriteKind, val subtitle: String)

class ObserveHomeFavoritesUseCase @Inject constructor(
    private val cards: CardRepository,
    private val tables: TableRepository,
    private val references: ReferenceRepository,
    private val settings: SettingsRepository
) {
    operator fun invoke() = combine(
        cards.getAllDecks(), tables.getAllTables(), references.getAllReferenceTables(),
        references.getAllSystemRules(), settings.observeFavoriteDeckIds()
    ) { decks, randomTables, referenceTables, rules, deckIds ->
        buildList {
            decks.filter { it.id in deckIds }.forEach { add(HomeFavorite(it.id, it.name, HomeFavoriteKind.DECK, "Mazo")) }
            randomTables.filter { it.isPinned }.forEach { add(HomeFavorite(it.id, it.name, HomeFavoriteKind.RANDOM_TABLE, "Tabla aleatoria")) }
            referenceTables.filter { it.isPinned }.forEach { add(HomeFavorite(it.id, it.name, HomeFavoriteKind.REFERENCE_TABLE, it.gameSystem)) }
            rules.filter { it.isPinned }.forEach { add(HomeFavorite(it.id, it.title, HomeFavoriteKind.RULE, it.gameSystem)) }
        }.sortedWith(compareBy<HomeFavorite> { it.kind.ordinal }.thenBy { it.title.lowercase() })
    }
}
