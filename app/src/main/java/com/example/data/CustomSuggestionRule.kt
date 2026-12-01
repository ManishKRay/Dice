package com.example.data

import java.util.Locale
import java.util.UUID

enum class SuggestionTriggerType(
    val id: String,
    val label: String,
    val shortLabel: String,
    val unitHint: String,
    val defaultThreshold: Double,
) {
    BALANCE_BELOW_PERCENT(
        id = "balance_below_percent",
        label = "Balance falls below % of Base",
        shortLabel = "Bal < %",
        unitHint = "%",
        defaultThreshold = 80.0,
    ),
    BALANCE_BELOW_AMOUNT(
        id = "balance_below_amount",
        label = "Balance falls below Amount",
        shortLabel = "Bal < Amt",
        unitHint = "COIN",
        defaultThreshold = 50.0,
    ),
    BALANCE_ABOVE_AMOUNT(
        id = "balance_above_amount",
        label = "Balance reaches Amount",
        shortLabel = "Bal >= Amt",
        unitHint = "COIN",
        defaultThreshold = 150.0,
    ),
    PROFIT_ABOVE_AMOUNT(
        id = "profit_above_amount",
        label = "Session profit reaches Amount",
        shortLabel = "Profit >=",
        unitHint = "COIN",
        defaultThreshold = 10.0,
    ),
    LOSS_ABOVE_AMOUNT(
        id = "loss_above_amount",
        label = "Session loss reaches Amount",
        shortLabel = "Loss >=",
        unitHint = "COIN",
        defaultThreshold = 10.0,
    ),
    LOSS_STREAK_REACHES(
        id = "loss_streak_reaches",
        label = "Loss streak reaches N",
        shortLabel = "Loss Streak",
        unitHint = "L",
        defaultThreshold = 6.0,
    ),
    WIN_STREAK_REACHES(
        id = "win_streak_reaches",
        label = "Win streak reaches N",
        shortLabel = "Win Streak",
        unitHint = "W",
        defaultThreshold = 5.0,
    ),
    WAGERED_ABOVE_AMOUNT(
        id = "wagered_above_amount",
        label = "Session wagered reaches Amount",
        shortLabel = "Wagered >=",
        unitHint = "COIN",
        defaultThreshold = 100.0,
    ),
    MULTIPLIER_HIT_ABOVE(
        id = "multiplier_hit_above",
        label = "Big multiplier hit >= X",
        shortLabel = "Hit >= X",
        unitHint = "x",
        defaultThreshold = 50.0,
    );

    fun suffixFor(coinSymbol: String): String = if (unitHint == "COIN") coinSymbol else unitHint

    companion object {
        fun fromId(id: String?): SuggestionTriggerType {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BALANCE_BELOW_PERCENT
        }
    }
}

data class CustomSuggestionRule(
    val id: String = UUID.randomUUID().toString(),
    val enabled: Boolean = true,
    val triggerTypeId: String = SuggestionTriggerType.BALANCE_BELOW_PERCENT.id,
    val threshold: Double = 80.0,
    val message: String = "Take a breath, only wager and save asset",
    val notifyEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true,
    val playSoundEnabled: Boolean = true,
    val pauseBotOnTrigger: Boolean = false,
) {
    val triggerType: SuggestionTriggerType
        get() = SuggestionTriggerType.fromId(triggerTypeId)

    fun describeCondition(coinSymbol: String): String {
        val t = triggerType
        val safeVal = if (threshold.isFinite() && threshold > 0.0) threshold else t.defaultThreshold
        val valStr = when (t) {
            SuggestionTriggerType.LOSS_STREAK_REACHES,
            SuggestionTriggerType.WIN_STREAK_REACHES -> safeVal.toInt().coerceAtLeast(1).toString()
            SuggestionTriggerType.BALANCE_BELOW_PERCENT,
            SuggestionTriggerType.MULTIPLIER_HIT_ABOVE -> {
                if (safeVal == safeVal.toInt().toDouble()) safeVal.toInt().toString()
                else Formatters.roll2(safeVal)
            }
            else -> {
                if (safeVal == safeVal.toLong().toDouble() && safeVal >= 1.0) safeVal.toLong().toString()
                else Formatters.crypto8(safeVal).trimEnd('0').trimEnd('.')
            }
        }
        return when (t) {
            SuggestionTriggerType.BALANCE_BELOW_PERCENT -> "If balance < $valStr% of base"
            SuggestionTriggerType.BALANCE_BELOW_AMOUNT -> "If balance < $valStr $coinSymbol"
            SuggestionTriggerType.BALANCE_ABOVE_AMOUNT -> "If balance >= $valStr $coinSymbol"
            SuggestionTriggerType.PROFIT_ABOVE_AMOUNT -> "If session profit >= $valStr $coinSymbol"
            SuggestionTriggerType.LOSS_ABOVE_AMOUNT -> "If session loss >= $valStr $coinSymbol"
            SuggestionTriggerType.LOSS_STREAK_REACHES -> "If loss streak >= ${valStr}L"
            SuggestionTriggerType.WIN_STREAK_REACHES -> "If win streak >= ${valStr}W"
            SuggestionTriggerType.WAGERED_ABOVE_AMOUNT -> "If wagered >= $valStr $coinSymbol"
            SuggestionTriggerType.MULTIPLIER_HIT_ABOVE -> "If multiplier hit >= ${valStr}x"
        }
    }
}

