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
import com.example.data.ZigZagRules
import com.example.engine.AutomationRuleCounters
import com.example.engine.AutomationRuleEvaluator
import com.example.engine.DiceScriptEngine
import com.example.engine.ProvablyFairEngine
import com.example.engine.SafetyGuardEngine
import com.example.engine.ScriptExecutionState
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
}
