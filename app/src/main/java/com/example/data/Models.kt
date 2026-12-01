package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.engine.AlertSoundProfile
import com.squareup.moshi.JsonClass
import java.util.Locale

enum class SupportedCoin(
    val symbol: String,
    val displayName: String,
    val coinGeckoId: String,
    val defaultUsdRate: Double,
) {
    INR("INR", "Indian Rupee", "", 1.0 / 84.50),
    USDT("USDT", "Tether", "tether", 1.00),
    BTC("BTC", "Bitcoin", "bitcoin", 92000.0),
    ETH("ETH", "Ethereum", "ethereum", 3200.0),
    LTC("LTC", "Litecoin", "litecoin", 98.0),
    DOGE("DOGE", "Dogecoin", "dogecoin", 0.22),
    TRX("TRX", "TRON", "tron", 0.24),
    XRP("XRP", "Ripple", "ripple", 2.15),
    SOL("SOL", "Solana", "solana", 210.0),
    BCH("BCH", "Bitcoin Cash", "bitcoin-cash", 430.0),
    BNB("BNB", "BNB", "binancecoin", 640.0);

    companion object {
        const val DEFAULT_USD_TO_INR = 84.50

        fun fromSymbol(symbol: String): SupportedCoin {
            return entries.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) } ?: USDT
        }

        fun fromSymbolOrNull(symbol: String): SupportedCoin? {
            return entries.firstOrNull { it.symbol.equals(symbol.trim(), ignoreCase = true) }
        }
    }
}

enum class SitePlatformAdapter(val label: String, val defaultDomain: String) {
    STAKE("Stake Mirrors", "https://stake.ac"),
    PRIMEDICE("Primedice", "https://primedice.com"),
    NINE_NINE_NINE_DICE("999Dice", "https://www.999dice.com"),
    BITSLER("Bitsler", "https://www.bitsler.com");

    companion object {
        val STAKE_MIRROR_PRESETS = listOf(
            "stake.ac",
            "stake.com",
            "stake.bet",
            "stake.games",
            "stake.pet",
            "stake.bz",
            "stake.mba",
            "stake.jp",
            "stake.krd",
            "staketr.com",
        )

        fun fromName(name: String): SitePlatformAdapter {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: STAKE
        }
    }
}

enum class BettingSystemType(val label: String, val subtitle: String) {
    MARTINGALE("Martingale", "Multiply stake on loss, reset on win"),
    FIBONACCI("Fibonacci", "Step forward on loss, back 2 steps on win"),
    DALEMBERT("d'Alembert", "Linear +1 unit on loss, -1 unit on win"),
    LABOUCHERE("Labouchere", "Cancel outer sequence numbers on win"),
    PAROLI("Paroli (Reverse)", "Press winning streaks up to N wins, reset on loss"),
    OSCARS_GRIND("Oscar's Grind", "Add +1 unit after wins until +1 unit cycle profit"),
    PROGRAMMER("Programmer", "Custom Lua-style dobet() script logic");

    companion object {
        fun fromName(name: String): BettingSystemType {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MARTINGALE
        }
    }
}

/**
 * Screenshot 1: Reset Seed rules (7 trigger options)
 */
@JsonClass(generateAdapter = true)
data class ResetSeedRules(
    val afterBetsEnabled: Boolean = false,
    val afterBetsCount: Int = 0,
    val afterWinsEnabled: Boolean = false,
    val afterWinsCount: Int = 0,
    val afterWinsInRowEnabled: Boolean = false,
    val afterWinsInRowCount: Int = 0,
    val afterLossesEnabled: Boolean = false,
    val afterLossesCount: Int = 0,
    val afterLossesInRowEnabled: Boolean = false,
    val afterLossesInRowCount: Int = 0,
    val afterProfitEnabled: Boolean = false,
    val afterProfitAmount: Double = 0.0,
    val afterLossEnabled: Boolean = false,
    val afterLossAmount: Double = 0.0,
)

/**
 * Screenshot 1: Bot Speed toggle + Bets per second
 */
