package com.example.data

import com.example.engine.ProvablyFairEngine
import com.example.engine.StrategyConditionEngine
import com.example.viewmodel.AutoBetState
import com.example.viewmodel.BotControlState
import com.example.viewmodel.DiceBotUiState
import com.example.viewmodel.ManualBetState
import com.example.viewmodel.RightDrawerSection
import com.example.viewmodel.ScriptControlState
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi

/**
 * Complete snapshot of user-configured play, automation, and script settings persisted across app restarts.
 * Intentionally excludes transient UI minimize/expand states, live session stats, logs, and running flags.
 */
@JsonClass(generateAdapter = true)
data class PersistedPlayState(
    val version: Int = 1,
    val selectedTabId: String = DiceTab.MANUAL.id,
    val rightDrawerSectionName: String = RightDrawerSection.SAFETY.name,
    // Manual tab
    val manualWinChance: Double = 49.5,
    val manualIsRollOver: Boolean = true,
    val manualBetAmountText: String = "0.01000000",
    val manualBetPercentText: String = "1.0",
    val manualTargetProfitText: String = "10.00000000",
    val manualShowGraph: Boolean = true,
    // Auto tab
    val autoWinChance: Double = 49.5,
    val autoIsRollOver: Boolean = true,
    val autoBetAmountText: String = "0.01000000",
    val autoBetPercentText: String = "0.5",
    val autoTargetProfitText: String = "5.00000000",
    val autoNumberOfBetsText: String = "0",
    val autoAdvancedEnabled: Boolean = true,
    val autoOnWinReset: Boolean = true,
    val autoOnWinIncreaseText: String = "0",
    val autoOnLossReset: Boolean = false,
    val autoOnLossIncreaseText: String = "100",
    val autoStopOnProfitText: String = "5.00000000",
    val autoStopOnLossText: String = "20.00000000",
    val autoShowGraph: Boolean = true,
    val autoActiveStrategyName: String = "",
    val autoActiveConditionsJson: String = "",
    // Bot tab
    val botActiveStrategyName: String = "Classic 49.5% Martingale",
    val botWinChance: Double = 49.5,
    val botIsRollOver: Boolean = true,
    val botBaseBetText: String = "0.01000000",
    val botBetPercentText: String = "0.5",
    val botTargetProfitText: String = "10.00000000",
    val botOnWinReset: Boolean = true,
    val botOnWinIncreaseText: String = "0",
    val botOnLossReset: Boolean = false,
    val botOnLossIncreaseText: String = "100",
    val botSwitchOnLossStreakText: String = "3",
    val botStopOnProfitText: String = "10.00000000",
    val botStopOnLossText: String = "25.00000000",
    val botBetsPerSecond: Float = 8f,
    val botShowGraph: Boolean = true,
    val botActiveConditionsJson: String = "",
    // Script tab
    val scriptName: String = DefaultPresets.defaultScripts.first().name,
    val scriptCode: String = DefaultPresets.defaultScripts.first().code,
    val scriptShowGraph: Boolean = true,
    // Automation rules
    val resetSeedRules: ResetSeedRules = ResetSeedRules(),
    val botSpeedConfig: BotSpeedConfig = BotSpeedConfig(),
    val zigZagRules: ZigZagRules = ZigZagRules(),
    val advancedRecovery: AdvancedRecoveryConfig = AdvancedRecoveryConfig(),
)

object PersistedPlayStateCodec {
    private val moshi: Moshi = Moshi.Builder().build()

    private val adapter = moshi.adapter(PersistedPlayState::class.java)

    fun fromUiState(state: DiceBotUiState): PersistedPlayState {
        return PersistedPlayState(
            version = 1,
            selectedTabId = state.selectedTab.id,
            rightDrawerSectionName = state.rightDrawerSection.name,
            manualWinChance = state.manual.winChance,
            manualIsRollOver = state.manual.isRollOver,
            manualBetAmountText = state.manual.betAmountText,
            manualBetPercentText = state.manual.betPercentText,
            manualTargetProfitText = state.manual.targetProfitText,
            manualShowGraph = state.manual.showGraph,
            autoWinChance = state.auto.winChance,
            autoIsRollOver = state.auto.isRollOver,
            autoBetAmountText = state.auto.betAmountText,
            autoBetPercentText = state.auto.betPercentText,
            autoTargetProfitText = state.auto.targetProfitText,
            autoNumberOfBetsText = state.auto.numberOfBetsText,
            autoAdvancedEnabled = state.auto.advancedEnabled,
            autoOnWinReset = state.auto.onWinReset,
            autoOnWinIncreaseText = state.auto.onWinIncreaseText,
            autoOnLossReset = state.auto.onLossReset,
            autoOnLossIncreaseText = state.auto.onLossIncreaseText,
            autoStopOnProfitText = state.auto.stopOnProfitText,
            autoStopOnLossText = state.auto.stopOnLossText,
            autoShowGraph = state.auto.showGraph,
            autoActiveStrategyName = state.auto.activeStrategyName,
            autoActiveConditionsJson = StrategyConditionEngine.serialize(state.auto.activeConditionBlocks),
            botActiveStrategyName = state.bot.activeStrategyName,
            botWinChance = state.bot.winChance,
            botIsRollOver = state.bot.isRollOver,
            botBaseBetText = state.bot.baseBetText,
            botBetPercentText = state.bot.betPercentText,
            botTargetProfitText = state.bot.targetProfitText,
            botOnWinReset = state.bot.onWinReset,
            botOnWinIncreaseText = state.bot.onWinIncreaseText,
            botOnLossReset = state.bot.onLossReset,
            botOnLossIncreaseText = state.bot.onLossIncreaseText,
            botSwitchOnLossStreakText = state.bot.switchOnLossStreakText,
            botStopOnProfitText = state.bot.stopOnProfitText,
            botStopOnLossText = state.bot.stopOnLossText,
            botBetsPerSecond = state.bot.betsPerSecond,
            botShowGraph = state.bot.showGraph,
            botActiveConditionsJson = StrategyConditionEngine.serialize(state.bot.activeConditionBlocks),
            scriptName = state.script.scriptName,
            scriptCode = state.script.code,
            scriptShowGraph = state.script.showGraph,
            resetSeedRules = state.resetSeedRules,
            botSpeedConfig = state.botSpeedConfig,
            zigZagRules = state.zigZagRules,
            advancedRecovery = state.advancedRecovery,
        )
    }

