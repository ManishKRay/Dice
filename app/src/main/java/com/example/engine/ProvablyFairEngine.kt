package com.example.engine

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.round

data class VerificationResult(
    val roll: Double,
    val hmacHex: String,
    val serverSeedHash: String,
    val bytesUsedHex: String,
    val nonce: Long,
)

data class StressTestResult(
    val totalRolls: Int,
    val wins: Int,
    val losses: Int,
    val finalBalance: Double,
    val netProfit: Double,
    val maxDrawdown: Double,
    val worstLossStreak: Int,
    val bestWinStreak: Int,
    val busted: Boolean,
    val bustedAtRoll: Int?,
)

object ProvablyFairEngine {
    const val DEFAULT_HOUSE_EDGE_PERCENT = 1.0
    const val MIN_WIN_CHANCE = 0.01
    const val MAX_WIN_CHANCE = 98.0

    private val secureRandom = SecureRandom()
    private val hexChars = "0123456789abcdef".toCharArray()
    private val seedChars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789".toCharArray()

    fun generateServerSeed(lengthBytes: Int = 32): String {
        val bytes = ByteArray(lengthBytes)
        secureRandom.nextBytes(bytes)
        return bytesToHex(bytes)
    }

    fun generateClientSeed(length: Int = 16): String {
        return buildString(length) {
            repeat(length) {
                append(seedChars[secureRandom.nextInt(seedChars.size)])
            }
        }
    }

