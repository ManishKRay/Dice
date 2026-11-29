package com.example.engine

import com.example.data.Formatters
import java.util.Locale

enum class MiniAiVerdict {
    SAFE,
    CAUTION,
    STOP_PROFIT,
    HARD_STOP,
}

data class MiniAiAgentAdvice(
    val verdict: MiniAiVerdict = MiniAiVerdict.SAFE,
    val layerLabel: String = "Layer 1 • Hard Local Guardrails (0 ms)",
    val headline: String = "All discipline guardrails clear",
    val detail: String = "Offline guardrails active: +3% profit lock, -10% session loss stop, and streak discipline.",
    val actionHint: String = "Keep stakes controlled and stick to your session plan.",
    val sessionProfitPercent: Double = 0.0,
    val profitTargetPercent: Double = 3.0,
    val lossLimitPercent: Double = 10.0,
    val guardrailTriggered: Boolean = false,
)

/**
 * Completely offline, deterministic Mini AI Agent (0 ms latency, zero cloud/network dependency).
 *
 * Layer 1 — Hard Local Guardrails (0 ms, Always Enforced):
 * Checks strict discipline rules FIRST:
 *   1. Cooldown / Night Ban locks
 *   2. +3% session profit target
 *   3. -10% session loss limit
 *   4. Loss streak suggestion threshold (configurable e.g. 6 losses or any custom number)
 * If any hard limit is hit, the agent immediately advises stopping—never talking the user into chasing a loss.
 *
 * Layer 2 — Local Discipline Telemetry (0 ms, Offline):
 * Evaluates stake sizing relative to balance, peak profit pullback, and win-rate drift.
 */
object OfflineMiniAiAgent {

    const val HARD_PROFIT_TARGET_PERCENT = 3.0
    const val HARD_LOSS_LIMIT_PERCENT = 10.0

