package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppSettings
import com.example.data.CoinRate
import com.example.data.Formatters
import com.example.data.ModeStats
import com.example.data.SavedScriptEntity
import com.example.ui.components.BalanceAndSeedLine
import com.example.ui.components.LiveProfitGraphAndStatsCard
import com.example.ui.components.RecentRollsLine
import com.example.ui.components.StreakStatsLine
import com.example.ui.theme.CodeEditorStyle
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import com.example.viewmodel.ScriptControlState

@Composable
fun ScriptScreen(
    settings: AppSettings,
    rate: CoinRate,
    state: ScriptControlState,
    stats: ModeStats,
    isPlayBlocked: Boolean,
    savedScripts: List<SavedScriptEntity>,
    onOpenBalanceDialog: () -> Unit,
    onQuickRotateSeed: () -> Unit,
    onOpenClientSeedDialog: () -> Unit,
    onToggleGraph: () -> Unit,
    onResetStats: () -> Unit,
    onLoadScript: (SavedScriptEntity) -> Unit,
    onNameChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onSaveScript: () -> Unit,
    onToggleRun: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    val coin = settings.selectedCoin.symbol

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 620.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "script_line1") {
            BalanceAndSeedLine(
                settings = settings,
                rate = rate,
                onOpenBalanceDialog = onOpenBalanceDialog,
                onQuickRotateSeed = onQuickRotateSeed,
                onOpenClientSeedDialog = onOpenClientSeedDialog,
            )
        }

        item(key = "script_line2") {
            RecentRollsLine(rolls = stats.last20Rolls)
        }

        item(key = "script_line3") {
            StreakStatsLine(stats = stats)
        }

        // Live Profit Graph & Stats for Script mode
        item(key = "script_graph") {
            LiveProfitGraphAndStatsCard(
                title = "Script",
                stats = stats,
                coinSymbol = coin,
                showGraph = state.showGraph,
                onToggleGraph = onToggleGraph,
                onResetStats = onResetStats,
            )
        }

        // Run / Stop / Save toolbar + Presets
        item(key = "script_controls") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onToggleRun,
                            enabled = state.isRunning || !isPlayBlocked,
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("script_run_stop_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isRunning) extra.stopActionBg else MaterialTheme.colorScheme.primary,
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                imageVector = if (state.isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            val label = when {
                                state.isRunning -> stringResource(R.string.action_stop_script)
                                isPlayBlocked -> "Play Locked"
                                else -> stringResource(R.string.action_run_script)
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            )
                        }

                        OutlinedButton(
                            onClick = onSaveScript,
                            modifier = Modifier
                                .weight(0.75f)
                                .height(48.dp)
                                .testTag("script_save_button"),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Save,
                                contentDescription = "Save script",
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Save")
                        }
                    }

                    if (savedScripts.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(savedScripts, key = { it.id }) { item ->
                                FilterChip(
                                    selected = item.name == state.scriptName,
                                    onClick = { onLoadScript(item) },
                                    label = { Text(item.name, style = MaterialTheme.typography.labelMedium) },
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "nextbet: ${Formatters.crypto8(state.currentBet)} $coin",
                            style = MonoNumericStyle.copy(fontSize = 11.sp),
                            color = extra.mutedText,
                        )
                        Text(
                            text = "chance: ${Formatters.roll2(state.currentChance)}%",
                            style = MonoNumericStyle.copy(fontSize = 11.sp),
                            color = extra.mutedText,
                        )
                    }

                    OutlinedTextField(
                        value = state.scriptName,
                        onValueChange = onNameChange,
                        label = { Text("Script Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Code,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "DiceBot Lua Script (basebet, nextbet, chance, bethigh, win, profit, currentstreak, stop(), resetseed())",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.mutedText,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 210.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(extra.inputSurface)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                    ) {
                        BasicTextField(
                            value = state.code,
                            onValueChange = onCodeChange,
                            textStyle = CodeEditorStyle.copy(
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("script_code_editor"),
                        )
                    }
                }
            }
        }

        // Script Console Output
        item(key = "script_console") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = extra.inputSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = null,
                            tint = extra.chartLine,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Script Console",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    state.logs.takeLast(6).forEach { entry ->
                        Text(
                            text = "> $entry",
                            style = MonoNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Normal),
                            color = extra.mutedText,
                        )
                    }
                }
            }
        }
    }
}