@JsonClass(generateAdapter = true)
data class BotSpeedConfig(
    val enabled: Boolean = false,
    val betsPerSecond: Double = 2.0,
)

/**
 * Screenshot 1: Zig Zag / High Low rules (5 trigger options)
 */
@JsonClass(generateAdapter = true)
data class ZigZagRules(
    val afterBetsEnabled: Boolean = false,
    val afterBetsCount: Int = 0,
    val afterWinsEnabled: Boolean = false,
    val afterWinsCount: Int = 0,
    val afterWinsInRowEnabled: Boolean = false,
    val afterWinsInRowCount: Int = 0,
    val afterLossesEnabled: Boolean = false,
    val afterLossesCount: Int = 0,
    val afterLossesInRowEnabled: Boolean = false,
    val afterLossesInRowCount: Int = 0,
)

/**
 * Screenshot 3: Advanced Automation & Recovery Guards
 */
@JsonClass(generateAdapter = true)
data class AdvancedRecoveryConfig(
    val prerollEnabled: Boolean = false,
    val prerollLossesBeforeScale: Int = 3,
    val chanceShiftingEnabled: Boolean = false,
    val shiftAfterLosses: Int = 4,
    val shiftedChance: Double = 33.0,
    val pauseOnStreakEnabled: Boolean = false,
    val pauseAfterLosses: Int = 5,
    val pauseDurationSeconds: Int = 5,
    val insuranceCapEnabled: Boolean = false,
    val maxProgressionLosses: Int = 6,
    val insuranceResetToBase: Boolean = true,
    val wagerRaceEnabled: Boolean = false,
    val wagerRaceTarget: Double = 100.0,
)

enum class BetMode(val label: String) {
    MANUAL("Manual"),
    AUTO("Auto"),
    BOT("Bot"),
    SCRIPT("Script"),
}

enum class DiceTab(val id: String, val label: String) {
    MANUAL("manual", "Manual"),
    AUTO("auto", "Auto"),
    BOT("bot", "Bot"),
    SCRIPT("script", "Script"),
    STRATEGY("strategy", "Strategy"),
    GAPS("gaps", "Gaps"),
    GOAL("goal", "Goal"),
    VERIFY("verify", "Verify"),
    HISTORY("history", "History"),
}

data class RollOutcome(
    val id: Long,
    val value: Double,
    val isWin: Boolean,
)

data class ModeStats(
    val profit: Double = 0.0,
    val peakProfit: Double = 0.0,
    val wagered: Double = 0.0,
    val wins: Int = 0,
    val losses: Int = 0,
    val greenStreak: Int = 0,
    val maxGreenStreak: Int = 0,
    val greyStreak: Int = 0,
    val maxGreyStreak: Int = 0,
    val lastRoll: Double? = null,
    val lastRollWin: Boolean = false,
    val last20Rolls: List<RollOutcome> = emptyList(),
    val profitHistory: List<Double> = listOf(0.0),
) {
    val totalBets: Int get() = wins + losses
    val winRatePercent: Double get() = if (totalBets == 0) 0.0 else (wins * 100.0) / totalBets
}

