package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BotSpeedConfig
import com.example.data.Formatters
import com.example.data.ResetSeedRules
import com.example.data.ZigZagRules
import com.example.ui.theme.LocalDiceBotColors
import java.util.Locale

@Composable
fun ResetSeedRulesCard(
    rules: ResetSeedRules,
    onUpdateRules: ((ResetSeedRules) -> ResetSeedRules) -> Unit,
    initiallyExpanded: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var localExpanded by remember { mutableStateOf(initiallyExpanded) }
    val collapseState = LocalDrawerCollapseState.current
    val persistedKey = "right_reset_seed"
    val expanded = if (collapseState.onToggleCollapsed != null) {
        persistedKey !in collapseState.collapsedKeys
    } else {
        localExpanded
    }
    var profitText by remember { mutableStateOf(Formatters.crypto8(rules.afterProfitAmount)) }
    var lossText by remember { mutableStateOf(Formatters.crypto8(rules.afterLossAmount)) }

    LaunchedEffect(rules.afterProfitAmount, rules.afterLossAmount) {
        if ((profitText.toDoubleOrNull() ?: 0.0) != rules.afterProfitAmount) {
            profitText = Formatters.crypto8(rules.afterProfitAmount)
        }
        if ((lossText.toDoubleOrNull() ?: 0.0) != rules.afterLossAmount) {
            lossText = Formatters.crypto8(rules.afterLossAmount)
        }
    }

    CollapsibleAutomationCard(
        title = "Reset Seed",
        icon = Icons.Default.Autorenew,
        expanded = expanded,
        onToggleExpanded = {
            val cb = collapseState.onToggleCollapsed
            if (cb != null) cb(persistedKey, expanded) else localExpanded = !localExpanded
        },
        modifier = modifier,
        testTag = "reset_seed_card_header",
    ) {
        RuleIntRow(
            checked = rules.afterBetsEnabled,
            value = rules.afterBetsCount,
            unitLabel = "Bets",
            onCheckedChange = { c -> onUpdateRules { it.copy(afterBetsEnabled = c) } },
            onValueChange = { v -> onUpdateRules { it.copy(afterBetsCount = v) } },
            testTagPrefix = "reset_seed_bets",
        )
        RuleIntRow(
            checked = rules.afterWinsEnabled,
            value = rules.afterWinsCount,
            unitLabel = "Wins",
            onCheckedChange = { c -> onUpdateRules { it.copy(afterWinsEnabled = c) } },
            onValueChange = { v -> onUpdateRules { it.copy(afterWinsCount = v) } },
            testTagPrefix = "reset_seed_wins",
        )
        RuleIntRow(
            checked = rules.afterWinsInRowEnabled,
            value = rules.afterWinsInRowCount,
            unitLabel = "Wins in a row",
            onCheckedChange = { c -> onUpdateRules { it.copy(afterWinsInRowEnabled = c) } },
            onValueChange = { v -> onUpdateRules { it.copy(afterWinsInRowCount = v) } },
            testTagPrefix = "reset_seed_wins_row",
        )
        RuleIntRow(
            checked = rules.afterLossesEnabled,
            value = rules.afterLossesCount,
            unitLabel = "Losses",
            onCheckedChange = { c -> onUpdateRules { it.copy(afterLossesEnabled = c) } },
            onValueChange = { v -> onUpdateRules { it.copy(afterLossesCount = v) } },
            testTagPrefix = "reset_seed_losses",
        )
        RuleIntRow(
            checked = rules.afterLossesInRowEnabled,
            value = rules.afterLossesInRowCount,
            unitLabel = "Losses in a row",
            onCheckedChange = { c -> onUpdateRules { it.copy(afterLossesInRowEnabled = c) } },
            onValueChange = { v -> onUpdateRules { it.copy(afterLossesInRowCount = v) } },
            testTagPrefix = "reset_seed_losses_row",
        )
        RuleDecimalRow(
            checked = rules.afterProfitEnabled,
            textValue = profitText,
            unitLabel = "Profit",
            onCheckedChange = { c -> onUpdateRules { it.copy(afterProfitEnabled = c) } },
            onTextChange = { txt ->
                profitText = txt
                txt.toDoubleOrNull()?.coerceAtLeast(0.0)?.let { amt ->
                    onUpdateRules { it.copy(afterProfitAmount = amt) }
                }
            },
            testTagPrefix = "reset_seed_profit",
        )
        RuleDecimalRow(
            checked = rules.afterLossEnabled,
            textValue = lossText,
            unitLabel = "Loss",
            onCheckedChange = { c -> onUpdateRules { it.copy(afterLossEnabled = c) } },
            onTextChange = { txt ->
                lossText = txt
                txt.toDoubleOrNull()?.coerceAtLeast(0.0)?.let { amt ->
                    onUpdateRules { it.copy(afterLossAmount = amt) }
                }
            },
            testTagPrefix = "reset_seed_loss",
        )
    }
}

