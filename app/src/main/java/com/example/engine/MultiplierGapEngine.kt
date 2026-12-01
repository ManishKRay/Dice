package com.example.engine

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class GapStatus {
    NORMAL,
    DUE,      // >= 1.0x expected avg
    OVERDUE,  // >= gapFactor (default 2.5x) expected avg
}

enum class GapTablePreset(val label: String) {
    FULL("Full"),
    COMPACT("Compact"),
}

data class HeatMapBucket(
    val index: Int,
    val rangeStart: Double,
    val rangeEnd: Double,
    val observedCount: Int,
    val expectedCount: Double,
) {
    val label: String
        get() = "${rangeStart.toInt()}–${rangeEnd.toInt()}"

    val delta: Double
        get() = observedCount - expectedCount

    val ratioToExpected: Double
        get() = if (expectedCount > 0.0) observedCount / expectedCount else 1.0

    val deviationPercent: Double
        get() = if (expectedCount > 0.0) ((observedCount - expectedCount) / expectedCount) * 100.0 else 0.0
}

data class MultiplierGapRow(
    val multiplier: Double,
    val winChance: Double,
    val underTarget: Double,
    val overTarget: Double,
    val expectedAvg: Int,
    val alertThreshold: Int,
    val overGap: Int,
    val underGap: Int,
    val hasEverPaidOver: Boolean,
    val hasEverPaidUnder: Boolean,
    val overHits: Int,
    val underHits: Int,
    val isCustom: Boolean = false,
) {
    val overStatus: GapStatus
        get() = when {
            overGap >= alertThreshold && overGap > 0 -> GapStatus.OVERDUE
            overGap >= expectedAvg && overGap > 0 -> GapStatus.DUE
            else -> GapStatus.NORMAL
        }

    val underStatus: GapStatus
        get() = when {
            underGap >= alertThreshold && underGap > 0 -> GapStatus.OVERDUE
            underGap >= expectedAvg && underGap > 0 -> GapStatus.DUE
            else -> GapStatus.NORMAL
        }

    val bestIsOver: Boolean get() = overGap >= underGap
    val topGap: Int get() = max(overGap, underGap)
    val droughtRatio: Double get() = if (expectedAvg > 0) topGap.toDouble() / expectedAvg.toDouble() else 0.0
    val topStatus: GapStatus get() = if (bestIsOver) overStatus else underStatus
    val suggestedSideLabel: String
        get() = if (bestIsOver) {
            "▲ Over ${String.format(Locale.US, "%.2f", overTarget)}"
        } else {
            "▼ Under ${String.format(Locale.US, "%.2f", underTarget)}"
        }
}

data class MultiplierGapState(
    val totalRolls: Int = 0,
    val gapFactor: Double = DEFAULT_GAP_FACTOR,
    val houseEdgePercent: Double = ProvablyFairEngine.DEFAULT_HOUSE_EDGE_PERCENT,
    val trackedMultipliers: List<Double> = FULL_TABLE_MULTIPLIERS,
    val customMultipliers: List<Double> = emptyList(),
    val rows: List<MultiplierGapRow> = emptyList(),
    val bucketCounts10: List<Int> = List(10) { 0 },
    val bucketCounts20: List<Int> = List(20) { 0 },
    val recentRolls: List<Double> = emptyList(),
    val loggedRolls: List<Double> = emptyList(),
) {
    val heatMap10: List<HeatMapBucket>
        get() = buildHeatMap(bucketCounts10, totalRolls)

    val heatMap20: List<HeatMapBucket>
        get() = buildHeatMap(bucketCounts20, totalRolls)

    val overdueAlerts: List<MultiplierGapRow>
        get() = rows
            .filter { it.overStatus == GapStatus.OVERDUE || it.underStatus == GapStatus.OVERDUE }
            .sortedByDescending { it.droughtRatio }

    val dueCount: Int
        get() = rows.count { it.topStatus == GapStatus.DUE }

    val overdueCount: Int
        get() = overdueAlerts.size

    companion object {
        const val MIN_MULTIPLIER = 1.01
        const val MAX_MULTIPLIER = 9900.0
        const val DEFAULT_GAP_FACTOR = 2.5
        const val MAX_RECENT_ROLLS = 60
        const val MAX_LOGGED_ROLLS = 5_000

        /** Default Full Multiplier list (10x to 9900x). */
        val FULL_TABLE_MULTIPLIERS = listOf(
            10.0, 20.0, 33.0, 49.5, 99.0, 198.0,
            330.0, 495.0, 990.0, 1980.0, 3300.0, 4950.0, 9900.0,
        )

        /** Compact subset drawn from the default list. */
        val COMPACT_MULTIPLIERS = listOf(
            10.0, 49.5, 99.0, 495.0, 990.0, 9900.0,
        )

        fun presetMultipliers(preset: GapTablePreset): List<Double> = when (preset) {
            GapTablePreset.FULL -> FULL_TABLE_MULTIPLIERS
            GapTablePreset.COMPACT -> COMPACT_MULTIPLIERS
        }

        private fun buildHeatMap(counts: List<Int>, total: Int): List<HeatMapBucket> {
            val n = counts.size.coerceAtLeast(1)
            val width = 100.0 / n
            val expected = if (total > 0) total.toDouble() / n else 0.0
            return counts.mapIndexed { idx, count ->
                HeatMapBucket(
                    index = idx,
                    rangeStart = idx * width,
                    rangeEnd = (idx + 1) * width,
                    observedCount = count,
                    expectedCount = expected,
                )
            }
        }
    }
}

