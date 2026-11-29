package com.example.engine

import com.example.data.BettingSystemType
import com.example.data.Formatters
import com.example.data.StrategyEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater
import java.util.zip.Inflater

private data class StrategySharePayload(
    val v: Int = 1,
    val n: String = "",
    val d: String = "",
    val wc: Double = 49.5,
    val ro: Boolean = true,
    val bp: Double = 1.0,
    val wr: Boolean = true,
    val wi: Double = 0.0,
    val lr: Boolean = false,
    val li: Double = 100.0,
    val sw: Int = 0,
    val sp: Double = 0.0,
    val sl: Double = 0.0,
    val bs: String = BettingSystemType.MARTINGALE.name,
    val mc: Double = 0.0,
    val rs: Int = 0,
    val ml: Int = 0,
    val tb: Int = 0,
    val bps: Double = 8.0,
    val cond: String = "",
)

/**
 * Compact, versioned, URL-safe shareable strategy code encoder & decoder (`DICEBOT1:...`)
 * designed for sharing and importing DiceBot strategies over Discord and Telegram.
 *
 * Uses Moshi JSON + zlib deflate + RFC-4648 Base64URL with strict input validation
 * so it works identically on Android API 24–36 and local JVM unit tests.
 */
object StrategyShareCodec {

    const val PREFIX = "DICEBOT1:"
    private const val MAX_CODE_CHARS = 8192
    private const val MAX_INFLATED_BYTES = 16384
    private val CODE_REGEX = Regex("DICEBOT1:[A-Za-z0-9_-]{8,8192}")

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val payloadAdapter by lazy {
        moshi.adapter(StrategySharePayload::class.java)
    }