data class AppSettings(
    val isDarkMode: Boolean = true,
    val showInrValue: Boolean = true,
    val showUsdValue: Boolean = true,
    val hideHistoryTab: Boolean = false,
    val hideScriptTab: Boolean = false,
    val hiddenTabs: Set<String> = emptySet(),
    val hideSliderAndChance: Boolean = false,
    val selectedCoin: SupportedCoin = SupportedCoin.USDT,
    val balance: Double = 0.0,
    val referenceBalance: Double = 0.0,
    val vaultedBalance: Double = 0.0,
    val maxBetLimit: Double = 0.0,
    val globalStopLoss: Double = 0.0,
    val maxLossStreakStop: Int = 0,
    val confirmHighBets: Boolean = false,
    val betDelayMs: Long = 350L,
    // Site & Mirror Connection (Screenshot 2)
    val sitePlatform: SitePlatformAdapter = SitePlatformAdapter.STAKE,
    val siteDomain: String = "https://stake.ac",
    val siteAccessToken: String = "",
    val houseEdgePercent: Double = 1.0,
    // Auto-Vault Balance Threshold (if balance reaches targetBalance, auto-vault fixedAmount)
    val autoVaultEnabled: Boolean = false,
    val autoVaultTargetBalance: Double = 0.0,
    val autoVaultFixedAmount: Double = 0.0,
    val autoVaultTriggerProfit: Double = 0.0,
    val autoVaultPercent: Int = 50,
    // Seed automation
    val rotateSeedOnNewSession: Boolean = false,
    // Right Safety Drawer Guards (Screenshots 2 & 3 + User Rules)
    val targetCooldownEnabled: Boolean = true,
    val below80CooldownEnabled: Boolean = true,
    val cooldownHours: Int = 6,
    val cooldownMinutes: Int = 0,
    val cooldownUntilEpochMs: Long = 0L,
    val cooldownReason: String = "",
    val playWithTenPercentBalance: Boolean = false,
    val bankrollFloor: Double = 0.0,
    val trailingStopEnabled: Boolean = false,
    val trailingStopPullbackPercent: Int = 25,
    val dailyMaxLoss: Double = 0.0,
    val weeklyMaxLoss: Double = 0.0,
    val dailyNetProfit: Double = 0.0,
    val weeklyNetProfit: Double = 0.0,
    val winGoalLockEnabled: Boolean = false,
    val dailyWinGoalTarget: Double = 0.0,
    val nightBanEnabled: Boolean = false,
    val nightBanStartHour: Int = 22,
    val nightBanStartMinute: Int = 0,
    val nightBanEndHour: Int = 6,
    val nightBanEndMinute: Int = 0,
    val appLockEnabled: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val pinHash: String = "",
    // Tilt, Feedback & Alerts
    val tiltWarnLosses: Int = 6,
    val hapticFeedbackEnabled: Boolean = true,
    val audibleAlertOnStop: Boolean = true,
    val alertsWebhookEnabled: Boolean = false,
    val webhookUrl: String = "",
    val telegramBotToken: String = "",
    val telegramChatId: String = "",
    val activeBettingSystem: BettingSystemType = BettingSystemType.MARTINGALE,
    val backgroundRunEnabled: Boolean = true,
    val alwaysKeepAliveBackground: Boolean = false,
    val keepScreenAwake: Boolean = true,
    val manualBetDelaySec: Double = 0.0,
    // Smart Offline Tools
    val bigMultiplierSuggestionEnabled: Boolean = true,
    val trackedMultipliersCsv: String = com.example.engine.BigMultiplierSuggestionState.DEFAULT_MULTIPLIERS_CSV,
    val miniAiAgentEnabled: Boolean = true,
    // Zero-Balance Betting & Custom Alert Sounds / Big-Hit Notifications
    val allowZeroBalanceBetting: Boolean = true,
    val bigHitNotifyEnabled: Boolean = true,
    val bigHitMinMultiplier: Double = 50.0,
    val bigHitSoundProfile: String = AlertSoundProfile.CHIME.id,
    val targetSoundProfile: String = AlertSoundProfile.CLASSIC_BELL.id,
    val stopSoundProfile: String = AlertSoundProfile.DOUBLE_BEEP.id,
    // Remembered Drawer Section Expand / Minimize states across restarts & tab switches
    val collapsedDrawerSections: Set<String> = emptySet(),
) {
    fun isTabHidden(tab: DiceTab): Boolean {
        return hiddenTabs.contains(tab.id) ||
            (tab == DiceTab.HISTORY && hideHistoryTab) ||
            (tab == DiceTab.SCRIPT && hideScriptTab)
    }

    val totalCooldownMinutes: Int
        get() = (cooldownHours.coerceIn(0, 72) * 60 + cooldownMinutes.coerceIn(0, 59)).coerceAtLeast(1)

    val cooldownDurationLabel: String
        get() = when {
            cooldownHours > 0 && cooldownMinutes > 0 -> "${cooldownHours}h ${cooldownMinutes}m"
            cooldownHours > 0 -> "${cooldownHours}h"
            else -> "${cooldownMinutes.coerceAtLeast(1)}m"
        }
}

