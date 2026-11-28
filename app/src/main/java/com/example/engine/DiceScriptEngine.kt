package com.example.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class ScriptExecutionState(
    var basebet: Double = 0.01,
    var nextbet: Double = 0.01,
    var chance: Double = 49.5,
    var bethigh: Boolean = true,
    var win: Boolean = false,
    var balance: Double = 100.0,
    var profit: Double = 0.0,
    var currentprofit: Double = 0.0,
    var currentstreak: Int = 0,
    var bets: Int = 0,
    var wins: Int = 0,
    var losses: Int = 0,
    var lastroll: Double = 0.0,
    var previousbet: Double = 0.01,
    var targetprofit: Double = 0.0,
    var stoploss: Double = 0.0,
    var shouldStop: Boolean = false,
    var shouldResetSeed: Boolean = false,
    val customVars: MutableMap<String, Double> = mutableMapOf(),
    val logs: MutableList<String> = mutableListOf(),
)

/**
 * Lightweight, safe DiceBot script interpreter supporting Seuntjie Lua-style scripts:
 * variable assignments, if/elseif/else/end blocks, function dobet() ... end,
 * arithmetic (+ - * /), comparisons, logical operators, print(), stop(), resetseed().
 */
object DiceScriptEngine {

    fun initialize(script: String, state: ScriptExecutionState) {
        val initLines = extractInitLines(script)
        executeBlock(initLines, state)
        if (state.nextbet <= 0.0) state.nextbet = state.basebet.coerceAtLeast(0.00000001)
        state.chance = state.chance.coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE)
    }

    fun stepDoBet(script: String, state: ScriptExecutionState) {
        state.shouldResetSeed = false
        val bodyLines = extractDoBetLines(script)
        executeBlock(bodyLines, state)
        state.chance = state.chance.coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE)
        if (state.nextbet.isNaN() || state.nextbet.isInfinite() || state.nextbet < 0.0) {
            state.nextbet = state.basebet.coerceAtLeast(0.00000001)
        }
    }

    private fun cleanLines(script: String): List<String> {
        return script.lines()
            .map { line ->
                val commentIdx = line.indexOf("--")
                val stripped = if (commentIdx >= 0) line.substring(0, commentIdx) else line
                stripped.trim()
            }
            .filter { it.isNotEmpty() }
    }

    private fun extractInitLines(script: String): List<String> {
        val lines = cleanLines(script)
        val result = mutableListOf<String>()
        var insideFunction = false
        var depth = 0
        for (line in lines) {
            if (line.startsWith("function dobet")) {
                insideFunction = true
                depth = 1
                continue
            }
            if (insideFunction) {
                if (line.startsWith("if ") || line.startsWith("for ") || line.startsWith("while ") || line.startsWith("function ")) {
                    depth++
                } else if (line == "end") {
                    depth--
                    if (depth == 0) insideFunction = false
                }
            } else {
                result.add(line)
            }
        }
        return result
    }

    private fun extractDoBetLines(script: String): List<String> {
        val lines = cleanLines(script)
        val result = mutableListOf<String>()
        var insideFunction = false
        var depth = 0
        for (line in lines) {
            if (!insideFunction && line.startsWith("function dobet")) {
                insideFunction = true
                depth = 1
                continue
            }
            if (insideFunction) {
                if (line.startsWith("if ") || line.startsWith("for ") || line.startsWith("while ") || line.startsWith("function ")) {
                    depth++
                    result.add(line)
                } else if (line == "end") {
                    depth--
                    if (depth == 0) {
                        insideFunction = false
                    } else {
                        result.add(line)
                    }
                } else {
                    result.add(line)
                }
            }
        }
        return result
    }

    private fun executeBlock(lines: List<String>, state: ScriptExecutionState) {
        var i = 0
        while (i < lines.size && !state.shouldStop) {
            val line = lines[i]
            when {
                line.startsWith("if ") && line.endsWith(" then") -> {
                    i = executeIfBlock(lines, i, state)
                }
                line == "stop()" -> {
                    state.shouldStop = true
                    state.logs.add("Script called stop()")
                    return
                }
                line == "resetseed()" -> {
                    state.shouldResetSeed = true
                    state.logs.add("Seed rotated by script")
                    i++
                }
                line.startsWith("print(") && line.endsWith(")") -> {
                    val inner = line.substring(6, line.length - 1).trim()
                    val msg = evaluatePrintArg(inner, state)
                    state.logs.add(msg)
                    i++
                }
                line.contains("=") && !line.contains("==") && !line.contains("!=") && !line.contains("~=") && !line.contains("<=") && !line.contains(">=") -> {
                    executeAssignment(line, state)
                    i++
                }
                else -> i++
            }
        }
    }

    private fun executeIfBlock(lines: List<String>, startIndex: Int, state: ScriptExecutionState): Int {
        // Parse branches: (conditionExpr?, bodyLines)
        val branches = mutableListOf<Pair<String?, MutableList<String>>>()
        var currentCond: String? = lines[startIndex].removePrefix("if ").removeSuffix(" then").trim()
        var currentBody = mutableListOf<String>()
        var depth = 0
        var idx = startIndex + 1

        while (idx < lines.size) {
            val line = lines[idx]
            if (line.startsWith("if ") && line.endsWith(" then")) {
                depth++
                currentBody.add(line)
            } else if (line == "end") {
                if (depth == 0) {
                    branches.add(currentCond to currentBody)
                    idx++
                    break
                } else {
                    depth--
                    currentBody.add(line)
                }
            } else if (depth == 0 && line.startsWith("elseif ") && line.endsWith(" then")) {
                branches.add(currentCond to currentBody)
                currentCond = line.removePrefix("elseif ").removeSuffix(" then").trim()
                currentBody = mutableListOf()
            } else if (depth == 0 && line == "else") {
                branches.add(currentCond to currentBody)
                currentCond = null
                currentBody = mutableListOf()
            } else {
                currentBody.add(line)
            }
            idx++
        }

        for ((cond, body) in branches) {
            if (cond == null || evaluateBoolean(cond, state)) {
                executeBlock(body, state)
                break
            }
        }
        return idx
    }

    private fun executeAssignment(line: String, state: ScriptExecutionState) {
        val clean = line.removePrefix("local ").trim()
        val eqIdx = clean.indexOf('=')
        if (eqIdx <= 0) return
        val varName = clean.substring(0, eqIdx).trim()
        val expr = clean.substring(eqIdx + 1).trim()
        if (varName == "bethigh") {
            state.bethigh = evaluateBoolean(expr, state)
            return
        }
        val value = evaluateNumber(expr, state)
        when (varName) {
            "basebet" -> state.basebet = value
            "nextbet" -> state.nextbet = value
            "chance" -> state.chance = value
            "targetprofit" -> state.targetprofit = value
            "stoploss" -> state.stoploss = value
            else -> state.customVars[varName] = value
        }
    }

    private fun evaluatePrintArg(arg: String, state: ScriptExecutionState): String {
        val parts = arg.split("..")
        return parts.joinToString("") { part ->
            val p = part.trim()
            if ((p.startsWith("\"") && p.endsWith("\"")) || (p.startsWith("'") && p.endsWith("'"))) {
                p.substring(1, p.length - 1)
            } else {
                val v = resolveVarOrNull(p, state)
                if (v != null) String.format("%.6f", v).trimEnd('0').trimEnd('.') else p
            }
        }
    }

    private fun evaluateBoolean(exprRaw: String, state: ScriptExecutionState): Boolean {
        val expr = unwrapParens(exprRaw.trim())
        if (expr.equals("true", ignoreCase = true)) return true
        if (expr.equals("false", ignoreCase = true)) return false
        if (expr == "win") return state.win
        if (expr == "bethigh") return state.bethigh

        // Split on top-level " or "
        val orParts = splitTopLevelKeyword(expr, "or")
        if (orParts.size > 1) return orParts.any { evaluateBoolean(it, state) }

        // Split on top-level " and "
        val andParts = splitTopLevelKeyword(expr, "and")
        if (andParts.size > 1) return andParts.all { evaluateBoolean(it, state) }

        if (expr.startsWith("not ")) {
            return !evaluateBoolean(expr.removePrefix("not ").trim(), state)
        }
        if (expr.startsWith("!")) {
            return !evaluateBoolean(expr.removePrefix("!").trim(), state)
        }

        val ops = listOf(">=", "<=", "==", "~=", "!=", ">", "<")
        for (op in ops) {
            val pos = findTopLevelOp(expr, op)
            if (pos > 0) {
                val left = evaluateNumber(expr.substring(0, pos).trim(), state)
                val right = evaluateNumber(expr.substring(pos + op.length).trim(), state)
                return when (op) {
                    ">=" -> left >= right
                    "<=" -> left <= right
                    "==" -> abs(left - right) < 1e-9
                    "~=", "!=" -> abs(left - right) >= 1e-9
                    ">" -> left > right
                    "<" -> left < right
                    else -> false
                }
            }
        }
        return evaluateNumber(expr, state) != 0.0
    }

    private fun evaluateNumber(exprRaw: String, state: ScriptExecutionState): Double {
        return try {
            val expr = unwrapParens(exprRaw.trim())
            if (expr.isEmpty()) return 0.0
            if (expr == "true") return 1.0
            if (expr == "false") return 0.0

            // Handle math.abs / math.min / math.max
            if (expr.startsWith("math.abs(") && expr.endsWith(")")) {
                return abs(evaluateNumber(expr.substring(9, expr.length - 1), state))
            }
            if (expr.startsWith("math.min(") && expr.endsWith(")")) {
                val args = splitTopLevelComma(expr.substring(9, expr.length - 1))
                if (args.size == 2) return min(evaluateNumber(args[0], state), evaluateNumber(args[1], state))
            }
            if (expr.startsWith("math.max(") && expr.endsWith(")")) {
                val args = splitTopLevelComma(expr.substring(9, expr.length - 1))
                if (args.size == 2) return max(evaluateNumber(args[0], state), evaluateNumber(args[1], state))
            }

            // Addition / Subtraction (right-to-left scan outside parens)
            var depth = 0
            for (i in expr.length - 1 downTo 1) {
                val c = expr[i]
                if (c == ')') depth++
                else if (c == '(') depth--
                else if (depth == 0 && (c == '+' || c == '-')) {
                    val prev = expr.substring(0, i).trimEnd().lastOrNull()
                    if (prev != null && prev !in listOf('+', '-', '*', '/', '(', 'e', 'E')) {
                        val left = evaluateNumber(expr.substring(0, i), state)
                        val right = evaluateNumber(expr.substring(i + 1), state)
                        return if (c == '+') left + right else left - right
                    }
                }
            }

            // Multiplication / Division / Modulo
            depth = 0
            for (i in expr.length - 1 downTo 1) {
                val c = expr[i]
                if (c == ')') depth++
                else if (c == '(') depth--
                else if (depth == 0 && (c == '*' || c == '/' || c == '%')) {
                    val left = evaluateNumber(expr.substring(0, i), state)
                    val right = evaluateNumber(expr.substring(i + 1), state)
                    return when (c) {
                        '*' -> left * right
                        '/' -> if (abs(right) < 1e-12) 0.0 else left / right
                        '%' -> if (abs(right) < 1e-12) 0.0 else left % right
                        else -> 0.0
                    }
                }
            }

            if (expr.startsWith("-")) {
                return -evaluateNumber(expr.substring(1), state)
            }

            expr.toDoubleOrNull() ?: resolveVarOrNull(expr, state) ?: 0.0
        } catch (_: Exception) {
            0.0
        }
    }

    private fun resolveVarOrNull(name: String, state: ScriptExecutionState): Double? {
        return when (name) {
            "basebet" -> state.basebet
            "nextbet" -> state.nextbet
            "chance" -> state.chance
            "bethigh" -> if (state.bethigh) 1.0 else 0.0
            "win" -> if (state.win) 1.0 else 0.0
            "balance" -> state.balance
            "profit" -> state.profit
            "currentprofit" -> state.currentprofit
            "currentstreak" -> state.currentstreak.toDouble()
            "bets" -> state.bets.toDouble()
            "wins" -> state.wins.toDouble()
            "losses" -> state.losses.toDouble()
            "lastroll" -> state.lastroll
            "previousbet" -> state.previousbet
            "targetprofit" -> state.targetprofit
            "stoploss" -> state.stoploss
            else -> state.customVars[name]
        }
    }

    private fun unwrapParens(expr: String): String {
        var s = expr.trim()
        while (s.startsWith("(") && s.endsWith(")")) {
            var depth = 0
            var matchesWhole = true
            for (i in s.indices) {
                if (s[i] == '(') depth++
                else if (s[i] == ')') depth--
                if (depth == 0 && i < s.length - 1) {
                    matchesWhole = false
                    break
                }
            }
            if (matchesWhole) s = s.substring(1, s.length - 1).trim() else break
        }
        return s
    }

    private fun splitTopLevelKeyword(expr: String, keyword: String): List<String> {
        val token = " $keyword "
        val parts = mutableListOf<String>()
        var depth = 0
        var start = 0
        var i = 0
        while (i <= expr.length - token.length) {
            val c = expr[i]
            if (c == '(') depth++
            else if (c == ')') depth--
            if (depth == 0 && expr.substring(i, i + token.length) == token) {
                parts.add(expr.substring(start, i).trim())
                start = i + token.length
                i = start
            } else {
                i++
            }
        }
        parts.add(expr.substring(start).trim())
        return parts
    }

    private fun splitTopLevelComma(expr: String): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in expr.indices) {
            when (expr[i]) {
                '(' -> depth++
                ')' -> depth--
                ',' -> if (depth == 0) {
                    parts.add(expr.substring(start, i).trim())
                    start = i + 1
                }
            }
        }
        parts.add(expr.substring(start).trim())
        return parts
    }

    private fun findTopLevelOp(expr: String, op: String): Int {
        var depth = 0
        for (i in 0..expr.length - op.length) {
            when (expr[i]) {
                '(' -> depth++
                ')' -> depth--
            }
            if (depth == 0 && expr.substring(i, i + op.length) == op) {
                // Avoid matching '=' inside '==', '<=', '>=', '!=', '~='
                return i
            }
        }
        return -1
    }
}