/**
 * Computes exact dynamic targets, roll heat maps against expected uniform distribution,
 * and Over/Under multiplier gaps for every Dice roll.
 *
 * Dynamic formula:
 * - Win Chance (%): p = (100.0 - houseEdge) / M   (99.0 / M at default 1% edge)
 * - Under Target: roll < p
 * - Over Target: roll > (99.99 - p)
 * - Expected Avg ("1 in"): round(100.0 / p)
 * - Alert Threshold: round((100.0 / p) * gapFactor)
 */
object MultiplierGapTracker {

    fun computeWinChance(multiplier: Double, houseEdgePercent: Double = 1.0): Double {
        val safeMult = multiplier.coerceIn(MultiplierGapState.MIN_MULTIPLIER, MultiplierGapState.MAX_MULTIPLIER)
        val payoutBase = (100.0 - houseEdgePercent.coerceIn(0.0, 10.0)).coerceAtLeast(50.0)
        return (payoutBase / safeMult).coerceIn(0.01, 98.0)
    }

    fun computeUnderTarget(winChance: Double): Double {
        return winChance.coerceIn(0.01, 98.0)
    }

    fun computeOverTarget(winChance: Double): Double {
        return (99.99 - winChance).coerceIn(0.01, 99.98)
    }

    fun computeExpectedAvg(winChance: Double): Int {
        val safeChance = winChance.coerceAtLeast(0.01)
        return (100.0 / safeChance).roundToInt().coerceAtLeast(1)
    }

    fun computeAlertThreshold(winChance: Double, gapFactor: Double = MultiplierGapState.DEFAULT_GAP_FACTOR): Int {
        val safeChance = winChance.coerceAtLeast(0.01)
        val safeFactor = gapFactor.coerceIn(1.1, 10.0)
        return ((100.0 / safeChance) * safeFactor).roundToInt().coerceAtLeast(2)
    }

    fun formatMultiplier(multiplier: Double): String {
        return if (abs(multiplier - multiplier.toLong().toDouble()) < 0.0001) {
            "${multiplier.toLong()}x"
        } else {
            val formatted = String.format(Locale.US, "%.2f", multiplier).trimEnd('0').trimEnd('.')
            "${formatted}x"
        }
    }

    fun formatMultiplierNumber(multiplier: Double): String {
        return if (abs(multiplier - multiplier.toLong().toDouble()) < 0.0001) {
            multiplier.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", multiplier).trimEnd('0').trimEnd('.')
        }
    }

    fun formatIntWithCommas(value: Int): String {
        return String.format(Locale.US, "%,d", value)
    }

    fun sanitizeMultipliers(list: List<Double>): List<Double> {
        return list
            .filter { it.isFinite() && it in MultiplierGapState.MIN_MULTIPLIER..MultiplierGapState.MAX_MULTIPLIER }
            .map { (it * 100.0).roundToInt() / 100.0 }
            .distinctBy { (it * 100.0).roundToInt() }
            .sorted()
    }

    fun parseCustomMultipliersCsv(csv: String?): List<Double> {
        if (csv.isNullOrBlank()) return emptyList()
        val parsed = csv.split(",", " ", ";", "\n", "\t")
            .mapNotNull { it.trim().trimEnd('x', 'X', '×').toDoubleOrNull() }
        return sanitizeMultipliers(parsed)
    }

