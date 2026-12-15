package com.deckapp.app

import android.content.Context
import com.deckapp.core.domain.repository.CardRepository
import com.deckapp.core.domain.repository.ReferenceRepository
import com.deckapp.core.model.backup.FullBackupDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import javax.inject.Inject

/** Idempotent, non-destructive artwork, deck cover and missing-table backfill for libraries installed before this update. */
class BundledArtworkUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val references: ReferenceRepository,
    private val cardRepository: CardRepository
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun updateInstalledArtwork() {
        try {
            updateChoirOfFlesh()
        } catch (e: Exception) {
            android.util.Log.w("BundledArtwork", "Error al actualizar Choir of Flesh", e)
        }
        try {
            updateSandboxGenerator()
        } catch (e: Exception) {
            android.util.Log.w("BundledArtwork", "Error al actualizar Sandbox Generator", e)
        }
        try {
            updateStarterPackDeckCovers()
        } catch (e: Exception) {
            android.util.Log.w("BundledArtwork", "Error al actualizar portadas de mazos", e)
        }
    }

    private suspend fun updateSandboxGenerator() {
        val packName = "sandbox_generator.json"
        val installed = references.getInstalledPackNames().first()
        val pack = context.assets.open("starter_packs/$packName")
            .bufferedReader(Charsets.UTF_8).use { stream ->
                json.decodeFromString<FullBackupDto>(stream.readText().trimStart('\uFEFF'))
            }
        if (packName !in installed) {
            android.util.Log.i("BundledArtwork", "Instalando automáticamente starter pack $packName")
            references.importStarterPack(pack, packName)
        } else {
            android.util.Log.i("BundledArtwork", "Actualizando starter pack $packName")
            references.updateStarterPackArtwork(pack, packName)
        }
    }

    private suspend fun updateChoirOfFlesh() {
        val packName = "choir_of_flesh.json"
        if (packName !in references.getInstalledPackNames().first()) return
        val pack = context.assets.open("starter_packs/$packName")
            .bufferedReader(Charsets.UTF_8).use { stream ->
                json.decodeFromString<FullBackupDto>(stream.readText().trimStart('\uFEFF'))
            }
        val previous = runCatching {
            context.assets.open("starter_packs/choir_of_flesh/legacy-bestiary.json")
                .bufferedReader(Charsets.UTF_8).use {
                    json.decodeFromString<FullBackupDto>(it.readText())
                }
        }.getOrNull()
        references.updateStarterPackArtwork(
            pack.copy(systemRules = pack.systemRules.filter {
                it.category == "Ilustraciones del manual" || it.title == "Combate, Iniciativa y Táctica"
            }),
            packName,
            previous
        )
    }

    private suspend fun updateStarterPackDeckCovers() {
        val starterPackFiles = listOf(
            "story_engine_deck_of_worlds.json",
            "story_engine_deck_of_worlds_expansions.json",
            "new_story_engine.json"
        )
        val officialCovers = mutableMapOf<String, String>()
        starterPackFiles.forEach { file ->
            try {
                context.assets.open("starter_packs/$file").bufferedReader(Charsets.UTF_8).use { stream ->
                    val dto = json.decodeFromString<FullBackupDto>(stream.readText().trimStart('\uFEFF'))
                    dto.decks.forEach { deckDto ->
                        deckDto.coverImagePath?.let { cover ->
                            officialCovers[deckDto.name] = cover
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("BundledArtwork", "No se pudo leer $file para actualizar portadas de mazos", e)
            }
        }

        if (officialCovers.isEmpty()) return

        val allDecks = cardRepository.getAllDecks().first() + cardRepository.getArchivedDecks().first()
        allDecks.forEach { deck ->
            val official = officialCovers[deck.name]
            if (official != null && deck.coverImagePath != official) {
                android.util.Log.i("BundledArtwork", "Actualizando portada de mazo '${deck.name}' a '$official'")
                cardRepository.updateStack(deck.copy(coverImagePath = official))
            }
        }
    }
}
