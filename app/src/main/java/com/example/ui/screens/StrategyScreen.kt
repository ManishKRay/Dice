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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.AdvancedRecoveryConfig
import com.example.data.BettingSystemType
import com.example.data.Formatters
import com.example.data.StrategyEntity
import com.example.engine.ProvablyFairEngine
import com.example.engine.StrategyConditionEngine
import com.example.ui.components.CompactNumericInput
import com.example.ui.components.ImportStrategyCodeDialog
import com.example.ui.components.ShareStrategyCodeDialog
import com.example.ui.components.StrategyConditionBuilderDialog
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StrategyScreen(
    strategies: List<StrategyEntity>,
    activeBettingSystem: BettingSystemType,
    advancedRecovery: AdvancedRecoveryConfig,
    houseEdgePercent: Double,
    coinSymbol: String,
    hasDiscordWebhook: Boolean,
    hasTelegramBot: Boolean,
    onSelectBettingSystem: (BettingSystemType) -> Unit,
    onUpdateAdvancedRecovery: ((AdvancedRecoveryConfig) -> AdvancedRecoveryConfig) -> Unit,
    onApplyToAuto: (StrategyEntity) -> Unit,
    onApplyToBot: (StrategyEntity) -> Unit,
    onSaveStrategy: (StrategyEntity) -> Unit,
    onDeleteStrategy: (Long) -> Unit,
    onImportStrategy: (StrategyEntity) -> Unit,
    onPostStrategyToDiscord: (StrategyEntity) -> Unit,
    onPostStrategyToTelegram: (StrategyEntity) -> Unit,
    onOpenAlertsSetup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingStrategy by remember { mutableStateOf<StrategyEntity?>(null) }
    var sharingStrategy by remember { mutableStateOf<StrategyEntity?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Strategies & Systems",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Advanced condition builder, betting systems & guards",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedText,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { showImportDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("strategy_import_button"),
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Import strategy code", modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                    Button(
                        onClick = {
                            editingStrategy = null
                            showCreateDialog = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("strategy_create_button"),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }

        // Betting Systems Switcher (Martingale, Fibonacci, d'Alembert, Labouchere, Paroli, Oscar's Grind, Programmer)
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

        // Advanced Automation & Recovery Guards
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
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
                                        Text("Reset to Base", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                    }
                                    OutlinedButton(
                                        onClick = { onUpdateAdvancedRecovery { it.copy(insuranceResetToBase = false) } },
                                        modifier = Modifier.weight(1f).height(34.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (!advancedRecovery.insuranceResetToBase) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                    ) {
                                        Text("Hold Flat", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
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
                        Text("No strategies yet", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text("Tap New to build an Advanced Bet condition strategy.", style = MaterialTheme.typography.bodySmall, color = extra.mutedText)
                    }
                }
            }
        }

        items(strategies, key = { it.id }) { strategy ->
            val mult = ProvablyFairEngine.multiplierFromChance(strategy.winChance, houseEdgePercent)
            val parsedConditions = remember(strategy.conditionsJson) {
                StrategyConditionEngine.deserialize(strategy.conditionsJson)
            }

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
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (parsedConditions.isNotEmpty()) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = extra.profitSteady.copy(alpha = 0.16f),
                                    ) {
                                        Text(
                                            text = "${parsedConditions.size} COND",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = extra.profitSteady,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                        )
                                    }
                                } else if (strategy.isCustom) {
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
                                onClick = { sharingStrategy = strategy },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("strategy_share_${strategy.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Share strategy code to Discord or Telegram",
                                    tint = extra.profitSteady,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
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
                            if (parsedConditions.isNotEmpty()) "Rules" else "On Loss",
                            if (parsedConditions.isNotEmpty()) {
                                "${parsedConditions.size} Top-Down"
                            } else if (strategy.onLossReset) {
                                "Reset"
                            } else {
                                "+${strategy.onLossIncreasePercent.toInt()}%"
                            },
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
                        if (parsedConditions.isNotEmpty()) {
                            StrategyMetaBadge("Advanced Top-Down")
                        }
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
                            Text("Use in Auto", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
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
                            Text("Use in Bot", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        StrategyConditionBuilderDialog(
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

    sharingStrategy?.let { toShare ->
        ShareStrategyCodeDialog(
            strategy = toShare,
            houseEdgePercent = houseEdgePercent,
            coinSymbol = coinSymbol,
            hasDiscordWebhook = hasDiscordWebhook,
            hasTelegramBot = hasTelegramBot,
            onPostToDiscordWebhook = onPostStrategyToDiscord,
            onPostToTelegramBot = onPostStrategyToTelegram,
            onOpenAlertsSetup = onOpenAlertsSetup,
            onDismiss = { sharingStrategy = null },
        )
    }

    if (showImportDialog) {
        ImportStrategyCodeDialog(
            houseEdgePercent = houseEdgePercent,
            coinSymbol = coinSymbol,
            onImport = { imported ->
                onImportStrategy(imported)
                showImportDialog = false
            },
            onDismiss = { showImportDialog = false },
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
                Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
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
            Text(value, style = MonoNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold), color = valueColor)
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
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
            color = extra.mutedText,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
