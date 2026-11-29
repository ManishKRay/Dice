package com.example.engine

import com.example.data.Formatters
import java.util.Locale

enum class ConditionMode(val label: String) {
    BET("Bet Condition"),
    PROFIT("Profit Condition"),
}

/**
 * Exact 5 Bet Condition trigger options from Stake Advanced Bet screenshot.
 */
enum class BetConditionTrigger(val label: String) {
    EVERY("Every"),
    EVERY_STREAK_OF("Every streak of"),
    FIRST_STREAK_OF("First streak of"),
    STREAK_GREATER_THAN("Streak greater than"),
    STREAK_LOWER_THAN("Streak lower than"),
}

enum class BetConditionTarget(val label: String) {
    BETS("Bets"),
    WINS("Wins"),
    LOSSES("Losses"),
}

enum class ProfitConditionMetric(val label: String) {
    BALANCE("Balance"),
    PROFIT("Profit"),
    LOSS("Loss"),
}

enum class ProfitConditionComparator(val label: String) {
    GREATER_THAN("Greater than"),
    GREATER_OR_EQUAL("Greater than or equal to"),
    LOWER_THAN("Lower than"),
    LOWER_OR_EQUAL("Lower than or equal to"),
}

/**
 * Exact 14 "Do" actions from Stake Advanced Bet screenshot.
 */
enum class StrategyConditionAction(
    val label: String,
    val needsValue: Boolean,
    val valueSuffix: String,
) {
    INCREASE_BET_AMOUNT("Increase bet amount", true, "%"),
    DECREASE_BET_AMOUNT("Decrease bet amount", true, "%"),
    INCREASE_WIN_CHANCE("Increase win chance", true, "%"),
    DECREASE_WIN_CHANCE("Decrease win chance", true, "%"),
    ADD_TO_BET_AMOUNT("Add to bet amount", true, ""),
    SUBTRACT_FROM_BET_AMOUNT("Subtract from bet amount", true, ""),
    ADD_TO_WIN_CHANCE("Add to win chance", true, "%"),
    SUBTRACT_FROM_WIN_CHANCE("Subtract from win chance", true, "%"),
    SET_BET_AMOUNT("Set bet amount", true, ""),
    SET_WIN_CHANCE("Set win chance", true, "%"),
    SWITCH_OVER_UNDER("Switch over under", false, ""),
    RESET_BET_AMOUNT("Reset bet amount", false, ""),
    RESET_WIN_CHANCE("Reset win chance", false, ""),
    STOP_AUTOBET("Stop autobet", false, ""),
}

data class StrategyConditionBlock(
    val id: Long = System.nanoTime(),
    val mode: ConditionMode = ConditionMode.BET,
    val betTrigger: BetConditionTrigger = BetConditionTrigger.EVERY,
    val betCountValue: Int = 1,
    val betTarget: BetConditionTarget = BetConditionTarget.BETS,
    val profitMetric: ProfitConditionMetric = ProfitConditionMetric.PROFIT,
    val profitComparator: ProfitConditionComparator = ProfitConditionComparator.GREATER_THAN,
    val profitThresholdValue: Double = 0.0,
    val action: StrategyConditionAction = StrategyConditionAction.ADD_TO_BET_AMOUNT,
    val actionValue: Double = 0.0,
    val minimized: Boolean = false,
) {
    fun summaryText(coinSymbol: String): String {
        val condPart = if (mode == ConditionMode.BET) {
            "On ${betTrigger.label} $betCountValue ${betTarget.label}"
        } else {
            "On ${profitMetric.label} ${profitComparator.label} ${Formatters.crypto8(profitThresholdValue)} $coinSymbol"
        }
        val actPart = if (action.needsValue) {
            val valStr = if (action.valueSuffix == "%") {
                "${String.format(Locale.US, "%.2f", actionValue)}%"
            } else {
                "${Formatters.crypto8(actionValue)} $coinSymbol"
            }
            "${action.label} ($valStr)"
        } else {
            action.label
        }
        return "$condPart → $actPart"
    }
}

data class ConditionExecutionRuntime(
    val baseBet: Double,
    val baseWinChance: Double,
    var currentBet: Double,
    var currentWinChance: Double,
    var isRollOver: Boolean,
    var totalBets: Int = 0,
    var totalWins: Int = 0,
    var totalLosses: Int = 0,
    var winStreak: Int = 0,
    var lossStreak: Int = 0,
    var runProfit: Double = 0.0,
    var balance: Double = 0.0,
    var shouldStop: Boolean = false,
    var stopReason: String? = null,
    val triggeredFirstStreakBlockIds: MutableSet<Long> = mutableSetOf(),
)

/**
 * Pure-Kotlin serializer & top-down evaluator for Stake-style Advanced Bet Condition Blocks.
 */
object StrategyConditionEngine {

