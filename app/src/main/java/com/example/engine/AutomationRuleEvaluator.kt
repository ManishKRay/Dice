package com.example.engine

import com.example.data.AppSettings
import com.example.data.BotSpeedConfig
import com.example.data.ResetSeedRules
import com.example.data.ZigZagRules
import kotlin.math.abs

/**
 * Tracks counters since the last seed reset or zig-zag flip and evaluates
 * all 7 Reset Seed rules and all 5 Zig Zag / High Low rules cleanly.
 */
data class AutomationRuleCounters(
    val betsSinceReset: Int = 0,
    val winsSinceReset: Int = 0,
    val lossesSinceReset: Int = 0,
    val profitSinceReset: Double = 0.0,
    val lossSinceReset: Double = 0.0,
    val betsSinceFlip: Int = 0,
    val winsSinceFlip: Int = 0,
    val lossesSinceFlip: Int = 0,
)

data class AutomationEvaluationOutcome(
    val shouldResetSeed: Boolean,
    val resetReason: String?,
    val shouldFlipHighLow: Boolean,
    val flipReason: String?,
    val updatedCounters: AutomationRuleCounters,
)

object AutomationRuleEvaluator {

    fun evaluateAfterBet(
        isWin: Boolean,
        betProfit: Double,
        currentWinStreak: Int,
        currentLossStreak: Int,
        counters: AutomationRuleCounters,
        resetRules: ResetSeedRules,
        zigZagRules: ZigZagRules,
    ): AutomationEvaluationOutcome {
        val nextBetsReset = counters.betsSinceReset + 1
        val nextWinsReset = counters.winsSinceReset + if (isWin) 1 else 0
        val nextLossesReset = counters.lossesSinceReset + if (!isWin) 1 else 0
        val nextProfitReset = if (betProfit > 0.0) counters.profitSinceReset + betProfit else counters.profitSinceReset
        val nextLossReset = if (betProfit < 0.0) counters.lossSinceReset + abs(betProfit) else counters.lossSinceReset

        val resetReason: String? = when {
            resetRules.afterBetsEnabled && resetRules.afterBetsCount > 0 && nextBetsReset >= resetRules.afterBetsCount ->
                "Reset seed: every ${resetRules.afterBetsCount} bets"
            resetRules.afterWinsEnabled && resetRules.afterWinsCount > 0 && nextWinsReset >= resetRules.afterWinsCount ->
                "Reset seed: every ${resetRules.afterWinsCount} wins"
            resetRules.afterWinsInRowEnabled && resetRules.afterWinsInRowCount > 0 && currentWinStreak > 0 && currentWinStreak % resetRules.afterWinsInRowCount == 0 ->
                "Reset seed: ${resetRules.afterWinsInRowCount} wins in a row"
            resetRules.afterLossesEnabled && resetRules.afterLossesCount > 0 && nextLossesReset >= resetRules.afterLossesCount ->
                "Reset seed: every ${resetRules.afterLossesCount} losses"
            resetRules.afterLossesInRowEnabled && resetRules.afterLossesInRowCount > 0 && currentLossStreak > 0 && currentLossStreak % resetRules.afterLossesInRowCount == 0 ->
                "Reset seed: ${resetRules.afterLossesInRowCount} losses in a row"
            resetRules.afterProfitEnabled && resetRules.afterProfitAmount > 0.0 && nextProfitReset >= resetRules.afterProfitAmount ->
                "Reset seed: profit threshold reached"
            resetRules.afterLossEnabled && resetRules.afterLossAmount > 0.0 && nextLossReset >= resetRules.afterLossAmount ->
                "Reset seed: loss threshold reached"
            else -> null
        }

        val nextBetsFlip = counters.betsSinceFlip + 1
        val nextWinsFlip = counters.winsSinceFlip + if (isWin) 1 else 0
        val nextLossesFlip = counters.lossesSinceFlip + if (!isWin) 1 else 0

        val flipReason: String? = when {
            zigZagRules.afterBetsEnabled && zigZagRules.afterBetsCount > 0 && nextBetsFlip >= zigZagRules.afterBetsCount ->
                "ZigZag flipped after ${zigZagRules.afterBetsCount} bets"
            zigZagRules.afterWinsEnabled && zigZagRules.afterWinsCount > 0 && nextWinsFlip >= zigZagRules.afterWinsCount ->
                "ZigZag flipped after ${zigZagRules.afterWinsCount} wins"
            zigZagRules.afterWinsInRowEnabled && zigZagRules.afterWinsInRowCount > 0 && currentWinStreak > 0 && currentWinStreak % zigZagRules.afterWinsInRowCount == 0 ->
                "ZigZag flipped after ${zigZagRules.afterWinsInRowCount} wins in a row"
            zigZagRules.afterLossesEnabled && zigZagRules.afterLossesCount > 0 && nextLossesFlip >= zigZagRules.afterLossesCount ->
                "ZigZag flipped after ${zigZagRules.afterLossesCount} losses"
            zigZagRules.afterLossesInRowEnabled && zigZagRules.afterLossesInRowCount > 0 && currentLossStreak > 0 && currentLossStreak % zigZagRules.afterLossesInRowCount == 0 ->
                "ZigZag flipped after ${zigZagRules.afterLossesInRowCount} losses in a row"
            else -> null
        }

        val updated = AutomationRuleCounters(
            betsSinceReset = if (resetReason != null) 0 else nextBetsReset,
            winsSinceReset = if (resetReason != null) 0 else nextWinsReset,
            lossesSinceReset = if (resetReason != null) 0 else nextLossesReset,
            profitSinceReset = if (resetReason != null) 0.0 else nextProfitReset,
            lossSinceReset = if (resetReason != null) 0.0 else nextLossReset,
            betsSinceFlip = if (flipReason != null) 0 else nextBetsFlip,
            winsSinceFlip = if (flipReason != null) 0 else nextWinsFlip,
            lossesSinceFlip = if (flipReason != null) 0 else nextLossesFlip,
        )

        return AutomationEvaluationOutcome(
            shouldResetSeed = resetReason != null,
            resetReason = resetReason,
            shouldFlipHighLow = flipReason != null,
            flipReason = flipReason,
            updatedCounters = updated,
        )
    }