    /**
     * Encodes a [StrategyEntity] (including all Stake-style top-down condition blocks)
     * into a compact `DICEBOT1:...` shareable code. Never includes API tokens or local DB IDs.
     */
    fun encode(strategy: StrategyEntity): String {
        val payload = StrategySharePayload(
            v = 1,
            n = strategy.name.trim().take(60).ifBlank { "Shared Strategy" },
            d = strategy.description.trim().take(160),
            wc = strategy.winChance.coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE),
            ro = strategy.isRollOver,
            bp = strategy.baseBetPercent.coerceIn(0.01, 100.0),
            wr = strategy.onWinReset,
            wi = strategy.onWinIncreasePercent.coerceIn(-99.0, 10000.0),
            lr = strategy.onLossReset,
            li = strategy.onLossIncreasePercent.coerceIn(-99.0, 10000.0),
            sw = strategy.switchOnLossStreak.coerceIn(0, 500),
            sp = strategy.stopOnProfit.coerceAtLeast(0.0),
            sl = strategy.stopOnLoss.coerceAtLeast(0.0),
            bs = strategy.bettingSystem,
            mc = strategy.maxBetCap.coerceAtLeast(0.0),
            rs = strategy.resetSeedEveryBets.coerceIn(0, 100000),
            ml = strategy.maxConsecutiveLossesStop.coerceIn(0, 1000),
            tb = strategy.targetBetsCount.coerceIn(0, 1000000),
            bps = strategy.betsPerSecond.toDouble().coerceIn(0.5, 50.0),
            cond = strategy.conditionsJson.trim(),
        )
        val json = payloadAdapter.toJson(payload)
        val compressed = deflate(json.toByteArray(StandardCharsets.UTF_8))
        return PREFIX + base64UrlEncode(compressed)
    }

    /**
     * Extracts a `DICEBOT1:...` code from anywhere inside a pasted Discord or Telegram message.
     */
    fun extractCode(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        return CODE_REGEX.find(trimmed)?.value
    }

    /**
     * Decodes a raw `DICEBOT1:...` code (or an entire copied Discord/Telegram post containing one)
     * into a validated [StrategyEntity] ready to be imported as a custom strategy.
     */
    fun decode(rawInput: String): Result<StrategyEntity> {
        val code = extractCode(rawInput)
            ?: return Result.failure(IllegalArgumentException("No valid DICEBOT1:... strategy code found."))
        if (code.length > MAX_CODE_CHARS) {
            return Result.failure(IllegalArgumentException("Strategy code is too long."))
        }

        val token = code.removePrefix(PREFIX)
        val compressed = base64UrlDecode(token)
            ?: return Result.failure(IllegalArgumentException("Strategy code is corrupted or incomplete."))

        val rawJsonBytes = inflate(compressed)
            ?: return Result.failure(IllegalArgumentException("Could not decompress strategy code."))

        return try {
            val payload = payloadAdapter.fromJson(String(rawJsonBytes, StandardCharsets.UTF_8))
                ?: return Result.failure(IllegalArgumentException("Invalid strategy code payload."))

            if (payload.v != 1) {
                return Result.failure(IllegalArgumentException("Unsupported strategy code version (${payload.v})."))
            }

            val name = payload.n.trim().take(60).ifBlank { "Imported Strategy" }
            val description = payload.d.trim().take(160).ifBlank { "Imported via DiceBot share code" }
            val winChance = payload.wc
                .takeIf { !it.isNaN() && !it.isInfinite() }
                ?.coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE)
                ?: 49.5
            val baseBetPercent = payload.bp
                .takeIf { !it.isNaN() && !it.isInfinite() }
                ?.coerceIn(0.01, 100.0)
                ?: 1.0
            val onWinInc = payload.wi
                .takeIf { !it.isNaN() && !it.isInfinite() }
                ?.coerceIn(-99.0, 10000.0)
                ?: 0.0
            val onLossInc = payload.li
                .takeIf { !it.isNaN() && !it.isInfinite() }
                ?.coerceIn(-99.0, 10000.0)
                ?: 100.0
            val stopProfit = payload.sp
                .takeIf { !it.isNaN() && !it.isInfinite() }
                ?.coerceAtLeast(0.0)
                ?: 0.0
            val stopLoss = payload.sl
                .takeIf { !it.isNaN() && !it.isInfinite() }
                ?.coerceAtLeast(0.0)
                ?: 0.0
            val validSystem = BettingSystemType.fromName(payload.bs).name
            val maxBetCap = payload.mc
                .takeIf { !it.isNaN() && !it.isInfinite() }
                ?.coerceAtLeast(0.0)
                ?: 0.0
            val bps = payload.bps
                .takeIf { !it.isNaN() && !it.isInfinite() }
                ?.coerceIn(0.5, 50.0)
                ?.toFloat()
                ?: 8f

            // Re-serialize conditions through StrategyConditionEngine to enforce strict validity
            val sanitizedCond = if (payload.cond.isBlank()) {
                ""
            } else {
                StrategyConditionEngine.serialize(StrategyConditionEngine.deserialize(payload.cond))
            }

            Result.success(
                StrategyEntity(
                    id = 0,
                    name = name,
                    description = description,
                    winChance = winChance,
                    isRollOver = payload.ro,
                    baseBetPercent = baseBetPercent,
                    onWinReset = payload.wr,
                    onWinIncreasePercent = onWinInc,
                    onLossReset = payload.lr,
                    onLossIncreasePercent = onLossInc,
                    switchOnLossStreak = payload.sw.coerceIn(0, 500),
                    stopOnProfit = stopProfit,
                    stopOnLoss = stopLoss,
                    isCustom = true,
                    bettingSystem = validSystem,
                    maxBetCap = maxBetCap,
                    resetSeedEveryBets = payload.rs.coerceIn(0, 100000),
                    maxConsecutiveLossesStop = payload.ml.coerceIn(0, 1000),
                    targetBetsCount = payload.tb.coerceIn(0, 1000000),
                    betsPerSecond = bps,
                    conditionsJson = sanitizedCond,
                ),
            )
        } catch (_: Exception) {
            Result.failure(IllegalArgumentException("Invalid strategy code format."))
        }
    }

    /**
     * Builds a clean Discord Markdown share post containing strategy highlights and a code block.
     */
    fun buildDiscordMessage(
        strategy: StrategyEntity,
        houseEdgePercent: Double = ProvablyFairEngine.DEFAULT_HOUSE_EDGE_PERCENT,
        coinSymbol: String = "USDT",
    ): String {
        val code = encode(strategy)
        val mult = ProvablyFairEngine.multiplierFromChance(strategy.winChance, houseEdgePercent)
        val side = if (strategy.isRollOver) "Roll Over" else "Roll Under"
        val sysLabel = BettingSystemType.fromName(strategy.bettingSystem).label
        val blocks = StrategyConditionEngine.deserialize(strategy.conditionsJson)

        return buildString {
            appendLine("**DiceBot Strategy: ${strategy.name}**")
            if (strategy.description.isNotBlank()) {
                appendLine("> ${strategy.description}")
            }
            appendLine("• **Chance:** `${Formatters.roll2(strategy.winChance)}%` (${Formatters.roll2(mult)}×) • **$side**")
            appendLine("• **Base Bet:** `${strategy.baseBetPercent}%` • **System:** $sysLabel")
            if (blocks.isNotEmpty()) {
                appendLine("• **Top-Down Conditions (${blocks.size}):**")
                blocks.take(5).forEachIndexed { idx, block ->
                    appendLine("  ${idx + 1}. ${block.summaryText(coinSymbol)}")
                }
                if (blocks.size > 5) {
                    appendLine("  _+${blocks.size - 5} more condition(s)_")
                }
            }
            appendLine()
            appendLine("**Import Code (Copy & paste in DiceBot → Strategy → Import):**")
            appendLine("```")
            appendLine(code)
            append("```")
        }
    }

    /**
     * Builds a clean Telegram share post containing strategy highlights and a copyable code line.
     */
    fun buildTelegramMessage(
        strategy: StrategyEntity,
        houseEdgePercent: Double = ProvablyFairEngine.DEFAULT_HOUSE_EDGE_PERCENT,
        coinSymbol: String = "USDT",
    ): String {
        val code = encode(strategy)
        val mult = ProvablyFairEngine.multiplierFromChance(strategy.winChance, houseEdgePercent)
        val side = if (strategy.isRollOver) "Roll Over" else "Roll Under"
        val sysLabel = BettingSystemType.fromName(strategy.bettingSystem).label
        val blocks = StrategyConditionEngine.deserialize(strategy.conditionsJson)

        return buildString {
            appendLine("🎲 DiceBot Strategy: ${strategy.name}")
            if (strategy.description.isNotBlank()) {
                appendLine(strategy.description)
            }
            appendLine("Chance: ${Formatters.roll2(strategy.winChance)}% (${Formatters.roll2(mult)}×) | $side")
            appendLine("Base Bet: ${strategy.baseBetPercent}% | System: $sysLabel")
            if (blocks.isNotEmpty()) {
                appendLine("Conditions (${blocks.size} top-down):")
                blocks.take(5).forEachIndexed { idx, block ->
                    appendLine("${idx + 1}) ${block.summaryText(coinSymbol)}")
                }
                if (blocks.size > 5) {
                    appendLine("+${blocks.size - 5} more condition(s)")
                }
            }
            appendLine()
            appendLine("Import in DiceBot → Strategy → Import:")
            append(code)
        }
    }

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size)
            val buf = ByteArray(512)
            while (!deflater.finished()) {
                val count = deflater.deflate(buf)
                if (count <= 0) break
                out.write(buf, 0, count)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun inflate(compressed: ByteArray): ByteArray? {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(compressed)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(512)
            var total = 0
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    total += count
                    if (total > MAX_INFLATED_BYTES) return null
                    out.write(buf, 0, count)
                }
            }
            if (total == 0) null else out.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private fun base64UrlEncode(data: ByteArray): String {
        val sb = StringBuilder((data.size * 4 + 2) / 3)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val hasB1 = i + 1 < data.size
            val hasB2 = i + 2 < data.size
            val b1 = if (hasB1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) data[i + 2].toInt() and 0xFF else 0

            sb.append(B64_ALPHABET[(b0 ushr 2) and 0x3F])
            sb.append(B64_ALPHABET[((b0 and 0x03) shl 4) or ((b1 ushr 4) and 0x0F)])
            if (hasB1) {
                sb.append(B64_ALPHABET[((b1 and 0x0F) shl 2) or ((b2 ushr 6) and 0x03)])
            }
            if (hasB2) {
                sb.append(B64_ALPHABET[b2 and 0x3F])
            }
            i += 3
        }
        return sb.toString()
    }

    private fun base64UrlDecode(text: String): ByteArray? {
        if (text.isEmpty()) return null
        val out = ByteArrayOutputStream((text.length * 3) / 4)
        var buffer = 0
        var bitsLeft = 0
        for (ch in text) {
            val value = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in 'a'..'z' -> ch - 'a' + 26
                in '0'..'9' -> ch - '0' + 52
                '-', '+' -> 62
                '_', '/' -> 63
                '=' -> continue
                else -> return null
            }
            buffer = (buffer shl 6) or value
            bitsLeft += 6
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.write((buffer ushr bitsLeft) and 0xFF)
            }
        }
        return out.toByteArray()
    }
}
