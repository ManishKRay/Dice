package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppSettings
import com.example.engine.GoalDayRow
import com.example.engine.GoalDayStatus
import com.example.engine.GoalPlanState
import com.example.engine.GoalTrackerEngine
import com.example.ui.components.CompactNumericInput
import com.example.ui.components.GoalProgressChartCard
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val GoalHeaderGreen = Color(0xFF2E5B32)
private val GoalAchievedGreen = Color(0xFF22C55E)
private val GoalPartialBlue = Color(0xFF38BDF8)
private val GoalMissedAmber = Color(0xFFF59E0B)

private enum class GoalFilter(val label: String) {
    ALL("All 365"),
    NEXT_30("Next 30"),
    ACHIEVED("Achieved"),
    PENDING("Pending"),
}

@Composable
fun GoalTrackerScreen(
    settings: AppSettings,
    goalPlan: GoalPlanState,
    onUpdateGoalConfig: (startingBankroll: Double, dailyTargetPercent: Double, totalDays: Int, startEpochDay: Long) -> Unit,
    onLogGoalDay: (day: Int, actualAchieved: Double?, achievedEpochDay: Long?) -> Unit,
    onClearAllGoalLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coin = settings.selectedCoin.symbol

    var bankrollText by remember(goalPlan.startingBankroll) {
        mutableStateOf(
            if (goalPlan.startingBankroll == goalPlan.startingBankroll.toLong().toDouble()) {
                goalPlan.startingBankroll.toLong().toString()
            } else {
                goalPlan.startingBankroll.toString()
            },
        )
    }
    var dailyPctText by remember(goalPlan.dailyTargetPercent) {
        mutableStateOf(
            if (goalPlan.dailyTargetPercent == goalPlan.dailyTargetPercent.toInt().toDouble()) {
                goalPlan.dailyTargetPercent.toInt().toString()
            } else {
                goalPlan.dailyTargetPercent.toString()
            },
        )
    }
    var daysText by remember(goalPlan.totalDays) {
        mutableStateOf(goalPlan.totalDays.toString())
    }
    var selectedFilter by remember { mutableStateOf(GoalFilter.ALL) }
    var editingRow by remember { mutableStateOf<GoalDayRow?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            try {
                val csv = GoalTrackerEngine.buildCsvReport(goalPlan, coin)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Saved ${goalPlan.totalDays}-day Goal CSV report", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "CSV export failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val txtExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) {
            try {
                val report = GoalTrackerEngine.buildSummaryReportText(goalPlan, coin)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(report.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Saved Goal summary report", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Report export failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val schedule = remember(goalPlan) { goalPlan.rows }
    val achievedCount = remember(schedule) { schedule.count { it.status == GoalDayStatus.ACHIEVED } }
    val finalTarget = remember(schedule) { schedule.lastOrNull()?.endingBalance ?: goalPlan.startingBankroll }
    val nextRow = remember(schedule) { schedule.firstOrNull { it.status != GoalDayStatus.ACHIEVED } }

    val visibleRows = remember(schedule, selectedFilter, nextRow) {
        when (selectedFilter) {
            GoalFilter.ALL -> schedule
            GoalFilter.NEXT_30 -> {
                val startIdx = ((nextRow?.day ?: 1) - 1).coerceAtLeast(0)
                schedule.drop(startIdx).take(30)
            }
            GoalFilter.ACHIEVED -> schedule.filter { it.status == GoalDayStatus.ACHIEVED }
            GoalFilter.PENDING -> schedule.filter { it.status != GoalDayStatus.ACHIEVED }
        }
    }

    val tableScrollState = rememberScrollState()

    fun applyConfig() {
        try {
            focusManager.clearFocus(force = true)
        } catch (_: Exception) {
        }
        val b = bankrollText.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: goalPlan.startingBankroll
        val p = dailyPctText.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: goalPlan.dailyTargetPercent
        val d = daysText.trim().toIntOrNull()?.coerceIn(1, 365) ?: goalPlan.totalDays
        onUpdateGoalConfig(b, p, d, goalPlan.startEpochDay)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 640.dp)
            .testTag("goal_tracker_screen"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. Goal Setup & Summary Card
        item(key = "goal_setup_card") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.Flag,
                                contentDescription = "Goal Tracker",
                                tint = GoalAchievedGreen,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Column {
                                Text(
                                    text = "${goalPlan.totalDays}-Day Compounding Goal",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Start ${GoalTrackerEngine.formatEpochDayShort(goalPlan.startEpochDay)} • +${GoalTrackerEngine.formatPercent(goalPlan.dailyTargetPercent)} daily target ($coin)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extra.mutedText,
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                onClick = { showExportDialog = true },
                                shape = RoundedCornerShape(8.dp),
                                color = GoalHeaderGreen,
                                modifier = Modifier.testTag("goal_header_export_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = "Export Goal Report",
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "Export",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                    )
                                }
                            }

                            Surface(
                                onClick = onClearAllGoalLogs,
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.testTag("goal_reset_logs_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Clear achieved logs",
                                        tint = extra.mutedText,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "Clear",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    // Inputs: Starting Bankroll, Daily Target %, Days
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1.3f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Bankroll ($coin)", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                            CompactNumericInput(
                                value = bankrollText,
                                onValueChange = { next ->
                                    bankrollText = next.filter { it.isDigit() || it == '.' }.take(12)
                                },
                                suffix = coin,
                                testTag = "goal_bankroll_input",
                            )
                        }
                        Column(modifier = Modifier.weight(0.95f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Daily %", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                            CompactNumericInput(
                                value = dailyPctText,
                                onValueChange = { next ->
                                    dailyPctText = next.filter { it.isDigit() || it == '.' }.take(6)
                                },
                                suffix = "%",
                                testTag = "goal_daily_pct_input",
                            )
                        }
                        Column(modifier = Modifier.weight(0.85f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Days", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                            CompactNumericInput(
                                value = daysText,
                                onValueChange = { next ->
                                    daysText = next.filter { it.isDigit() }.take(3)
                                },
                                suffix = "d",
                                testTag = "goal_days_input",
                            )
                        }
                    }

                    // Quick % Presets + Live Balance + Apply
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(1.0, 2.0, 3.0, 5.0, 10.0).forEach { pct ->
                            val selected = kotlin.math.abs(goalPlan.dailyTargetPercent - pct) < 0.01
                            Surface(
                                onClick = {
                                    dailyPctText = pct.toInt().toString()
                                    val b = bankrollText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: goalPlan.startingBankroll
                                    val d = daysText.toIntOrNull()?.coerceIn(1, 365) ?: goalPlan.totalDays
                                    onUpdateGoalConfig(b, pct, d, goalPlan.startEpochDay)
                                },
                                shape = RoundedCornerShape(7.dp),
                                color = if (selected) GoalHeaderGreen else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(28.dp)
                                    .testTag("goal_pct_${pct.toInt()}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "+${pct.toInt()}%",
                                        style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (settings.balance > 0.0) {
                            OutlinedButton(
                                onClick = {
                                    bankrollText = GoalTrackerEngine.formatCompactAmount(settings.balance).replace(",", "")
                                    onUpdateGoalConfig(
                                        settings.balance,
                                        dailyPctText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: goalPlan.dailyTargetPercent,
                                        daysText.toIntOrNull()?.coerceIn(1, 365) ?: goalPlan.totalDays,
                                        goalPlan.startEpochDay,
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .testTag("goal_use_live_balance_button"),
                            ) {
                                Text(
                                    text = "Use Live (${GoalTrackerEngine.formatCompactAmount(settings.balance)})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Button(
                            onClick = { applyConfig() },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GoalHeaderGreen),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .testTag("goal_apply_plan_button"),
                        ) {
                            Icon(Icons.Default.TrendingUp, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Update Plan",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                    }

                    // KPI Summary Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GoalKpiPill(
                            label = "Day ${goalPlan.totalDays} Target",
                            value = "${GoalTrackerEngine.formatCompactAmount(finalTarget)} $coin",
                            accent = GoalAchievedGreen,
                            modifier = Modifier.weight(1.2f),
                        )
                        GoalKpiPill(
                            label = "Achieved",
                            value = "$achievedCount / ${goalPlan.totalDays}",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(0.9f),
                        )
                        GoalKpiPill(
                            label = "Next Target",
                            value = nextRow?.let { "D${it.day}: ${GoalTrackerEngine.formatCompactAmount(it.endingBalance)}" } ?: "Done!",
                            accent = GoalPartialBlue,
                            modifier = Modifier.weight(1.1f),
                        )
                    }

                    // 1-Tap Log Live Balance for Next Day
                    if (nextRow != null) {
                        Surface(
                            onClick = { editingRow = nextRow },
                            shape = RoundedCornerShape(9.dp),
                            color = GoalHeaderGreen.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, GoalAchievedGreen.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("goal_log_next_day_button"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Day ${nextRow.day} • ${nextRow.scheduledDateLabel}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = GoalAchievedGreen,
                                    )
                                    Text(
                                        text = "Target: ${GoalTrackerEngine.formatCompactAmount(nextRow.endingBalance)} $coin (+${GoalTrackerEngine.formatCompactAmount(nextRow.dailyTargetProfit)})",
                                        style = MonoNumericStyle.copy(fontSize = 11.sp),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Log Day Progress",
                                        tint = GoalAchievedGreen,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Log Day ${nextRow.day}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = GoalAchievedGreen,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Interactive Visual Progress Chart (Actual Achieved vs Daily Targets over 365 Days)
        item(key = "goal_progress_chart") {
            GoalProgressChartCard(
                schedule = schedule,
                coinSymbol = coin,
                dailyTargetPercent = goalPlan.dailyTargetPercent,
                onExportReport = { showExportDialog = true },
            )
        }

        // 3. Filter Bar
        item(key = "goal_filter_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GoalFilter.entries.forEach { filter ->
                    val selected = selectedFilter == filter
                    Surface(
                        onClick = { selectedFilter = filter },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) GoalHeaderGreen else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (selected) GoalHeaderGreen else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .testTag("goal_filter_${filter.name}"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // 3. Spreadsheet-Style Header Bar (matching Screenshot 2 green header!)
        item(key = "goal_table_header") {
            Surface(
                shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
                color = GoalHeaderGreen,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(tableScrollState)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeaderCell("Day", width = 66.dp, align = TextAlign.Start)
                    HeaderCell("Starting Balance", width = 104.dp, align = TextAlign.End)
                    HeaderCell("Daily Target (+${GoalTrackerEngine.formatPercent(goalPlan.dailyTargetPercent)})", width = 114.dp, align = TextAlign.End)
                    HeaderCell("Ending Balance", width = 104.dp, align = TextAlign.End)
                    HeaderCell("Actual Achieved", width = 116.dp, align = TextAlign.End)
                    HeaderCell("Status", width = 88.dp, align = TextAlign.Center)
                }
            }
        }

        // 4. Virtualized 365-Day Rows
        if (visibleRows.isEmpty()) {
            item(key = "goal_empty_filter") {
                Surface(
                    shape = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No days match this filter yet. Tap any day to log your achieved balance & date.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedText,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(visibleRows, key = { it.day }) { row ->
                val isEven = row.day % 2 == 0
                val rowBg = when {
                    row.status == GoalDayStatus.ACHIEVED -> GoalAchievedGreen.copy(alpha = 0.08f)
                    row.status == GoalDayStatus.TODAY -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    isEven -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                    else -> MaterialTheme.colorScheme.surface
                }
                val statusColor = when (row.status) {
                    GoalDayStatus.ACHIEVED -> GoalAchievedGreen
                    GoalDayStatus.PARTIAL -> GoalPartialBlue
                    GoalDayStatus.TODAY -> MaterialTheme.colorScheme.primary
                    GoalDayStatus.MISSED -> GoalMissedAmber
                    GoalDayStatus.PENDING -> extra.mutedText
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(rowBg)
                        .clickable { editingRow = row }
                        .testTag("goal_day_row_${row.day}"),
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(tableScrollState)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Day + Scheduled Target Date
                        Column(modifier = Modifier.width(66.dp)) {
                            Text(
                                text = "Day ${row.day}",
                                style = MonoNumericStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                text = row.scheduledDateLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = extra.mutedText,
                                maxLines = 1,
                            )
                        }

                        // Starting Balance
                        Text(
                            text = GoalTrackerEngine.formatCompactAmount(row.startingBalance),
                            style = MonoNumericStyle.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.width(104.dp),
                        )

                        // Daily Target (+%)
                        Text(
                            text = "+${GoalTrackerEngine.formatCompactAmount(row.dailyTargetProfit)}",
                            style = MonoNumericStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                            color = GoalAchievedGreen,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.width(114.dp),
                        )

                        // Ending Balance
                        Text(
                            text = GoalTrackerEngine.formatCompactAmount(row.endingBalance),
                            style = MonoNumericStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.width(104.dp),
                        )

                        // Actual Achieved + Actual Achieved Date
                        Column(
                            modifier = Modifier.width(116.dp),
                            horizontalAlignment = Alignment.End,
                        ) {
                            Text(
                                text = row.actualAchieved?.let { GoalTrackerEngine.formatCompactAmount(it) } ?: "Tap to log",
                                style = MonoNumericStyle.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = if (row.actualAchieved != null) FontWeight.Bold else FontWeight.Normal,
                                ),
                                color = if (row.actualAchieved != null) statusColor else extra.mutedText.copy(alpha = 0.7f),
                                maxLines = 1,
                            )
                            if (row.achievedDateLabel != null) {
                                Text(
                                    text = "Hit ${row.achievedDateLabel}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = statusColor.copy(alpha = 0.9f),
                                    maxLines = 1,
                                )
                            }
                        }

                        // Status Pill
                        Box(
                            modifier = Modifier.width(88.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = statusColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
                            ) {
                                Text(
                                    text = row.status.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                                    color = statusColor,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                    HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                }
            }
        }
    }

    val targetRow = editingRow
    if (targetRow != null) {
        GoalDayLogDialog(
            row = targetRow,
            liveBalance = settings.balance,
            coinSymbol = coin,
            onDismiss = { editingRow = null },
            onSave = { actual, achievedDay ->
                editingRow = null
                onLogGoalDay(targetRow.day, actual, achievedDay)
            },
            onClear = {
                editingRow = null
                onLogGoalDay(targetRow.day, null, null)
            },
        )
    }

    if (showExportDialog) {
        ExportGoalReportDialog(
            totalDays = goalPlan.totalDays,
            achievedCount = achievedCount,
            loggedCount = goalPlan.logsByDay.size,
            coinSymbol = coin,
            onDismiss = { showExportDialog = false },
            onSaveCsv = {
                showExportDialog = false
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                csvExportLauncher.launch("goal_report_${goalPlan.totalDays}d_$stamp.csv")
            },
            onSaveTxt = {
                showExportDialog = false
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                txtExportLauncher.launch("goal_summary_${goalPlan.totalDays}d_$stamp.txt")
            },
            onShareSummary = {
                showExportDialog = false
                try {
                    val report = GoalTrackerEngine.buildSummaryReportText(goalPlan, coin)
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "${goalPlan.totalDays}-Day Compounding Goal Report ($coin)")
                        putExtra(Intent.EXTRA_TEXT, report)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Goal Report"))
                } catch (e: Exception) {
                    Toast.makeText(context, "Share failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            },
            onCopySummary = {
                showExportDialog = false
                val report = GoalTrackerEngine.buildSummaryReportText(goalPlan, coin)
                clipboardManager.setText(AnnotatedString(report))
                Toast.makeText(context, "Goal report copied to clipboard", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun ExportGoalReportDialog(
    totalDays: Int,
    achievedCount: Int,
    loggedCount: Int,
    coinSymbol: String,
    onDismiss: () -> Unit,
    onSaveCsv: () -> Unit,
    onSaveTxt: () -> Unit,
    onShareSummary: () -> Unit,
    onCopySummary: () -> Unit,
) {
    val extra = LocalDiceBotColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Export Goal Report",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = "$totalDays-day schedule ($coinSymbol) • $achievedCount achieved, $loggedCount logged",
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.mutedText,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onSaveCsv,
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GoalHeaderGreen),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("goal_export_csv_button"),
                ) {
                    Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Full $totalDays-Day CSV Spreadsheet", color = Color.White, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onSaveTxt,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("goal_export_txt_button"),
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save Summary Report (.txt)", fontWeight = FontWeight.SemiBold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onShareSummary,
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("goal_export_share_button"),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Share", fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = onCopySummary,
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("goal_export_copy_button"),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Copy", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun HeaderCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    align: TextAlign,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        ),
        color = Color.White,
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.width(width),
    )
}

@Composable
private fun GoalKpiPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = extra.mutedText,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MonoNumericStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GoalDayLogDialog(
    row: GoalDayRow,
    liveBalance: Double,
    coinSymbol: String,
    onDismiss: () -> Unit,
    onSave: (actualAchieved: Double, achievedEpochDay: Long) -> Unit,
    onClear: () -> Unit,
) {
    val extra = LocalDiceBotColors.current
    val today = remember { GoalTrackerEngine.todayEpochDay() }

    var actualText by remember(row) {
        mutableStateOf(
            row.actualAchieved?.let { GoalTrackerEngine.formatCompactAmount(it).replace(",", "") }
                ?: GoalTrackerEngine.formatCompactAmount(row.endingBalance).replace(",", ""),
        )
    }
    var achievedEpochDay by remember(row) {
        mutableStateOf(row.achievedEpochDay ?: today)
    }
    var dateIsoText by remember(row) {
        mutableStateOf(GoalTrackerEngine.formatEpochDayIso(row.achievedEpochDay ?: today))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Day ${row.day} Goal Progress",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = "Scheduled: ${row.scheduledDateLabel} • Target: ${GoalTrackerEngine.formatCompactAmount(row.endingBalance)} $coinSymbol",
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.mutedText,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Actual Achieved Balance ($coinSymbol)", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                CompactNumericInput(
                    value = actualText,
                    onValueChange = { next -> actualText = next.filter { it.isDigit() || it == '.' }.take(14) },
                    suffix = coinSymbol,
                    testTag = "goal_dialog_actual_input",
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            actualText = GoalTrackerEngine.formatCompactAmount(row.endingBalance).replace(",", "")
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(32.dp),
                    ) {
                        Text("Exact Target", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                    if (liveBalance > 0.0) {
                        OutlinedButton(
                            onClick = {
                                actualText = GoalTrackerEngine.formatCompactAmount(liveBalance).replace(",", "")
                            },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f).height(32.dp),
                        ) {
                            Text("Live Balance", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }

                // Actual Achieved Date picker / quick adjusters
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CalendarToday,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Actual Achieved Date (YYYY-MM-DD)",
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.mutedText,
                    )
                }
                OutlinedTextField(
                    value = dateIsoText,
                    onValueChange = { next ->
                        dateIsoText = next.take(10)
                        GoalTrackerEngine.parseIsoDateToEpochDay(next)?.let { achievedEpochDay = it }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_dialog_date_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            achievedEpochDay -= 1
                            dateIsoText = GoalTrackerEngine.formatEpochDayIso(achievedEpochDay)
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.weight(1f).height(30.dp),
                    ) {
                        Text("-1 Day", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = {
                            achievedEpochDay = today
                            dateIsoText = GoalTrackerEngine.formatEpochDayIso(today)
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.weight(1f).height(30.dp),
                    ) {
                        Text("Today", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            achievedEpochDay += 1
                            dateIsoText = GoalTrackerEngine.formatEpochDayIso(achievedEpochDay)
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.weight(1f).height(30.dp),
                    ) {
                        Text("+1 Day", style = MaterialTheme.typography.labelSmall)
                    }
                }

                if (row.actualAchieved != null) {
                    TextButton(
                        onClick = onClear,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Clear day log",
                            tint = extra.warningAccent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Clear Day ${row.day} Log", color = extra.warningAccent)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = actualText.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
                        ?: row.endingBalance
                    val parsedDate = GoalTrackerEngine.parseIsoDateToEpochDay(dateIsoText) ?: achievedEpochDay
                    onSave(parsed, parsedDate)
                },
                colors = ButtonDefaults.buttonColors(containerColor = GoalHeaderGreen),
                modifier = Modifier.testTag("goal_dialog_save_button"),
            ) {
                Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