    fun serialize(blocks: List<StrategyConditionBlock>): String {
        if (blocks.isEmpty()) return ""
        return blocks.joinToString("\n") { b ->
            listOf(
                b.mode.name,
                b.betTrigger.name,
                b.betCountValue.coerceAtLeast(1).toString(),
                b.betTarget.name,
                b.profitMetric.name,
                b.profitComparator.name,
                String.format(Locale.US, "%.8f", b.profitThresholdValue),
                b.action.name,
                String.format(Locale.US, "%.8f", b.actionValue),
            ).joinToString("|")
        }
    }

    fun deserialize(raw: String): List<StrategyConditionBlock> {
        if (raw.isBlank()) return emptyList()
        return raw.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapIndexedNotNull { idx, line ->
                val parts = line.split("|")
                if (parts.size < 9) return@mapIndexedNotNull null
                StrategyConditionBlock(
                    id = idx.toLong() + 1L,
                    mode = ConditionMode.entries.firstOrNull { it.name == parts[0] } ?: ConditionMode.BET,
                    betTrigger = BetConditionTrigger.entries.firstOrNull { it.name == parts[1] } ?: BetConditionTrigger.EVERY,
                    betCountValue = parts[2].toIntOrNull()?.coerceAtLeast(1) ?: 1,
                    betTarget = BetConditionTarget.entries.firstOrNull { it.name == parts[3] } ?: BetConditionTarget.BETS,
                    profitMetric = ProfitConditionMetric.entries.firstOrNull { it.name == parts[4] } ?: ProfitConditionMetric.PROFIT,
                    profitComparator = ProfitConditionComparator.entries.firstOrNull { it.name == parts[5] } ?: ProfitConditionComparator.GREATER_THAN,
                    profitThresholdValue = parts[6].toDoubleOrNull() ?: 0.0,
                    action = StrategyConditionAction.entries.firstOrNull { it.name == parts[7] } ?: StrategyConditionAction.RESET_BET_AMOUNT,
                    actionValue = parts[8].toDoubleOrNull() ?: 0.0,
                )
            }
    }

    /**
     * Evaluates all condition blocks strictly in TOP-DOWN order after a bet settles.
     */
    fun evaluateTopDown(
        blocks: List<StrategyConditionBlock>,
        runtime: ConditionExecutionRuntime,
        lastBetWasWin: Boolean,
        betProfit: Double,
        balanceAfter: Double,
    ): List<String> {
        runtime.totalBets++
        runtime.runProfit += betProfit
        runtime.balance = balanceAfter
        if (lastBetWasWin) {
            runtime.totalWins++
            runtime.winStreak++
            runtime.lossStreak = 0
        } else {
            runtime.totalLosses++
            runtime.lossStreak++
            runtime.winStreak = 0
        }

        val logs = mutableListOf<String>()
        for ((index, block) in blocks.withIndex()) {
            if (runtime.shouldStop) break
            if (!matches(block, runtime, lastBetWasWin)) continue
            applyAction(block, runtime, index + 1)?.let { logs.add(it) }
        }
        return logs
    }

    private fun matches(
        block: StrategyConditionBlock,
        runtime: ConditionExecutionRuntime,
        lastBetWasWin: Boolean,
    ): Boolean {
        if (block.mode == ConditionMode.PROFIT) {
            val metricVal = when (block.profitMetric) {
                ProfitConditionMetric.BALANCE -> runtime.balance
                ProfitConditionMetric.PROFIT -> runtime.runProfit
                ProfitConditionMetric.LOSS -> (-runtime.runProfit).coerceAtLeast(0.0)
            }
            val threshold = block.profitThresholdValue
            return when (block.profitComparator) {
                ProfitConditionComparator.GREATER_THAN -> metricVal > threshold
                ProfitConditionComparator.GREATER_OR_EQUAL -> metricVal >= threshold
                ProfitConditionComparator.LOWER_THAN -> metricVal < threshold
                ProfitConditionComparator.LOWER_OR_EQUAL -> metricVal <= threshold
            }
        }

        val n = block.betCountValue.coerceAtLeast(1)
        val countValue = when (block.betTarget) {
            BetConditionTarget.BETS -> runtime.totalBets
            BetConditionTarget.WINS -> runtime.totalWins
            BetConditionTarget.LOSSES -> runtime.totalLosses
        }
        val activeStreak = when (block.betTarget) {
            BetConditionTarget.BETS -> runtime.totalBets
            BetConditionTarget.WINS -> runtime.winStreak
            BetConditionTarget.LOSSES -> runtime.lossStreak
        }
        val outcomeMatchesTarget = when (block.betTarget) {
            BetConditionTarget.BETS -> true
            BetConditionTarget.WINS -> lastBetWasWin
            BetConditionTarget.LOSSES -> !lastBetWasWin
        }

        if (!outcomeMatchesTarget) return false

        return when (block.betTrigger) {
            BetConditionTrigger.EVERY -> countValue > 0 && countValue % n == 0
            BetConditionTrigger.EVERY_STREAK_OF -> activeStreak > 0 && activeStreak % n == 0
            BetConditionTrigger.FIRST_STREAK_OF -> {
                if (activeStreak == n && !runtime.triggeredFirstStreakBlockIds.contains(block.id)) {
                    runtime.triggeredFirstStreakBlockIds.add(block.id)
                    true
                } else {
                    false
                }
            }
            BetConditionTrigger.STREAK_GREATER_THAN -> activeStreak > n
            BetConditionTrigger.STREAK_LOWER_THAN -> activeStreak in 1 until n
        }
    }

