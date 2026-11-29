package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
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
import com.example.engine.ProvablyFairEngine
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
import com.example.ui.theme.MonoNumericStyle
import com.example.viewmodel.AutoBetState
import kotlin.math.max

@Composable
fun AutoScreen(
    settings: AppSettings,
    rate: CoinRate,
    state: AutoBetState,
    stats: ModeStats,
    isPlayBlocked: Boolean,
    bigMultiplierState: BigMultiplierSuggestionState,
    miniAiAdvice: MiniAiAgentAdvice,
    anyRunning: Boolean,
    onOpenBalanceDialog: () -> Unit,
    onOpenClientSeedDialog: () -> Unit,
    onToggleHideSliderChance: () -> Unit,
    onApplyBalancePercent: (String) -> Unit,
    onUpdateAutoState: ((AutoBetState) -> AutoBetState) -> Unit,
    onResetStats: () -> Unit,
    onToggleAutobet: () -> Unit,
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
        // 1st Line: Balance, INR/USD, Change Client Seed
        item(key = "auto_line1") {
            BalanceAndSeedLine(
                settings = settings,
                rate = rate,
                onOpenBalanceDialog = onOpenBalanceDialog,
                onOpenClientSeedDialog = onOpenClientSeedDialog,
            )
        }

        // 2nd Line: Last 20 rolls
        item(key = "auto_line2") {
            RecentRollsLine(rolls = stats.last20Rolls)
        }

        // 3rd Line: Green & Grey streaks
        item(key = "auto_line3") {
            StreakStatsLine(stats = stats)
        }

        // 4th Line: Bet % of balance & Target Profit
        item(key = "auto_line4") {
            BalancePercentAndTargetLine(
                betPercentText = state.betPercentText,
                targetProfitText = state.targetProfitText,
                currentProfit = stats.profit,
                coinSymbol = coin,
                onPercentChange = onApplyBalancePercent,
                onTargetProfitChange = { v -> onUpdateAutoState { it.copy(targetProfitText = v) } },
            )
        }

        // Hide / Show Slider & Chance Percentage Toggle Button
        item(key = "auto_slider_toggle") {
            SliderChanceToggleRow(
                isHidden = settings.hideSliderAndChance,
                winChance = state.winChance,
                multiplier = state.multiplier(settings.houseEdgePercent),
                isRollOver = state.isRollOver,
                onToggleHidden = onToggleHideSliderChance,
            )
        }

        // Collapsible Slider & Multiplier / Roll Over / Win Chance
        item(key = "auto_slider_and_params") {
            AnimatedVisibility(visible = !settings.hideSliderAndChance) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DiceSliderCard(
                        target = state.target,
                        isRollOver = state.isRollOver,
                        lastRoll = stats.lastRoll,
                        lastRollWin = stats.lastRollWin,
                        onTargetChanged = { newTarget ->
                            val chance = ProvablyFairEngine.chanceFromTarget(newTarget, state.isRollOver)
                            onUpdateAutoState { it.copy(winChance = chance) }
                        },
                    )
                    MultiplierRollChanceCard(
                        multiplier = state.multiplier(settings.houseEdgePercent),
                        target = state.target,
                        winChance = state.winChance,
                        isRollOver = state.isRollOver,
                        onMultiplierCommit = { mult ->
                            val chance = ProvablyFairEngine.chanceFromMultiplier(mult, settings.houseEdgePercent)
                            onUpdateAutoState { it.copy(winChance = chance) }
                        },
                        onFlipRollOver = { onUpdateAutoState { it.copy(isRollOver = !it.isRollOver) } },
                        onChanceCommit = { chance -> onUpdateAutoState { it.copy(winChance = chance) } },
                    )
                }
            }
        }

        if (settings.miniAiAgentEnabled) {
            item(key = "auto_mini_ai_agent") {
                OfflineMiniAiAgentCard(
                    advice = miniAiAdvice,
                    anyRunning = anyRunning,
                    onStopRun = onStopRun,
                    onTakeBreak = onTakeBreak,
                )
            }
        }

        if (settings.bigMultiplierSuggestionEnabled) {
            item(key = "auto_big_multiplier_suggestion") {
                BigMultiplierSuggestionCard(
                    state = bigMultiplierState,
                    trackedCsv = settings.trackedMultipliersCsv,
                    onApplySuggestion = onApplyBigMultiplier,
                    onUpdateMultipliers = onUpdateTrackedMultipliers,
                    onResetDroughts = onResetBigMultiplierDroughts,
                )
            }
        }

        // Live Profit Graph & Stats (Profit stays non-red even when negative!)
        item(key = "auto_graph_stats") {
            LiveProfitGraphAndStatsCard(
                title = "Auto",
                stats = stats,
                coinSymbol = coin,
                showGraph = state.showGraph,
                onToggleGraph = { onUpdateAutoState { it.copy(showGraph = !it.showGraph) } },
                onResetStats = onResetStats,
            )
        }

        // Autobet controls card matching auto.jpeg
        item(key = "auto_controls_card") {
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
                    if (state.activeConditionBlocks.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = extra.profitSteady.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, extra.profitSteady.copy(alpha = 0.5f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${state.activeStrategyName.ifBlank { "Strategy" }} • ${state.activeConditionBlocks.size} Conditions (Top-Down)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = extra.profitSteady,
                                )
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable {
                                        onUpdateAutoState { it.copy(activeStrategyName = "", activeConditionBlocks = emptyList()) }
                                    },
                                )
                            }
                        }
                    }
                    Button(
                        onClick = onToggleAutobet,
                        enabled = state.isRunning || !isPlayBlocked,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("auto_start_stop_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.isRunning) extra.stopActionBg else MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                    ) {
                        val label = when {
                            state.isRunning -> "${stringResource(R.string.action_stop_autobet)} (${state.betsPlacedInRun})"
                            isPlayBlocked -> "Play Locked (Safety Active)"
                            else -> stringResource(R.string.action_start_autobet)
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }

                    BetAmountField(
                        label = stringResource(R.string.label_bet_amount),
                        value = state.betAmountText,
                        onValueChange = { v -> onUpdateAutoState { it.copy(betAmountText = v) } },
                        coinSymbol = coin,
                        fiatHint = buildFiatHint(state.baseBetAmount, settings, rate),
                        onHalf = {
                            val next = (state.baseBetAmount / 2.0).coerceAtLeast(0.00000001)
                            onUpdateAutoState { it.copy(betAmountText = Formatters.crypto8(next)) }
                        },
                        onDouble = {
                            val cur = state.baseBetAmount.coerceAtLeast(0.00000001)
                            val next = (cur * 2.0).coerceAtMost(max(settings.balance, cur))
                            onUpdateAutoState { it.copy(betAmountText = Formatters.crypto8(next)) }
                        },
                        testTag = "auto_bet_amount",
                    )

                    // Number of Bets with ∞ button (matching auto.jpeg)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.label_number_of_bets),
                            style = MaterialTheme.typography.labelMedium,
                            color = extra.mutedText,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(extra.inputSurface)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                .padding(start = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicTextField(
                                value = state.numberOfBetsText,
                                onValueChange = { v -> onUpdateAutoState { it.copy(numberOfBetsText = v.filter { c -> c.isDigit() }) } },
                                singleLine = true,
                                textStyle = MonoNumericStyle.copy(
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auto_number_of_bets"),
                            )
                            IconButton(
                                onClick = { onUpdateAutoState { it.copy(numberOfBetsText = "0") } },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AllInclusive,
                                    contentDescription = "Unlimited bets",
                                    tint = if (state.numberOfBetsText == "0" || state.numberOfBetsText.isEmpty()) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        extra.mutedText
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    // Advanced Toggle Row (matching auto.jpeg)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.label_advanced),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Switch(
                            checked = state.advancedEnabled,
                            onCheckedChange = { enabled -> onUpdateAutoState { it.copy(advancedEnabled = enabled) } },
                            modifier = Modifier.testTag("auto_advanced_switch"),
                        )
                    }

                    // Advanced Section: On Win, On Loss, Stop on Profit, Stop on Loss
                    AnimatedVisibility(visible = state.advancedEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ResetOrIncreaseRow(
                                label = stringResource(R.string.label_on_win),
                                isReset = state.onWinReset,
                                percentValue = state.onWinIncreaseText,
                                onSelectReset = { reset -> onUpdateAutoState { it.copy(onWinReset = reset) } },
                                onPercentChange = { v -> onUpdateAutoState { it.copy(onWinIncreaseText = v) } },
                                testTagPrefix = "auto_on_win",
                            )

                            ResetOrIncreaseRow(
                                label = stringResource(R.string.label_on_loss),
                                isReset = state.onLossReset,
                                percentValue = state.onLossIncreaseText,
                                onSelectReset = { reset -> onUpdateAutoState { it.copy(onLossReset = reset) } },
                                onPercentChange = { v -> onUpdateAutoState { it.copy(onLossIncreaseText = v) } },
                                testTagPrefix = "auto_on_loss",
                            )

                            // Stop on Profit
                            val stopProfitVal = state.stopOnProfitText.toDoubleOrNull() ?: 0.0
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.label_stop_on_profit),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = extra.mutedText,
                                    )
                                    val hint = buildFiatHint(stopProfitVal, settings, rate)
                                    if (hint.isNotEmpty()) {
                                        Text(hint, style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                CompactNumericInput(
                                    value = state.stopOnProfitText,
                                    onValueChange = { v -> onUpdateAutoState { it.copy(stopOnProfitText = v) } },
                                    suffix = coin,
                                    testTag = "auto_stop_on_profit",
                                )
                            }

                            // Stop on Loss
                            val stopLossVal = state.stopOnLossText.toDoubleOrNull() ?: 0.0
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.label_stop_on_loss),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = extra.mutedText,
                                    )
                                    val hint = buildFiatHint(stopLossVal, settings, rate)
                                    if (hint.isNotEmpty()) {
                                        Text(hint, style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                CompactNumericInput(
                                    value = state.stopOnLossText,
                                    onValueChange = { v -> onUpdateAutoState { it.copy(stopOnLossText = v) } },
                                    suffix = coin,
                                    testTag = "auto_stop_on_loss",
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ResetOrIncreaseRow(
    label: String,
    isReset: Boolean,
    percentValue: String,
    onSelectReset: (Boolean) -> Unit,
    onPercentChange: (String) -> Unit,
    testTagPrefix: String,
) {
    val extra = LocalDiceBotColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = extra.mutedText,
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Segmented Reset | Increase by: toggle (matching auto.jpeg)
            Row(
                modifier = Modifier
                    .weight(1.2f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(extra.inputSurface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    .padding(3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isReset) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .clickable { onSelectReset(true) }
                        .testTag("${testTagPrefix}_reset"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.label_reset),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isReset) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (isReset) MaterialTheme.colorScheme.onSurface else extra.mutedText,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1.3f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (!isReset) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .clickable { onSelectReset(false) }
                        .testTag("${testTagPrefix}_increase"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.label_increase_by),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (!isReset) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (!isReset) MaterialTheme.colorScheme.onSurface else extra.mutedText,
                    )
                }
            }

            CompactNumericInput(
                value = percentValue,
                onValueChange = {
                    onPercentChange(it)
                    if (isReset && (it.toDoubleOrNull() ?: 0.0) > 0.0) {
                        onSelectReset(false)
                    }
                },
                suffix = "%",
                testTag = "${testTagPrefix}_percent",
                modifier = Modifier.weight(0.9f),
            )
        }
    }
}