    fun sha256(input: String): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            bytesToHex(digest)
        } catch (_: Exception) {
            ""
        }
    }

    fun computeRoll(serverSeed: String, clientSeed: String, nonce: Long): VerificationResult {
        val message = "$clientSeed:$nonce:0"
        val hmacBytes = hmacSha256(serverSeed, message)
        val hmacHex = bytesToHex(hmacBytes)

        val b0 = (hmacBytes[0].toInt() and 0xFF) / 256.0
        val b1 = (hmacBytes[1].toInt() and 0xFF) / 65536.0
        val b2 = (hmacBytes[2].toInt() and 0xFF) / 16777216.0
        val b3 = (hmacBytes[3].toInt() and 0xFF) / 4294967296.0
        val fraction = b0 + b1 + b2 + b3
        val rawRoll = floor(fraction * 10001.0) / 100.0
        val clampedRoll = rawRoll.coerceIn(0.0, 100.0)

        return VerificationResult(
            roll = round2(clampedRoll),
            hmacHex = hmacHex,
            serverSeedHash = sha256(serverSeed),
            bytesUsedHex = hmacHex.take(8),
            nonce = nonce,
        )
    }

    fun multiplierFromChance(
        winChance: Double,
        houseEdgePercent: Double = DEFAULT_HOUSE_EDGE_PERCENT,
    ): Double {
        val safeChance = winChance.coerceIn(MIN_WIN_CHANCE, MAX_WIN_CHANCE)
        val numerator = (100.0 - houseEdgePercent.coerceIn(0.0, 10.0)).coerceIn(90.0, 100.0)
        return round4(numerator / safeChance)
    }

    fun chanceFromMultiplier(
        multiplier: Double,
        houseEdgePercent: Double = DEFAULT_HOUSE_EDGE_PERCENT,
    ): Double {
        val safeMult = multiplier.coerceIn(1.0102, 9900.0)
        val numerator = (100.0 - houseEdgePercent.coerceIn(0.0, 10.0)).coerceIn(90.0, 100.0)
        return round4((numerator / safeMult).coerceIn(MIN_WIN_CHANCE, MAX_WIN_CHANCE))
    }

    fun targetFromChance(winChance: Double, isRollOver: Boolean): Double {
        val safeChance = winChance.coerceIn(MIN_WIN_CHANCE, MAX_WIN_CHANCE)
        return if (isRollOver) {
            round2((100.0 - safeChance).coerceIn(2.0, 99.99))
        } else {
            round2(safeChance.coerceIn(0.01, 98.0))
        }
    }

    fun chanceFromTarget(target: Double, isRollOver: Boolean): Double {
        val safeTarget = target.coerceIn(2.0, 98.0)
        val chance = if (isRollOver) 100.0 - safeTarget else safeTarget
        return round4(chance.coerceIn(MIN_WIN_CHANCE, MAX_WIN_CHANCE))
    }

    fun isWinningRoll(roll: Double, target: Double, isRollOver: Boolean): Boolean {
        return if (isRollOver) roll > target else roll < target
    }

    fun profitOnWin(betAmount: Double, multiplier: Double): Double {
        if (betAmount <= 0.0 || multiplier <= 1.0 || betAmount.isNaN() || betAmount.isInfinite()) return 0.0
        return betAmount * (multiplier - 1.0)
    }

    /**
     * Runs a fast deterministic 10,000-roll stress test to evaluate bust risk,
     * max drawdown, and worst streak before running live strategies.
     */
    fun runStressTest(
        rolls: Int = 10_000,
        startingBalance: Double,
        baseBet: Double,
        winChance: Double,
        isRollOver: Boolean,
        houseEdgePercent: Double = DEFAULT_HOUSE_EDGE_PERCENT,
        onWinReset: Boolean = true,
        onWinIncreasePercent: Double = 0.0,
        onLossReset: Boolean = false,
        onLossIncreasePercent: Double = 100.0,
        maxProgressionLosses: Int = 0,
    ): StressTestResult {
        val safeStart = startingBalance.coerceAtLeast(0.00000001)
        val safeBase = baseBet.coerceIn(0.00000001, safeStart)
        val safeChance = winChance.coerceIn(MIN_WIN_CHANCE, MAX_WIN_CHANCE)
        val mult = multiplierFromChance(safeChance, houseEdgePercent)
        val target = targetFromChance(safeChance, isRollOver)

        val simServer = generateServerSeed(16)
        val simClient = generateClientSeed(12)

        var balance = safeStart
        var peakBalance = safeStart
        var maxDrawdown = 0.0
        var currentBet = safeBase
        var wins = 0
        var losses = 0
        var curWinStreak = 0
        var curLossStreak = 0
        var bestWin = 0
        var worstLoss = 0
        var busted = false
        var bustedAt: Int? = null
        var completed = 0

        for (i in 1..rolls.coerceIn(100, 50_000)) {
            if (balance <= 0.0 || currentBet > balance) {
                busted = true
                bustedAt = i
                break
            }
            val roll = computeRoll(simServer, simClient, i.toLong()).roll
            val win = isWinningRoll(roll, target, isRollOver)
            completed++

            if (win) {
                wins++
                curWinStreak++
                curLossStreak = 0
                bestWin = max(bestWin, curWinStreak)
                balance += profitOnWin(currentBet, mult)
                currentBet = if (onWinReset) safeBase else currentBet * (1.0 + onWinIncreasePercent / 100.0)
            } else {
                losses++
                curLossStreak++
                curWinStreak = 0
                worstLoss = max(worstLoss, curLossStreak)
                balance = (balance - currentBet).coerceAtLeast(0.0)
                currentBet = when {
                    onLossReset -> safeBase
                    maxProgressionLosses > 0 && curLossStreak >= maxProgressionLosses -> safeBase
                    else -> currentBet * (1.0 + onLossIncreasePercent / 100.0)
                }
            }
            currentBet = currentBet.coerceAtLeast(0.00000001)

            if (balance > peakBalance) peakBalance = balance
            val dd = peakBalance - balance
            if (dd > maxDrawdown) maxDrawdown = dd
        }

        return StressTestResult(
            totalRolls = completed,
            wins = wins,
            losses = losses,
            finalBalance = balance,
            netProfit = balance - safeStart,
            maxDrawdown = maxDrawdown,
            worstLossStreak = worstLoss,
            bestWinStreak = bestWin,
            busted = busted,
            bustedAtRoll = bustedAt,
        )
    }

    private fun hmacSha256(key: String, data: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val secretKey = SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256")
        mac.init(secretKey)
        return mac.doFinal(data.toByteArray(Charsets.UTF_8))
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }

    fun round2(value: Double): Double = round(value * 100.0) / 100.0
    fun round4(value: Double): Double = round(value * 10000.0) / 10000.0
}
