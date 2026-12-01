package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BetRecordEntity
import com.example.data.Formatters
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HistoryFilter(val label: String) {
    ALL("All"),
    WINS("Wins"),
    LOSSES("Losses"),
    MANUAL("Manual"),
    AUTO("Auto"),
    BOT("Bot"),
    SCRIPT("Script"),
}

@Composable
fun HistoryScreen(
    records: List<BetRecordEntity>,
    onVerifyBet: (BetRecordEntity) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    val context = LocalContext.current
    var activeFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var showClearDialog by remember { mutableStateOf(false) }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            try {
                val csv = buildBetHistoryCsv(records)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Saved ${records.size} bets to CSV", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "CSV save failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val filtered = remember(records, activeFilter) {
        when (activeFilter) {
            HistoryFilter.ALL -> records
            HistoryFilter.WINS -> records.filter { it.isWin }
            HistoryFilter.LOSSES -> records.filter { !it.isWin }
            HistoryFilter.MANUAL -> records.filter { it.mode == "MANUAL" }
            HistoryFilter.AUTO -> records.filter { it.mode == "AUTO" }
            HistoryFilter.BOT -> records.filter { it.mode == "BOT" }
            HistoryFilter.SCRIPT -> records.filter { it.mode == "SCRIPT" }
        }
    }

    val totalWagered = remember(filtered) { filtered.sumOf { it.betAmount } }
    val totalProfit = remember(filtered) { filtered.sumOf { it.profit } }
    val winCount = remember(filtered) { filtered.count { it.isWin } }
    val winRate = if (filtered.isEmpty()) 0.0 else (winCount * 100.0) / filtered.size
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 620.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "history_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Bet History (${filtered.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                if (records.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                csvLauncher.launch("dicebot_history_$stamp.csv")
                            },
                            modifier = Modifier.testTag("history_export_csv_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Export bet history CSV",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(
                            onClick = { showClearDialog = true },
                            modifier = Modifier.testTag("history_clear_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear bet history",
                                tint = extra.mutedText,
                            )
                        }
                    }
                }
            }
        }

        // Session Summary Strip (Profit never turns red even when negative)
        item(key = "history_summary") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Net Profit", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                        Text(
                            text = Formatters.cryptoSigned8(totalProfit),
                            style = MonoNumericStyle.copy(fontSize = 12.5.sp),
                            color = extra.profitSteady, // Steady non-red even on negative!
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Wagered", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                        Text(
                            text = Formatters.crypto8(totalWagered),
                            style = MonoNumericStyle.copy(fontSize = 12.5.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Win Rate", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                        Text(
                            text = "${Formatters.roll2(winRate)}%",
                            style = MonoNumericStyle.copy(fontSize = 12.5.sp),
                            color = extra.profitSteady,
                        )
                    }
                }
            }
        }

        // Filter Chips
        item(key = "history_filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(HistoryFilter.entries, key = { it.name }) { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "history_empty") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = extra.mutedText,
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("No bets recorded yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Place bets from Manual, Auto, Bot, or Script to inspect and verify them here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.mutedText,
                        )
                    }
                }
            }
        }

        items(filtered, key = { it.id }) { item ->
            val pillBg = if (item.isWin) extra.winGreen else extra.lossGreyPill
            val pillFg = if (item.isWin) extra.onWinGreen else extra.onLossGreyPill
            val targetStr = if (item.isRollOver) "> ${Formatters.roll2(item.target)}" else "< ${Formatters.roll2(item.target)}"

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onVerifyBet(item) }
                    .testTag("history_item_${item.id}"),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(pillBg)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = Formatters.roll2(item.rolledNumber),
                                style = MonoNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = pillFg,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${item.mode} • $targetStr • ${Formatters.roll2(item.multiplier)}×",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Text(
                                text = "Bet ${Formatters.crypto8(item.betAmount)} ${item.coinSymbol} • #${item.nonce} • ${timeFormatter.format(Date(item.timestamp))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = extra.mutedText,
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = Formatters.cryptoSigned8(item.profit),
                            style = MonoNumericStyle.copy(fontSize = 12.sp),
                            color = extra.profitSteady, // Profit never changes to red!
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = "Verify roll",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "Verify",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear Bet History?") },
            text = { Text("All saved bet records will be permanently removed from this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearHistory()
                        showClearDialog = false
                    },
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            },
        )
    }
}

private fun buildBetHistoryCsv(records: List<BetRecordEntity>): String {
    val sb = StringBuilder()
    sb.appendLine("id,timestamp,mode,coin,bet_amount,win_chance,target,direction,rolled,multiplier,is_win,profit,nonce,client_seed")
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    records.forEach { r ->
        val ts = sdf.format(Date(r.timestamp))
        val dir = if (r.isRollOver) "OVER" else "UNDER"
        val safeSeed = r.clientSeed.replace("\"", "\"\"")
        sb.append(r.id).append(',')
            .append('"').append(ts).append("\",")
            .append(r.mode).append(',')
            .append(r.coinSymbol).append(',')
            .append(Formatters.crypto8(r.betAmount)).append(',')
            .append(Formatters.roll2(r.winChance)).append(',')
            .append(Formatters.roll2(r.target)).append(',')
            .append(dir).append(',')
            .append(Formatters.roll2(r.rolledNumber)).append(',')
            .append(Formatters.roll2(r.multiplier)).append(',')
            .append(r.isWin).append(',')
            .append(Formatters.crypto8(r.profit)).append(',')
            .append(r.nonce).append(',')
            .append('"').append(safeSeed).append('"')
            .appendLine()
    }
    return sb.toString()
}

