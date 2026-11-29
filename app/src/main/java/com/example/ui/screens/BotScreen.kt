package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppSettings
import com.example.data.BotSpeedConfig
import com.example.data.CoinRate
import com.example.data.Formatters
import com.example.data.ModeStats
import com.example.data.ResetSeedRules
import com.example.data.ZigZagRules
import com.example.engine.BigMultiplierSuggestionState
import com.example.engine.MiniAiAgentAdvice
import com.example.engine.MultiplierDroughtItem
import com.example.engine.ProvablyFairEngine
import com.example.ui.components.BalanceAndSeedLine
import com.example.ui.components.BalancePercentAndTargetLine
import com.example.ui.components.BigMultiplierSuggestionCard
import com.example.ui.components.BotSpeedCard
import com.example.ui.components.CompactNumericInput
import com.example.ui.components.LiveProfitGraphAndStatsCard
import com.example.ui.components.MultiplierRollChanceCard
import com.example.ui.components.OfflineMiniAiAgentCard
import com.example.ui.components.RecentRollsLine
import com.example.ui.components.ResetSeedRulesCard
import com.example.ui.components.StreakStatsLine
import com.example.ui.components.ZigZagRulesCard
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import com.example.viewmodel.BotControlState
import kotlin.math.roundToInt

