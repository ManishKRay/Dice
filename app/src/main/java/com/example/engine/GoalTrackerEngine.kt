package com.example.engine

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class GoalDayStatus(val label: String) {
    ACHIEVED("Achieved"),
    PARTIAL("In Progress"),
    TODAY("Today"),
    MISSED("Missed"),
    PENDING("Pending"),
}

data class GoalDayLog(
    val day: Int,
    val actualAchieved: Double? = null,
    val achievedEpochDay: Long? = null,
)

data class GoalDayRow(
    val day: Int,
    val scheduledEpochDay: Long,
    val scheduledDateLabel: String,
    val startingBalance: Double,
    val dailyTargetProfit: Double,
    val endingBalance: Double,
    val actualAchieved: Double?,
    val achievedEpochDay: Long?,
    val achievedDateLabel: String?,
    val status: GoalDayStatus,
)

data class GoalPlanState(
    val startingBankroll: Double = 100.0,
    val dailyTargetPercent: Double = 3.0,
    val totalDays: Int = 365,
    val startEpochDay: Long = GoalTrackerEngine.todayEpochDay(),
    val logsByDay: Map<Int, GoalDayLog> = emptyMap(),
) {
    val rows: List<GoalDayRow>
        get() = GoalTrackerEngine.buildSchedule(this)

    val achievedCount: Int
        get() = rows.count { it.status == GoalDayStatus.ACHIEVED }

    val finalTargetBalance: Double
        get() = rows.lastOrNull()?.endingBalance ?: startingBankroll

    val nextUnachievedDay: GoalDayRow?
        get() = rows.firstOrNull { it.status != GoalDayStatus.ACHIEVED }
}

/**
 * Pure-Kotlin 365-day compounding bankroll goal calculator & zero-reflection JSON codec.
 * Safe for Android API 24+ (no java.time desugaring required).
 */
object GoalTrackerEngine {

    private const val MS_PER_DAY = 86_400_000L