    fun formatCustomMultipliersCsv(list: List<Double>): String {
        return sanitizeMultipliers(list).joinToString(",") { formatMultiplierNumber(it) }
    }

    fun formatEditableMultipliersCsv(list: List<Double>): String {
        return sanitizeMultipliers(list).joinToString(", ") { formatMultiplierNumber(it) }
    }

    fun createInitial(
        customMultipliers: List<Double> = emptyList(),
        houseEdgePercent: Double = ProvablyFairEngine.DEFAULT_HOUSE_EDGE_PERCENT,
        gapFactor: Double = MultiplierGapState.DEFAULT_GAP_FACTOR,
        trackedMultipliers: List<Double>? = null,
    ): MultiplierGapState {
        val activeList = if (trackedMultipliers != null) {
            sanitizeMultipliers(trackedMultipliers).ifEmpty { MultiplierGapState.FULL_TABLE_MULTIPLIERS }
        } else {
            sanitizeMultipliers(MultiplierGapState.FULL_TABLE_MULTIPLIERS + customMultipliers)
        }
        val cleanCustom = activeList.filter { mult ->
            MultiplierGapState.FULL_TABLE_MULTIPLIERS.none { abs(it - mult) < 0.005 }
        }

        val rows = activeList.map { mult ->
            val isCustom = MultiplierGapState.FULL_TABLE_MULTIPLIERS.none { abs(it - mult) < 0.005 }
            buildRow(
                multiplier = mult,
                houseEdgePercent = houseEdgePercent,
                gapFactor = gapFactor,
                overGap = 0,
                underGap = 0,
                hasEverPaidOver = false,
                hasEverPaidUnder = false,
                overHits = 0,
                underHits = 0,
                isCustom = isCustom,
            )
        }
        return MultiplierGapState(
            totalRolls = 0,
            gapFactor = gapFactor.coerceIn(1.1, 10.0),
            houseEdgePercent = houseEdgePercent.coerceIn(0.0, 10.0),
            trackedMultipliers = activeList,
            customMultipliers = cleanCustom,
            rows = rows,
            bucketCounts10 = List(10) { 0 },
            bucketCounts20 = List(20) { 0 },
            recentRolls = emptyList(),
            loggedRolls = emptyList(),
        )
    }

    fun recordRoll(
        current: MultiplierGapState,
        rolledNumber: Double,
        houseEdgePercent: Double = current.houseEdgePercent,
    ): MultiplierGapState {
        val base = if (current.rows.isEmpty()) {
            createInitial(
                trackedMultipliers = current.trackedMultipliers,
                houseEdgePercent = houseEdgePercent,
                gapFactor = current.gapFactor,
            )
        } else {
            current
        }
        val roll = rolledNumber.coerceIn(0.0, 99.99)

        val idx10 = (roll / 10.0).toInt().coerceIn(0, 9)
        val next10 = base.bucketCounts10.toMutableList().apply { this[idx10] = this[idx10] + 1 }

        val idx20 = (roll / 5.0).toInt().coerceIn(0, 19)
        val next20 = base.bucketCounts20.toMutableList().apply { this[idx20] = this[idx20] + 1 }

        val updatedRows = base.rows.map { row ->
            val winChance = computeWinChance(row.multiplier, houseEdgePercent)
            val underTarget = computeUnderTarget(winChance)
            val overTarget = computeOverTarget(winChance)

            val hitUnder = roll < underTarget
            val hitOver = roll > overTarget

            val nextUnderGap = if (hitUnder) 0 else row.underGap + 1
            val nextOverGap = if (hitOver) 0 else row.overGap + 1

            buildRow(
                multiplier = row.multiplier,
                houseEdgePercent = houseEdgePercent,
                gapFactor = base.gapFactor,
                overGap = nextOverGap,
                underGap = nextUnderGap,
                hasEverPaidOver = row.hasEverPaidOver || hitOver,
                hasEverPaidUnder = row.hasEverPaidUnder || hitUnder,
                overHits = row.overHits + if (hitOver) 1 else 0,
                underHits = row.underHits + if (hitUnder) 1 else 0,
                isCustom = row.isCustom,
            )
        }

        val updatedRecent = (listOf(roll) + base.recentRolls).take(MultiplierGapState.MAX_RECENT_ROLLS)
        val updatedLogged = if (base.loggedRolls.size >= MultiplierGapState.MAX_LOGGED_ROLLS) {
            base.loggedRolls.drop(1) + roll
        } else {
            base.loggedRolls + roll
        }

        return base.copy(
            totalRolls = base.totalRolls + 1,
            houseEdgePercent = houseEdgePercent,
            rows = updatedRows,
            bucketCounts10 = next10,
            bucketCounts20 = next20,
            recentRolls = updatedRecent,
            loggedRolls = updatedLogged,
        )
    }

