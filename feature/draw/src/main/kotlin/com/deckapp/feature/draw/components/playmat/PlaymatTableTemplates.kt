package com.deckapp.feature.draw.components.playmat

import android.content.Context
import com.deckapp.core.model.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Plantillas incluidas y conversión plantilla <-> mesa. Lógica pura, sin Compose. */
internal object PlaymatTableTemplates {
    private const val ENEMY = "#EF5350"
    private const val ALLY = "#66BB6A"
    private const val INFO = "#FFCA28"
    private const val NEUTRAL = "#42A5F5"
    private const val MYSTIC = "#AB47BC"

    val builtIn: List<PlaymatTableTemplate> = listOf(
        PlaymatTableTemplate(
            id = "builtin_combat", name = "Combate", builtIn = true, theme = PlaymatTheme.DARK_MINIMAL,
            description = "Aliados y enemigos enfrentados, iniciativa, un reloj de amenaza y mazos a un lado.",
            zones = listOf(
                TemplateZone("Enemigos", 40f, 40f, 640f, 240f, ENEMY),
                TemplateZone("Aliados", 40f, 320f, 640f, 300f, ALLY),
                TemplateZone("Iniciativa y turnos", 720f, 40f, 300f, 240f, INFO),
                TemplateZone("Mazos y efectos", 720f, 320f, 300f, 300f, NEUTRAL)
            ),
            deckSlots = listOf(PlaymatPosition(730f, 340f), PlaymatPosition(730f, 500f)),
            tokens = listOf(
                TemplateToken("PJ 1", 100f, 400f), TemplateToken("PJ 2", 240f, 400f),
                TemplateToken("Enemigo 1", 100f, 100f, PlaymatTokenType.ENEMY, ringColorHex = "#E53935"),
                TemplateToken("Enemigo 2", 240f, 100f, PlaymatTokenType.ENEMY, ringColorHex = "#E53935")
            ),
            clocks = listOf(TemplateClock("Amenaza", 770f, 100f, 6))
        ),
        PlaymatTableTemplate(
            id = "builtin_exploration", name = "Exploración", builtIn = true, theme = PlaymatTheme.PARCHMENT_LEATHER,
            description = "Lugar actual, pistas, eventos y el grupo, con relojes de peligro y tiempo.",
            zones = listOf(
                TemplateZone("Lugar actual", 40f, 40f, 560f, 400f, NEUTRAL),
                TemplateZone("Pistas y hallazgos", 640f, 40f, 380f, 400f, INFO),
                TemplateZone("Eventos", 40f, 480f, 560f, 320f, MYSTIC),
                TemplateZone("Grupo", 640f, 480f, 380f, 320f, ALLY)
            ),
            deckSlots = listOf(PlaymatPosition(60f, 520f), PlaymatPosition(60f, 700f)),
            tokens = listOf(TemplateToken("Grupo", 720f, 560f)),
            clocks = listOf(TemplateClock("Peligro", 800f, 560f, 4), TemplateClock("Tiempo y luz", 900f, 560f, 6, "#FFB300"))
        ),
        PlaymatTableTemplate(
            id = "builtin_tarot5", name = "Tarot de 5 cartas", builtIn = true, theme = PlaymatTheme.DARK_MINIMAL,
            description = "Cruz de cinco posiciones con imán (centro, arriba, abajo, izquierda y derecha) y el mazo al lado.",
            slotTemplate = PlaymatTemplateType.ORACLE_CROSS,
            zones = listOf(TemplateZone("Lectura", 100f, 0f, 540f, 640f, MYSTIC)),
            deckSlots = listOf(PlaymatPosition(680f, 260f))
        )
    )

    /** Mesa nueva con el contenido de la plantilla; los mazos ocupan los lugares en el orden recibido. */
    fun instantiate(template: PlaymatTableTemplate, sessionDeckIds: List<Long>): PlaymatSurface {
        val decks = template.deckSlots.zip(sessionDeckIds).map { (slot, stackId) ->
            PlaymatDeckPlacement(stackId = stackId, x = slot.x, y = slot.y, discardX = slot.x + 150f, discardY = slot.y)
        }
        return PlaymatSurface(
            name = template.name,
            backgroundTheme = template.theme,
            template = template.slotTemplate,
            isPreparationMode = true,
            decks = decks,
            zones = template.zones.map { PlaymatZone(name = it.name, x = it.x, y = it.y, width = it.width, height = it.height, colorHex = it.colorHex) },
            tokens = template.tokens.map {
                PlaymatTokenPlacement(name = it.name, x = it.x, y = it.y, currentHp = it.maxHp, maxHp = it.maxHp,
                    tokenType = it.tokenType, ringColorHex = it.ringColorHex)
            },
            clocks = template.clocks.map {
                PlaymatClockPlacement(title = it.title, totalSegments = it.totalSegments, x = it.x, y = it.y, colorHex = it.colorHex)
            }
        )
    }

    /** Captura la distribución actual (sin cartas) como plantilla propia. */
    fun fromSurface(surface: PlaymatSurface, name: String): PlaymatTableTemplate = PlaymatTableTemplate(
        name = name.trim().ifBlank { surface.name },
        theme = surface.backgroundTheme,
        slotTemplate = surface.template,
        zones = surface.zones.map { TemplateZone(it.name, it.x, it.y, it.width, it.height, it.colorHex) },
        deckSlots = surface.decks.filter { it.isVisibleOnPlaymat }.map { PlaymatPosition(it.x, it.y) },
        tokens = surface.tokens.map { TemplateToken(it.name, it.x, it.y, it.tokenType, it.maxHp, it.ringColorHex) },
        clocks = surface.clocks.map { TemplateClock(it.title, it.x, it.y, it.totalSegments, it.colorHex) }
    )
}

/** Plantillas propias guardadas en este dispositivo (disponibles en cualquier sesión). */
internal class PlaymatTableTemplateStore(context: Context) {
    private val preferences = context.getSharedPreferences("playmat_table_templates", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): List<PlaymatTableTemplate> = runCatching {
        json.decodeFromString<List<PlaymatTableTemplate>>(preferences.getString("custom", "[]").orEmpty())
    }.getOrDefault(emptyList())

    fun save(template: PlaymatTableTemplate): List<PlaymatTableTemplate> {
        val updated = (load().filterNot { it.name.equals(template.name, ignoreCase = true) } + template.copy(builtIn = false)).takeLast(30)
        write(updated); return updated
    }

    fun delete(id: String): List<PlaymatTableTemplate> = load().filterNot { it.id == id }.also(::write)

    private fun write(list: List<PlaymatTableTemplate>) {
        preferences.edit().putString("custom", json.encodeToString(list)).apply()
    }
}