    fun evaluate(
        balance: Double,
        referenceBalance: Double,
        sessionProfit: Double,
        peakSessionProfit: Double,
        currentBet: Double,
        winChance: Double,
        wins: Int,
        losses: Int,
        currentLossStreak: Int,
        lossStreakSuggestThreshold: Int,
        playBlockStatus: PlayBlockStatus,
        coinSymbol: String,
    ): MiniAiAgentAdvice {
        val baseRef = when {
            referenceBalance > 0.0 -> referenceBalance
            balance > 0.0 -> balance
            else -> 0.0
        }
        val sessionPct = if (baseRef > 0.0) (sessionProfit / baseRef) * 100.0 else 0.0

        // --- LAYER 1: HARD LOCAL GUARDRAILS (0 ms, ALWAYS ENFORCED FIRST) ---
        if (playBlockStatus.isBlocked) {
            return MiniAiAgentAdvice(
                verdict = MiniAiVerdict.HARD_STOP,
                layerLabel = "Layer 1 • Hard Lock Active (0 ms)",
                headline = "STOP — ${playBlockStatus.title}",
                detail = "${playBlockStatus.reason} (${playBlockStatus.remainingText}).",
                actionHint = "Respect the lock. Step away until the timer completes.",
                sessionProfitPercent = sessionPct,
                guardrailTriggered = true,
            )
        }

        if (baseRef > 0.0 && sessionPct <= -HARD_LOSS_LIMIT_PERCENT) {
            return MiniAiAgentAdvice(
                verdict = MiniAiVerdict.HARD_STOP,
                layerLabel = "Layer 1 • -10% Loss Limit Hit (0 ms)",
                headline = "STOP IMMEDIATELY — -10% Session Loss Limit Hit",
                detail = "Session is at ${formatSignedPct(sessionPct)} (${Formatters.cryptoSigned8(sessionProfit)} $coinSymbol). Never chase a loss.",
                actionHint = "Stop betting now and activate a Cooldown Break to protect your bankroll.",
                sessionProfitPercent = sessionPct,
                guardrailTriggered = true,
            )
        }

        if (baseRef > 0.0 && sessionPct >= HARD_PROFIT_TARGET_PERCENT) {
            return MiniAiAgentAdvice(
                verdict = MiniAiVerdict.STOP_PROFIT,
                layerLabel = "Layer 1 • +3% Profit Target Hit (0 ms)",
                headline = "STOP & LOCK PROFIT — +3% Target Reached",
                detail = "Session reached ${formatSignedPct(sessionPct)} (+${Formatters.crypto8(sessionProfit)} $coinSymbol).",
                actionHint = "Bank your win now or vault profits before variance gives it back.",
                sessionProfitPercent = sessionPct,
                guardrailTriggered = true,
            )
        }

        if (lossStreakSuggestThreshold > 0 && currentLossStreak >= lossStreakSuggestThreshold) {
            return MiniAiAgentAdvice(
                verdict = MiniAiVerdict.CAUTION,
                layerLabel = "Layer 1 • Loss Streak Guard (${lossStreakSuggestThreshold}L)",
                headline = "Loss Streak Alert: $currentLossStreak Losses in a Row",
                detail = "Reached your configured ${lossStreakSuggestThreshold}L threshold. Chasing streaks escalates drawdown fast.",
                actionHint = "Pause, reset to base bet, rotate seed pair, or switch Over/Under side.",
                sessionProfitPercent = sessionPct,
                guardrailTriggered = true,
            )
        }

        // --- LAYER 2: LOCAL TELEMETRY & DISCIPLINE ADVISOR (0 ms, OFFLINE) ---
        if (baseRef > 0.0 && sessionPct <= -6.5) {
            val remainingToLimit = HARD_LOSS_LIMIT_PERCENT + sessionPct
            return MiniAiAgentAdvice(
                verdict = MiniAiVerdict.CAUTION,
                layerLabel = "Layer 2 • Drawdown Watch (0 ms)",
                headline = "Approaching -10% Hard Loss Limit",
                detail = "Currently ${formatSignedPct(sessionPct)} (${String.format(Locale.US, "%.2f", remainingToLimit)}% buffer left before mandatory stop).",
                actionHint = "Halve your bet size or take a short break now.",
                sessionProfitPercent = sessionPct,
                guardrailTriggered = false,
            )
        }

        if (balance > 0.0 && currentBet > balance * 0.10) {
            val betPct = (currentBet / balance) * 100.0
            return MiniAiAgentAdvice(
                verdict = MiniAiVerdict.CAUTION,
                layerLabel = "Layer 2 • Stake Sizing Check (0 ms)",
                headline = "High Stake Detected (${String.format(Locale.US, "%.1f", betPct)}% of Balance)",
                detail = "Single bet exceeds 10% of active balance. High variance can trigger the -10% stop in 1 roll.",
                actionHint = "Lower bet to 0.5%–2% of balance for safer runway.",
                sessionProfitPercent = sessionPct,
                guardrailTriggered = false,
            )
        }

        if (peakSessionProfit > 0.0 && baseRef > 0.0 && (peakSessionProfit - sessionProfit) >= baseRef * 0.02 && sessionProfit > 0.0) {
            return MiniAiAgentAdvice(
                verdict = MiniAiVerdict.CAUTION,
                layerLabel = "Layer 2 • Profit Pullback Watch (0 ms)",
                headline = "Peak Profit Pulling Back",
                detail = "Session peaked at +${Formatters.crypto8(peakSessionProfit)} $coinSymbol and is now ${Formatters.cryptoSigned8(sessionProfit)} $coinSymbol.",
                actionHint = "Consider locking remaining green profit before it turns negative.",
                sessionProfitPercent = sessionPct,
                guardrailTriggered = false,
            )
        }

        val totalBets = wins + losses
        val winRate = if (totalBets > 0) (wins * 100.0) / totalBets else winChance
        val statusSummary = if (totalBets == 0) {
            "Offline guardrails armed: +3.0% profit stop, -10.0% loss stop, ${if (lossStreakSuggestThreshold > 0) "${lossStreakSuggestThreshold}L streak alert" else "streak alert off"}."
        } else {
            "Session ${formatSignedPct(sessionPct)} • Win rate ${String.format(Locale.US, "%.1f", winRate)}% vs ${String.format(Locale.US, "%.1f", winChance)}% target ($totalBets bets)."
        }

        return MiniAiAgentAdvice(
            verdict = MiniAiVerdict.SAFE,
            layerLabel = "Layer 1 • Hard Local Guardrails (0 ms)",
            headline = "Discipline Guardrails Clear",
            detail = statusSummary,
            actionHint = if (baseRef > 0.0) {
                "Target: +3% (${Formatters.crypto8(baseRef * 0.03)} $coinSymbol) • Hard Stop: -10%"
            } else {
                "Sync live balance to track +3% target & -10% hard stop automatically."
            },
            sessionProfitPercent = sessionPct,
            guardrailTriggered = false,
        )
    }

    private fun formatSignedPct(pct: Double): String {
        val sign = if (pct > 0.0) "+" else ""
        return "$sign${String.format(Locale.US, "%.2f", pct)}%"
    }
}
