package com.example.engine

import java.util.Locale
import kotlin.math.max

data class MultiplierDroughtItem(
    val multiplier: Double,
    val winChance: Double,
    val underTarget: Double,
    val overTarget: Double,
    val underDrought: Int,
    val overDrought: Int,
    val expectedGap: Double,
) {
    val bestIsOver: Boolean get() = overDrought > underDrought
    val topDrought: Int get() = max(underDrought, overDrought)
    val droughtRatio: Double get() = if (expectedGap > 0.0) topDrought / expectedGap else 0.0
    val suggestedTarget: Double get() = if (bestIsOver) overTarget else underTarget
    val suggestedSideLabel: String get() = if (bestIsOver) "Over ${String.format(Locale.US, "%.2f", overTarget)}" else "Under ${String.format(Locale.US, "%.2f", underTarget)}"
}

data class BigMultiplierSuggestionState(
    val trackedMultipliers: List<Double> = DEFAULT_MULTIPLIERS,
    val totalObservedRolls: Int = 0,
    val items: List<MultiplierDroughtItem> = emptyList(),
    val topSuggestion: MultiplierDroughtItem? = null,
) {
    val rankedItems: List<MultiplierDroughtItem>
        get() = items.sortedWith(
            compareByDescending<MultiplierDroughtItem> { it.droughtRatio }
                .thenByDescending { it.topDrought }
                .thenByDescending { it.multiplier },
        )

    companion object {
        const val LEGACY_DEFAULT_CSV = "5,10,25,50,100,500,1000,9900"
        val DEFAULT_MULTIPLIERS = listOf(
            5.0, 6.0, 7.0, 8.0, 9.0, 10.0,
            12.0, 15.0, 20.0, 25.0, 30.0, 33.0, 40.0, 50.0,
            66.0, 75.0, 99.0, 100.0, 150.0, 200.0, 250.0, 300.0, 330.0,
            400.0, 500.0, 660.0, 750.0, 990.0, 1000.0,
            1500.0, 2000.0, 2500.0, 3300.0, 4950.0, 5000.0, 7500.0, 9900.0,
        )
        const val DEFAULT_MULTIPLIERS_CSV =
            "5,6,7,8,9,10,12,15,20,25,30,33,40,50,66,75,99,100,150,200,250,300,330,400,500,660,750,990,1000,1500,2000,2500,3300,4950,5000,7500,9900"
        const val MIN_MULTIPLIER = 5.0
        const val MAX_MULTIPLIER = 9900.0
    }
}

/**
 * Dynamically tracks Under and Over drought gaps for any list of multipliers from 5x to 9900x
 * and outputs the top side suggestion ranked by drought-to-expected-gap ratio.
 */
object BigMultiplierTracker {

    fun parseMultiplierList(csv: String): List<Double> {
        val parsed = csv.split(",", " ", ";", "\n")
            .mapNotNull { token ->
                val cleaned = token.trim().trimEnd('x', 'X', '×')
                cleaned.toDoubleOrNull()
            }
            .filter { !it.isNaN() && !it.isInfinite() && it in BigMultiplierSuggestionState.MIN_MULTIPLIER..BigMultiplierSuggestionState.MAX_MULTIPLIER }
            .distinct()
            .sorted()
        return if (parsed.isEmpty()) BigMultiplierSuggestionState.DEFAULT_MULTIPLIERS else parsed
    }

    fun formatMultiplierList(list: List<Double>): String {
        return list.distinct()
            .filter { it in BigMultiplierSuggestionState.MIN_MULTIPLIER..BigMultiplierSuggestionState.MAX_MULTIPLIER }
            .sorted()
            .joinToString(",") { formatMultiplierLabel(it) }
    }

    fun formatMultiplierLabel(mult: Double): String {
        return if (mult == mult.toLong().toDouble()) {
            mult.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", mult).trimEnd('0').trimEnd('.')
        }
    }

    fun createInitial(
        multipliers: List<Double> = BigMultiplierSuggestionState.DEFAULT_MULTIPLIERS,
        houseEdgePercent: Double = ProvablyFairEngine.DEFAULT_HOUSE_EDGE_PERCENT,
    ): BigMultiplierSuggestionState {
        val cleanList = multipliers
            .filter { it in BigMultiplierSuggestionState.MIN_MULTIPLIER..BigMultiplierSuggestionState.MAX_MULTIPLIER }
            .distinct()
            .sorted()
            .ifEmpty { BigMultiplierSuggestionState.DEFAULT_MULTIPLIERS }

        val items = cleanList.map { mult -> buildItem(mult, houseEdgePercent, underDrought = 0, overDrought = 0) }
        return BigMultiplierSuggestionState(
            trackedMultipliers = cleanList,
            totalObservedRolls = 0,
            items = items,
            topSuggestion = items.firstOrNull(),
        )
    }

