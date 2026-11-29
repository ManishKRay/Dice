package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import com.example.data.CoinRate
import com.example.data.Formatters
import com.example.data.ModeStats
import com.example.engine.BigMultiplierSuggestionState
import com.example.engine.MiniAiAgentAdvice
import com.example.engine.MultiplierDroughtItem
import com.example.ui.components.BalanceAndSeedLine
import com.example.ui.components.BalancePercentAndTargetLine
import com.example.ui.components.BetAmountField
import com.example.ui.components.BigMultiplierSuggestionCard
import com.example.ui.components.CompactNumericInput
import com.example.ui.components.DiceSliderCard
import com.example.ui.components.LiveProfitGraphAndStatsCard
import com.example.ui.components.MultiplierRollChanceCard
import com.example.ui.components.OfflineMiniAiAgentCard
import com.example.ui.components.RecentRollsLine
import com.example.ui.components.SliderChanceToggleRow
import com.example.ui.components.StreakStatsLine
import com.example.ui.components.buildFiatHint
import com.example.ui.theme.LocalDiceBotColors
import com.example.viewmodel.ManualBetState

@Composable
fun ManualScreen(
    settings: AppSettings,
    rate: CoinRate,
    state: ManualBetState,
    stats: ModeStats,
    isPlayBlocked: Boolean,
    manualCooldownRemainingMs: Long,
    bigMultiplierState: BigMultiplierSuggestionState,
    miniAiAdvice: MiniAiAgentAdvice,
    anyRunning: Boolean,
    onOpenBalanceDialog: () -> Unit,
    onOpenClientSeedDialog: () -> Unit,
    onToggleHideSliderChance: () -> Unit,
    onPercentChange: (String) -> Unit,
    onTargetProfitChange: (String) -> Unit,
    onTargetChanged: (Double) -> Unit,
    onMultiplierCommit: (Double) -> Unit,
    onFlipRollOver: () -> Unit,
    onChanceCommit: (Double) -> Unit,
    onToggleGraph: () -> Unit,
    onResetStats: () -> Unit,
    onBetAmountChange: (String) -> Unit,
    onHalfBet: () -> Unit,
    onDoubleBet: () -> Unit,
    onPlaceBet: () -> Unit,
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
        // 1st Line: Balance, /INR, /USD, Change Client Seed button
        item(key = "manual_line1") {
            BalanceAndSeedLine(
                settings = settings,
                rate = rate,
                onOpenBalanceDialog = onOpenBalanceDialog,
                onOpenClientSeedDialog = onOpenClientSeedDialog,
            )
        }

        // 2nd Line: Last rolled outcomes up to 20 (green & grey pills)
        item(key = "manual_line2") {
            RecentRollsLine(rolls = stats.last20Rolls)
        }

        // 3rd Line: Green Streak & Grey Streak
        item(key = "manual_line3") {
            StreakStatsLine(stats = stats)
        }

        // 4th Line: % of balance for betting + Target Profit
        item(key = "manual_line4") {
            BalancePercentAndTargetLine(
                betPercentText = state.betPercentText,
                targetProfitText = state.targetProfitText,
                currentProfit = stats.profit,
                coinSymbol = coin,
                onPercentChange = onPercentChange,
                onTargetProfitChange = onTargetProfitChange,
            )
        }

        // Hide / Show Slider & Chance Percentage Toggle Button
        item(key = "manual_slider_toggle") {
            SliderChanceToggleRow(
                isHidden = settings.hideSliderAndChance,
                winChance = state.winChance,
                multiplier = state.multiplier(settings.houseEdgePercent),
                isRollOver = state.isRollOver,
                onToggleHidden = onToggleHideSliderChance,
            )
        }

        // Collapsible Stake-style Slider & 3-Column Multiplier / Roll Over / Win Chance
        item(key = "manual_slider_and_params") {
            AnimatedVisibility(visible = !settings.hideSliderAndChance) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DiceSliderCard(
                        target = state.target,
                        isRollOver = state.isRollOver,
                        lastRoll = stats.lastRoll,
                        lastRollWin = stats.lastRollWin,
                        onTargetChanged = onTargetChanged,
                    )
                    MultiplierRollChanceCard(
                        multiplier = state.multiplier(settings.houseEdgePercent),
                        target = state.target,
                        winChance = state.winChance,
                        isRollOver = state.isRollOver,
                        onMultiplierCommit = onMultiplierCommit,
                        onFlipRollOver = onFlipRollOver,
                        onChanceCommit = onChanceCommit,
                    )
                }
            }
        }

        // Offline Mini AI Agent (Layer 1 Hard Guardrails, 0 ms)
        if (settings.miniAiAgentEnabled) {
            item(key = "manual_mini_ai_agent") {
                OfflineMiniAiAgentCard(
                    advice = miniAiAdvice,
                    anyRunning = anyRunning,
                    onStopRun = onStopRun,
                    onTakeBreak = onTakeBreak,
                )
            }
        }

        // Big Multiplier Roll Suggestion (5x - 9900x Drought Tracker)
        if (settings.bigMultiplierSuggestionEnabled) {
            item(key = "manual_big_multiplier_suggestion") {
                BigMultiplierSuggestionCard(
                    state = bigMultiplierState,
                    trackedCsv = settings.trackedMultipliersCsv,
                    onApplySuggestion = onApplyBigMultiplier,
                    onUpdateMultipliers = onUpdateTrackedMultipliers,
                    onResetDroughts = onResetBigMultiplierDroughts,
                )
            }
        }

        // Live Profit Graph & Stats (Profit stays steady non-red even when negative)
        item(key = "manual_graph_stats") {
            LiveProfitGraphAndStatsCard(
                title = "Manual",
                stats = stats,
                coinSymbol = coin,
                showGraph = state.showGraph,
                onToggleGraph = onToggleGraph,
                onResetStats = onResetStats,
            )
        }

        // Action Panel from manual.jpeg: Bet Button, Bet Amount (½ / 2×), Profit on Win
        item(key = "manual_bet_card") {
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
                    val isDelayWaiting = manualCooldownRemainingMs > 0L
                    Button(
                        onClick = onPlaceBet,
                        enabled = !isPlayBlocked && !isDelayWaiting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("manual_bet_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                    ) {
                        val betLabel = when {
                            isPlayBlocked -> "Play Locked (Safety Active)"
                            isDelayWaiting -> String.format(java.util.Locale.US, "Wait %.1fs...", manualCooldownRemainingMs / 1000.0)
                            settings.manualBetDelaySec > 0.0 -> "${stringResource(R.string.action_bet)} (${settings.manualBetDelaySec}s delay)"
                            else -> stringResource(R.string.action_bet)
                        }
                        Text(
                            text = betLabel,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }

                    BetAmountField(
                        label = stringResource(R.string.label_bet_amount),
                        value = state.betAmountText,
                        onValueChange = onBetAmountChange,
                        coinSymbol = coin,
                        fiatHint = buildFiatHint(state.betAmount, settings, rate),
                        onHalf = onHalfBet,
                        onDouble = onDoubleBet,
                        testTag = "manual_bet_amount",
                    )

                    // Profit on Win (read-only display matching manual.jpeg)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.label_profit_on_win),
                                style = MaterialTheme.typography.labelMedium,
                                color = extra.mutedText,
                            )
                            val winProfit = state.profitOnWin(settings.houseEdgePercent)
                            val winFiat = buildFiatHint(winProfit, settings, rate)
                            if (winFiat.isNotEmpty()) {
                                Text(
                                    text = winFiat,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extra.mutedText,
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        CompactNumericInput(
                            value = Formatters.crypto8(state.profitOnWin(settings.houseEdgePercent)),
                            onValueChange = {},
                            suffix = coin,
                            readOnly = true,
                            testTag = "manual_profit_on_win",
                        )
                    }
                }
            }
        }
    }
}