@Entity(tableName = "bet_history")
data class BetRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: String,
    val coinSymbol: String,
    val betAmount: Double,
    val multiplier: Double,
    val winChance: Double,
    val target: Double,
    val isRollOver: Boolean,
    val rolledNumber: Double,
    val isWin: Boolean,
    val profit: Double,
    val balanceAfter: Double,
    val serverSeedHash: String,
    val clientSeed: String,
    val nonce: Long,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "strategies")
data class StrategyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val winChance: Double,
    val isRollOver: Boolean,
    val baseBetPercent: Double,
    val onWinReset: Boolean,
    val onWinIncreasePercent: Double,
    val onLossReset: Boolean,
    val onLossIncreasePercent: Double,
    val switchOnLossStreak: Int,
    val stopOnProfit: Double,
    val stopOnLoss: Double,
    val isCustom: Boolean = false,
    val bettingSystem: String = BettingSystemType.MARTINGALE.name,
    val maxBetCap: Double = 0.0,
    val resetSeedEveryBets: Int = 0,
    val maxConsecutiveLossesStop: Int = 0,
    val targetBetsCount: Int = 0,
    val betsPerSecond: Float = 8f,
    val conditionsJson: String = "",
)

@Entity(tableName = "saved_scripts")
data class SavedScriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val code: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

object Formatters {
    fun crypto8(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        return String.format(Locale.US, "%.8f", safe)
    }

    fun cryptoSigned8(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        val sign = if (safe > 0.0) "+" else ""
        return sign + String.format(Locale.US, "%.8f", safe)
    }

    fun roll2(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        return String.format(Locale.US, "%.2f", safe)
    }

    fun decimal4(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        return String.format(Locale.US, "%.4f", safe)
    }

    fun usd(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        return String.format(Locale.US, "$%.2f", safe)
    }

    fun inr(value: Double): String {
        val safe = if (value.isNaN() || value.isInfinite()) 0.0 else value
        return String.format(Locale.US, "₹%.2f", safe)
    }
}

object DefaultPresets {
    val defaultStrategies = listOf(
        StrategyEntity(
            name = "Classic 49.5% Martingale",
            description = "Seuntjie standard 2.0x recovery on loss at 1% house edge.",
            winChance = 49.5,
            isRollOver = true,
            baseBetPercent = 0.5,
            onWinReset = true,
            onWinIncreasePercent = 0.0,
            onLossReset = false,
            onLossIncreasePercent = 100.0,
            switchOnLossStreak = 0,
            stopOnProfit = 10.0,
            stopOnLoss = 25.0,
            isCustom = false,
        ),
        StrategyEntity(
            name = "Conservative Fibonacci",
            description = "Steps +1 forward on loss, -2 back on win at 49.5% chance.",
            winChance = 49.5,
            isRollOver = true,
            baseBetPercent = 0.5,
            onWinReset = true,
            onWinIncreasePercent = 0.0,
            onLossReset = false,
            onLossIncreasePercent = 62.0,
            switchOnLossStreak = 0,
            stopOnProfit = 10.0,
            stopOnLoss = 20.0,
            isCustom = false,
        ),
        StrategyEntity(
            name = "Balanced d'Alembert",
            description = "Linear +1 unit on loss, -1 unit on win to reduce drawdown.",
            winChance = 49.5,
            isRollOver = true,
            baseBetPercent = 1.0,
            onWinReset = true,
            onWinIncreasePercent = 0.0,
            onLossReset = false,
            onLossIncreasePercent = 35.0,
            switchOnLossStreak = 0,
            stopOnProfit = 8.0,
            stopOnLoss = 15.0,
            isCustom = false,
        ),
        StrategyEntity(
            name = "Labouchere 1-2-3-4",
            description = "Split cancellation line betting outer sum (first + last).",
            winChance = 49.5,
            isRollOver = true,
            baseBetPercent = 0.5,
            onWinReset = true,
            onWinIncreasePercent = 0.0,
            onLossReset = false,
            onLossIncreasePercent = 50.0,
            switchOnLossStreak = 2,
            stopOnProfit = 12.0,
            stopOnLoss = 25.0,
            isCustom = false,
        ),
        StrategyEntity(
            name = "Paroli (Reverse Martingale)",
            description = "Increases bet +100% on win streaks to compound runs, resets on loss.",
            winChance = 49.5,
            isRollOver = true,
            baseBetPercent = 1.0,
            onWinReset = false,
            onWinIncreasePercent = 100.0,
            onLossReset = true,
            onLossIncreasePercent = 0.0,
            switchOnLossStreak = 0,
            stopOnProfit = 15.0,
            stopOnLoss = 15.0,
            isCustom = false,
        ),
        StrategyEntity(
            name = "3x Sniper Grinder",
            description = "33% chance chasing 3x payouts with +55% recovery and streak flip.",
            winChance = 33.0,
            isRollOver = true,
            baseBetPercent = 0.25,
            onWinReset = true,
            onWinIncreasePercent = 0.0,
            onLossReset = false,
            onLossIncreasePercent = 55.0,
            switchOnLossStreak = 3,
            stopOnProfit = 12.0,
            stopOnLoss = 30.0,
            isCustom = false,
        ),
    )