@Composable
fun BotSpeedCard(
    config: BotSpeedConfig,
    onUpdateConfig: ((BotSpeedConfig) -> BotSpeedConfig) -> Unit,
    initiallyExpanded: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    var localExpanded by remember { mutableStateOf(initiallyExpanded) }
    val collapseState = LocalDrawerCollapseState.current
    val persistedKey = "right_bot_speed"
    val expanded = if (collapseState.onToggleCollapsed != null) {
        persistedKey !in collapseState.collapsedKeys
    } else {
        localExpanded
    }
    var speedText by remember { mutableStateOf(String.format(Locale.US, "%.5f", config.betsPerSecond)) }

    LaunchedEffect(config.betsPerSecond) {
        val parsed = speedText.toDoubleOrNull()
        if (parsed == null || kotlin.math.abs(parsed - config.betsPerSecond) > 0.00001) {
            speedText = String.format(Locale.US, "%.5f", config.betsPerSecond)
        }
    }

    CollapsibleAutomationCard(
        title = "Bot Speed",
        icon = Icons.Default.Speed,
        expanded = expanded,
        onToggleExpanded = {
            val cb = collapseState.onToggleCollapsed
            if (cb != null) cb(persistedKey, expanded) else localExpanded = !localExpanded
        },
        leadingExtra = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = config.enabled,
                    onCheckedChange = { en -> onUpdateConfig { it.copy(enabled = en) } },
                    modifier = Modifier.testTag("bot_speed_enable_switch"),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (config.enabled) "On" else "Off",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (config.enabled) MaterialTheme.colorScheme.primary else extra.mutedText,
                )
            }
        },
        modifier = modifier,
        testTag = "bot_speed_card_header",
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompactNumericInput(
                value = speedText,
                onValueChange = { txt ->
                    speedText = txt
                    txt.toDoubleOrNull()?.coerceIn(0.1, 50.0)?.let { bps ->
                        onUpdateConfig { it.copy(betsPerSecond = bps) }
                    }
                },
                modifier = Modifier.weight(1f),
                testTag = "bot_speed_bps_input",
            )
            Text(
                text = "Bets per second",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = "By default, the bot bets as fast as it can. The bot speed setting should only be enabled if you intend to slow down the betting speed or if you are getting errors from the site.",
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
            color = extra.mutedText,
        )
    }
}

