package com.example.viewmodel

import com.example.data.AdvancedRecoveryConfig
import com.example.data.BetMode
import com.example.data.BotSpeedConfig
import com.example.data.CustomSuggestionRule
import com.example.data.CustomSuggestionRuleCodec
import com.example.data.DefaultPresets
import com.example.data.DiceTab
import com.example.data.ModeStats
import com.example.data.ResetSeedRules
import com.example.data.SiteConnectionStatus
import com.example.data.ZigZagRules
import com.example.engine.BigMultiplierSuggestionState
import com.example.engine.BigMultiplierTracker
import com.example.engine.GoalPlanState
import com.example.engine.MiniAiAgentAdvice
import com.example.engine.MultiplierGapState
import com.example.engine.MultiplierGapTracker
import com.example.engine.PlayBlockStatus
import com.example.engine.ProvablyFairEngine
import com.example.engine.StrategyConditionBlock
import com.example.engine.VerificationResult

data class SeedState(
    val serverSeed: String = ProvablyFairEngine.generateServerSeed(),
    val serverSeedHash: String = "",
    val nextServerSeed: String = "",
    val nextServerSeedHash: String = "",
    val clientSeed: String = ProvablyFairEngine.generateClientSeed(),
    val nonce: Long = 0L,
    val previousServerSeed: String? = null,
    val previousServerSeedHash: String? = null,
    val previousClientSeed: String? = null,
    val previousNonce: Long = 0L,
) {
    companion object {
        fun createInitial(): SeedState {
            val server = ProvablyFairEngine.generateServerSeed()
            val nextServer = ProvablyFairEngine.generateServerSeed()
            return SeedState(
                serverSeed = server,
                serverSeedHash = ProvablyFairEngine.sha256(server),
                nextServerSeed = nextServer,
                nextServerSeedHash = ProvablyFairEngine.sha256(nextServer),
                clientSeed = ProvablyFairEngine.generateClientSeed(),
                nonce = 0L,
            )
        }
    }
}

data class ManualBetState(
    val winChance: Double = 49.5,
    val isRollOver: Boolean = true,
    val betAmountText: String = "0.01000000",
    val betPercentText: String = "1.0",
    val targetProfitText: String = "10.00000000",
    val showGraph: Boolean = true,
) {
    fun multiplier(houseEdge: Double = 1.0): Double = ProvablyFairEngine.multiplierFromChance(winChance, houseEdge)
    val multiplier: Double get() = ProvablyFairEngine.multiplierFromChance(winChance)
    val target: Double get() = ProvablyFairEngine.targetFromChance(winChance, isRollOver)
    val betAmount: Double get() = betAmountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val targetProfit: Double get() = targetProfitText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    fun profitOnWin(houseEdge: Double = 1.0): Double = ProvablyFairEngine.profitOnWin(betAmount, multiplier(houseEdge))
    val profitOnWin: Double get() = ProvablyFairEngine.profitOnWin(betAmount, multiplier)
}

data class AutoBetState(
    val winChance: Double = 49.5,
    val isRollOver: Boolean = true,
    val betAmountText: String = "0.01000000",
    val betPercentText: String = "0.5",
    val targetProfitText: String = "5.00000000",
    val numberOfBetsText: String = "0",
    val advancedEnabled: Boolean = true,
    val onWinReset: Boolean = true,
    val onWinIncreaseText: String = "0",
    val onLossReset: Boolean = false,
    val onLossIncreaseText: String = "100",
    val stopOnProfitText: String = "5.00000000",
    val stopOnLossText: String = "20.00000000",
    val isRunning: Boolean = false,
    val betsPlacedInRun: Int = 0,
    val currentBetAmount: Double = 0.01,
    val showGraph: Boolean = true,
    val activeStrategyName: String = "",
    val activeConditionBlocks: List<StrategyConditionBlock> = emptyList(),
) {
    fun multiplier(houseEdge: Double = 1.0): Double = ProvablyFairEngine.multiplierFromChance(winChance, houseEdge)
    val multiplier: Double get() = ProvablyFairEngine.multiplierFromChance(winChance)
    val target: Double get() = ProvablyFairEngine.targetFromChance(winChance, isRollOver)
    val baseBetAmount: Double get() = betAmountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val targetProfit: Double get() = targetProfitText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
}

