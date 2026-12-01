package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.GoalDayRow
import com.example.engine.GoalTrackerEngine
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val ChartTargetEmerald = Color(0xFF22C55E)
private val ChartActualCyan = Color(0xFF38BDF8)
private val ChartBehindAmber = Color(0xFFF59E0B)
private val ChartHeaderGreen = Color(0xFF2E5B32)

private enum class GoalChartRange(val label: String) {
    LOGGED("Logged"),
    D30("30d"),
    D90("90d"),
    ALL("365d"),
}

private enum class GoalChartMetric(val label: String) {
    BALANCE("Balance"),
    DAILY_TARGET("Daily +"),
}

/**
 * Interactive dual-series area/line progress chart comparing Actual Achieved vs Daily Financial Target
 * over the 365-day compounding period, with touch scrubbing, range presets, and log/linear scaling.
 */
@Composable
fun GoalProgressChartCard(
    schedule: List<GoalDayRow>,
    coinSymbol: String,
    dailyTargetPercent: Double,
    onExportReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (schedule.isEmpty()) return

    val extra = LocalDiceBotColors.current
    var selectedRange by remember { mutableStateOf(GoalChartRange.ALL) }
    var selectedMetric by remember { mutableStateOf(GoalChartMetric.BALANCE) }
    var useLogScale by remember { mutableStateOf(true) }
    var inspectedIndex by remember(schedule.size, selectedRange) { mutableStateOf<Int?>(null) }

    val chartRows = remember(schedule, selectedRange) {
        when (selectedRange) {
            GoalChartRange.ALL -> schedule
            GoalChartRange.D30 -> schedule.take(min(30, schedule.size))
            GoalChartRange.D90 -> schedule.take(min(90, schedule.size))
            GoalChartRange.LOGGED -> {
                val lastLoggedDay = schedule.lastOrNull { it.actualAchieved != null }?.day ?: 14
                val windowEnd = (lastLoggedDay + 7).coerceIn(min(14, schedule.size), schedule.size)
                schedule.take(windowEnd)
            }
        }
    }

    val loggedCount = remember(chartRows) { chartRows.count { it.actualAchieved != null } }
    val activeRow = remember(chartRows, inspectedIndex) {
        val idx = inspectedIndex
        if (idx != null && idx in chartRows.indices) {
            chartRows[idx]
        } else {
            chartRows.lastOrNull { it.actualAchieved != null } ?: chartRows.last()
        }
    }

    // Value selectors for Balance vs Daily Profit comparison
    fun targetValueOf(row: GoalDayRow): Double = when (selectedMetric) {
        GoalChartMetric.BALANCE -> row.endingBalance
        GoalChartMetric.DAILY_TARGET -> row.dailyTargetProfit
    }

    fun actualValueOf(row: GoalDayRow): Double? {
        val actual = row.actualAchieved ?: return null
        return when (selectedMetric) {
            GoalChartMetric.BALANCE -> actual
            GoalChartMetric.DAILY_TARGET -> (actual - row.startingBalance).coerceAtLeast(0.0)
        }
    }

    val valueBounds = remember(chartRows, selectedMetric, useLogScale) {
        var minV = Double.POSITIVE_INFINITY
        var maxV = Double.NEGATIVE_INFINITY
        chartRows.forEach { r ->
            val t = targetValueOf(r)
            if (t.isFinite() && t >= 0.0) {
                minV = min(minV, t)
                maxV = max(maxV, t)
            }
            val a = actualValueOf(r)
            if (a != null && a.isFinite() && a >= 0.0) {
                minV = min(minV, a)
                maxV = max(maxV, a)
            }
        }
        if (!minV.isFinite() || !maxV.isFinite()) {
            minV = 0.0
            maxV = 100.0
        }
        if (maxV <= minV) {
            maxV = minV + max(1.0, minV * 0.1)
        }
        val floor = if (useLogScale) max(minV, 0.0001) else max(0.0, minV * 0.92)
        val ceiling = maxV * 1.06
        Pair(floor, max(ceiling, floor + 0.0001))
    }

    fun normalizeY(value: Double, floor: Double, ceiling: Double): Float {
        if (!value.isFinite()) return 0f
        return if (useLogScale) {
            val lMin = ln(max(floor, 0.0001))
            val lMax = ln(max(ceiling, floor * 1.01))
            val lVal = ln(max(value, floor))
            ((lVal - lMin) / max(1e-9, lMax - lMin)).toFloat().coerceIn(0f, 1f)
        } else {
            ((value - floor) / max(1e-9, ceiling - floor)).toFloat().coerceIn(0f, 1f)
        }
    }

    val yAxisLabels = remember(valueBounds, useLogScale) {
        val (floor, ceiling) = valueBounds
        val mid = if (useLogScale) {
            kotlin.math.exp((ln(max(floor, 0.0001)) + ln(max(ceiling, floor * 1.01))) / 2.0)
        } else {
            (floor + ceiling) / 2.0
        }
        listOf(
            GoalTrackerEngine.formatCompactAmount(ceiling),
            GoalTrackerEngine.formatCompactAmount(mid),
            GoalTrackerEngine.formatCompactAmount(floor),
        )
    }

    val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val cursorColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("goal_progress_chart_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header + Export Report button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.ShowChart,
                        contentDescription = "Goal Progress Chart",
                        tint = ChartActualCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "Actual vs Target Progress",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Drag chart to inspect • $loggedCount/${chartRows.size} days logged",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = extra.mutedText,
                        )
                    }
                }

                Surface(
                    onClick = onExportReport,
                    shape = RoundedCornerShape(8.dp),
                    color = ChartHeaderGreen,
                    modifier = Modifier.testTag("goal_chart_export_report_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Export Goal Report",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Export Report",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }
                }
            }

            // Range + Metric + Scale Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GoalChartRange.entries.forEach { range ->
                    val selected = selectedRange == range
                    Surface(
                        onClick = {
                            selectedRange = range
                            inspectedIndex = null
                        },
                        shape = RoundedCornerShape(7.dp),
                        color = if (selected) ChartHeaderGreen else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp)
                            .testTag("goal_chart_range_${range.name}"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = range.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Surface(
                    onClick = {
                        selectedMetric = if (selectedMetric == GoalChartMetric.BALANCE) {
                            GoalChartMetric.DAILY_TARGET
                        } else {
                            GoalChartMetric.BALANCE
                        }
                    },
                    shape = RoundedCornerShape(7.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .height(26.dp)
                        .testTag("goal_chart_metric_toggle"),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 7.dp),
                    ) {
                        Text(
                            text = selectedMetric.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                        )
                    }
                }

                Surface(
                    onClick = { useLogScale = !useLogScale },
                    shape = RoundedCornerShape(7.dp),
                    color = if (useLogScale) ChartActualCyan.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (useLogScale) ChartActualCyan.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .height(26.dp)
                        .testTag("goal_chart_scale_toggle"),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 7.dp),
                    ) {
                        Text(
                            text = if (useLogScale) "Log" else "Lin",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                            color = if (useLogScale) ChartActualCyan else extra.mutedText,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Live Inspected Tooltip Strip
            val activeTargetVal = targetValueOf(activeRow)
            val activeActualVal = actualValueOf(activeRow)
            val variance = activeActualVal?.let { it - activeTargetVal }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Day ${activeRow.day} • ${activeRow.scheduledDateLabel}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = "Target: ${GoalTrackerEngine.formatCompactAmount(activeTargetVal)} $coinSymbol",
                            style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                            color = ChartTargetEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (activeActualVal != null) {
                                "Actual: ${GoalTrackerEngine.formatCompactAmount(activeActualVal)} $coinSymbol"
                            } else {
                                "Actual: Not logged"
                            },
                            style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                            color = if (activeActualVal != null) ChartActualCyan else extra.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subLine = when {
                            variance != null -> {
                                val sign = if (variance >= 0.0) "+" else ""
                                val hitDate = activeRow.achievedDateLabel?.let { " • Hit $it" } ?: ""
                                "$sign${GoalTrackerEngine.formatCompactAmount(variance)}$hitDate"
                            }
                            else -> "+${GoalTrackerEngine.formatPercent(dailyTargetPercent)} daily plan"
                        }
                        val subColor = when {
                            variance == null -> extra.mutedText
                            variance >= -1e-6 -> ChartTargetEmerald
                            else -> ChartBehindAmber
                        }
                        Text(
                            text = subLine,
                            style = MonoNumericStyle.copy(fontSize = 9.5.sp),
                            color = subColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Chart Canvas + Y-Axis labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .width(52.dp)
                        .height(172.dp)
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    yAxisLabels.forEach { label ->
                        Text(
                            text = label,
                            style = MonoNumericStyle.copy(fontSize = 9.sp),
                            color = extra.mutedText,
                            maxLines = 1,
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(172.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                        .pointerInput(chartRows) {
                            detectTapGestures { offset ->
                                if (size.width > 0 && chartRows.isNotEmpty()) {
                                    val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    inspectedIndex = (ratio * (chartRows.size - 1)).roundToInt()
                                        .coerceIn(0, chartRows.lastIndex)
                                }
                            }
                        }
                        .pointerInput(chartRows) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                if (size.width > 0 && chartRows.isNotEmpty()) {
                                    val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    inspectedIndex = (ratio * (chartRows.size - 1)).roundToInt()
                                        .coerceIn(0, chartRows.lastIndex)
                                }
                            }
                        }
                        .testTag("goal_progress_chart_canvas"),
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val padLeft = 8f
                        val padRight = 8f
                        val padTop = 10f
                        val padBottom = 10f
                        val plotW = (size.width - padLeft - padRight).coerceAtLeast(1f)
                        val plotH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                        val (floor, ceiling) = valueBounds

                        fun xForIndex(i: Int): Float {
                            if (chartRows.size <= 1) return padLeft + plotW / 2f
                            return padLeft + (i.toFloat() / (chartRows.size - 1).toFloat()) * plotW
                        }

                        fun yForValue(v: Double): Float {
                            val norm = normalizeY(v, floor, ceiling)
                            return padTop + plotH * (1f - norm)
                        }

                        // Horizontal dashed gridlines
                        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                        listOf(0f, 0.5f, 1f).forEach { frac ->
                            val y = padTop + plotH * frac
                            drawLine(
                                color = gridLineColor,
                                start = Offset(padLeft, y),
                                end = Offset(size.width - padRight, y),
                                strokeWidth = 1.2f,
                                pathEffect = dash,
                            )
                        }

                        // 1. Target Area & Line Path (Emerald)
                        val targetLine = Path()
                        val targetArea = Path()
                        chartRows.forEachIndexed { i, row ->
                            val x = xForIndex(i)
                            val y = yForValue(targetValueOf(row))
                            if (i == 0) {
                                targetLine.moveTo(x, y)
                                targetArea.moveTo(x, padTop + plotH)
                                targetArea.lineTo(x, y)
                            } else {
                                targetLine.lineTo(x, y)
                                targetArea.lineTo(x, y)
                            }
                            if (i == chartRows.lastIndex) {
                                targetArea.lineTo(x, padTop + plotH)
                                targetArea.close()
                            }
                        }

                        drawPath(
                            path = targetArea,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    ChartTargetEmerald.copy(alpha = 0.24f),
                                    ChartTargetEmerald.copy(alpha = 0.02f),
                                ),
                                startY = padTop,
                                endY = padTop + plotH,
                            ),
                        )
                        drawPath(
                            path = targetLine,
                            color = ChartTargetEmerald,
                            style = Stroke(
                                width = 2.6f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 6f), 0f),
                            ),
                        )

                        // 2. Actual Achieved Area & Solid Line Path (Cyan)
                        val actualPoints = chartRows.mapIndexedNotNull { idx, row ->
                            actualValueOf(row)?.let { v -> Triple(idx, xForIndex(idx), yForValue(v)) }
                        }

                        if (actualPoints.size >= 2) {
                            val actualLine = Path()
                            val actualArea = Path()
                            actualPoints.forEachIndexed { pIdx, (_, x, y) ->
                                if (pIdx == 0) {
                                    actualLine.moveTo(x, y)
                                    actualArea.moveTo(x, padTop + plotH)
                                    actualArea.lineTo(x, y)
                                } else {
                                    actualLine.lineTo(x, y)
                                    actualArea.lineTo(x, y)
                                }
                                if (pIdx == actualPoints.lastIndex) {
                                    actualArea.lineTo(x, padTop + plotH)
                                    actualArea.close()
                                }
                            }
                            drawPath(
                                path = actualArea,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        ChartActualCyan.copy(alpha = 0.30f),
                                        ChartActualCyan.copy(alpha = 0.03f),
                                    ),
                                    startY = padTop,
                                    endY = padTop + plotH,
                                ),
                            )
                            drawPath(
                                path = actualLine,
                                color = ChartActualCyan,
                                style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }

                        // Plot markers for logged days when zoomed or few points
                        if (actualPoints.size <= 45) {
                            actualPoints.forEach { (_, x, y) ->
                                drawCircle(color = ChartActualCyan, radius = 4.2f, center = Offset(x, y))
                            }
                        } else if (actualPoints.isNotEmpty()) {
                            val (_, lx, ly) = actualPoints.last()
                            drawCircle(color = ChartActualCyan, radius = 5f, center = Offset(lx, ly))
                        }

                        // 3. Interactive Scrubber Cursor
                        val focusIdx = inspectedIndex ?: chartRows.indexOfFirst { it.day == activeRow.day }.coerceAtLeast(0)
                        if (focusIdx in chartRows.indices) {
                            val cx = xForIndex(focusIdx)
                            val row = chartRows[focusIdx]
                            drawLine(
                                color = cursorColor,
                                start = Offset(cx, padTop),
                                end = Offset(cx, padTop + plotH),
                                strokeWidth = 1.6f,
                            )
                            val ty = yForValue(targetValueOf(row))
                            drawCircle(color = ChartTargetEmerald, radius = 5.5f, center = Offset(cx, ty))
                            actualValueOf(row)?.let { av ->
                                val ay = yForValue(av)
                                drawCircle(color = Color.White, radius = 7f, center = Offset(cx, ay))
                                drawCircle(color = ChartActualCyan, radius = 4.8f, center = Offset(cx, ay))
                            }
                        }
                    }
                }
            }

            // X-Axis Day Markers + Legend
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 58.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val firstDay = chartRows.first().day
                val midDay = chartRows[chartRows.size / 2].day
                val lastDay = chartRows.last().day
                Text("Day $firstDay", style = MonoNumericStyle.copy(fontSize = 9.sp), color = extra.mutedText)
                Text("Day $midDay", style = MonoNumericStyle.copy(fontSize = 9.sp), color = extra.mutedText)
                Text("Day $lastDay", style = MonoNumericStyle.copy(fontSize = 9.sp), color = extra.mutedText)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendChip(color = ChartTargetEmerald, label = "Daily Target")
                    LegendChip(color = ChartActualCyan, label = "Actual Achieved")
                }
                Text(
                    text = if (useLogScale) "Log scale" else "Linear scale",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = extra.mutedText,
                )
            }
        }
    }
}

@Composable
private fun LegendChip(color: Color, label: String) {
    val extra = LocalDiceBotColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
            color = extra.mutedText,
        )
    }
}