    fun replayRolls(
        rollsChronological: List<Double>,
        customMultipliers: List<Double> = emptyList(),
        houseEdgePercent: Double = ProvablyFairEngine.DEFAULT_HOUSE_EDGE_PERCENT,
        gapFactor: Double = MultiplierGapState.DEFAULT_GAP_FACTOR,
        trackedMultipliers: List<Double>? = null,
    ): MultiplierGapState {
        var state = createInitial(
            customMultipliers = customMultipliers,
            houseEdgePercent = houseEdgePercent,
            gapFactor = gapFactor,
            trackedMultipliers = trackedMultipliers,
        )
        for (roll in rollsChronological) {
            state = recordRoll(state, roll, houseEdgePercent)
        }
        return state
    }

    /**
     * Replaces the entire tracked multiplier list while preserving live gaps for unchanged
     * multipliers and automatically computing accurate gaps from loggedRolls for any newly
     * added or edited multipliers.
     */
    fun replaceMultipliers(
        current: MultiplierGapState,
        newMultipliers: List<Double>,
        houseEdgePercent: Double = current.houseEdgePercent,
        gapFactor: Double = current.gapFactor,
    ): MultiplierGapState {
        val safeList = sanitizeMultipliers(newMultipliers).ifEmpty { current.trackedMultipliers.ifEmpty { MultiplierGapState.FULL_TABLE_MULTIPLIERS } }
        val safeEdge = houseEdgePercent.coerceIn(0.0, 10.0)
        val safeFactor = gapFactor.coerceIn(1.1, 10.0)
        val cleanCustom = safeList.filter { mult ->
            MultiplierGapState.FULL_TABLE_MULTIPLIERS.none { abs(it - mult) < 0.005 }
        }

        val updatedRows = safeList.map { mult ->
            val existing = current.rows.firstOrNull { abs(it.multiplier - mult) < 0.005 }
            val isCustom = MultiplierGapState.FULL_TABLE_MULTIPLIERS.none { abs(it - mult) < 0.005 }
            if (existing != null) {
                buildRow(
                    multiplier = mult,
                    houseEdgePercent = safeEdge,
                    gapFactor = safeFactor,
                    overGap = existing.overGap,
                    underGap = existing.underGap,
                    hasEverPaidOver = existing.hasEverPaidOver,
                    hasEverPaidUnder = existing.hasEverPaidUnder,
                    overHits = existing.overHits,
                    underHits = existing.underHits,
                    isCustom = isCustom,
                )
            } else {
                computeRowFromLoggedRolls(
                    multiplier = mult,
                    rollsChronological = current.loggedRolls,
                    houseEdgePercent = safeEdge,
                    gapFactor = safeFactor,
                    isCustom = isCustom,
                )
            }
        }

        return current.copy(
            gapFactor = safeFactor,
            houseEdgePercent = safeEdge,
            trackedMultipliers = safeList,
            customMultipliers = cleanCustom,
            rows = updatedRows,
        )
    }

    fun editMultiplier(
        current: MultiplierGapState,
        oldMultiplier: Double,
        newMultiplier: Double,
        houseEdgePercent: Double = current.houseEdgePercent,
    ): MultiplierGapState {
        val rounded = (newMultiplier.coerceIn(MultiplierGapState.MIN_MULTIPLIER, MultiplierGapState.MAX_MULTIPLIER) * 100.0).roundToInt() / 100.0
        val withoutOld = current.trackedMultipliers.filterNot { abs(it - oldMultiplier) < 0.005 }
        return replaceMultipliers(
            current = current,
            newMultipliers = withoutOld + rounded,
            houseEdgePercent = houseEdgePercent,
            gapFactor = current.gapFactor,
        )
    }

    fun addMultiplier(
        current: MultiplierGapState,
        multiplier: Double,
        houseEdgePercent: Double = current.houseEdgePercent,
    ): MultiplierGapState {
        val rounded = (multiplier.coerceIn(MultiplierGapState.MIN_MULTIPLIER, MultiplierGapState.MAX_MULTIPLIER) * 100.0).roundToInt() / 100.0
        return replaceMultipliers(
            current = current,
            newMultipliers = current.trackedMultipliers + rounded,
            houseEdgePercent = houseEdgePercent,
            gapFactor = current.gapFactor,
        )
    }