    fun todayEpochDay(): Long {
        val cal = Calendar.getInstance()
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        }
        return utc.timeInMillis / MS_PER_DAY
    }

    fun formatEpochDayShort(epochDay: Long): String {
        val sdf = SimpleDateFormat("dd MMM yy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(epochDay * MS_PER_DAY))
    }

    fun formatEpochDayIso(epochDay: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(epochDay * MS_PER_DAY))
    }

    fun parseIsoDateToEpochDay(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val parts = trimmed.split("-", "/")
        if (parts.size != 3) return null
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val day = parts[2].toIntOrNull() ?: return null
        if (year !in 2000..2100 || month !in 1..12 || day !in 1..31) return null
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day, 0, 0, 0)
        }
        return utc.timeInMillis / MS_PER_DAY
    }

    fun buildSchedule(
        plan: GoalPlanState,
        todayDay: Long = todayEpochDay(),
    ): List<GoalDayRow> {
        val safeStartBankroll = if (plan.startingBankroll.isFinite() && plan.startingBankroll > 0.0) {
            plan.startingBankroll.coerceIn(0.0001, 1_000_000_000.0)
        } else {
            100.0
        }
        val safePercent = if (plan.dailyTargetPercent.isFinite() && plan.dailyTargetPercent > 0.0) {
            plan.dailyTargetPercent.coerceIn(0.05, 100.0)
        } else {
            3.0
        }
        val safeDays = plan.totalDays.coerceIn(1, 365)
        val rate = safePercent / 100.0

        val out = ArrayList<GoalDayRow>(safeDays)
        var runningBalance = safeStartBankroll

        for (day in 1..safeDays) {
            val startBal = runningBalance
            val dailyTarget = startBal * rate
            val endBal = (startBal + dailyTarget).coerceAtMost(1e15)
            val scheduledDay = plan.startEpochDay + (day - 1)
            val log = plan.logsByDay[day]
            val actual = log?.actualAchieved?.takeIf { it.isFinite() && it >= 0.0 }
            val achievedDay = log?.achievedEpochDay

            val status = when {
                actual != null && actual >= endBal - 1e-6 -> GoalDayStatus.ACHIEVED
                actual != null -> GoalDayStatus.PARTIAL
                scheduledDay == todayDay -> GoalDayStatus.TODAY
                scheduledDay < todayDay -> GoalDayStatus.MISSED
                else -> GoalDayStatus.PENDING
            }

            out.add(
                GoalDayRow(
                    day = day,
                    scheduledEpochDay = scheduledDay,
                    scheduledDateLabel = formatEpochDayShort(scheduledDay),
                    startingBalance = startBal,
                    dailyTargetProfit = dailyTarget,
                    endingBalance = endBal,
                    actualAchieved = actual,
                    achievedEpochDay = achievedDay,
                    achievedDateLabel = achievedDay?.let { formatEpochDayShort(it) },
                    status = status,
                ),
            )
            runningBalance = endBal
        }
        return out
    }

    fun formatCompactAmount(value: Double): String {
        if (!value.isFinite()) return "0.00"
        val absVal = abs(value)
        return when {
            absVal >= 1_000_000_000_000.0 -> String.format(Locale.US, "%.2fT", value / 1_000_000_000_000.0)
            absVal >= 1_000_000_000.0 -> String.format(Locale.US, "%.2fB", value / 1_000_000_000.0)
            absVal >= 1_000_000.0 -> String.format(Locale.US, "%.2fM", value / 1_000_000.0)
            absVal >= 100_000.0 -> String.format(Locale.US, "%.2fK", value / 1_000.0)
            absVal >= 1.0 -> String.format(Locale.US, "%,.2f", value)
            absVal == 0.0 -> "0.00"
            else -> String.format(Locale.US, "%.4f", value)
        }
    }

    fun formatPercent(pct: Double): String {
        val safe = if (pct.isFinite()) pct else 3.0
        return if (abs(safe - safe.toInt().toDouble()) < 0.001) {
            "${safe.toInt()}%"
        } else {
            String.format(Locale.US, "%.2f", safe).trimEnd('0').trimEnd('.') + "%"
        }
    }

    fun buildCsvReport(
        plan: GoalPlanState,
        coinSymbol: String,
        todayDay: Long = todayEpochDay(),
    ): String {
        val schedule = buildSchedule(plan, todayDay)
        val pctLabel = formatPercent(plan.dailyTargetPercent)
        val achievedDays = schedule.count { it.status == GoalDayStatus.ACHIEVED }
        val loggedDays = schedule.count { it.actualAchieved != null }
        val latestLogged = schedule.lastOrNull { it.actualAchieved != null }
        val finalTarget = schedule.lastOrNull()?.endingBalance ?: plan.startingBankroll

        val sb = StringBuilder(schedule.size * 96)
        sb.appendLine("# DiceBot ${plan.totalDays}-Day Compounding Goal Report")
        sb.appendLine("# Coin,$coinSymbol,Starting Bankroll,${fmtCsvNumber(plan.startingBankroll)},Daily Target,$pctLabel,Start Date,${formatEpochDayIso(plan.startEpochDay)}")
        sb.appendLine("# Achieved Days,$achievedDays/${plan.totalDays},Logged Days,$loggedDays,Final Target,${fmtCsvNumber(finalTarget)},Latest Actual,${latestLogged?.actualAchieved?.let(::fmtCsvNumber) ?: ""}")
        sb.appendLine("Day,Scheduled Date,Starting Balance ($coinSymbol),Daily Target (+$pctLabel),Ending Balance ($coinSymbol),Actual Achieved ($coinSymbol),Actual Achieved Date,Variance ($coinSymbol),Status")
        schedule.forEach { row ->
            val actualStr = row.actualAchieved?.let(::fmtCsvNumber) ?: ""
            val actualDateStr = row.achievedEpochDay?.let(::formatEpochDayIso) ?: ""
            val varianceStr = row.actualAchieved?.let { fmtCsvNumber(it - row.endingBalance) } ?: ""
            sb.append(row.day).append(',')
                .append(formatEpochDayIso(row.scheduledEpochDay)).append(',')
                .append(fmtCsvNumber(row.startingBalance)).append(',')
                .append(fmtCsvNumber(row.dailyTargetProfit)).append(',')
                .append(fmtCsvNumber(row.endingBalance)).append(',')
                .append(actualStr).append(',')
                .append(actualDateStr).append(',')
                .append(varianceStr).append(',')
                .appendLine(row.status.label)
        }
        return sb.toString()
    }

    fun buildSummaryReportText(
        plan: GoalPlanState,
        coinSymbol: String,
        todayDay: Long = todayEpochDay(),
    ): String {
        val schedule = buildSchedule(plan, todayDay)
        val pctLabel = formatPercent(plan.dailyTargetPercent)
        val achievedCount = schedule.count { it.status == GoalDayStatus.ACHIEVED }
        val loggedRows = schedule.filter { it.actualAchieved != null }
        val latestLogged = loggedRows.lastOrNull()
        val completionPct = if (schedule.isEmpty()) 0.0 else (achievedCount * 100.0) / schedule.size
        val finalTarget = schedule.lastOrNull()?.endingBalance ?: plan.startingBankroll

        return buildString {
            appendLine("=== ${plan.totalDays}-Day Compounding Goal Report ===")
            appendLine("Start Date: ${formatEpochDayIso(plan.startEpochDay)}")
            appendLine("Starting Bankroll: ${formatCompactAmount(plan.startingBankroll)} $coinSymbol")
            appendLine("Daily Target: +$pctLabel")
            appendLine("Final Day ${plan.totalDays} Target: ${formatCompactAmount(finalTarget)} $coinSymbol")
            appendLine("Progress: $achievedCount / ${plan.totalDays} days achieved (${String.format(Locale.US, "%.1f", completionPct)}%)")
            if (latestLogged != null && latestLogged.actualAchieved != null) {
                val delta = latestLogged.actualAchieved - latestLogged.endingBalance
                val deltaSign = if (delta >= 0.0) "+" else ""
                appendLine(
                    "Latest Logged: Day ${latestLogged.day} = ${formatCompactAmount(latestLogged.actualAchieved)} $coinSymbol " +
                        "(Target ${formatCompactAmount(latestLogged.endingBalance)}, Variance $deltaSign${formatCompactAmount(delta)}) " +
                        "on ${latestLogged.achievedEpochDay?.let(::formatEpochDayIso) ?: "N/A"}",
                )
            }
            appendLine()
            appendLine("--- Key Milestones ---")
            listOf(7, 30, 90, 180, plan.totalDays).distinct().filter { it in 1..schedule.size }.forEach { d ->
                val r = schedule[d - 1]
                val actualPart = r.actualAchieved?.let {
                    " | Actual: ${formatCompactAmount(it)} (${r.achievedDateLabel ?: ""})"
                } ?: ""
                appendLine("Day $d (${r.scheduledDateLabel}): Target ${formatCompactAmount(r.endingBalance)} $coinSymbol$actualPart [${r.status.label}]")
            }
            if (loggedRows.isNotEmpty()) {
                appendLine()
                appendLine("--- Logged Days (${loggedRows.size}) ---")
                loggedRows.forEach { r ->
                    val actual = r.actualAchieved ?: 0.0
                    val delta = actual - r.endingBalance
                    val sign = if (delta >= 0.0) "+" else ""
                    appendLine(
                        "Day ${r.day} (${r.scheduledDateLabel}) | Target: ${formatCompactAmount(r.endingBalance)} | " +
                            "Actual: ${formatCompactAmount(actual)} ($sign${formatCompactAmount(delta)}) | " +
                            "Hit: ${r.achievedDateLabel ?: "-"} | ${r.status.label}",
                    )
                }
            }
        }
    }

    private fun fmtCsvNumber(value: Double): String {
        if (!value.isFinite()) return "0.00"
        return String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
    }
}