@Composable
fun BotScreen(
    settings: AppSettings,
    rate: CoinRate,
    state: BotControlState,
    stats: ModeStats,
    isPlayBlocked: Boolean,
    resetSeedRules: ResetSeedRules,
    botSpeedConfig: BotSpeedConfig,
    zigZagRules: ZigZagRules,
    bigMultiplierState: BigMultiplierSuggestionState,
    miniAiAdvice: MiniAiAgentAdvice,
    anyRunning: Boolean,
    onOpenBalanceDialog: () -> Unit,
    onOpenClientSeedDialog: () -> Unit,
    onApplyBalancePercent: (String) -> Unit,
    onUpdateBotState: ((BotControlState) -> BotControlState) -> Unit,
    onUpdateResetSeedRules: ((ResetSeedRules) -> ResetSeedRules) -> Unit,
    onUpdateBotSpeedConfig: ((BotSpeedConfig) -> BotSpeedConfig) -> Unit,
    onUpdateZigZagRules: ((ZigZagRules) -> ZigZagRules) -> Unit,
    onToggleGraph: () -> Unit,
    onResetStats: () -> Unit,
    onToggleBot: () -> Unit,
    onStopRun: () -> Unit,
    onTakeBreak: () -> Unit,
    onApplyBigMultiplier: (MultiplierDroughtItem) -> Unit,
    onUpdateTrackedMultipliers: (String) -> Unit,
    onResetBigMultiplierDroughts: () -> Unit,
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
        item(key = "bot_line1") {
            BalanceAndSeedLine(
                settings = settings,
                rate = rate,
                onOpenBalanceDialog = onOpenBalanceDialog,
                onOpenClientSeedDialog = onOpenClientSeedDialog,
            )
        }

        item(key = "bot_line2") {
            RecentRollsLine(rolls = stats.last20Rolls)
        }

        item(key = "bot_line3") {
            StreakStatsLine(stats = stats)
        }

        item(key = "bot_line4") {
            BalancePercentAndTargetLine(
                betPercentText = state.betPercentText,
                targetProfitText = state.targetProfitText,
                currentProfit = stats.profit,
                coinSymbol = coin,
                onPercentChange = onApplyBalancePercent,
                onTargetProfitChange = { v -> onUpdateBotState { it.copy(targetProfitText = v, stopOnProfitText = v) } },
            )
        }

        if (settings.miniAiAgentEnabled) {
            item(key = "bot_mini_ai_agent") {
                OfflineMiniAiAgentCard(
                    advice = miniAiAdvice,
                    anyRunning = anyRunning,
                    onStopRun = onStopRun,
                    onTakeBreak = onTakeBreak,
                )
            }
        }

        if (settings.bigMultiplierSuggestionEnabled) {
            item(key = "bot_big_multiplier_suggestion") {
                BigMultiplierSuggestionCard(
                    state = bigMultiplierState,
                    trackedCsv = settings.trackedMultipliersCsv,
                    onApplySuggestion = onApplyBigMultiplier,
                    onUpdateMultipliers = onUpdateTrackedMultipliers,
                    onResetDroughts = onResetBigMultiplierDroughts,
                )
            }
        }

        // Live Profit Graph & Stats for Bot
        item(key = "bot_graph") {
            LiveProfitGraphAndStatsCard(
                title = "Bot",
                stats = stats,
                coinSymbol = coin,
                showGraph = state.showGraph,
                onToggleGraph = onToggleGraph,
                onResetStats = onResetStats,
            )
        }

        // Bot Active Strategy Banner + Start/Stop + Speed
        item(key = "bot_controls") {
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.SmartToy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = state.activeStrategyName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (state.activeConditionBlocks.isNotEmpty()) {
                                        "Next: ${Formatters.crypto8(state.currentBetAmount)} $coin • ${state.activeConditionBlocks.size} Cond (Top-Down)"
                                    } else {
                                        "Next Bet: ${Formatters.crypto8(state.currentBetAmount)} $coin"
                                    },
                                    style = MonoNumericStyle.copy(fontSize = 11.sp),
                                    color = if (state.activeConditionBlocks.isNotEmpty()) extra.profitSteady else extra.mutedText,
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (state.isRunning) extra.winGreen.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = if (state.isRunning) "ACTIVE" else "IDLE",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (state.isRunning) extra.profitSteady else extra.mutedText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Button(
                        onClick = onToggleBot,
                        enabled = state.isRunning || !isPlayBlocked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("bot_start_stop_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.isRunning) extra.stopActionBg else MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(
                            imageVector = if (state.isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        val label = when {
                            state.isRunning -> stringResource(R.string.action_stop_bot)
                            isPlayBlocked -> "Play Locked (Safety Active)"
                            else -> stringResource(R.string.action_start_bot)
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }

                    // Quick Bet Speed Slider (active when precision Bot Speed cap is Off)
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Bet Speed", style = MaterialTheme.typography.labelMedium, color = extra.mutedText)
                            Text(
                                text = if (botSpeedConfig.enabled) {
                                    "Capped: ${Formatters.roll2(botSpeedConfig.betsPerSecond)}/s"
                                } else {
                                    "${state.betsPerSecond.roundToInt()} bets/sec"
                                },
                                style = MonoNumericStyle.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = state.betsPerSecond,
                            onValueChange = { spd -> onUpdateBotState { it.copy(betsPerSecond = spd) } },
                            valueRange = 1f..20f,
                            steps = 18,
                            modifier = Modifier.testTag("bot_speed_slider"),
                        )
                    }
                }
            }
        }

        // Multiplier / Roll Over / Win Chance (house-edge aware)
        item(key = "bot_params") {
            MultiplierRollChanceCard(
                multiplier = state.multiplier(settings.houseEdgePercent),
                target = state.target,
                winChance = state.winChance,
                isRollOver = state.isRollOver,
                onMultiplierCommit = { mult ->
                    onUpdateBotState { it.copy(winChance = ProvablyFairEngine.chanceFromMultiplier(mult, settings.houseEdgePercent)) }
                },
                onFlipRollOver = { onUpdateBotState { it.copy(isRollOver = !it.isRollOver) } },
                onChanceCommit = { chance -> onUpdateBotState { it.copy(winChance = chance) } },
            )
        }

        // Screenshot 1: Collapsible Reset Seed, Bot Speed, and Zig Zag / High Low cards
        item(key = "bot_reset_seed_card") {
            ResetSeedRulesCard(
                rules = resetSeedRules,
                onUpdateRules = onUpdateResetSeedRules,
                initiallyExpanded = false,
            )
        }

        item(key = "bot_speed_precision_card") {
            BotSpeedCard(
                config = botSpeedConfig,
                onUpdateConfig = onUpdateBotSpeedConfig,
                initiallyExpanded = false,
            )
        }

        item(key = "bot_zigzag_card") {
            ZigZagRulesCard(
                rules = zigZagRules,
                onUpdateRules = onUpdateZigZagRules,
                initiallyExpanded = false,
            )
        }

        // Bot Progression Rules
        item(key = "bot_rules") {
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
                    Text(
                        text = "Bot Progression Rules",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Base Bet", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                            Spacer(Modifier.height(3.dp))
                            CompactNumericInput(
                                value = state.baseBetText,
                                onValueChange = { v -> onUpdateBotState { it.copy(baseBetText = v) } },
                                suffix = coin,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Flip Side on Loss Streak", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                            Spacer(Modifier.height(3.dp))
                            CompactNumericInput(
                                value = state.switchOnLossStreakText,
                                onValueChange = { v -> onUpdateBotState { it.copy(switchOnLossStreakText = v.filter { c -> c.isDigit() }) } },
                                suffix = "losses",
                            )
                        }
                    }

                    ResetOrIncreaseRow(
                        label = "On Win",
                        isReset = state.onWinReset,
                        percentValue = state.onWinIncreaseText,
                        onSelectReset = { r -> onUpdateBotState { it.copy(onWinReset = r) } },
                        onPercentChange = { v -> onUpdateBotState { it.copy(onWinIncreaseText = v) } },
                        testTagPrefix = "bot_on_win",
                    )

                    ResetOrIncreaseRow(
                        label = "On Loss",
                        isReset = state.onLossReset,
                        percentValue = state.onLossIncreaseText,
                        onSelectReset = { r -> onUpdateBotState { it.copy(onLossReset = r) } },
                        onPercentChange = { v -> onUpdateBotState { it.copy(onLossIncreaseText = v) } },
                        testTagPrefix = "bot_on_loss",
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Stop on Profit", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                            Spacer(Modifier.height(3.dp))
                            CompactNumericInput(
                                value = state.stopOnProfitText,
                                onValueChange = { v -> onUpdateBotState { it.copy(stopOnProfitText = v) } },
                                suffix = coin,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Stop on Loss", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                            Spacer(Modifier.height(3.dp))
                            CompactNumericInput(
                                value = state.stopOnLossText,
                                onValueChange = { v -> onUpdateBotState { it.copy(stopOnLossText = v) } },
                                suffix = coin,
                            )
                        }
                    }
                }
            }
        }

        // Live Bot Activity Console
        item(key = "bot_console") {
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
                            text = "Bot Activity Log",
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