    fun removeMultiplier(
        current: MultiplierGapState,
        multiplier: Double,
        houseEdgePercent: Double = current.houseEdgePercent,
    ): MultiplierGapState {
        val remaining = current.trackedMultipliers.filterNot { abs(it - multiplier) < 0.005 }
        if (remaining.isEmpty()) return current
        return replaceMultipliers(
            current = current,
            newMultipliers = remaining,
            houseEdgePercent = houseEdgePercent,
            gapFactor = current.gapFactor,
        )
    }

    fun updateConfig(
        current: MultiplierGapState,
        customMultipliers: List<Double> = current.customMultipliers,
        houseEdgePercent: Double = current.houseEdgePercent,
        gapFactor: Double = current.gapFactor,
        trackedMultipliers: List<Double> = current.trackedMultipliers,
    ): MultiplierGapState {
        val targetList = if (trackedMultipliers.isNotEmpty()) {
            trackedMultipliers
        } else {
            MultiplierGapState.FULL_TABLE_MULTIPLIERS + customMultipliers
        }
        return replaceMultipliers(
            current = current,
            newMultipliers = targetList,
            houseEdgePercent = houseEdgePercent,
            gapFactor = gapFactor,
        )
    }

    fun buildPreviewRow(
        multiplier: Double,
        houseEdgePercent: Double,
        gapFactor: Double,
    ): MultiplierGapRow {
        return buildRow(
            multiplier = multiplier.coerceIn(MultiplierGapState.MIN_MULTIPLIER, MultiplierGapState.MAX_MULTIPLIER),
            houseEdgePercent = houseEdgePercent,
            gapFactor = gapFactor,
            overGap = 0,
            underGap = 0,
            hasEverPaidOver = false,
            hasEverPaidUnder = false,
            overHits = 0,
            underHits = 0,
            isCustom = true,
        )
    }

    private fun computeRowFromLoggedRolls(
        multiplier: Double,
        rollsChronological: List<Double>,
        houseEdgePercent: Double,
        gapFactor: Double,
        isCustom: Boolean,
    ): MultiplierGapRow {
        val winChance = computeWinChance(multiplier, houseEdgePercent)
        val underTarget = computeUnderTarget(winChance)
        val overTarget = computeOverTarget(winChance)
        var overGap = 0
        var underGap = 0
        var hasEverPaidOver = false
        var hasEverPaidUnder = false
        var overHits = 0
        var underHits = 0
        for (raw in rollsChronological) {
            val roll = raw.coerceIn(0.0, 99.99)
            val hitUnder = roll < underTarget
            val hitOver = roll > overTarget
            if (hitUnder) {
                underGap = 0
                hasEverPaidUnder = true
                underHits++
            } else {
                underGap++
            }
            if (hitOver) {
                overGap = 0
                hasEverPaidOver = true
                overHits++
            } else {
                overGap++
            }
        }
        return buildRow(
            multiplier = multiplier,
            houseEdgePercent = houseEdgePercent,
            gapFactor = gapFactor,
            overGap = overGap,
            underGap = underGap,
            hasEverPaidOver = hasEverPaidOver,
            hasEverPaidUnder = hasEverPaidUnder,
            overHits = overHits,
            underHits = underHits,
            isCustom = isCustom,
        )
    }

    private fun buildRow(
        multiplier: Double,
        houseEdgePercent: Double,
        gapFactor: Double,
        overGap: Int,
        underGap: Int,
        hasEverPaidOver: Boolean,
        hasEverPaidUnder: Boolean,
        overHits: Int,
        underHits: Int,
        isCustom: Boolean,
    ): MultiplierGapRow {
        val winChance = computeWinChance(multiplier, houseEdgePercent)
        val underTarget = computeUnderTarget(winChance)
        val overTarget = computeOverTarget(winChance)
        val expectedAvg = computeExpectedAvg(winChance)
        val alertThreshold = computeAlertThreshold(winChance, gapFactor)
        return MultiplierGapRow(
            multiplier = multiplier,
            winChance = winChance,
            underTarget = underTarget,
            overTarget = overTarget,
            expectedAvg = expectedAvg,
            alertThreshold = alertThreshold,
            overGap = overGap,
            underGap = underGap,
            hasEverPaidOver = hasEverPaidOver,
            hasEverPaidUnder = hasEverPaidUnder,
            overHits = overHits,
            underHits = underHits,
            isCustom = isCustom,
        )
    }
}
