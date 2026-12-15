package com.deckapp.core.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class PlaymatZoneRules(
    val enterFaceDown: Boolean = false,
    val autoAlign: Boolean = false,
    /** null means unlimited; counts cards only. */
    val cardCapacity: Int? = null
)

@Serializable
enum class PlaymatGeneratorStepType { DRAW_CARD, ROLL_TABLE }

@Serializable
data class PlaymatGeneratorStep(
    val label: String,
    val type: PlaymatGeneratorStepType,
    val resourceId: Long,
    val revealStage: Int = 1
)

@Serializable
data class PlaymatGeneratorRecipe(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val steps: List<PlaymatGeneratorStep>,
    val destinationZoneId: String? = null,
    val cardsFaceDown: Boolean = false
)

/** A frozen source reference, retained even after editing/deleting the recipe. */
@Serializable
data class PlaymatGeneratorOrigin(
    val runId: String,
    val recipeId: String,
    val recipeName: String,
    val stepNumber: Int,
    val stepLabel: String,
    val resourceId: Long,
    val resourceName: String,
    val createdAt: Long = System.currentTimeMillis()
)