    /**
     * Updates Under & Over drought counters across every tracked multiplier after a new roll
     * and recomputes the top overdue side suggestion.
     */
    fun recordRoll(
        current: BigMultiplierSuggestionState,
        rolledNumber: Double,
        houseEdgePercent: Double = ProvablyFairEngine.DEFAULT_HOUSE_EDGE_PERCENT,
    ): BigMultiplierSuggestionState {
        val base = if (current.items.isEmpty()) createInitial(current.trackedMultipliers, houseEdgePercent) else current
        val roll = rolledNumber.coerceIn(0.0, 100.0)

        val updatedItems = base.trackedMultipliers.map { mult ->
            val prev = base.items.firstOrNull { kotlin.math.abs(it.multiplier - mult) < 0.001 }
            val chance = ProvablyFairEngine.chanceFromMultiplier(mult, houseEdgePercent)
            val underTarget = ProvablyFairEngine.targetFromChance(chance, isRollOver = false)
            val overTarget = ProvablyFairEngine.targetFromChance(chance, isRollOver = true)

            val hitUnder = roll < underTarget
            val hitOver = roll > overTarget

            val nextUnder = if (hitUnder) 0 else (prev?.underDrought ?: 0) + 1
            val nextOver = if (hitOver) 0 else (prev?.overDrought ?: 0) + 1

            buildItem(
                multiplier = mult,
                houseEdgePercent = houseEdgePercent,
                underDrought = nextUnder,
                overDrought = nextOver,
            )
        }

        val top = updatedItems.maxWithOrNull(
            compareBy<MultiplierDroughtItem> { it.droughtRatio }
                .thenBy { it.topDrought }
                .thenByDescending { it.multiplier },
        )

        return base.copy(
            totalObservedRolls = base.totalObservedRolls + 1,
            items = updatedItems,
            topSuggestion = top,
        )
    }

    fun updateTrackedMultipliers(
        current: BigMultiplierSuggestionState,
        newMultipliers: List<Double>,
        houseEdgePercent: Double = ProvablyFairEngine.DEFAULT_HOUSE_EDGE_PERCENT,
    ): BigMultiplierSuggestionState {
        val cleanList = newMultipliers
            .filter { it in BigMultiplierSuggestionState.MIN_MULTIPLIER..BigMultiplierSuggestionState.MAX_MULTIPLIER }
            .distinct()
            .sorted()
            .ifEmpty { BigMultiplierSuggestionState.DEFAULT_MULTIPLIERS }

        val updatedItems = cleanList.map { mult ->
            val existing = current.items.firstOrNull { kotlin.math.abs(it.multiplier - mult) < 0.001 }
            buildItem(
                multiplier = mult,
                houseEdgePercent = houseEdgePercent,
                underDrought = existing?.underDrought ?: 0,
                overDrought = existing?.overDrought ?: 0,
            )
        }

        val top = updatedItems.maxWithOrNull(
            compareBy<MultiplierDroughtItem> { it.droughtRatio }
                .thenBy { it.topDrought },
        )

        return current.copy(
            trackedMultipliers = cleanList,
            items = updatedItems,
            topSuggestion = top,
        )
    }

    private fun buildItem(
        multiplier: Double,
        houseEdgePercent: Double,
        underDrought: Int,
        overDrought: Int,
    ): MultiplierDroughtItem {
        val chance = ProvablyFairEngine.chanceFromMultiplier(multiplier, houseEdgePercent)
        val underTarget = ProvablyFairEngine.targetFromChance(chance, isRollOver = false)
        val overTarget = ProvablyFairEngine.targetFromChance(chance, isRollOver = true)
        val expectedGap = (100.0 / chance.coerceAtLeast(0.01))
        return MultiplierDroughtItem(
            multiplier = multiplier,
            winChance = chance,
            underTarget = underTarget,
            overTarget = overTarget,
            underDrought = underDrought,
            overDrought = overDrought,
            expectedGap = expectedGap,
        )
    }
}