    private fun applyAction(
        block: StrategyConditionBlock,
        runtime: ConditionExecutionRuntime,
        condIndex: Int,
    ): String? {
        val v = block.actionValue
        return when (block.action) {
            StrategyConditionAction.INCREASE_BET_AMOUNT -> {
                runtime.currentBet = (runtime.currentBet * (1.0 + v / 100.0)).coerceAtLeast(0.00000001)
                "C$condIndex: Bet +${Formatters.roll2(v)}% -> ${Formatters.crypto8(runtime.currentBet)}"
            }
            StrategyConditionAction.DECREASE_BET_AMOUNT -> {
                runtime.currentBet = (runtime.currentBet * (1.0 - v / 100.0)).coerceAtLeast(0.00000001)
                "C$condIndex: Bet -${Formatters.roll2(v)}% -> ${Formatters.crypto8(runtime.currentBet)}"
            }
            StrategyConditionAction.INCREASE_WIN_CHANCE -> {
                runtime.currentWinChance = (runtime.currentWinChance * (1.0 + v / 100.0))
                    .coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE)
                "C$condIndex: Chance +${Formatters.roll2(v)}% -> ${Formatters.roll2(runtime.currentWinChance)}%"
            }
            StrategyConditionAction.DECREASE_WIN_CHANCE -> {
                runtime.currentWinChance = (runtime.currentWinChance * (1.0 - v / 100.0))
                    .coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE)
                "C$condIndex: Chance -${Formatters.roll2(v)}% -> ${Formatters.roll2(runtime.currentWinChance)}%"
            }
            StrategyConditionAction.ADD_TO_BET_AMOUNT -> {
                runtime.currentBet = (runtime.currentBet + v).coerceAtLeast(0.00000001)
                "C$condIndex: Bet +${Formatters.crypto8(v)} -> ${Formatters.crypto8(runtime.currentBet)}"
            }
            StrategyConditionAction.SUBTRACT_FROM_BET_AMOUNT -> {
                runtime.currentBet = (runtime.currentBet - v).coerceAtLeast(0.00000001)
                "C$condIndex: Bet -${Formatters.crypto8(v)} -> ${Formatters.crypto8(runtime.currentBet)}"
            }
            StrategyConditionAction.ADD_TO_WIN_CHANCE -> {
                runtime.currentWinChance = (runtime.currentWinChance + v)
                    .coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE)
                "C$condIndex: Chance +${Formatters.roll2(v)}% -> ${Formatters.roll2(runtime.currentWinChance)}%"
            }
            StrategyConditionAction.SUBTRACT_FROM_WIN_CHANCE -> {
                runtime.currentWinChance = (runtime.currentWinChance - v)
                    .coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE)
                "C$condIndex: Chance -${Formatters.roll2(v)}% -> ${Formatters.roll2(runtime.currentWinChance)}%"
            }
            StrategyConditionAction.SET_BET_AMOUNT -> {
                runtime.currentBet = v.coerceAtLeast(0.00000001)
                "C$condIndex: Set bet -> ${Formatters.crypto8(runtime.currentBet)}"
            }
            StrategyConditionAction.SET_WIN_CHANCE -> {
                runtime.currentWinChance = v.coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE)
                "C$condIndex: Set chance -> ${Formatters.roll2(runtime.currentWinChance)}%"
            }
            StrategyConditionAction.SWITCH_OVER_UNDER -> {
                runtime.isRollOver = !runtime.isRollOver
                "C$condIndex: Switched to ${if (runtime.isRollOver) "Roll Over" else "Roll Under"}"
            }
            StrategyConditionAction.RESET_BET_AMOUNT -> {
                runtime.currentBet = runtime.baseBet.coerceAtLeast(0.00000001)
                "C$condIndex: Reset bet -> ${Formatters.crypto8(runtime.currentBet)}"
            }
            StrategyConditionAction.RESET_WIN_CHANCE -> {
                runtime.currentWinChance = runtime.baseWinChance
                    .coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE)
                "C$condIndex: Reset chance -> ${Formatters.roll2(runtime.currentWinChance)}%"
            }
            StrategyConditionAction.STOP_AUTOBET -> {
                runtime.shouldStop = true
                runtime.stopReason = "Stopped by Condition $condIndex"
                "C$condIndex: Stop autobet triggered"
            }
        }
    }
}
