package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.BettingSystemType
import com.example.data.Formatters
import com.example.data.StrategyEntity
import com.example.engine.BetConditionTarget
import com.example.engine.BetConditionTrigger
import com.example.engine.ConditionMode
import com.example.engine.ProfitConditionComparator
import com.example.engine.ProfitConditionMetric
import com.example.engine.ProvablyFairEngine
import com.example.engine.StrategyConditionAction
import com.example.engine.StrategyConditionBlock
import com.example.engine.StrategyConditionEngine
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle

/**
 * Stake-style Advanced Bet Strategy Builder dialog matching the attached screenshots:
 * - Condition 1..N cards with (•) Bet Condition / ( ) Profit Condition
 * - On: Every / Every streak of / First streak of / Streak greater than / Streak lower than + count + Bets/Wins/Losses
 *   or Profit Condition (Balance / Profit / Loss + comparator + threshold)
 * - Do: All 14 exact Stake actions + value input with clear button
 * - Minimize & Delete per condition, Add Condition Block button, "Conditions will be executed in a top down order"
 */
@Composable
fun StrategyConditionBuilderDialog(
    initial: StrategyEntity?,
    houseEdgePercent: Double,
    coinSymbol: String,
    onDismiss: () -> Unit,
    onSave: (StrategyEntity) -> Unit,
) {
    val extra = LocalDiceBotColors.current
    val isEditingExisting = initial != null && initial.id != 0L

    var name by remember { mutableStateOf(initial?.name ?: "") }
    var chanceText by remember { mutableStateOf((initial?.winChance ?: 49.5).toString()) }
    var isRollOver by remember { mutableStateOf(initial?.isRollOver ?: true) }
    var basePercentText by remember { mutableStateOf((initial?.baseBetPercent ?: 0.5).toString()) }

    val initialBlocks = remember(initial) {
        val parsed = initial?.conditionsJson?.let { StrategyConditionEngine.deserialize(it) }.orEmpty()
        if (parsed.isNotEmpty()) {
            parsed
        } else if (initial != null) {
            buildDefaultBlocksFromLegacy(initial)
        } else {
            listOf(
                StrategyConditionBlock(
                    id = 1L,
                    mode = ConditionMode.BET,
                    betTrigger = BetConditionTrigger.EVERY,
                    betCountValue = 1,
                    betTarget = BetConditionTarget.BETS,
                    action = StrategyConditionAction.ADD_TO_BET_AMOUNT,
                    actionValue = 0.0,
                ),
            )
        }
    }

    val blocks = remember { mutableStateListOf<StrategyConditionBlock>().apply { addAll(initialBlocks) } }
    var nextBlockId by remember { mutableStateOf((initialBlocks.maxOfOrNull { it.id } ?: 1L) + 1L) }

    val parsedChance = (chanceText.toDoubleOrNull() ?: 49.5).coerceIn(0.01, 98.0)
    val liveMult = ProvablyFairEngine.multiplierFromChance(parsedChance, houseEdgePercent)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header: Advanced Bet + Close X (matching screenshot)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Advanced Bet",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("strategy_builder_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Advanced Bet builder",
                            tint = extra.mutedText,
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Strategy Name
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Strategy Name", fontWeight = FontWeight.SemiBold) },
                        placeholder = { Text("e.g. Safe Recovery / 50x Sniper") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("strategy_dialog_name"),
                    )

                    // Compact Base Dice Setup Row (Win Chance %, Over/Under, Base Bet %)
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
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Base Setup",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Payout: ${Formatters.decimal4(liveMult)}×",
                                    style = MonoNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                    color = extra.profitSteady,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Win Chance", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                                    CompactNumericInput(
                                        value = chanceText,
                                        onValueChange = { chanceText = it },
                                        suffix = "%",
                                        testTag = "strategy_base_chance_input",
                                    )
                                }
                                Column(modifier = Modifier.weight(0.95f)) {
                                    Text("Side", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                                    Surface(
                                        onClick = { isRollOver = !isRollOver },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(40.dp)
                                            .testTag("strategy_base_side_toggle"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = if (isRollOver) "Over" else "Under",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Icon(
                                                imageVector = Icons.Default.SwapHoriz,
                                                contentDescription = "Flip Roll Over/Under",
                                                modifier = Modifier.size(15.dp),
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(0.9f)) {
                                    Text("Base Bet", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                                    CompactNumericInput(
                                        value = basePercentText,
                                        onValueChange = { basePercentText = it },
                                        suffix = "%",
                                        testTag = "strategy_base_bet_pct_input",
                                    )
                                }
                            }
                        }
                    }

                    // Condition 1..N Cards
                    blocks.forEachIndexed { index, block ->
                        ConditionBlockCard(
                            conditionNumber = index + 1,
                            block = block,
                            coinSymbol = coinSymbol,
                            canDelete = blocks.size > 1,
                            onUpdate = { updated -> blocks[index] = updated },
                            onDelete = {
                                if (blocks.size > 1) {
                                    blocks.removeAt(index)
                                }
                            },
                        )
                    }

                    // Add Condition Block full-width button (matching screenshot)
                    Surface(
                        onClick = {
                            blocks.add(
                                StrategyConditionBlock(
                                    id = nextBlockId++,
                                    mode = ConditionMode.BET,
                                    betTrigger = BetConditionTrigger.EVERY,
                                    betCountValue = 1,
                                    betTarget = BetConditionTarget.LOSSES,
                                    action = StrategyConditionAction.INCREASE_BET_AMOUNT,
                                    actionValue = 100.0,
                                ),
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("add_condition_block_button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Add Condition Block",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    // Exact Stake caption from screenshot
                    Text(
                        text = "Conditions will be executed in a top down order",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = extra.mutedText,
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Footer buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val cleanName = name.trim().ifEmpty { "Custom Strategy (${blocks.size} Cond)" }
                            val serialized = StrategyConditionEngine.serialize(blocks)
                            val autoDesc = blocks.take(2).joinToString(" • ") { it.summaryText(coinSymbol) }
                            val entity = StrategyEntity(
                                id = if (isEditingExisting) initial!!.id else 0L,
                                name = cleanName,
                                description = autoDesc.ifEmpty { "Top-down condition strategy" },
                                winChance = parsedChance,
                                isRollOver = isRollOver,
                                baseBetPercent = (basePercentText.toDoubleOrNull() ?: 0.5).coerceIn(0.01, 50.0),
                                onWinReset = initial?.onWinReset ?: true,
                                onWinIncreasePercent = initial?.onWinIncreasePercent ?: 0.0,
                                onLossReset = initial?.onLossReset ?: false,
                                onLossIncreasePercent = initial?.onLossIncreasePercent ?: 0.0,
                                switchOnLossStreak = initial?.switchOnLossStreak ?: 0,
                                stopOnProfit = initial?.stopOnProfit ?: 0.0,
                                stopOnLoss = initial?.stopOnLoss ?: 0.0,
                                isCustom = true,
                                bettingSystem = initial?.bettingSystem ?: BettingSystemType.MARTINGALE.name,
                                maxBetCap = initial?.maxBetCap ?: 0.0,
                                resetSeedEveryBets = initial?.resetSeedEveryBets ?: 0,
                                maxConsecutiveLossesStop = initial?.maxConsecutiveLossesStop ?: 0,
                                targetBetsCount = initial?.targetBetsCount ?: 0,
                                betsPerSecond = initial?.betsPerSecond ?: 8f,
                                conditionsJson = serialized,
                            )
                            onSave(entity)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("strategy_dialog_save"),
                    ) {
                        Text(
                            text = if (isEditingExisting) "Update Strategy" else "Save Strategy",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConditionBlockCard(
    conditionNumber: Int,
    block: StrategyConditionBlock,
    coinSymbol: String,
    canDelete: Boolean,
    onUpdate: (StrategyConditionBlock) -> Unit,
    onDelete: () -> Unit,
) {
    val extra = LocalDiceBotColors.current
    var betCountText by remember(block.id, block.betCountValue) { mutableStateOf(block.betCountValue.toString()) }
    var profitValText by remember(block.id, block.profitThresholdValue) {
        mutableStateOf(
            if (block.profitThresholdValue == 0.0) "0.00000000" else Formatters.crypto8(block.profitThresholdValue),
        )
    }
    var actionValText by remember(block.id, block.action, block.actionValue) {
        mutableStateOf(
            if (block.action.valueSuffix == "%") {
                if (block.actionValue == block.actionValue.toLong().toDouble()) {
                    block.actionValue.toLong().toString()
                } else {
                    block.actionValue.toString()
                }
            } else {
                Formatters.crypto8(block.actionValue)
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Condition $conditionNumber",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("condition_block_card_$conditionNumber"),
            shape = RoundedCornerShape(12.dp),
            color = extra.inputSurface.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            if (block.minimized) {
                // Minimized 1-line summary card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = block.summaryText(coinSymbol),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = { onUpdate(block.copy(minimized = false)) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.height(34.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Expand", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Default.OpenInFull, contentDescription = "Expand condition", modifier = Modifier.size(14.dp))
                            }
                        }
                        if (canDelete) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                onClick = onDelete,
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.height(34.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Delete", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Default.Delete, contentDescription = "Delete condition", modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                // Expanded full condition builder matching Stake screenshot
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Radio row: (•) Bet Condition   ( ) Profit Condition
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable { onUpdate(block.copy(mode = ConditionMode.BET)) }
                                .testTag("cond_${conditionNumber}_bet_radio"),
                        ) {
                            RadioButton(
                                selected = block.mode == ConditionMode.BET,
                                onClick = { onUpdate(block.copy(mode = ConditionMode.BET)) },
                            )
                            Text(
                                text = "Bet Condition",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable { onUpdate(block.copy(mode = ConditionMode.PROFIT)) }
                                .testTag("cond_${conditionNumber}_profit_radio"),
                        ) {
                            RadioButton(
                                selected = block.mode == ConditionMode.PROFIT,
                                onClick = { onUpdate(block.copy(mode = ConditionMode.PROFIT)) },
                            )
                            Text(
                                text = "Profit Condition",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    // ON Section
                    Text(
                        text = "On",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    if (block.mode == ConditionMode.BET) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ConditionDropdownField(
                                selectedText = block.betTrigger.label,
                                options = BetConditionTrigger.entries.map { it.label },
                                onSelectIndex = { idx ->
                                    onUpdate(block.copy(betTrigger = BetConditionTrigger.entries[idx]))
                                },
                                modifier = Modifier.weight(1.35f),
                                testTag = "cond_${conditionNumber}_trigger_dropdown",
                            )
                            ConditionNumericBox(
                                value = betCountText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(5)
                                    betCountText = digits
                                    val parsed = digits.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                    onUpdate(block.copy(betCountValue = parsed))
                                },
                                modifier = Modifier.weight(0.68f),
                                showClear = false,
                                testTag = "cond_${conditionNumber}_count_input",
                            )
                            ConditionDropdownField(
                                selectedText = block.betTarget.label,
                                options = BetConditionTarget.entries.map { it.label },
                                onSelectIndex = { idx ->
                                    onUpdate(block.copy(betTarget = BetConditionTarget.entries[idx]))
                                },
                                modifier = Modifier.weight(0.95f),
                                testTag = "cond_${conditionNumber}_target_dropdown",
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ConditionDropdownField(
                                    selectedText = block.profitMetric.label,
                                    options = ProfitConditionMetric.entries.map { it.label },
                                    onSelectIndex = { idx ->
                                        onUpdate(block.copy(profitMetric = ProfitConditionMetric.entries[idx]))
                                    },
                                    modifier = Modifier.weight(0.95f),
                                    testTag = "cond_${conditionNumber}_metric_dropdown",
                                )
                                ConditionDropdownField(
                                    selectedText = block.profitComparator.label,
                                    options = ProfitConditionComparator.entries.map { it.label },
                                    onSelectIndex = { idx ->
                                        onUpdate(block.copy(profitComparator = ProfitConditionComparator.entries[idx]))
                                    },
                                    modifier = Modifier.weight(1.35f),
                                    testTag = "cond_${conditionNumber}_comparator_dropdown",
                                )
                            }
                            ConditionNumericBox(
                                value = profitValText,
                                onValueChange = { raw ->
                                    profitValText = raw
                                    onUpdate(block.copy(profitThresholdValue = raw.toDoubleOrNull() ?: 0.0))
                                },
                                suffix = coinSymbol,
                                showClear = true,
                                onClear = {
                                    profitValText = "0.00000000"
                                    onUpdate(block.copy(profitThresholdValue = 0.0))
                                },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "cond_${conditionNumber}_profit_val_input",
                            )
                        }
                    }

                    // DO Section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Do",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (block.action.needsValue) {
                            Text(
                                text = if (block.action.valueSuffix == "%") "Percent (%)" else coinSymbol,
                                style = MaterialTheme.typography.labelSmall,
                                color = extra.mutedText,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ConditionDropdownField(
                            selectedText = block.action.label,
                            options = StrategyConditionAction.entries.map { it.label },
                            onSelectIndex = { idx ->
                                val nextAction = StrategyConditionAction.entries[idx]
                                val defaultVal = when {
                                    !nextAction.needsValue -> 0.0
                                    nextAction.valueSuffix == "%" && block.action.valueSuffix != "%" -> 10.0
                                    else -> block.actionValue
                                }
                                onUpdate(block.copy(action = nextAction, actionValue = defaultVal))
                            },
                            modifier = Modifier.weight(1.15f),
                            testTag = "cond_${conditionNumber}_action_dropdown",
                        )

                        if (block.action.needsValue) {
                            ConditionNumericBox(
                                value = actionValText,
                                onValueChange = { raw ->
                                    actionValText = raw
                                    onUpdate(block.copy(actionValue = raw.toDoubleOrNull() ?: 0.0))
                                },
                                suffix = block.action.valueSuffix,
                                showClear = true,
                                onClear = {
                                    actionValText = if (block.action.valueSuffix == "%") "0" else "0.00000000"
                                    onUpdate(block.copy(actionValue = 0.0))
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "cond_${conditionNumber}_action_val_input",
                            )
                        }
                    }

                    // Minimize & Delete row (matching screenshot)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { onUpdate(block.copy(minimized = true)) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("cond_${conditionNumber}_minimize_btn"),
                        ) {
                            Text("Minimize", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Default.CloseFullscreen, contentDescription = "Minimize condition", modifier = Modifier.size(15.dp))
                        }

                        Spacer(Modifier.width(8.dp))

                        Button(
                            onClick = onDelete,
                            enabled = canDelete,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("cond_${conditionNumber}_delete_btn"),
                        ) {
                            Text("Delete", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Default.Delete, contentDescription = "Delete condition", modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConditionDropdownField(
    selectedText: String,
    options: List<String>,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    val extra = LocalDiceBotColors.current
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(8.dp),
            color = extra.inputSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .testTag(testTag),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = selectedText,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Select option",
                    tint = extra.mutedText,
                    modifier = Modifier.size(17.dp),
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 320.dp),
        ) {
            options.forEachIndexed { idx, label ->
                val isSelected = label == selectedText
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectIndex(idx)
                    },
                )
            }
        }
    }
}

@Composable
private fun ConditionNumericBox(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    suffix: String = "",
    showClear: Boolean = false,
    onClear: () -> Unit = {},
    testTag: String = "",
) {
    val extra = LocalDiceBotColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = extra.inputSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.height(42.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MonoNumericStyle.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .weight(1f)
                    .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
            )
            if (suffix.isNotEmpty()) {
                Spacer(Modifier.width(3.dp))
                Text(
                    text = suffix,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = extra.mutedText,
                )
            }
            if (showClear) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear value",
                    tint = extra.mutedText,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable(onClick = onClear),
                )
            }
        }
    }
}

private fun buildDefaultBlocksFromLegacy(entity: StrategyEntity): List<StrategyConditionBlock> {
    val list = mutableListOf<StrategyConditionBlock>()
    var id = 1L
    if (!entity.onLossReset && entity.onLossIncreasePercent > 0.0) {
        list.add(
            StrategyConditionBlock(
                id = id++,
                mode = ConditionMode.BET,
                betTrigger = BetConditionTrigger.EVERY,
                betCountValue = 1,
                betTarget = BetConditionTarget.LOSSES,
                action = StrategyConditionAction.INCREASE_BET_AMOUNT,
                actionValue = entity.onLossIncreasePercent,
            ),
        )
    }
    if (entity.onWinReset) {
        list.add(
            StrategyConditionBlock(
                id = id++,
                mode = ConditionMode.BET,
                betTrigger = BetConditionTrigger.EVERY,
                betCountValue = 1,
                betTarget = BetConditionTarget.WINS,
                action = StrategyConditionAction.RESET_BET_AMOUNT,
                actionValue = 0.0,
            ),
        )
    } else if (entity.onWinIncreasePercent > 0.0) {
        list.add(
            StrategyConditionBlock(
                id = id++,
                mode = ConditionMode.BET,
                betTrigger = BetConditionTrigger.EVERY,
                betCountValue = 1,
                betTarget = BetConditionTarget.WINS,
                action = StrategyConditionAction.INCREASE_BET_AMOUNT,
                actionValue = entity.onWinIncreasePercent,
            ),
        )
    }
    if (entity.switchOnLossStreak > 0) {
        list.add(
            StrategyConditionBlock(
                id = id++,
                mode = ConditionMode.BET,
                betTrigger = BetConditionTrigger.EVERY_STREAK_OF,
                betCountValue = entity.switchOnLossStreak,
                betTarget = BetConditionTarget.LOSSES,
                action = StrategyConditionAction.SWITCH_OVER_UNDER,
                actionValue = 0.0,
            ),
        )
    }
    if (list.isEmpty()) {
        list.add(
            StrategyConditionBlock(
                id = 1L,
                mode = ConditionMode.BET,
                betTrigger = BetConditionTrigger.EVERY,
                betCountValue = 1,
                betTarget = BetConditionTarget.BETS,
                action = StrategyConditionAction.ADD_TO_BET_AMOUNT,
                actionValue = 0.0,
            ),
        )
    }
    return list
}