object GoalPlanCodec {

    fun encode(plan: GoalPlanState): String {
        return try {
            val safeBankroll = if (plan.startingBankroll.isFinite() && plan.startingBankroll > 0.0) plan.startingBankroll else 100.0
            val safePct = if (plan.dailyTargetPercent.isFinite() && plan.dailyTargetPercent > 0.0) plan.dailyTargetPercent else 3.0
            buildString {
                append('{')
                append("\"startingBankroll\":").append(formatDouble(safeBankroll)).append(',')
                append("\"dailyTargetPercent\":").append(formatDouble(safePct)).append(',')
                append("\"totalDays\":").append(plan.totalDays.coerceIn(1, 365)).append(',')
                append("\"startEpochDay\":").append(plan.startEpochDay).append(',')
                append("\"logs\":[")
                var first = true
                plan.logsByDay.toSortedMap().forEach { (day, entry) ->
                    if (entry.actualAchieved != null || entry.achievedEpochDay != null) {
                        if (!first) append(',')
                        first = false
                        append("{\"day\":").append(day)
                        entry.actualAchieved?.takeIf { it.isFinite() && it >= 0.0 }?.let { amt ->
                            append(",\"actual\":").append(formatDouble(amt))
                        }
                        entry.achievedEpochDay?.let { dt ->
                            append(",\"date\":").append(dt)
                        }
                        append('}')
                    }
                }
                append("]}")
            }
        } catch (_: Exception) {
            ""
        }
    }