data class BotControlState(
    val activeStrategyName: String = "Classic 49.5% Martingale",
    val winChance: Double = 49.5,
    val isRollOver: Boolean = true,
    val baseBetText: String = "0.01000000",
    val betPercentText: String = "0.5",
    val targetProfitText: String = "10.00000000",
    val onWinReset: Boolean = true,
    val onWinIncreaseText: String = "0",
    val onLossReset: Boolean = false,
    val onLossIncreaseText: String = "100",
    val switchOnLossStreakText: String = "3",
    val stopOnProfitText: String = "10.00000000",
    val stopOnLossText: String = "25.00000000",
    val betsPerSecond: Float = 8f,
    val isRunning: Boolean = false,
    val currentBetAmount: Double = 0.01,
    val showGraph: Boolean = true,
    val activeConditionBlocks: List<StrategyConditionBlock> = emptyList(),
    val logs: List<String> = listOf("Bot ready. Configure rules or apply a Strategy."),
) {
    fun multiplier(houseEdge: Double = 1.0): Double = ProvablyFairEngine.multiplierFromChance(winChance, houseEdge)
    val multiplier: Double get() = ProvablyFairEngine.multiplierFromChance(winChance)
    val target: Double get() = ProvablyFairEngine.targetFromChance(winChance, isRollOver)
}

data class ScriptControlState(
    val scriptName: String = DefaultPresets.defaultScripts.first().name,
    val code: String = DefaultPresets.defaultScripts.first().code,
    val isRunning: Boolean = false,
    val showGraph: Boolean = true,
    val currentBet: Double = 0.01,
    val currentChance: Double = 49.5,
    val logs: List<String> = listOf("Script engine ready. Select a preset or write Lua-style dobet()."),
)

data class VerifyInputState(
    val serverSeed: String = "",
    val clientSeed: String = "",
    val nonceText: String = "1",
    val result: VerificationResult? = null,
    val errorMessage: String? = null,
)

enum class RightDrawerSection(val label: String) {
    SAFETY("Safety"),
    SITE_API("Site"),
    BOT_RULES("Rules"),
    SUGGESTIONS("Suggest"),
    ALERTS("Alerts"),
}

data class DiceBotUiState(
    val selectedTab: DiceTab = DiceTab.MANUAL,
    val rightDrawerSection: RightDrawerSection = RightDrawerSection.SAFETY,
    val seedState: SeedState = SeedState.createInitial(),
    val manual: ManualBetState = ManualBetState(),
    val auto: AutoBetState = AutoBetState(),
    val bot: BotControlState = BotControlState(),
    val script: ScriptControlState = ScriptControlState(),
    val verify: VerifyInputState = VerifyInputState(),
    val modeStats: Map<BetMode, ModeStats> = BetMode.entries.associateWith { ModeStats() },
    // New modules from user screenshots
    val resetSeedRules: ResetSeedRules = ResetSeedRules(),
    val botSpeedConfig: BotSpeedConfig = BotSpeedConfig(),
    val zigZagRules: ZigZagRules = ZigZagRules(),
    val advancedRecovery: AdvancedRecoveryConfig = AdvancedRecoveryConfig(),
    val siteConnection: SiteConnectionStatus = SiteConnectionStatus(),
    val isConnectingSite: Boolean = false,
    val bigMultiplierState: BigMultiplierSuggestionState = BigMultiplierTracker.createInitial(),
    val miniAiAdvice: MiniAiAgentAdvice = MiniAiAgentAdvice(),
    val lastAutoSyncEpochMs: Long = 0L,
    val statusMessage: String? = null,
    val pendingHighBetConfirm: Double? = null,
    val isRefreshingRates: Boolean = false,
    val playBlockStatus: PlayBlockStatus = PlayBlockStatus(isBlocked = false),
    val isAppLocked: Boolean = false,
    val lockInitialized: Boolean = false,
    val isAmoledSaverActive: Boolean = false,
    val manualCooldownRemainingMs: Long = 0L,
    val multiplierGapState: MultiplierGapState = MultiplierGapTracker.createInitial(),
    val goalPlan: GoalPlanState = GoalPlanState(),
    val customSuggestionRules: List<CustomSuggestionRule> = CustomSuggestionRuleCodec.defaultStarterRules,
    val activeSuggestionBanner: String? = null,
    val lastStopAlertEventId: Long = 0L,
    val lastWinEventId: Long = 0L,
) {
    fun statsFor(mode: BetMode): ModeStats = modeStats[mode] ?: ModeStats()
}