    fun encode(state: PersistedPlayState): String {
        return adapter.toJson(state)
    }

    fun decode(raw: String?): PersistedPlayState? {
        if (raw.isNullOrBlank()) return null
        return try {
            adapter.fromJson(raw)
        } catch (_: Exception) {
            null
        }
    }

    fun applyToUiState(base: DiceBotUiState, saved: PersistedPlayState): DiceBotUiState {
        val restoredTab = DiceTab.entries.firstOrNull { it.id == saved.selectedTabId } ?: base.selectedTab
        val restoredRightSection = RightDrawerSection.entries.firstOrNull {
            it.name.equals(saved.rightDrawerSectionName, ignoreCase = true)
        } ?: base.rightDrawerSection
        val manualChance = saved.manualWinChance.coerceIn(
            ProvablyFairEngine.MIN_WIN_CHANCE,
            ProvablyFairEngine.MAX_WIN_CHANCE,
        )
        val autoChance = saved.autoWinChance.coerceIn(
            ProvablyFairEngine.MIN_WIN_CHANCE,
            ProvablyFairEngine.MAX_WIN_CHANCE,
        )
        val botChance = saved.botWinChance.coerceIn(
            ProvablyFairEngine.MIN_WIN_CHANCE,
            ProvablyFairEngine.MAX_WIN_CHANCE,
        )
        val autoBaseBet = saved.autoBetAmountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.01
        val botBaseBet = saved.botBaseBetText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.01

        return base.copy(
            selectedTab = restoredTab,
            rightDrawerSection = restoredRightSection,
            manual = ManualBetState(
                winChance = manualChance,
                isRollOver = saved.manualIsRollOver,
                betAmountText = saved.manualBetAmountText,
                betPercentText = saved.manualBetPercentText,
                targetProfitText = saved.manualTargetProfitText,
                showGraph = saved.manualShowGraph,
            ),
            auto = AutoBetState(
                winChance = autoChance,
                isRollOver = saved.autoIsRollOver,
                betAmountText = saved.autoBetAmountText,
                betPercentText = saved.autoBetPercentText,
                targetProfitText = saved.autoTargetProfitText,
                numberOfBetsText = saved.autoNumberOfBetsText,
                advancedEnabled = saved.autoAdvancedEnabled,
                onWinReset = saved.autoOnWinReset,
                onWinIncreaseText = saved.autoOnWinIncreaseText,
                onLossReset = saved.autoOnLossReset,
                onLossIncreaseText = saved.autoOnLossIncreaseText,
                stopOnProfitText = saved.autoStopOnProfitText,
                stopOnLossText = saved.autoStopOnLossText,
                isRunning = false,
                betsPlacedInRun = 0,
                currentBetAmount = autoBaseBet,
                showGraph = saved.autoShowGraph,
                activeStrategyName = saved.autoActiveStrategyName,
                activeConditionBlocks = StrategyConditionEngine.deserialize(saved.autoActiveConditionsJson),
            ),
            bot = BotControlState(
                activeStrategyName = saved.botActiveStrategyName.ifBlank { "Classic 49.5% Martingale" },
                winChance = botChance,
                isRollOver = saved.botIsRollOver,
                baseBetText = saved.botBaseBetText,
                betPercentText = saved.botBetPercentText,
                targetProfitText = saved.botTargetProfitText,
                onWinReset = saved.botOnWinReset,
                onWinIncreaseText = saved.botOnWinIncreaseText,
                onLossReset = saved.botOnLossReset,
                onLossIncreaseText = saved.botOnLossIncreaseText,
                switchOnLossStreakText = saved.botSwitchOnLossStreakText,
                stopOnProfitText = saved.botStopOnProfitText,
                stopOnLossText = saved.botStopOnLossText,
                betsPerSecond = saved.botBetsPerSecond.coerceIn(1f, 20f),
                isRunning = false,
                currentBetAmount = botBaseBet,
                showGraph = saved.botShowGraph,
                activeConditionBlocks = StrategyConditionEngine.deserialize(saved.botActiveConditionsJson),
                logs = base.bot.logs,
            ),
            script = ScriptControlState(
                scriptName = saved.scriptName.ifBlank { DefaultPresets.defaultScripts.first().name },
                code = saved.scriptCode.ifBlank { DefaultPresets.defaultScripts.first().code },
                isRunning = false,
                showGraph = saved.scriptShowGraph,
                currentBet = base.script.currentBet,
                currentChance = base.script.currentChance,
                logs = base.script.logs,
            ),
            resetSeedRules = saved.resetSeedRules,
            botSpeedConfig = saved.botSpeedConfig,
            zigZagRules = saved.zigZagRules,
            advancedRecovery = saved.advancedRecovery,
        )
    }
}
