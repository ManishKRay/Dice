package com.example

import com.example.data.AppSettings
import com.example.data.BettingSystemType
import com.example.data.BotSpeedConfig
import com.example.data.ExchangeRateRepository
import com.example.data.Formatters
import com.example.data.ResetSeedRules
import com.example.data.SiteApiRepository
import com.example.data.StrategyEntity
import com.example.data.SupportedCoin
import com.example.data.DiceTab
import com.example.data.ZigZagRules
import com.example.engine.AutomationRuleCounters
import com.example.engine.AutomationRuleEvaluator
import com.example.engine.BetConditionTarget
import com.example.engine.BetConditionTrigger
import com.example.engine.BigMultiplierTracker
import com.example.engine.ConditionExecutionRuntime
import com.example.engine.ConditionMode
import com.example.engine.DiceScriptEngine
import com.example.engine.MiniAiVerdict
import com.example.engine.OfflineMiniAiAgent
import com.example.engine.PlayBlockStatus
import com.example.engine.ProfitConditionComparator
import com.example.engine.ProfitConditionMetric
import com.example.engine.ProvablyFairEngine
import com.example.engine.SafetyGuardEngine
import com.example.engine.ScriptExecutionState
import com.example.engine.StrategyConditionAction
import com.example.engine.StrategyConditionBlock
import com.example.engine.StrategyConditionEngine
import com.example.service.BackgroundRunCoordinator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun provablyFairRoll_isDeterministicAndInBounds() {
        val r1 = ProvablyFairEngine.computeRoll("server_seed_abc", "client_seed_123", 1L)
        val r2 = ProvablyFairEngine.computeRoll("server_seed_abc", "client_seed_123", 1L)
        assertEquals(r1.roll, r2.roll, 0.0001)
        assertEquals(r1.hmacHex, r2.hmacHex)
        assertTrue(r1.roll in 0.0..100.0)
    }

    @Test
    fun diceMath_houseEdgesRoundTripCleanly() {
        assertEquals(2.0, ProvablyFairEngine.multiplierFromChance(49.5, 1.0), 0.0001)
        assertEquals(2.004, ProvablyFairEngine.multiplierFromChance(49.5, 0.8), 0.0005)
        assertEquals(1.9798, ProvablyFairEngine.multiplierFromChance(49.5, 2.0), 0.0005)

        val targetOver = ProvablyFairEngine.targetFromChance(49.5, isRollOver = true)
        assertEquals(50.5, targetOver, 0.01)
        assertTrue(ProvablyFairEngine.isWinningRoll(71.93, targetOver, isRollOver = true))
        assertFalse(ProvablyFairEngine.isWinningRoll(20.32, targetOver, isRollOver = true))
    }

    @Test
    fun stressTest10000_handlesNormalAndExtremeInputsWithoutCrashing() {
        val normal = ProvablyFairEngine.runStressTest(
            rolls = 10_000,
            startingBalance = 100.0,
            baseBet = 0.001,
            winChance = 49.5,
            isRollOver = true,
            houseEdgePercent = 1.0,
            onLossIncreasePercent = 100.0,
            maxProgressionLosses = 6,
        )
        assertTrue(normal.totalRolls in 1..10_000)
        assertEquals(normal.totalRolls, normal.wins + normal.losses)
        assertFalse(normal.finalBalance.isNaN())
        assertFalse(normal.maxDrawdown.isNaN())

        // Extreme edge cases: 0 balance, negative bet, out-of-range chance, extreme house edge
        val extreme = ProvablyFairEngine.runStressTest(
            rolls = 500,
            startingBalance = 0.0,
            baseBet = -5.0,
            winChance = 0.0,
            isRollOver = false,
            houseEdgePercent = 50.0,
        )
        assertFalse(extreme.finalBalance.isNaN())
        assertFalse(extreme.netProfit.isInfinite())
    }

    @Test
    fun automationRules_all7ResetSeedAnd5ZigZagRulesTriggerAndResetCounters() {
        // 1. Reset after every 3 bets
        var counters = AutomationRuleCounters()
        val resetAfterBets = ResetSeedRules(afterBetsEnabled = true, afterBetsCount = 3)
        repeat(2) {
            val out = AutomationRuleEvaluator.evaluateAfterBet(true, 1.0, it + 1, 0, counters, resetAfterBets, ZigZagRules())
            assertFalse(out.shouldResetSeed)
            counters = out.updatedCounters
        }
        val third = AutomationRuleEvaluator.evaluateAfterBet(true, 1.0, 3, 0, counters, resetAfterBets, ZigZagRules())
        assertTrue(third.shouldResetSeed)
        assertEquals(0, third.updatedCounters.betsSinceReset)

        // 2. Reset after wins in a row
        val resetWinStreak = ResetSeedRules(afterWinsInRowEnabled = true, afterWinsInRowCount = 4)
        val outWinRow = AutomationRuleEvaluator.evaluateAfterBet(true, 1.0, 4, 0, AutomationRuleCounters(), resetWinStreak, ZigZagRules())
        assertTrue(outWinRow.shouldResetSeed)

        // 3. Reset after profit & loss thresholds
        val resetProfit = ResetSeedRules(afterProfitEnabled = true, afterProfitAmount = 5.0)
        val outProfit = AutomationRuleEvaluator.evaluateAfterBet(true, 5.5, 1, 0, AutomationRuleCounters(), resetProfit, ZigZagRules())
        assertTrue(outProfit.shouldResetSeed)
        assertEquals(0.0, outProfit.updatedCounters.profitSinceReset, 0.0001)

        val resetLoss = ResetSeedRules(afterLossEnabled = true, afterLossAmount = 3.0)
        val outLoss = AutomationRuleEvaluator.evaluateAfterBet(false, -3.5, 0, 1, AutomationRuleCounters(), resetLoss, ZigZagRules())
        assertTrue(outLoss.shouldResetSeed)
        assertEquals(0.0, outLoss.updatedCounters.lossSinceReset, 0.0001)

        // 4. ZigZag after losses in a row & after every N wins
        val zigLossRow = ZigZagRules(afterLossesInRowEnabled = true, afterLossesInRowCount = 2)
        val outZig = AutomationRuleEvaluator.evaluateAfterBet(false, -1.0, 0, 2, AutomationRuleCounters(), ResetSeedRules(), zigLossRow)
        assertTrue(outZig.shouldFlipHighLow)

        val zigWins = ZigZagRules(afterWinsEnabled = true, afterWinsCount = 2)
        val z1 = AutomationRuleEvaluator.evaluateAfterBet(true, 1.0, 1, 0, AutomationRuleCounters(), ResetSeedRules(), zigWins)
        assertFalse(z1.shouldFlipHighLow)
        val z2 = AutomationRuleEvaluator.evaluateAfterBet(true, 1.0, 2, 0, z1.updatedCounters, ResetSeedRules(), zigWins)
        assertTrue(z2.shouldFlipHighLow)
        assertEquals(0, z2.updatedCounters.winsSinceFlip)
    }

    @Test
    fun botSpeedAndTrailingStop_enforceSafeBounds() {
        assertEquals(500L, AutomationRuleEvaluator.computeDelayMs(BotSpeedConfig(enabled = true, betsPerSecond = 2.0), 350L))
        assertEquals(10_000L, AutomationRuleEvaluator.computeDelayMs(BotSpeedConfig(enabled = true, betsPerSecond = 0.0), 350L))
        assertEquals(20L, AutomationRuleEvaluator.computeDelayMs(BotSpeedConfig(enabled = true, betsPerSecond = 9999.0), 350L))
        assertEquals(600L, AutomationRuleEvaluator.computeDelayMs(BotSpeedConfig(enabled = false, betsPerSecond = 2.0), 600L))

        assertTrue(AutomationRuleEvaluator.isTrailingStopTriggered(enabled = true, pullbackPercent = 25, peakProfit = 10.0, currentProfit = 7.4))
        assertFalse(AutomationRuleEvaluator.isTrailingStopTriggered(enabled = true, pullbackPercent = 25, peakProfit = 10.0, currentProfit = 8.0))
        assertFalse(AutomationRuleEvaluator.isTrailingStopTriggered(enabled = true, pullbackPercent = 25, peakProfit = 0.0, currentProfit = -5.0))
    }

    @Test
    fun configJsonBackup_roundTripsAndRejectsCorruptJsonSafely() {
        val json = AutomationRuleEvaluator.exportConfigToJson(
            settings = AppSettings(siteDomain = "https://stake.bet", houseEdgePercent = 0.8, cooldownHours = 12),
            resetRules = ResetSeedRules(afterBetsEnabled = true, afterBetsCount = 50),
            zigZagRules = ZigZagRules(afterLossesInRowEnabled = true, afterLossesInRowCount = 3),
            botSpeed = BotSpeedConfig(enabled = true, betsPerSecond = 2.5),
        )
        val parsed = AutomationRuleEvaluator.parseConfigJson(json)
        assertNotNull(parsed)
        assertEquals("https://stake.bet", parsed!!["siteDomain"])
        assertEquals(0.8, parsed["houseEdgePercent"]?.toDoubleOrNull() ?: 0.0, 0.001)

        assertNull(AutomationRuleEvaluator.parseConfigJson(""))
        assertNull(AutomationRuleEvaluator.parseConfigJson("{not valid json"))
        assertNull(AutomationRuleEvaluator.parseConfigJson("{}"))
    }

    @Test
    fun scriptEngine_executesMartingaleAndSurvivesFuzzInputsWithoutCrashing() {
        val script = """
            chance = 49.5
            basebet = 0.01
            nextbet = basebet
            function dobet()
              if win then
                nextbet = basebet
              else
                nextbet = previousbet * 2
              end
              if bets >= 5 then
                stop()
              end
            end
        """.trimIndent()
        val state = ScriptExecutionState(balance = 100.0)
        DiceScriptEngine.initialize(script, state)
        assertEquals(0.01, state.nextbet, 0.00001)

        state.previousbet = 0.01
        state.win = false
        state.bets = 1
        DiceScriptEngine.stepDoBet(script, state)
        assertEquals(0.02, state.nextbet, 0.00001)

        state.previousbet = 0.02
        state.win = true
        state.bets = 5
        DiceScriptEngine.stepDoBet(script, state)
        assertEquals(0.01, state.nextbet, 0.00001)
        assertTrue(state.shouldStop)

        // Fuzz crash tests: empty, division by zero, unclosed blocks, garbage tokens
        val fuzzScripts = listOf(
            "",
            "chance = 1 / 0\nbasebet = 0 / 0",
            "function dobet()\nif win then\nif true then\nnextbet = previousbet / 0",
            "!!!@@@###$$$%%%^^^&&&***()",
            "nextbet = 999999999999999999999999999999999999999999999",
        )
        fuzzScripts.forEach { bad ->
            val s = ScriptExecutionState(balance = 50.0)
            try {
                DiceScriptEngine.initialize(bad, s)
                DiceScriptEngine.stepDoBet(bad, s)
            } catch (_: Exception) {
                // Controlled exception is acceptable, never an unhandled Error/StackOverflow
            }
            assertFalse(s.nextbet.isNaN())
            assertFalse(s.chance.isNaN())
        }
    }

    @Test
    fun formattersAndSiteUrl_handleNaNInfinityAndMalformedUrlsSafely() {
        assertEquals("0.00000000", Formatters.crypto8(Double.NaN))
        assertEquals("0.00000000", Formatters.crypto8(Double.POSITIVE_INFINITY))
        assertEquals("$0.00", Formatters.usd(Double.NEGATIVE_INFINITY))
        assertEquals("₹0.00", Formatters.inr(Double.NaN))

        val repo = SiteApiRepository()
        assertEquals("https://stake.ac", repo.normalizeHttpsUrl("stake.ac"))
        assertEquals("https://stake.bet", repo.normalizeHttpsUrl("http://stake.bet/"))
        assertNull(repo.normalizeHttpsUrl("   "))
        assertNull(repo.normalizeHttpsUrl("localhost"))
    }

    @Test
    fun safetyGuard_nightBanPinAndCooldownWorkAccurately() {
        assertTrue(SafetyGuardEngine.isInsideNightBanWindow(23, 30, 22, 0, 6, 0))
        assertTrue(SafetyGuardEngine.isInsideNightBanWindow(2, 15, 22, 0, 6, 0))
        assertFalse(SafetyGuardEngine.isInsideNightBanWindow(14, 0, 22, 0, 6, 0))
        assertFalse(SafetyGuardEngine.isInsideNightBanWindow(6, 0, 22, 0, 6, 0))

        val hash = SafetyGuardEngine.hashPin("2468")
        assertTrue(SafetyGuardEngine.verifyPin("2468", hash))
        assertFalse(SafetyGuardEngine.verifyPin("1234", hash))

        val now = 1_700_000_000_000L
        val sixHoursLater = now + 6 * 3600_000L
        val status = SafetyGuardEngine.evaluatePlayBlock(
            nowEpochMs = now,
            cooldownUntilEpochMs = sixHoursLater,
            cooldownReason = "Target profit achieved",
            nightBanEnabled = false,
            nightStartHour = 22,
            nightStartMinute = 0,
            nightEndHour = 6,
            nightEndMinute = 0,
        )
        assertTrue(status.isBlocked)
        assertEquals("06h 00m 00s", status.remainingText)
    }

    @Test
    fun siteApiParser_distinguishesValidUserNullUserAndCloudflare403() {
        val repo = SiteApiRepository()

        val valid = repo.parseSiteResponse(
            normalizedDomain = "https://stake.ac",
            hostName = "stake.ac",
            httpCode = 200,
            cfMitigatedHeader = null,
            body = """{"data":{"user":{"id":"u123","name":"ManishTest","activeClientSeed":{"seed":"my_stake_seed_99"},"activeServerSeed":{"seedHash":"abc123def456","nonce":42},"balances":[{"available":{"amount":2540.75,"currency":"inr"},"vault":{"amount":500.0,"currency":"inr"}},{"available":{"amount":1.5e-5,"currency":"btc"},"vault":{"amount":0,"currency":"btc"}},{"available":{"currency":"usdt","amount":12.345},"vault":{"currency":"usdt","amount":1.5}}]}}}""",
        )
        assertTrue(valid.isConnected)
        assertEquals("ManishTest", valid.username)
        assertEquals("my_stake_seed_99", valid.activeClientSeed)
        assertEquals("abc123def456", valid.activeServerSeedHash)
        assertEquals(42L, valid.activeNonce)
        assertEquals(2540.75, valid.balances[SupportedCoin.INR] ?: 0.0, 0.0001)
        assertEquals(500.0, valid.vaultBalances[SupportedCoin.INR] ?: 0.0, 0.0001)
        assertEquals(0.000015, valid.balances[SupportedCoin.BTC] ?: 0.0, 0.0000001)
        assertEquals(12.345, valid.balances[SupportedCoin.USDT] ?: 0.0, 0.0001)
        assertEquals(1.5, valid.vaultBalances[SupportedCoin.USDT] ?: 0.0, 0.0001)
        assertEquals(0.0, AppSettings().balance, 0.0001)
        val inrRate = ExchangeRateRepository().defaultRates()[SupportedCoin.INR]!!
        assertEquals(1.0, inrRate.inr, 0.0001)
        assertTrue(inrRate.usd > 0.0)

        // Verify live Stake diceRoll response parsing (result, payout, nonce, updated INR balance)
        val betWin = repo.parseDiceBetResponse(
            betAmount = 10.0,
            httpCode = 200,
            cfMitigatedHeader = null,
            body = """{"data":{"diceRoll":{"id":"bet_777","amount":10.0,"payout":20.0,"payoutMultiplier":2.0,"currency":"inr","nonce":43,"user":{"balances":[{"available":{"amount":2550.75,"currency":"inr"}}]},"state":{"result":78.42,"target":50.5,"condition":"above"}}}}""",
        )
        assertTrue(betWin.success)
        assertTrue(betWin.isWin)
        assertEquals(78.42, betWin.rolledNumber, 0.001)
        assertEquals(10.0, betWin.profit, 0.001)
        assertEquals(43L, betWin.nonce)
        assertEquals(2550.75, betWin.updatedBalances[SupportedCoin.INR] ?: 0.0, 0.001)

        val betErr = repo.parseDiceBetResponse(
            betAmount = 10.0,
            httpCode = 200,
            cfMitigatedHeader = null,
            body = """{"errors":[{"message":"Insufficient balance"}]}""",
        )
        assertFalse(betErr.success)
        assertEquals("Insufficient balance", betErr.errorMessage)

        val invalidToken = repo.parseSiteResponse(
            normalizedDomain = "https://stake.ac",
            hostName = "stake.ac",
            httpCode = 200,
            cfMitigatedHeader = null,
            body = """{"data":{"user":null}}""",
        )
        assertFalse(invalidToken.isConnected)
        assertTrue(invalidToken.message.contains("rejected", ignoreCase = true))

        val cfBlocked = repo.parseSiteResponse(
            normalizedDomain = "https://stake.ac",
            hostName = "stake.ac",
            httpCode = 403,
            cfMitigatedHeader = "challenge",
            body = "<!DOCTYPE html><html><title>Just a moment...</title></html>",
        )
        assertFalse(cfBlocked.isConnected)
        assertTrue(cfBlocked.message.contains("Cloudflare", ignoreCase = true))
    }

    @Test
    fun strategyEntityAndBackgroundCoordinator_workReliably() = runBlocking {
        val custom = StrategyEntity(
            name = "Safe Fibonacci",
            description = "Custom builder test",
            winChance = 49.5,
            isRollOver = true,
            baseBetPercent = 0.25,
            onWinReset = true,
            onWinIncreasePercent = 0.0,
            onLossReset = false,
            onLossIncreasePercent = 60.0,
            switchOnLossStreak = 3,
            stopOnProfit = 15.0,
            stopOnLoss = 20.0,
            isCustom = true,
            bettingSystem = BettingSystemType.FIBONACCI.name,
            maxBetCap = 5.0,
            resetSeedEveryBets = 100,
            maxConsecutiveLossesStop = 8,
            targetBetsCount = 500,
            betsPerSecond = 4f,
        )
        assertEquals(BettingSystemType.FIBONACCI.name, custom.bettingSystem)
        assertEquals(5.0, custom.maxBetCap, 0.0001)
        assertEquals(100, custom.resetSeedEveryBets)
        assertEquals(8, custom.maxConsecutiveLossesStop)
        assertEquals(500, custom.targetBetsCount)

        var receivedReason: String? = null
        val job = launch {
            receivedReason = BackgroundRunCoordinator.stopRequests.first()
        }
        kotlinx.coroutines.yield()
        BackgroundRunCoordinator.requestStop("Unit test notification stop")
        job.join()
        assertEquals("Unit test notification stop", receivedReason)
    }

    @Test
    fun bigMultiplierTracker_tracksUnderOverDroughtsFrom5xTo9900xAndOutputsTopSuggestion() {
        val parsed = BigMultiplierTracker.parseMultiplierList("2, 5, 10x, 50, 9900, 15000")
        assertEquals(listOf(5.0, 10.0, 50.0, 9900.0), parsed)

        // Default ladder tracks all 37 big multipliers across 5x to 9900x
        val allBigState = BigMultiplierTracker.createInitial()
        assertTrue(allBigState.trackedMultipliers.size >= 30)
        assertEquals(5.0, allBigState.trackedMultipliers.first(), 0.001)
        assertEquals(9900.0, allBigState.trackedMultipliers.last(), 0.001)
        assertTrue(allBigState.trackedMultipliers.containsAll(listOf(5.0, 10.0, 25.0, 50.0, 100.0, 250.0, 500.0, 1000.0, 3300.0, 9900.0)))

        var state = BigMultiplierTracker.createInitial(listOf(5.0, 100.0, 9900.0), houseEdgePercent = 1.0)
        // Roll 15 mid-range numbers (50.00): misses both Under and Over for 5x, 100x, 9900x
        repeat(15) {
            state = BigMultiplierTracker.recordRoll(state, rolledNumber = 50.0, houseEdgePercent = 1.0)
        }
        assertEquals(15, state.totalObservedRolls)
        // 5x expected gap is ~5.05 so ratio ~2.97 is highest overdue!
        val top = state.topSuggestion
        assertNotNull(top)
        assertEquals(5.0, top!!.multiplier, 0.01)
        assertEquals(15, top.underDrought)
        assertEquals(15, top.overDrought)
        assertEquals(5.0, state.rankedItems.first().multiplier, 0.01)

        // Now hit 5x Under (roll = 10.0 < ~19.80), so 5x Under resets to 0 while 5x Over becomes 16!
        state = BigMultiplierTracker.recordRoll(state, rolledNumber = 10.0, houseEdgePercent = 1.0)
        val item5x = state.items.first { it.multiplier == 5.0 }
        assertEquals(0, item5x.underDrought)
        assertEquals(16, item5x.overDrought)
        assertTrue(item5x.bestIsOver)
    }

    @Test
    fun offlineMiniAiAgent_enforcesLayer1HardGuardrailsAtZeroMs() {
        val unblocked = PlayBlockStatus(isBlocked = false)

        // 1. -10% session loss hard stop always triggers first
        val lossStop = OfflineMiniAiAgent.evaluate(
            balance = 90.0,
            referenceBalance = 100.0,
            sessionProfit = -10.5,
            peakSessionProfit = 0.0,
            currentBet = 1.0,
            winChance = 49.5,
            wins = 2,
            losses = 12,
            currentLossStreak = 4,
            lossStreakSuggestThreshold = 6,
            playBlockStatus = unblocked,
            coinSymbol = "USDT",
        )
        assertEquals(MiniAiVerdict.HARD_STOP, lossStop.verdict)
        assertTrue(lossStop.guardrailTriggered)
        assertTrue(lossStop.headline.contains("-10%"))

        // 2. +3% profit target triggers STOP_PROFIT
        val profitStop = OfflineMiniAiAgent.evaluate(
            balance = 103.5,
            referenceBalance = 100.0,
            sessionProfit = 3.5,
            peakSessionProfit = 3.5,
            currentBet = 1.0,
            winChance = 49.5,
            wins = 10,
            losses = 5,
            currentLossStreak = 0,
            lossStreakSuggestThreshold = 6,
            playBlockStatus = unblocked,
            coinSymbol = "USDT",
        )
        assertEquals(MiniAiVerdict.STOP_PROFIT, profitStop.verdict)
        assertTrue(profitStop.guardrailTriggered)

        // 3. Editable loss streak suggestion (e.g. custom 4 losses) triggers Layer 1 caution
        val streakWarn = OfflineMiniAiAgent.evaluate(
            balance = 98.0,
            referenceBalance = 100.0,
            sessionProfit = -2.0,
            peakSessionProfit = 0.0,
            currentBet = 0.5,
            winChance = 49.5,
            wins = 5,
            losses = 9,
            currentLossStreak = 4,
            lossStreakSuggestThreshold = 4,
            playBlockStatus = unblocked,
            coinSymbol = "USDT",
        )
        assertEquals(MiniAiVerdict.CAUTION, streakWarn.verdict)
        assertTrue(streakWarn.guardrailTriggered)
        assertTrue(streakWarn.headline.contains("4 Losses"))

        // 4. Active Cooldown / Night Ban lock overrides everything
        val lockStop = OfflineMiniAiAgent.evaluate(
            balance = 100.0,
            referenceBalance = 100.0,
            sessionProfit = 0.0,
            peakSessionProfit = 0.0,
            currentBet = 0.5,
            winChance = 49.5,
            wins = 0,
            losses = 0,
            currentLossStreak = 0,
            lossStreakSuggestThreshold = 6,
            playBlockStatus = PlayBlockStatus(isBlocked = true, title = "Cooldown Active", reason = "Break", remainingText = "00h 15m 00s"),
            coinSymbol = "USDT",
        )
        assertEquals(MiniAiVerdict.HARD_STOP, lockStop.verdict)
        assertTrue(lockStop.guardrailTriggered)
    }

    @Test
    fun strategyConditionEngine_serializesAndExecutesTopDownOrder() {
        val blocks = listOf(
            StrategyConditionBlock(
                id = 1L,
                mode = ConditionMode.BET,
                betTrigger = BetConditionTrigger.EVERY_STREAK_OF,
                betCountValue = 2,
                betTarget = BetConditionTarget.LOSSES,
                action = StrategyConditionAction.INCREASE_BET_AMOUNT,
                actionValue = 100.0,
            ),
            StrategyConditionBlock(
                id = 2L,
                mode = ConditionMode.BET,
                betTrigger = BetConditionTrigger.FIRST_STREAK_OF,
                betCountValue = 2,
                betTarget = BetConditionTarget.LOSSES,
                action = StrategyConditionAction.SWITCH_OVER_UNDER,
                actionValue = 0.0,
            ),
            StrategyConditionBlock(
                id = 3L,
                mode = ConditionMode.PROFIT,
                profitMetric = ProfitConditionMetric.PROFIT,
                profitComparator = ProfitConditionComparator.GREATER_OR_EQUAL,
                profitThresholdValue = 5.0,
                action = StrategyConditionAction.STOP_AUTOBET,
                actionValue = 0.0,
            ),
        )

        val serialized = StrategyConditionEngine.serialize(blocks)
        val deserialized = StrategyConditionEngine.deserialize(serialized)
        assertEquals(3, deserialized.size)
        assertEquals(StrategyConditionAction.SWITCH_OVER_UNDER, deserialized[1].action)
        assertEquals(ConditionMode.PROFIT, deserialized[2].mode)

        val rt = ConditionExecutionRuntime(
            baseBet = 1.0,
            baseWinChance = 49.5,
            currentBet = 1.0,
            currentWinChance = 49.5,
            isRollOver = true,
            balance = 100.0,
        )
        // Loss 1: streak=1 (no condition triggers)
        StrategyConditionEngine.evaluateTopDown(deserialized, rt, lastBetWasWin = false, betProfit = -1.0, balanceAfter = 99.0)
        assertEquals(1.0, rt.currentBet, 0.0001)
        assertTrue(rt.isRollOver)

        // Loss 2: streak=2 -> C1 doubles bet to 2.0, C2 flips to Under
        StrategyConditionEngine.evaluateTopDown(deserialized, rt, lastBetWasWin = false, betProfit = -1.0, balanceAfter = 98.0)
        assertEquals(2.0, rt.currentBet, 0.0001)
        assertFalse(rt.isRollOver)

        // Win with +8.0 profit -> net runProfit = +6.0 >= 5.0 -> C3 triggers STOP_AUTOBET
        StrategyConditionEngine.evaluateTopDown(deserialized, rt, lastBetWasWin = true, betProfit = 8.0, balanceAfter = 106.0)
        assertTrue(rt.shouldStop)
    }

    @Test
    fun settings_cooldownMinutesAndAllTabHidingWorkCorrectly() {
        val s1 = AppSettings(cooldownHours = 1, cooldownMinutes = 30)
        assertEquals(90, s1.totalCooldownMinutes)
        assertEquals("1h 30m", s1.cooldownDurationLabel)

        val s2 = AppSettings(cooldownHours = 0, cooldownMinutes = 15)
        assertEquals(15, s2.totalCooldownMinutes)
        assertEquals("15m", s2.cooldownDurationLabel)

        val sTabs = AppSettings(hiddenTabs = setOf(DiceTab.SCRIPT.id, DiceTab.VERIFY.id, DiceTab.BOT.id))
        assertTrue(sTabs.isTabHidden(DiceTab.SCRIPT))
        assertTrue(sTabs.isTabHidden(DiceTab.VERIFY))
        assertTrue(sTabs.isTabHidden(DiceTab.BOT))
        assertFalse(sTabs.isTabHidden(DiceTab.MANUAL))
    }

    @Test
    fun strategyShareCodec_roundTripsAndExtractsFromDiscordAndTelegram() {
        val blocks = listOf(
            StrategyConditionBlock(
                id = 1L,
                mode = ConditionMode.BET,
                betTrigger = BetConditionTrigger.EVERY_STREAK_OF,
                betCountValue = 2,
                betTarget = BetConditionTarget.LOSSES,
                action = StrategyConditionAction.INCREASE_BET_AMOUNT,
                actionValue = 75.0,
            ),
            StrategyConditionBlock(
                id = 2L,
                mode = ConditionMode.PROFIT,
                profitMetric = ProfitConditionMetric.PROFIT,
                profitComparator = ProfitConditionComparator.GREATER_OR_EQUAL,
                profitThresholdValue = 5.0,
                action = StrategyConditionAction.STOP_AUTOBET,
            ),
        )
        val original = StrategyEntity(
            id = 42L,
            name = "Discord Sniper 10x",
            description = "Tracks 10x with 2-loss ramp and +5 stop",
            winChance = 9.9,
            isRollOver = true,
            baseBetPercent = 0.5,
            onWinReset = true,
            onWinIncreasePercent = 0.0,
            onLossReset = false,
            onLossIncreasePercent = 75.0,
            switchOnLossStreak = 4,
            stopOnProfit = 5.0,
            stopOnLoss = 10.0,
            isCustom = true,
            bettingSystem = BettingSystemType.DALEMBERT.name,
            maxBetCap = 2.5,
            resetSeedEveryBets = 250,
            maxConsecutiveLossesStop = 12,
            targetBetsCount = 1000,
            betsPerSecond = 6f,
            conditionsJson = StrategyConditionEngine.serialize(blocks),
        )

        val code = com.example.engine.StrategyShareCodec.encode(original)
        assertTrue(code.startsWith(com.example.engine.StrategyShareCodec.PREFIX))

        // Extract directly from a formatted Discord Markdown message
        val discordMsg = com.example.engine.StrategyShareCodec.buildDiscordMessage(original, 1.0, "USDT")
        assertTrue(discordMsg.contains("```"))
        val fromDiscord = com.example.engine.StrategyShareCodec.decode(discordMsg).getOrThrow()
        assertEquals(0L, fromDiscord.id)
        assertTrue(fromDiscord.isCustom)
        assertEquals("Discord Sniper 10x", fromDiscord.name)
        assertEquals(9.9, fromDiscord.winChance, 0.001)
        assertEquals(BettingSystemType.DALEMBERT.name, fromDiscord.bettingSystem)
        assertEquals(2, StrategyConditionEngine.deserialize(fromDiscord.conditionsJson).size)

        // Extract directly from a formatted Telegram message
        val tgMsg = com.example.engine.StrategyShareCodec.buildTelegramMessage(original, 1.0, "USDT")
        val fromTelegram = com.example.engine.StrategyShareCodec.decode(tgMsg).getOrThrow()
        assertEquals(original.name, fromTelegram.name)
        assertEquals(original.resetSeedEveryBets, fromTelegram.resetSeedEveryBets)

        // Corrupted or blank inputs fail gracefully
        assertTrue(com.example.engine.StrategyShareCodec.decode("hello world").isFailure)
        assertTrue(com.example.engine.StrategyShareCodec.decode("DICEBOT1:not_valid_deflate_payload").isFailure)
    }

    @Test
    fun persistedPlayStateCodec_roundTripsBetAdvancedAndStopLimits() {
        val original = com.example.viewmodel.DiceBotUiState(
            selectedTab = com.example.data.DiceTab.AUTO,
            manual = com.example.viewmodel.ManualBetState(
                winChance = 25.0,
                isRollOver = false,
                betAmountText = "0.12500000",
                betPercentText = "2.5",
                targetProfitText = "15.00000000",
                showGraph = false,
            ),
            auto = com.example.viewmodel.AutoBetState(
                winChance = 33.0,
                isRollOver = false,
                betAmountText = "0.05000000",
                betPercentText = "1.2",
                targetProfitText = "8.50000000",
                numberOfBetsText = "250",
                advancedEnabled = false,
                onWinReset = false,
                onWinIncreaseText = "15",
                onLossReset = false,
                onLossIncreaseText = "65",
                stopOnProfitText = "12.50000000",
                stopOnLossText = "30.00000000",
                isRunning = true,
                betsPlacedInRun = 19,
                showGraph = true,
                activeStrategyName = "Saved Auto Strat",
            ),
            bot = com.example.viewmodel.BotControlState(
                activeStrategyName = "Custom Bot",
                winChance = 10.0,
                isRollOver = true,
                baseBetText = "0.00200000",
                stopOnProfitText = "4.00000000",
                stopOnLossText = "9.00000000",
                betsPerSecond = 12f,
                isRunning = true,
            ),
            resetSeedRules = com.example.data.ResetSeedRules(afterBetsEnabled = true, afterBetsCount = 50),
            botSpeedConfig = com.example.data.BotSpeedConfig(enabled = true, betsPerSecond = 3.5),
            zigZagRules = com.example.data.ZigZagRules(afterLossesInRowEnabled = true, afterLossesInRowCount = 4),
        )

        val encoded = com.example.data.PersistedPlayStateCodec.encode(
            com.example.data.PersistedPlayStateCodec.fromUiState(original),
        )
        val decoded = com.example.data.PersistedPlayStateCodec.decode(encoded)
        assertNotNull(decoded)

        val restored = com.example.data.PersistedPlayStateCodec.applyToUiState(
            com.example.viewmodel.DiceBotUiState(),
            decoded!!,
        )

        assertEquals(com.example.data.DiceTab.AUTO, restored.selectedTab)
        assertEquals("0.12500000", restored.manual.betAmountText)
        assertEquals("15.00000000", restored.manual.targetProfitText)
        assertEquals(false, restored.manual.isRollOver)
        assertEquals("0.05000000", restored.auto.betAmountText)
        assertEquals(false, restored.auto.advancedEnabled)
        assertEquals("12.50000000", restored.auto.stopOnProfitText)
        assertEquals("30.00000000", restored.auto.stopOnLossText)
        assertEquals("250", restored.auto.numberOfBetsText)
        assertEquals("65", restored.auto.onLossIncreaseText)
        assertEquals("Saved Auto Strat", restored.auto.activeStrategyName)
        assertEquals("0.00200000", restored.bot.baseBetText)
        assertEquals("4.00000000", restored.bot.stopOnProfitText)
        assertEquals("9.00000000", restored.bot.stopOnLossText)
        assertEquals(50, restored.resetSeedRules.afterBetsCount)
        assertTrue(restored.botSpeedConfig.enabled)
        assertEquals(4, restored.zigZagRules.afterLossesInRowCount)
        // Transient running flags must always restore safely as stopped
        assertFalse(restored.auto.isRunning)
        assertFalse(restored.bot.isRunning)
        assertEquals(0, restored.auto.betsPlacedInRun)
    }

    @Test
    fun customSuggestionRuleCodec_roundTripsAndHandlesEdgeValuesWithoutCrashing() {
        val rules = listOf(
            com.example.data.CustomSuggestionRule(
                id = "rule_1",
                enabled = true,
                triggerTypeId = com.example.data.SuggestionTriggerType.BALANCE_BELOW_PERCENT.id,
                threshold = 75.5,
                message = "Take a \"breath\", save asset\nnow!",
                notifyEnabled = true,
                vibrateEnabled = true,
                playSoundEnabled = false,
                pauseBotOnTrigger = true,
            ),
            com.example.data.CustomSuggestionRule(
                id = "rule_nan",
                enabled = true,
                triggerTypeId = com.example.data.SuggestionTriggerType.LOSS_ABOVE_AMOUNT.id,
                threshold = Double.NaN,
                message = "",
            ),
            com.example.data.CustomSuggestionRule(
                id = "rule_inf",
                enabled = false,
                triggerTypeId = com.example.data.SuggestionTriggerType.PROFIT_ABOVE_AMOUNT.id,
                threshold = Double.POSITIVE_INFINITY,
                message = "Lock profit",
            ),
        )

        val encoded = com.example.data.CustomSuggestionRuleCodec.encode(rules)
        val decoded = com.example.data.CustomSuggestionRuleCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(3, decoded!!.size)
        assertEquals("rule_1", decoded[0].id)
        assertEquals(75.5, decoded[0].threshold, 0.0001)
        assertEquals("Take a \"breath\", save asset\nnow!", decoded[0].message)
        assertTrue(decoded[0].pauseBotOnTrigger)
        assertFalse(decoded[0].playSoundEnabled)
        // NaN and Infinity thresholds safely recover to trigger default thresholds
        assertTrue(decoded[1].threshold.isFinite() && decoded[1].threshold > 0.0)
        assertTrue(decoded[2].threshold.isFinite() && decoded[2].threshold > 0.0)
        assertTrue(decoded[1].message.isNotBlank())

        // Evaluator verifies trigger firing cleanly
        assertTrue(
            com.example.data.CustomSuggestionEvaluator.isConditionMet(
                rule = decoded[0],
                balance = 70.0,
                referenceBalance = 100.0,
                sessionProfit = -30.0,
                sessionWagered = 50.0,
                winStreak = 0,
                lossStreak = 2,
                lastBetWasWin = false,
                lastBetMultiplier = 2.0,
                betAmount = 1.0,
            ),
        )
        assertNull(com.example.data.CustomSuggestionRuleCodec.decode("corrupt_json"))
    }

    @Test
    fun multiplierGapTracker_computesDynamicTargetsHeatMapAndOverUnderGaps() {
        val defaultState = com.example.engine.MultiplierGapTracker.createInitial(houseEdgePercent = 1.0, gapFactor = 2.5)
        assertEquals(
            listOf(10.0, 20.0, 33.0, 49.5, 99.0, 198.0, 330.0, 495.0, 990.0, 1980.0, 3300.0, 4950.0, 9900.0),
            defaultState.trackedMultipliers,
        )

        var state = com.example.engine.MultiplierGapTracker.createInitial(
            customMultipliers = listOf(7.5),
            houseEdgePercent = 1.0,
            gapFactor = 2.5,
        )

        // Verify 10x specs: 9.90%, < 9.90 / > 90.09, 1 in 10, alert 25+ misses
        val row10x = state.rows.first { it.multiplier == 10.0 }
        assertEquals(9.90, row10x.winChance, 0.01)
        assertEquals(9.90, row10x.underTarget, 0.01)
        assertEquals(90.09, row10x.overTarget, 0.01)
        assertEquals(10, row10x.expectedAvg)
        assertEquals(25, row10x.alertThreshold)

        // Verify 3300x and 9900x specs
        val row3300x = state.rows.first { it.multiplier == 3300.0 }
        assertEquals(0.03, row3300x.winChance, 0.001)
        val row9900x = state.rows.first { it.multiplier == 9900.0 }
        assertEquals(0.01, row9900x.winChance, 0.001)
        assertEquals(0.01, row9900x.underTarget, 0.001)
        assertEquals(99.98, row9900x.overTarget, 0.001)
        assertEquals(10_000, row9900x.expectedAvg)
        assertEquals(25_000, row9900x.alertThreshold)

        // Verify dynamic custom multiplier 7.5x: p = 99 / 7.5 = 13.20%
        val rowCustom = state.rows.first { it.multiplier == 7.5 }
        assertTrue(rowCustom.isCustom)
        assertEquals(13.20, rowCustom.winChance, 0.01)
        assertEquals(86.79, rowCustom.overTarget, 0.01)

        // Log 26 mid-range rolls (50.0) -> 10x becomes OVERDUE (>= 25 misses) and heat map bucket 50-60 gets 26
        repeat(26) {
            state = com.example.engine.MultiplierGapTracker.recordRoll(state, 50.0, houseEdgePercent = 1.0)
        }
        assertEquals(26, state.totalRolls)
        assertEquals(26, state.heatMap10[5].observedCount)
        assertEquals(2.6, state.heatMap10[5].expectedCount, 0.001)
        val overdue10x = state.rows.first { it.multiplier == 10.0 }
        assertEquals(26, overdue10x.overGap)
        assertEquals(26, overdue10x.underGap)
        assertEquals(com.example.engine.GapStatus.OVERDUE, overdue10x.overStatus)

        // Roll 95.50 hits 10x Over (> 90.09) -> overGap resets to 0 while underGap increments to 27
        state = com.example.engine.MultiplierGapTracker.recordRoll(state, 95.50, houseEdgePercent = 1.0)
        val afterHit10x = state.rows.first { it.multiplier == 10.0 }
        assertEquals(0, afterHit10x.overGap)
        assertEquals(27, afterHit10x.underGap)
        assertTrue(afterHit10x.hasEverPaidOver)
        assertEquals(1, afterHit10x.overHits)

        // Edit 10x -> 12x: old 10x is removed, 12x is added and immediately backfilled from loggedRolls!
        // 12x Over target = 99.99 - (99/12) = 91.74, so the final roll 95.50 hits 12x Over (overGap = 0, underGap = 27)
        val edited = com.example.engine.MultiplierGapTracker.editMultiplier(state, oldMultiplier = 10.0, newMultiplier = 12.0)
        assertTrue(edited.rows.none { it.multiplier == 10.0 })
        val row12x = edited.rows.first { it.multiplier == 12.0 }
        assertEquals(0, row12x.overGap)
        assertEquals(27, row12x.underGap)
        assertEquals(1, row12x.overHits)

        // Bulk replace multiplier list
        val replaced = com.example.engine.MultiplierGapTracker.replaceMultipliers(edited, listOf(2.5, 25.0, 250.0))
        assertEquals(listOf(2.5, 25.0, 250.0), replaced.trackedMultipliers)
        assertEquals(3, replaced.rows.size)
    }

    @Test
    fun goalTrackerEngine_computes365DayCompoundingAndPersistsAchievedDates() {
        val startDay = com.example.engine.GoalTrackerEngine.parseIsoDateToEpochDay("2026-01-01")!!
        val achievedDay2 = com.example.engine.GoalTrackerEngine.parseIsoDateToEpochDay("2026-01-03")!!
        val plan = com.example.engine.GoalPlanState(
            startingBankroll = 100.0,
            dailyTargetPercent = 3.0,
            totalDays = 365,
            startEpochDay = startDay,
            logsByDay = mapOf(
                1 to com.example.engine.GoalDayLog(day = 1, actualAchieved = 103.5, achievedEpochDay = startDay),
                2 to com.example.engine.GoalDayLog(day = 2, actualAchieved = 104.5, achievedEpochDay = achievedDay2),
            ),
        )

        val rows = com.example.engine.GoalTrackerEngine.buildSchedule(plan, todayDay = startDay + 2)
        assertEquals(365, rows.size)

        // Day 1: 100 -> +3.00 -> 103.00; achieved 103.5 >= 103.0 -> ACHIEVED on 2026-01-01
        val day1 = rows[0]
        assertEquals(100.0, day1.startingBalance, 0.001)
        assertEquals(3.0, day1.dailyTargetProfit, 0.001)
        assertEquals(103.0, day1.endingBalance, 0.001)
        assertEquals(com.example.engine.GoalDayStatus.ACHIEVED, day1.status)
        assertEquals("2026-01-01", com.example.engine.GoalTrackerEngine.formatEpochDayIso(day1.achievedEpochDay!!))

        // Day 2: 103.00 -> +3.09 -> 106.09; achieved 104.5 < 106.09 -> PARTIAL on 2026-01-03
        val day2 = rows[1]
        assertEquals(103.0, day2.startingBalance, 0.001)
        assertEquals(3.09, day2.dailyTargetProfit, 0.001)
        assertEquals(106.09, day2.endingBalance, 0.001)
        assertEquals(com.example.engine.GoalDayStatus.PARTIAL, day2.status)
        assertEquals("2026-01-03", com.example.engine.GoalTrackerEngine.formatEpochDayIso(day2.achievedEpochDay!!))

        // Day 3 is todayDay -> TODAY; Day 4 -> PENDING
        assertEquals(com.example.engine.GoalDayStatus.TODAY, rows[2].status)
        assertEquals(com.example.engine.GoalDayStatus.PENDING, rows[3].status)

        // Day 365 ending balance = 100 * 1.03^365
        assertEquals(100.0 * Math.pow(1.03, 365.0), rows.last().endingBalance, 1.0)

        // Round-trip serialization
        val encoded = com.example.engine.GoalPlanCodec.encode(plan)
        val decoded = com.example.engine.GoalPlanCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(100.0, decoded!!.startingBankroll, 0.001)
        assertEquals(3.0, decoded.dailyTargetPercent, 0.001)
        assertEquals(365, decoded.totalDays)
        assertEquals(2, decoded.logsByDay.size)
        assertEquals(achievedDay2, decoded.logsByDay[2]?.achievedEpochDay)

        // CSV & Summary Report Export verification
        val csv = com.example.engine.GoalTrackerEngine.buildCsvReport(plan, "USDT", todayDay = startDay + 2)
        val csvLines = csv.trim().lines()
        assertEquals(365 + 4, csvLines.size)
        assertTrue(csv.contains("Day,Scheduled Date,Starting Balance (USDT),Daily Target (+3%),Ending Balance (USDT),Actual Achieved (USDT),Actual Achieved Date,Variance (USDT),Status"))
        assertTrue(csv.contains("1,2026-01-01,100,3,103,103.5,2026-01-01,0.5,Achieved"))
        assertTrue(csv.contains("2,2026-01-02,103,3.09,106.09,104.5,2026-01-03,-1.59,In Progress"))

        val summary = com.example.engine.GoalTrackerEngine.buildSummaryReportText(plan, "USDT", todayDay = startDay + 2)
        assertTrue(summary.contains("365-Day Compounding Goal Report"))
        assertTrue(summary.contains("Progress: 1 / 365 days achieved"))
        assertTrue(summary.contains("Logged Days (2)"))
    }
}