@Composable
fun ZigZagRulesCard(
    rules: ZigZagRules,
    onUpdateRules: ((ZigZagRules) -> ZigZagRules) -> Unit,
    initiallyExpanded: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var localExpanded by remember { mutableStateOf(initiallyExpanded) }
    val collapseState = LocalDrawerCollapseState.current
    val persistedKey = "right_zig_zag_high_low"
    val expanded = if (collapseState.onToggleCollapsed != null) {
        persistedKey !in collapseState.collapsedKeys
    } else {
        localExpanded
    }

    CollapsibleAutomationCard(
        title = "Zig Zag / High low",
        icon = Icons.Default.SwapVert,
        expanded = expanded,
        onToggleExpanded = {
            val cb = collapseState.onToggleCollapsed
            if (cb != null) cb(persistedKey, expanded) else localExpanded = !localExpanded
        },
        modifier = modifier,
        testTag = "zigzag_card_header",
    ) {
        RuleIntRow(
            checked = rules.afterBetsEnabled,
            value = rules.afterBetsCount,
            unitLabel = "Bets",
            onCheckedChange = { c -> onUpdateRules { it.copy(afterBetsEnabled = c) } },
            onValueChange = { v -> onUpdateRules { it.copy(afterBetsCount = v) } },
            testTagPrefix = "zigzag_bets",
        )
        RuleIntRow(
            checked = rules.afterWinsEnabled,
            value = rules.afterWinsCount,
            unitLabel = "Wins",
            onCheckedChange = { c -> onUpdateRules { it.copy(afterWinsEnabled = c) } },
            onValueChange = { v -> onUpdateRules { it.copy(afterWinsCount = v) } },
            testTagPrefix = "zigzag_wins",
        )
        RuleIntRow(
            checked = rules.afterWinsInRowEnabled,
            value = rules.afterWinsInRowCount,
            unitLabel = "Wins in a row",
            onCheckedChange = { c -> onUpdateRules { it.copy(afterWinsInRowEnabled = c) } },
            onValueChange = { v -> onUpdateRules { it.copy(afterWinsInRowCount = v) } },
            testTagPrefix = "zigzag_wins_row",
        )
        RuleIntRow(
            checked = rules.afterLossesEnabled,
            value = rules.afterLossesCount,
            unitLabel = "Losses",
            onCheckedChange = { c -> onUpdateRules { it.copy(afterLossesEnabled = c) } },
            onValueChange = { v -> onUpdateRules { it.copy(afterLossesCount = v) } },
            testTagPrefix = "zigzag_losses",
        )
        RuleIntRow(
            checked = rules.afterLossesInRowEnabled,
            value = rules.afterLossesInRowCount,
            unitLabel = "Losses in a row",
            onCheckedChange = { c -> onUpdateRules { it.copy(afterLossesInRowEnabled = c) } },
            onValueChange = { v -> onUpdateRules { it.copy(afterLossesInRowCount = v) } },
            testTagPrefix = "zigzag_losses_row",
        )
    }
}

@Composable
private fun CollapsibleAutomationCard(
    title: String,
    icon: ImageVector,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    leadingExtra: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    testTag: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag(testTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (leadingExtra != null) {
                        leadingExtra()
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(2.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun RuleIntRow(
    checked: Boolean,
    value: Int,
    unitLabel: String,
    onCheckedChange: (Boolean) -> Unit,
    onValueChange: (Int) -> Unit,
    testTagPrefix: String,
) {
    val extra = LocalDiceBotColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier
                .size(28.dp)
                .testTag("${testTagPrefix}_check"),
        )
        Text(
            text = "After every",
            style = MaterialTheme.typography.bodySmall,
            color = extra.mutedText,
        )
        CompactNumericInput(
            value = value.toString(),
            onValueChange = { txt ->
                val digits = txt.filter { it.isDigit() }
                onValueChange(digits.toIntOrNull()?.coerceIn(0, 1_000_000) ?: 0)
            },
            modifier = Modifier.weight(1f),
            testTag = "${testTagPrefix}_input",
        )
        Text(
            text = unitLabel,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(86.dp),
        )
    }
}

@Composable
private fun RuleDecimalRow(
    checked: Boolean,
    textValue: String,
    unitLabel: String,
    onCheckedChange: (Boolean) -> Unit,
    onTextChange: (String) -> Unit,
    testTagPrefix: String,
) {
    val extra = LocalDiceBotColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier
                .size(28.dp)
                .testTag("${testTagPrefix}_check"),
        )
        Text(
            text = "After every",
            style = MaterialTheme.typography.bodySmall,
            color = extra.mutedText,
        )
        CompactNumericInput(
            value = textValue,
            onValueChange = onTextChange,
            modifier = Modifier.weight(1f),
            testTag = "${testTagPrefix}_input",
        )
        Text(
            text = unitLabel,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(86.dp),
        )
    }
}