    val defaultScripts = listOf(
        SavedScriptEntity(
            name = "Martingale 2x",
            code = """
                -- Classic Martingale 2x
                chance = 49.5
                basebet = 0.01
                nextbet = basebet
                bethigh = true
                targetprofit = 5.0

                function dobet()
                  if win then
                    nextbet = basebet
                  else
                    nextbet = previousbet * 2
                  end
                  if profit >= targetprofit then
                    print("Target reached: " .. profit)
                    stop()
                  end
                end
            """.trimIndent(),
        ),
        SavedScriptEntity(
            name = "Streak Switcher",
            code = """
                -- Flips High/Low after 2 losses
                chance = 49.5
                basebet = 0.01
                nextbet = basebet
                bethigh = true

                function dobet()
                  if win then
                    nextbet = basebet
                  else
                    nextbet = previousbet * 2.05
                    if currentstreak <= -2 then
                      bethigh = not bethigh
                      print("Switched side on streak " .. currentstreak)
                    end
                  end
                  if bets >= 100 then
                    stop()
                  end
                end
            """.trimIndent(),
        ),
        SavedScriptEntity(
            name = "D'Alembert Safe",
            code = """
                -- Linear D'Alembert progression
                chance = 49.5
                basebet = 0.05
                nextbet = basebet
                bethigh = true

                function dobet()
                  if win then
                    nextbet = math.max(basebet, previousbet - basebet)
                  else
                    nextbet = previousbet + basebet
                  end
                  if profit >= 2.0 then
                    print("Profit target hit!")
                    stop()
                  end
                end
            """.trimIndent(),
        ),
        SavedScriptEntity(
            name = "Paroli 3-Win Ride",
            code = """
                -- Doubles up to 3 wins then resets
                chance = 49.5
                basebet = 0.02
                nextbet = basebet
                bethigh = true

                function dobet()
                  if win then
                    if currentstreak >= 3 then
                      nextbet = basebet
                      print("3-win cycle banked!")
                    else
                      nextbet = previousbet * 2
                    end
                  else
                    nextbet = basebet
                  end
                end
            """.trimIndent(),
        ),
        SavedScriptEntity(
            name = "Seed Rotator 3x",
            code = """
                -- 3x payout with seed rotation every 25 bets
                chance = 33.0
                basebet = 0.01
                nextbet = basebet
                bethigh = true

                function dobet()
                  if win then
                    nextbet = basebet
                  else
                    nextbet = previousbet * 1.52
                  end
                  if bets % 25 == 0 then
                    resetseed()
                  end
                end
            """.trimIndent(),
        ),
    )
}