    fun computeDelayMs(botSpeed: BotSpeedConfig, fallbackPacingMs: Long): Long {
        if (!botSpeed.enabled) {
            return fallbackPacingMs.coerceIn(30L, 5000L)
        }
        val bps = botSpeed.betsPerSecond.coerceIn(0.1, 50.0)
        return (1000.0 / bps).toLong().coerceIn(20L, 10_000L)
    }

    fun isTrailingStopTriggered(
        enabled: Boolean,
        pullbackPercent: Int,
        peakProfit: Double,
        currentProfit: Double,
    ): Boolean {
        if (!enabled || peakProfit <= 0.0) return false
        val allowedDrop = peakProfit * (pullbackPercent.coerceIn(5, 95) / 100.0)
        return (peakProfit - currentProfit) >= allowedDrop
    }

    fun exportConfigToJson(
        settings: AppSettings,
        resetRules: ResetSeedRules,
        zigZagRules: ZigZagRules,
        botSpeed: BotSpeedConfig,
    ): String {
        val safeDomain = settings.siteDomain.replace("\\", "").replace("\"", "")
        return buildString {
            appendLine("{")
            appendLine("""  "version": "2.4.0",""")
            appendLine("""  "siteDomain": "$safeDomain",""")
            appendLine("""  "houseEdgePercent": ${settings.houseEdgePercent},""")
            appendLine("""  "betDelayMs": ${settings.betDelayMs},""")
            appendLine("""  "cooldownHours": ${settings.cooldownHours},""")
            appendLine("""  "playWithTenPercentBalance": ${settings.playWithTenPercentBalance},""")
            appendLine("""  "bankrollFloor": ${settings.bankrollFloor},""")
            appendLine("""  "trailingStopEnabled": ${settings.trailingStopEnabled},""")
            appendLine("""  "trailingStopPullbackPercent": ${settings.trailingStopPullbackPercent},""")
            appendLine("""  "dailyMaxLoss": ${settings.dailyMaxLoss},""")
            appendLine("""  "weeklyMaxLoss": ${settings.weeklyMaxLoss},""")
            appendLine("""  "nightBanEnabled": ${settings.nightBanEnabled},""")
            appendLine("""  "nightBanStartHour": ${settings.nightBanStartHour},""")
            appendLine("""  "nightBanEndHour": ${settings.nightBanEndHour},""")
            appendLine("""  "botSpeedEnabled": ${botSpeed.enabled},""")
            appendLine("""  "botSpeedBps": ${botSpeed.betsPerSecond},""")
            appendLine("""  "resetAfterBets": ${resetRules.afterBetsCount},""")
            appendLine("""  "zigZagAfterLossesInRow": ${zigZagRules.afterLossesInRowCount}""")
            append("}")
        }
    }

    fun parseConfigJson(rawJson: String): Map<String, String>? {
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
        val inner = trimmed.substring(1, trimmed.length - 1).trim()
        if (inner.isEmpty()) return null
        val result = mutableMapOf<String, String>()
        val pairRegex = Regex("\"([^\"]+)\"\\s*:\\s*(\"[^\"]*\"|true|false|-?\\d+(?:\\.\\d+)?)")
        pairRegex.findAll(inner).forEach { match ->
            val key = match.groupValues[1]
            val rawVal = match.groupValues[2].trim().removeSurrounding("\"")
            result[key] = rawVal
        }
        return if (result.isEmpty()) null else result
    }
}
