package com.deckapp.feature.tables.components

import com.deckapp.core.model.RandomTable
import com.deckapp.core.model.TableRollMode
import java.util.Locale

/** Probabilidad de cada fila para las fórmulas estándar NdM±K. */
internal object TableEntryProbabilities {
    private val diceFormula = Regex("""(\d+)d(\d+)([+\-]\d+)?""", RegexOption.IGNORE_CASE)

    fun labels(table: RandomTable): List<String?> = when (table.rollMode) {
        TableRollMode.WEIGHTED -> {
            val total = table.entries.sumOf { it.weight.coerceAtLeast(0) }
            table.entries.map { entry ->
                if (total <= 0) null else format(entry.weight.coerceAtLeast(0) * 100.0 / total)
            }
        }
        TableRollMode.RANGE -> rangeProbabilities(table)
        else -> List(table.entries.size) { null }
    }

    private fun rangeProbabilities(table: RandomTable): List<String?> {
        val formula = table.rollFormula.trim()
        val fixed = formula.toIntOrNull()
        if (fixed != null) return table.entries.map { entry ->
            format(if (fixed in entry.minRoll..entry.maxRoll) 100.0 else 0.0)
        }

        val match = diceFormula.matchEntire(formula) ?: return List(table.entries.size) { null }
        val dice = match.groupValues[1].toIntOrNull() ?: return List(table.entries.size) { null }
        val sides = match.groupValues[2].toIntOrNull() ?: return List(table.entries.size) { null }
        val modifier = match.groupValues[3].toIntOrNull() ?: 0
        if (dice !in 1..20 || sides !in 1..100 || dice * sides > 2000) {
            return List(table.entries.size) { null }
        }

        var distribution = doubleArrayOf(1.0)
        repeat(dice) {
            val next = DoubleArray(distribution.size + sides)
            distribution.forEachIndexed { sumIndex, ways ->
                for (face in 1..sides) next[sumIndex + face] += ways / sides
            }
            distribution = next
        }
        return table.entries.map { entry ->
            val first = maxOf(entry.minRoll, dice + modifier)
            val last = minOf(entry.maxRoll, dice * sides + modifier)
            val probability = if (first > last) 0.0 else (first..last).sumOf { roll ->
                distribution.getOrElse(roll - modifier) { 0.0 }
            } * 100.0
            format(probability)
        }
    }

    private fun format(percent: Double): String =
        String.format(Locale.getDefault(), "%.1f%%", percent.coerceIn(0.0, 100.0))
}