    fun decode(raw: String?): GoalPlanState? {
        if (raw.isNullOrBlank()) return null
        return try {
            val bankroll = extractDouble(raw, "startingBankroll")?.takeIf { it.isFinite() && it > 0.0 } ?: 100.0
            val pct = extractDouble(raw, "dailyTargetPercent")?.takeIf { it.isFinite() && it > 0.0 } ?: 3.0
            val days = extractLong(raw, "totalDays")?.toInt()?.coerceIn(1, 365) ?: 365
            val startDay = extractLong(raw, "startEpochDay") ?: GoalTrackerEngine.todayEpochDay()

            val logs = mutableMapOf<Int, GoalDayLog>()
            val logsKeyIdx = raw.indexOf("\"logs\"")
            if (logsKeyIdx >= 0) {
                val arrStart = raw.indexOf('[', logsKeyIdx)
                val arrEnd = raw.lastIndexOf(']')
                if (arrStart >= 0 && arrEnd > arrStart) {
                    val body = raw.substring(arrStart + 1, arrEnd)
                    var cursor = 0
                    while (cursor < body.length) {
                        val objStart = body.indexOf('{', cursor)
                        if (objStart < 0) break
                        val objEnd = body.indexOf('}', objStart)
                        if (objEnd < 0) break
                        val obj = body.substring(objStart, objEnd + 1)
                        val day = extractLong(obj, "day")?.toInt()
                        if (day != null && day in 1..365) {
                            val actual = extractDouble(obj, "actual")?.takeIf { it.isFinite() && it >= 0.0 }
                            val date = extractLong(obj, "date")
                            if (actual != null || date != null) {
                                logs[day] = GoalDayLog(day = day, actualAchieved = actual, achievedEpochDay = date)
                            }
                        }
                        cursor = objEnd + 1
                    }
                }
            }
            GoalPlanState(
                startingBankroll = bankroll,
                dailyTargetPercent = pct,
                totalDays = days,
                startEpochDay = startDay,
                logsByDay = logs,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun formatDouble(v: Double): String {
        return String.format(Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
    }

    private fun extractDouble(json: String, key: String): Double? {
        val token = "\"$key\""
        var idx = json.indexOf(token)
        if (idx < 0) return null
        idx = json.indexOf(':', idx + token.length)
        if (idx < 0) return null
        idx++
        while (idx < json.length && json[idx].isWhitespace()) idx++
        val start = idx
        while (idx < json.length && (json[idx].isDigit() || json[idx] in ".-+eE")) idx++
        if (idx <= start) return null
        return json.substring(start, idx).toDoubleOrNull()
    }

    private fun extractLong(json: String, key: String): Long? {
        return extractDouble(json, key)?.toLong()
    }
}
