package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.example.data.AdvancedRecoveryConfig
import com.example.data.BettingSystemType
import com.example.data.Formatters
import com.example.data.StrategyEntity
import com.example.engine.ProvablyFairEngine
import com.example.engine.StressTestResult
import com.example.ui.components.CompactNumericInput
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StrategyScreen(
    strategies: List<StrategyEntity>,
    activeBettingSystem: BettingSystemType,
    advancedRecovery: AdvancedRecoveryConfig,
    isRunningStressTest: Boolean,
    stressTestResult: StressTestResult?,
    houseEdgePercent: Double,
    coinSymbol: String,
    onSelectBettingSystem: (BettingSystemType) -> Unit,
    onUpdateAdvancedRecovery: ((AdvancedRecoveryConfig) -> AdvancedRecoveryConfig) -> Unit,
    onRunStressTest10000: () -> Unit,
    onApplyToAuto: (StrategyEntity) -> Unit,
    onApplyToBot: (StrategyEntity) -> Unit,
    onSaveStrategy: (StrategyEntity) -> Unit,
    onDeleteStrategy: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingStrategy by remember { mutableStateOf<StrategyEntity?>(null) }
    var recoveryExpanded by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 620.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "strategy_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Strategies & Systems",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Betting systems, 10k stress test & recovery guards",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedText,
                    )
                }
                Button(
                    onClick = {
                        editingStrategy = null
                        showCreateDialog = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("strategy_create_button"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
        }

        // Screenshot 3: Betting Systems Switcher (Martingale, Fibonacci, d'Alembert, Labouchere, Paroli, Oscar's Grind, Programmer)
        item(key = "betting_systems_card") {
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
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Betting Systems",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BettingSystemType.entries.forEach { sys ->
                            val selected = activeBettingSystem == sys
                            Surface(
                                onClick = { onSelectBettingSystem(sys) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("betting_system_${sys.name}"),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                ) {
                                    Text(
                                        text = sys.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "${activeBettingSystem.label}: ${activeBettingSystem.subtitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedText,
                    )
                }
            }
        }

        // Screenshot 3: Pre-Play 10,000-Roll Stress Test Card
        item(key = "stress_test_card") {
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
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Science,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = "Pre-Play 10,000-Roll Stress Test",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Checks bust risk, drawdown & worst streak on Bot config",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.mutedText,
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onRunStressTest10000,
                        enabled = !isRunningStressTest,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .testTag("run_stress_test_button"),
                    ) {
                        if (isRunningStressTest) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Running 10,000 Rolls...")
                        } else {
                            Text("Run 10,000-Roll Stress Test")
                        }
                    }

                    stressTestResult?.let { res ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = extra.inputSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = if (res.busted) "BUSTED at roll #${res.bustedAtRoll}" else "SURVIVED ${res.totalRolls} ROLLS",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (res.busted) extra.warningAccent else extra.profitSteady,
                                    )
                                    Text(
                                        text = "W:${res.wins} / L:${res.losses}",
                                        style = MonoNumericStyle.copy(fontSize = 11.sp),
                                        color = extra.mutedText,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    StrategyStatChip("Net Profit", Formatters.cryptoSigned8(res.netProfit), valueColor = extra.profitSteady)
                                    StrategyStatChip("Max DD", Formatters.crypto8(res.maxDrawdown))
                                    StrategyStatChip("Worst L", "${res.worstLossStreak}L")
                                    StrategyStatChip("Best W", "${res.bestWinStreak}W")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Screenshot 3: Advanced Automation & Recovery Guards
        item(key = "advanced_recovery_card") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { recoveryExpanded = !recoveryExpanded }
                            .padding(12.dp)
                            .testTag("advanced_recovery_header"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = "Advanced Automation & Recovery Guards",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Preroll, Chance Shift, Streak Pause, Insurance Cap & Wager Race",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.mutedText,
                                )
                            }
                        }
                        Icon(
                            imageVector = if (recoveryExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Toggle Advanced Recovery Guards",
                            tint = extra.mutedText,
                        )
                    }

                    AnimatedVisibility(visible = recoveryExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            RecoverySwitchAndParamRow(
                                title = "Pre-Bet Preroll Mode",
                                subtitle = "Bet 5% probe unit until N consecutive losses before scaling",
                                checked = advancedRecovery.prerollEnabled,
                                onCheckedChange = { c -> onUpdateAdvancedRecovery { it.copy(prerollEnabled = c) } },
                                paramLabel = "Losses before scale",
                                paramValue = advancedRecovery.prerollLossesBeforeScale.toString(),
                                onParamChange = { txt ->
                                    val v = txt.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 50) ?: 3
                                    onUpdateAdvancedRecovery { it.copy(prerollLossesBeforeScale = v) }
                                },
                                suffix = "L",
                            )

                            RecoverySwitchAndParamRow(
                                title = "Chance Shifting / Adaptive Payout",
                                subtitle = "Shift win chance after N losses, revert on win",
                                checked = advancedRecovery.chanceShiftingEnabled,
                                onCheckedChange = { c -> onUpdateAdvancedRecovery { it.copy(chanceShiftingEnabled = c) } },
                                paramLabel = "Shifted chance %",
                                paramValue = advancedRecovery.shiftedChance.toString(),
                                onParamChange = { txt ->
                                    val v = txt.toDoubleOrNull()?.coerceIn(1.0, 95.0) ?: 33.0
                                    onUpdateAdvancedRecovery { it.copy(shiftedChance = v) }
                                },
                                suffix = "%",
                            )

                            RecoverySwitchAndParamRow(
                                title = "Pause-on-Streak Micro-Break",
                                subtitle = "Auto-pause bot briefly after N consecutive losses",
                                checked = advancedRecovery.pauseOnStreakEnabled,
                                onCheckedChange = { c -> onUpdateAdvancedRecovery { it.copy(pauseOnStreakEnabled = c) } },
                                paramLabel = "Pause duration",
                                paramValue = advancedRecovery.pauseDurationSeconds.toString(),
                                onParamChange = { txt ->
                                    val v = txt.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 60) ?: 5
                                    onUpdateAdvancedRecovery { it.copy(pauseDurationSeconds = v) }
                                },
                                suffix = "sec",
                            )

                            RecoverySwitchAndParamRow(
                                title = "Multi-Stage Recovery / Insurance Cap",
                                subtitle = if (advancedRecovery.insuranceResetToBase) "Reset to base bet at max progression losses" else "Hold flat stake at max progression losses",
                                checked = advancedRecovery.insuranceCapEnabled,
                                onCheckedChange = { c -> onUpdateAdvancedRecovery { it.copy(insuranceCapEnabled = c) } },
                                paramLabel = "Max progression losses",
                                paramValue = advancedRecovery.maxProgressionLosses.toString(),
                                onParamChange = { txt ->
                                    val v = txt.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 50) ?: 6
                                    onUpdateAdvancedRecovery { it.copy(maxProgressionLosses = v) }
                                },
                                suffix = "L",
                            )

                            if (advancedRecovery.insuranceCapEnabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { onUpdateAdvancedRecovery { it.copy(insuranceResetToBase = true) } },
                                        modifier = Modifier.weight(1f).height(34.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (advancedRecovery.insuranceResetToBase) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                    ) {
                                        Text("Reset to Base", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = { onUpdateAdvancedRecovery { it.copy(insuranceResetToBase = false) } },
                                        modifier = Modifier.weight(1f).height(34.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (!advancedRecovery.insuranceResetToBase) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                    ) {
                                        Text("Hold Flat", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }

                            RecoverySwitchAndParamRow(
                                title = "Wager Race / Volume Target",
                                subtitle = "Auto-stop Bot when target wagered volume is reached",
                                checked = advancedRecovery.wagerRaceEnabled,
                                onCheckedChange = { c -> onUpdateAdvancedRecovery { it.copy(wagerRaceEnabled = c) } },
                                paramLabel = "Volume target",
                                paramValue = advancedRecovery.wagerRaceTarget.toString(),
                                onParamChange = { txt ->
                                    val v = txt.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 100.0
                                    onUpdateAdvancedRecovery { it.copy(wagerRaceTarget = v) }
                                },
                                suffix = coinSymbol,
                            )
                        }
                    }
                }
            }
        }

        if (strategies.isEmpty()) {
            item(key = "strategy_empty") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = extra.mutedText,
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("No strategies yet", style = MaterialTheme.typography.titleMedium)
                        Text("Tap New to build your first betting strategy.", style = MaterialTheme.typography.bodySmall, color = extra.mutedText)
                    }
                }
            }
        }

        items(strategies, key = { it.id }) { strategy ->
            val mult = ProvablyFairEngine.multiplierFromChance(strategy.winChance, houseEdgePercent)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("strategy_card_${strategy.id}"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = strategy.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (strategy.isCustom) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Text(
                                            text = "CUSTOM",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = strategy.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = extra.mutedText,
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    editingStrategy = if (strategy.isCustom) {
                                        strategy
                                    } else {
                                        strategy.copy(
                                            id = 0,
                                            name = "${strategy.name} (Copy)",
                                            isCustom = true,
                                        )
                                    }
                                    showCreateDialog = true
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("strategy_edit_${strategy.id}"),
                            ) {
                                Icon(
                                    imageVector = if (strategy.isCustom) Icons.Default.Edit else Icons.Default.ContentCopy,
                                    contentDescription = if (strategy.isCustom) "Edit strategy" else "Duplicate & customize strategy",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (strategy.isCustom) {
                                IconButton(
                                    onClick = { onDeleteStrategy(strategy.id) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete strategy",
                                        tint = extra.mutedText,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        StrategyStatChip("Chance", "${Formatters.roll2(strategy.winChance)}%")
                        StrategyStatChip("Mult", "${Formatters.roll2(mult)}×")
                        StrategyStatChip("Base", "${strategy.baseBetPercent}%")
                        StrategyStatChip(
                            "On Loss",
                            if (strategy.onLossReset) "Reset" else "+${strategy.onLossIncreasePercent.toInt()}%",
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val sysLabel = BettingSystemType.entries
                            .firstOrNull { it.name == strategy.bettingSystem }
                            ?.label ?: "Martingale"
                        StrategyMetaBadge(sysLabel)
                        StrategyMetaBadge(if (strategy.isRollOver) "Roll Over" else "Roll Under")
                        if (!strategy.onWinReset && strategy.onWinIncreasePercent > 0.0) {
                            StrategyMetaBadge("Win +${strategy.onWinIncreasePercent.toInt()}%")
                        }
                        if (strategy.switchOnLossStreak > 0) {
                            StrategyMetaBadge("Flip ${strategy.switchOnLossStreak}L")
                        }
                        if (strategy.resetSeedEveryBets > 0) {
                            StrategyMetaBadge("Seed/${strategy.resetSeedEveryBets}")
                        }
                        if (strategy.maxBetCap > 0.0) {
                            StrategyMetaBadge("Cap ${Formatters.roll2(strategy.maxBetCap)}")
                        }
                        if (strategy.maxConsecutiveLossesStop > 0) {
                            StrategyMetaBadge("Max ${strategy.maxConsecutiveLossesStop}L")
                        }
                        if (strategy.targetBetsCount > 0) {
                            StrategyMetaBadge("${strategy.targetBetsCount} bets")
                        }
                        StrategyMetaBadge("${strategy.betsPerSecond.roundToInt()}/s")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onApplyToAuto(strategy) },
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp),
                            shape = RoundedCornerShape(9.dp),
                        ) {
                            Icon(Icons.Default.AutoMode, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Use in Auto", style = MaterialTheme.typography.labelMedium)
                        }

                        Button(
                            onClick = { onApplyToBot(strategy) },
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp),
                            shape = RoundedCornerShape(9.dp),
                        ) {
                            Icon(Icons.Default.SmartToy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Use in Bot", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateStrategyDialog(
            initial = editingStrategy,
            houseEdgePercent = houseEdgePercent,
            coinSymbol = coinSymbol,
            onDismiss = {
                showCreateDialog = false
                editingStrategy = null
            },
            onSave = { entity ->
                onSaveStrategy(entity)
                showCreateDialog = false
                editingStrategy = null
            },
        )
    }
}

@Composable
private fun RecoverySwitchAndParamRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    paramLabel: String,
    paramValue: String,
    onParamChange: (String) -> Unit,
    suffix: String,
) {
    val extra = LocalDiceBotColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = extra.mutedText)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
        if (checked) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(paramLabel, style = MaterialTheme.typography.labelSmall, color = extra.mutedText, modifier = Modifier.weight(1f))
                CompactNumericInput(
                    value = paramValue,
                    onValueChange = onParamChange,
                    suffix = suffix,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StrategyStatChip(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val extra = LocalDiceBotColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = extra.inputSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
            Text(value, style = MonoNumericStyle.copy(fontSize = 11.sp), color = valueColor)
        }
    }
}

@Composable
private fun StrategyMetaBadge(text: String) {
    val extra = LocalDiceBotColors.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = extra.mutedText,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateStrategyDialog(
    initial: StrategyEntity?,
    houseEdgePercent: Double,
    coinSymbol: String,
    onDismiss: () -> Unit,
    onSave: (StrategyEntity) -> Unit,
) {
    val extra = LocalDiceBotColors.current
    val isEditingExisting = initial != null && initial.id != 0L

    var name by remember { mutableStateOf(initial?.name ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var selectedSystem by remember {
        mutableStateOf(
            BettingSystemType.entries.firstOrNull { it.name == initial?.bettingSystem }
                ?: BettingSystemType.MARTINGALE,
        )
    }
    var chanceText by remember { mutableStateOf((initial?.winChance ?: 49.5).toString()) }
    var isRollOver by remember { mutableStateOf(initial?.isRollOver ?: true) }
    var basePercentText by remember { mutableStateOf((initial?.baseBetPercent ?: 0.5).toString()) }
    var maxBetCapText by remember { mutableStateOf((initial?.maxBetCap ?: 0.0).toString()) }

    var onWinReset by remember { mutableStateOf(initial?.onWinReset ?: true) }
    var onWinIncreaseText by remember { mutableStateOf((initial?.onWinIncreasePercent ?: 0.0).toString()) }
    var onLossReset by remember { mutableStateOf(initial?.onLossReset ?: false) }
    var onLossIncreaseText by remember { mutableStateOf((initial?.onLossIncreasePercent ?: 100.0).toString()) }

    var switchStreakText by remember { mutableStateOf((initial?.switchOnLossStreak ?: 0).toString()) }
    var resetSeedEveryText by remember { mutableStateOf((initial?.resetSeedEveryBets ?: 0).toString()) }
    var stopProfitText by remember { mutableStateOf((initial?.stopOnProfit ?: 10.0).toString()) }
    var stopLossText by remember { mutableStateOf((initial?.stopOnLoss ?: 25.0).toString()) }
    var maxLossesStopText by remember { mutableStateOf((initial?.maxConsecutiveLossesStop ?: 0).toString()) }
    var targetBetsText by remember { mutableStateOf((initial?.targetBetsCount ?: 0).toString()) }
    var betsPerSec by remember { mutableFloatStateOf((initial?.betsPerSecond ?: 8f).coerceIn(1f, 20f)) }

    val parsedChance = (chanceText.toDoubleOrNull() ?: 49.5).coerceIn(0.01, 98.0)
    val liveMult = ProvablyFairEngine.multiplierFromChance(parsedChance, houseEdgePercent)
    val liveTarget = ProvablyFairEngine.targetFromChance(parsedChance, isRollOver)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditingExisting) "Edit Strategy" else "Create New Strategy",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Strategy Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("strategy_dialog_name"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description / Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Betting System Selector
                Text("Betting System", style = MaterialTheme.typography.labelMedium, color = extra.mutedText)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    BettingSystemType.entries.filter { it != BettingSystemType.PROGRAMMER }.forEach { sys ->
                        val active = selectedSystem == sys
                        Surface(
                            onClick = { selectedSystem = sys },
                            shape = RoundedCornerShape(7.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .height(30.dp)
                                .testTag("strategy_dialog_sys_${sys.name}"),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            ) {
                                Text(
                                    text = sys.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // Live Multiplier & Target Preview Strip
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = extra.inputSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Payout: ${Formatters.decimal4(liveMult)}×",
                            style = MonoNumericStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                            color = extra.profitSteady,
                        )
                        Text(
                            text = "${if (isRollOver) "Over" else "Under"} ${Formatters.roll2(liveTarget)}",
                            style = MonoNumericStyle.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = chanceText,
                        onValueChange = { chanceText = it },
                        label = { Text("Win Chance %") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = basePercentText,
                        onValueChange = { basePercentText = it },
                        label = { Text("Base Bet %") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isRollOver) "Condition: Roll Over" else "Condition: Roll Under",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(checked = isRollOver, onCheckedChange = { isRollOver = it })
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // On Win Action (Reset vs Increase by %)
                Text("On Win Action", style = MaterialTheme.typography.labelMedium, color = extra.mutedText)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { onWinReset = true },
                        modifier = Modifier.weight(1f).height(36.dp),
                        border = BorderStroke(
                            1.dp,
                            if (onWinReset) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Text("Reset", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onWinReset = false },
                        modifier = Modifier.weight(1f).height(36.dp),
                        border = BorderStroke(
                            1.dp,
                            if (!onWinReset) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Text("Increase %", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (!onWinReset) {
                    OutlinedTextField(
                        value = onWinIncreaseText,
                        onValueChange = { onWinIncreaseText = it },
                        label = { Text("On Win Increase %") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // On Loss Action (Reset vs Increase by %)
                Text("On Loss Action", style = MaterialTheme.typography.labelMedium, color = extra.mutedText)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { onLossReset = true },
                        modifier = Modifier.weight(1f).height(36.dp),
                        border = BorderStroke(
                            1.dp,
                            if (onLossReset) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Text("Reset", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onLossReset = false },
                        modifier = Modifier.weight(1f).height(36.dp),
                        border = BorderStroke(
                            1.dp,
                            if (!onLossReset) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Text("Increase %", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (!onLossReset) {
                    OutlinedTextField(
                        value = onLossIncreaseText,
                        onValueChange = { onLossIncreaseText = it },
                        label = { Text("On Loss Increase %") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Automation Rules: Flip High/Low & Reset Seed
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = switchStreakText,
                        onValueChange = { switchStreakText = it.filter { c -> c.isDigit() } },
                        label = { Text("Flip on Losses") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = resetSeedEveryText,
                        onValueChange = { resetSeedEveryText = it.filter { c -> c.isDigit() } },
                        label = { Text("Reset Seed / N") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                // Stop Limits: Stop Profit / Stop Loss
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stopProfitText,
                        onValueChange = { stopProfitText = it },
                        label = { Text("Stop Profit ($coinSymbol)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = stopLossText,
                        onValueChange = { stopLossText = it },
                        label = { Text("Stop Loss ($coinSymbol)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                // Safety Caps: Max Bet Cap, Max Consecutive Losses, Target Bets Count
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maxBetCapText,
                        onValueChange = { maxBetCapText = it },
                        label = { Text("Max Bet Cap (0=Off)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = maxLossesStopText,
                        onValueChange = { maxLossesStopText = it.filter { c -> c.isDigit() } },
                        label = { Text("Max Loss Streak") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                OutlinedTextField(
                    value = targetBetsText,
                    onValueChange = { targetBetsText = it.filter { c -> c.isDigit() } },
                    label = { Text("Target Number of Bets (0 = Unlimited)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Speed Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Bot Speed", style = MaterialTheme.typography.labelMedium, color = extra.mutedText)
                    Text(
                        text = "${betsPerSec.roundToInt()} bets/sec",
                        style = MonoNumericStyle.copy(fontSize = 11.5.sp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = betsPerSec,
                    onValueChange = { betsPerSec = it },
                    valueRange = 1f..20f,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safeName = name.trim().ifEmpty { "${selectedSystem.label} Strategy" }
                    val safeDesc = description.trim().ifEmpty {
                        "${selectedSystem.label} • ${Formatters.roll2(parsedChance)}% ${if (isRollOver) "Over" else "Under"}"
                    }
                    onSave(
                        StrategyEntity(
                            id = if (isEditingExisting) initial!!.id else 0,
                            name = safeName,
                            description = safeDesc,
                            winChance = parsedChance,
                            isRollOver = isRollOver,
                            baseBetPercent = (basePercentText.toDoubleOrNull() ?: 0.5).coerceIn(0.01, 100.0),
                            onWinReset = onWinReset,
                            onWinIncreasePercent = if (onWinReset) 0.0 else (onWinIncreaseText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                            onLossReset = onLossReset,
                            onLossIncreasePercent = if (onLossReset) 0.0 else (onLossIncreaseText.toDoubleOrNull() ?: 100.0).coerceAtLeast(0.0),
                            switchOnLossStreak = (switchStreakText.toIntOrNull() ?: 0).coerceAtLeast(0),
                            stopOnProfit = (stopProfitText.toDoubleOrNull() ?: 10.0).coerceAtLeast(0.0),
                            stopOnLoss = (stopLossText.toDoubleOrNull() ?: 25.0).coerceAtLeast(0.0),
                            isCustom = true,
                            bettingSystem = selectedSystem.name,
                            maxBetCap = (maxBetCapText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                            resetSeedEveryBets = (resetSeedEveryText.toIntOrNull() ?: 0).coerceAtLeast(0),
                            maxConsecutiveLossesStop = (maxLossesStopText.toIntOrNull() ?: 0).coerceAtLeast(0),
                            targetBetsCount = (targetBetsText.toIntOrNull() ?: 0).coerceAtLeast(0),
                            betsPerSecond = betsPerSec.coerceIn(1f, 20f),
                        ),
                    )
                },
                modifier = Modifier.testTag("strategy_dialog_save_button"),
            ) {
                Text(if (isEditingExisting) "Update" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
