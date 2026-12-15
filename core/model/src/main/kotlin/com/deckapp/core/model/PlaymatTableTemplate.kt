package com.deckapp.core.model

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Plantilla de mesa por tipo de partida: áreas, lugares para mazos, fichas y relojes ya puestos.
 * No guarda cartas ni referencias a mazos concretos: al aplicarla, los lugares de mazo se
 * ocupan en orden con los mazos de la sesión.
 */
@Serializable
data class PlaymatTableTemplate(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val builtIn: Boolean = false,
    val theme: PlaymatTheme = PlaymatTheme.FELT_GREEN,
    val slotTemplate: PlaymatTemplateType = PlaymatTemplateType.FREEFORM,
    val zones: List<TemplateZone> = emptyList(),
    val deckSlots: List<PlaymatPosition> = emptyList(),
    val tokens: List<TemplateToken> = emptyList(),
    val clocks: List<TemplateClock> = emptyList()
)

@Serializable
data class TemplateZone(
    val name: String, val x: Float, val y: Float, val width: Float, val height: Float,
    val colorHex: String = "#42A5F5"
)

@Serializable
data class TemplateToken(
    val name: String, val x: Float, val y: Float,
    val tokenType: PlaymatTokenType = PlaymatTokenType.ALLY,
    val maxHp: Int = 10, val ringColorHex: String = "#4CAF50"
)

@Serializable
data class TemplateClock(
    val title: String, val x: Float, val y: Float,
    val totalSegments: Int = 4, val colorHex: String = "#E53935"
)