/**
 * Pure-Kotlin, zero-reflection JSON codec for CustomSuggestionRule.
 * Completely eliminates Moshi reflection / non-finite Double / ProGuard runtime crashes.
 */
object CustomSuggestionRuleCodec {

    val defaultStarterRules: List<CustomSuggestionRule> = listOf(
        CustomSuggestionRule(
            id = "starter_balance_below_80_pct",
            enabled = true,
            triggerTypeId = SuggestionTriggerType.BALANCE_BELOW_PERCENT.id,
            threshold = 80.0,
            message = "Take a breath, only wager and save asset",
            notifyEnabled = true,
            vibrateEnabled = true,
            playSoundEnabled = true,
            pauseBotOnTrigger = false,
        ),
    )

    val quickMessagePresets: List<String> = listOf(
        "Take a breath, only wager and save asset",
        "Lock profit now and pause session",
        "Lower bet size & switch to safe wager mode",
        "Rotate seed pair & reset focus",
    )

    fun encode(rules: List<CustomSuggestionRule>): String {
        return try {
            buildString {
                append("{\"rules\":[")
                rules.forEachIndexed { index, r ->
                    if (index > 0) append(',')
                    val safeThreshold = if (r.threshold.isFinite() && r.threshold > 0.0) {
                        r.threshold.coerceIn(0.00000001, 1_000_000_000_000.0)
                    } else {
                        r.triggerType.defaultThreshold
                    }
                    append('{')
                    append("\"id\":\"").append(escapeJson(r.id)).append("\",")
                    append("\"enabled\":").append(r.enabled).append(',')
                    append("\"triggerTypeId\":\"").append(escapeJson(r.triggerTypeId)).append("\",")
                    append("\"threshold\":").append(String.format(Locale.US, "%.8f", safeThreshold).trimEnd('0').trimEnd('.')).append(',')
                    append("\"message\":\"").append(escapeJson(r.message)).append("\",")
                    append("\"notifyEnabled\":").append(r.notifyEnabled).append(',')
                    append("\"vibrateEnabled\":").append(r.vibrateEnabled).append(',')
                    append("\"playSoundEnabled\":").append(r.playSoundEnabled).append(',')
                    append("\"pauseBotOnTrigger\":").append(r.pauseBotOnTrigger)
                    append('}')
                }
                append("]}")
            }
        } catch (_: Exception) {
            "{\"rules\":[]}"
        }
    }

    fun decode(raw: String?): List<CustomSuggestionRule>? {
        if (raw.isNullOrBlank()) return null
        return try {
            val rulesKeyIdx = raw.indexOf("\"rules\"")
            if (rulesKeyIdx < 0) return null
            val arrayStart = raw.indexOf('[', rulesKeyIdx)
            val arrayEnd = raw.lastIndexOf(']')
            if (arrayStart < 0 || arrayEnd <= arrayStart) return null
            val arrayBody = raw.substring(arrayStart + 1, arrayEnd).trim()
            if (arrayBody.isEmpty()) return emptyList()

            val objects = splitTopLevelJsonObjects(arrayBody)
            objects.mapNotNull { obj -> parseRuleObject(obj) }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseRuleObject(obj: String): CustomSuggestionRule? {
        val triggerId = extractStringField(obj, "triggerTypeId")
            ?: SuggestionTriggerType.BALANCE_BELOW_PERCENT.id
        val triggerType = SuggestionTriggerType.fromId(triggerId)
        val rawThreshold = extractNumberField(obj, "threshold")
        val safeThreshold = if (rawThreshold != null && rawThreshold.isFinite() && rawThreshold > 0.0) {
            rawThreshold.coerceIn(0.00000001, 1_000_000_000_000.0)
        } else {
            triggerType.defaultThreshold
        }
        val id = extractStringField(obj, "id")?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val message = extractStringField(obj, "message")?.trim()?.ifEmpty {
            "Take a breath, only wager and save asset"
        } ?: "Take a breath, only wager and save asset"

        return CustomSuggestionRule(
            id = id,
            enabled = extractBooleanField(obj, "enabled") ?: true,
            triggerTypeId = triggerType.id,
            threshold = safeThreshold,
            message = message,
            notifyEnabled = extractBooleanField(obj, "notifyEnabled") ?: true,
            vibrateEnabled = extractBooleanField(obj, "vibrateEnabled") ?: true,
            playSoundEnabled = extractBooleanField(obj, "playSoundEnabled") ?: true,
            pauseBotOnTrigger = extractBooleanField(obj, "pauseBotOnTrigger") ?: false,
        )
    }

    private fun splitTopLevelJsonObjects(body: String): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var inString = false
        var escaped = false
        var start = -1
        for (i in body.indices) {
            val c = body[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\' && inString) {
                escaped = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == '{') {
                    if (depth == 0) start = i
                    depth++
                } else if (c == '}') {
                    depth--
                    if (depth == 0 && start >= 0) {
                        out.add(body.substring(start, i + 1))
                        start = -1
                    }
                }
            }
        }
        return out
    }

    private fun extractStringField(json: String, key: String): String? {
        val keyToken = "\"$key\""
        var idx = json.indexOf(keyToken)
        if (idx < 0) return null
        idx = json.indexOf(':', idx + keyToken.length)
        if (idx < 0) return null
        idx++
        while (idx < json.length && json[idx].isWhitespace()) idx++
        if (idx >= json.length || json[idx] != '"') return null
        idx++
        val sb = StringBuilder()
        var escaped = false
        while (idx < json.length) {
            val c = json[idx]
            if (escaped) {
                when (c) {
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    else -> sb.append(c)
                }
                escaped = false
            } else if (c == '\\') {
                escaped = true
            } else if (c == '"') {
                return sb.toString()
            } else {
                sb.append(c)
            }
            idx++
        }
        return sb.toString()
    }

    private fun extractBooleanField(json: String, key: String): Boolean? {
        val keyToken = "\"$key\""
        var idx = json.indexOf(keyToken)
        if (idx < 0) return null
        idx = json.indexOf(':', idx + keyToken.length)
        if (idx < 0) return null
        idx++
        while (idx < json.length && json[idx].isWhitespace()) idx++
        return when {
            json.startsWith("true", idx) -> true
            json.startsWith("false", idx) -> false
            else -> null
        }
    }

    private fun extractNumberField(json: String, key: String): Double? {
        val keyToken = "\"$key\""
        var idx = json.indexOf(keyToken)
        if (idx < 0) return null
        idx = json.indexOf(':', idx + keyToken.length)
        if (idx < 0) return null
        idx++
        while (idx < json.length && json[idx].isWhitespace()) idx++
        val start = idx
        while (idx < json.length && (json[idx].isDigit() || json[idx] in ".-+eE")) idx++
        if (idx <= start) return null
        return json.substring(start, idx).toDoubleOrNull()
    }

    private fun escapeJson(value: String): String {
        val sb = StringBuilder(value.length + 8)
        for (c in value) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c.code >= 0x20) sb.append(c)
            }
        }
        return sb.toString()
    }
}

object CustomSuggestionEvaluator {
    fun isConditionMet(
        rule: CustomSuggestionRule,
        balance: Double,
        referenceBalance: Double,
        sessionProfit: Double,
        sessionWagered: Double,
        winStreak: Int,
        lossStreak: Int,
        lastBetWasWin: Boolean,
        lastBetMultiplier: Double,
        betAmount: Double,
    ): Boolean {
        if (!rule.enabled || !rule.threshold.isFinite() || rule.threshold <= 0.0) return false
        return when (rule.triggerType) {
            SuggestionTriggerType.BALANCE_BELOW_PERCENT -> {
                if (referenceBalance <= 0.0 || betAmount <= 0.0) false
                else ((balance / referenceBalance) * 100.0) < rule.threshold
            }
            SuggestionTriggerType.BALANCE_BELOW_AMOUNT -> {
                if (betAmount <= 0.0) false
                else balance < rule.threshold
            }
            SuggestionTriggerType.BALANCE_ABOVE_AMOUNT -> balance >= rule.threshold
            SuggestionTriggerType.PROFIT_ABOVE_AMOUNT -> sessionProfit >= rule.threshold
            SuggestionTriggerType.LOSS_ABOVE_AMOUNT -> (-sessionProfit) >= rule.threshold
            SuggestionTriggerType.LOSS_STREAK_REACHES -> lossStreak >= rule.threshold.toInt().coerceAtLeast(1)
            SuggestionTriggerType.WIN_STREAK_REACHES -> winStreak >= rule.threshold.toInt().coerceAtLeast(1)
            SuggestionTriggerType.WAGERED_ABOVE_AMOUNT -> sessionWagered >= rule.threshold
            SuggestionTriggerType.MULTIPLIER_HIT_ABOVE -> lastBetWasWin && lastBetMultiplier >= rule.threshold
        }
    }
}
