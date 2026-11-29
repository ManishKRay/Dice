package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.BigMultiplierSuggestionState
import com.example.engine.BigMultiplierTracker
import com.example.engine.MiniAiAgentAdvice
import com.example.engine.MiniAiVerdict
import com.example.engine.MultiplierDroughtItem
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Completely offline 0 ms Mini AI Agent card.
 * Layer 1 — Hard Local Guardrails (0 ms, Always Enforced):
 * Checks +3% profit target, -10% session loss limit, loss streak alert, and cooldown locks first.
 * Never colors negative profit text red — uses amber warning accent for stops & steady profit color.
 */
@Composable
fun OfflineMiniAiAgentCard(
    advice: MiniAiAgentAdvice,
    anyRunning: Boolean,
    onStopRun: () -> Unit,
    onTakeBreak: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    val accentColor = when (advice.verdict) {
        MiniAiVerdict.HARD_STOP -> extra.warningAccent
        MiniAiVerdict.STOP_PROFIT -> extra.profitSteady
        MiniAiVerdict.CAUTION -> extra.warningAccent
        MiniAiVerdict.SAFE -> MaterialTheme.colorScheme.primary
    }
    val containerColor = when (advice.verdict) {
        MiniAiVerdict.HARD_STOP -> extra.stopActionBg.copy(alpha = 0.14f)
        MiniAiVerdict.STOP_PROFIT -> extra.profitSteady.copy(alpha = 0.10f)
        MiniAiVerdict.CAUTION -> extra.warningAccent.copy(alpha = 0.10f)
        MiniAiVerdict.SAFE -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when (advice.verdict) {
        MiniAiVerdict.SAFE -> MaterialTheme.colorScheme.outlineVariant
        else -> accentColor.copy(alpha = 0.75f)
    }

    // Visual gauge from -10% (0.0) to +3% (1.0)
    val normalizedMeter = ((advice.sessionProfitPercent + advice.lossLimitPercent) /
        (advice.lossLimitPercent + advice.profitTargetPercent)).toFloat().coerceIn(0f, 1f)
    val signedPctText = buildString {
        if (advice.sessionProfitPercent > 0.0) append("+")
        append(String.format(Locale.US, "%.2f", advice.sessionProfitPercent))
        append("%")
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("offline_mini_ai_agent_card"),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Header: Title + Layer 1 / 0 ms badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (advice.guardrailTriggered) Icons.Default.Shield else Icons.Default.Psychology,
                        contentDescription = "Offline Mini AI Agent",
                        tint = accentColor,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Mini AI Agent • Offline",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accentColor.copy(alpha = 0.18f),
                ) {
                    Text(
                        text = advice.layerLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Bold verdict headline
            Text(
                text = advice.headline,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = if (advice.verdict == MiniAiVerdict.SAFE) MaterialTheme.colorScheme.onSurface else accentColor,
            )

            // Detail & Hint
            Text(
                text = advice.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
            )
            Text(
                text = advice.actionHint,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = extra.mutedText,
            )

            // Guardrail discipline meter (-10% <-> +3%)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "-10% Stop",
                    style = MonoNumericStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                    color = extra.warningAccent,
                )
                Text(
                    text = "Session: $signedPctText",
                    style = MonoNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = extra.profitSteady,
                )
                Text(
                    text = "+3% Target",
                    style = MonoNumericStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                    color = extra.profitSteady,
                )
            }
            LinearProgressIndicator(
                progress = { normalizedMeter },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (advice.verdict == MiniAiVerdict.HARD_STOP) extra.warningAccent else extra.profitSteady,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )

            // Immediate Stop / Take Break controls when Layer 1 Guardrail triggers
            if (advice.guardrailTriggered) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (anyRunning) {
                        Button(
                            onClick = onStopRun,
                            colors = ButtonDefaults.buttonColors(containerColor = extra.stopActionBg),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .testTag("mini_ai_stop_run_button"),
                        ) {
                            Icon(Icons.Default.StopCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "Stop Now",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onTakeBreak,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .testTag("mini_ai_take_break_button"),
                    ) {
                        Icon(Icons.Default.PauseCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "Start Cooldown",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Big Multiplier Roll Suggestion card (5x to 9900x).
 * Dynamically tracks Under and Over drought gaps for any custom list of multipliers
 * and outputs the top overdue side suggestion with 1-tap Apply.
 */
@Composable
fun BigMultiplierSuggestionCard(
    state: BigMultiplierSuggestionState,
    trackedCsv: String,
    onApplySuggestion: (MultiplierDroughtItem) -> Unit,
    onUpdateMultipliers: (String) -> Unit,
    onResetDroughts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    var showEditDialog by remember { mutableStateOf(false) }
    var sortByOverdue by remember { mutableStateOf(true) }
    var isMinimized by remember { mutableStateOf(false) }
    val top = state.topSuggestion
    val displayItems = remember(state.items, sortByOverdue) {
        if (sortByOverdue) state.rankedItems else state.items
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("big_multiplier_suggestion_card"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { isMinimized = !isMinimized },
                ) {
                    Icon(
                        imageVector = Icons.Default.TrendingUp,
                        contentDescription = "Big Multiplier Suggestion",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "Big Multiplier Roll Suggestion",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "All ${state.items.size} big multipliers (5x–9900x) • ${state.totalObservedRolls} rolls",
                            style = MaterialTheme.typography.labelSmall,
                            color = extra.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showEditDialog = true },
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("edit_tracked_multipliers_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit tracked multipliers",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(
                        onClick = onResetDroughts,
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("reset_big_mult_droughts_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset drought counters",
                            tint = extra.mutedText,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(
                        onClick = { isMinimized = !isMinimized },
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("minimize_big_mult_card_button"),
                    ) {
                        Icon(
                            imageVector = if (isMinimized) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                            contentDescription = if (isMinimized) "Expand Big Multiplier Tracker" else "Minimize Big Multiplier Tracker",
                            tint = extra.mutedText,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = !isMinimized) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    // Top side suggestion highlight banner
                    if (top != null) {
                        val multLabel = BigMultiplierTracker.formatMultiplierLabel(top.multiplier)
                        val ratioText = String.format(Locale.US, "%.2fx", top.droughtRatio)
                        val expectedGapInt = top.expectedGap.roundToInt().coerceAtLeast(1)

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = extra.profitSteady,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "TOP PICK: ${multLabel}× • ${top.suggestedSideLabel}",
                                            style = MonoNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "Gap ${top.topDrought} / avg $expectedGapInt ($ratioText) • U:${top.underDrought} vs O:${top.overDrought}",
                                        style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                                        color = extra.mutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = { onApplySuggestion(top) },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("apply_top_big_multiplier_button"),
                                ) {
                                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "Apply",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                        }
                    }

                    // Sort bar + Horizontally scrollable drought chips for ALL tracked big multipliers (5x - 9900x)
                    if (displayItems.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (sortByOverdue) "Sorted: Most Overdue First" else "Sorted: 5x → 9900x",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = extra.mutedText,
                            )
                            Surface(
                                onClick = { sortByOverdue = !sortByOverdue },
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.testTag("big_mult_sort_toggle"),
                            ) {
                                Text(
                                    text = if (sortByOverdue) "View 5x→9900x" else "View Hottest",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .testTag("big_multiplier_drought_chips"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            displayItems.forEach { item ->
                                val isTop = top != null && kotlin.math.abs(top.multiplier - item.multiplier) < 0.001
                                val isHot = item.droughtRatio >= 1.0
                                val multText = BigMultiplierTracker.formatMultiplierLabel(item.multiplier)
                                val sideTag = if (item.bestIsOver) "O" else "U"
                                val ratioBadge = String.format(Locale.US, "%.1fx", item.droughtRatio)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = when {
                                        isTop -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                        isHot -> extra.profitSteady.copy(alpha = 0.14f)
                                        else -> extra.inputSurface
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            isTop -> MaterialTheme.colorScheme.primary
                                            isHot -> extra.profitSteady.copy(alpha = 0.65f)
                                            else -> MaterialTheme.colorScheme.outlineVariant
                                        },
                                    ),
                                    modifier = Modifier
                                        .clickable { onApplySuggestion(item) }
                                        .testTag("big_mult_chip_${multText}"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = "${multText}× ($sideTag) • $ratioBadge",
                                            style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                                            color = when {
                                                isTop -> MaterialTheme.colorScheme.primary
                                                isHot -> extra.profitSteady
                                                else -> MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                        Text(
                                            text = "U:${item.underDrought} O:${item.overDrought}",
                                            style = MonoNumericStyle.copy(fontSize = 9.5.sp),
                                            color = extra.mutedText,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        EditTrackedMultipliersDialog(
            currentCsv = trackedCsv,
            onSave = { csv ->
                onUpdateMultipliers(csv)
                showEditDialog = false
            },
            onDismiss = { showEditDialog = false },
        )
    }
}

@Composable
private fun EditTrackedMultipliersDialog(
    currentCsv: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var inputText by remember(currentCsv) { mutableStateOf(currentCsv) }
    val presets = listOf(
        "All Big (37)" to BigMultiplierSuggestionState.DEFAULT_MULTIPLIERS_CSV,
        "Mid Hunters" to "5,10,15,20,25,33,50,75,99,100",
        "Moonshot" to "100,250,500,750,1000,2000,3300,5000,9900",
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Tracked Multipliers (5x–9900x)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter comma-separated multipliers between 5 and 9900. Both Under & Over drought gaps are tracked dynamically on every roll.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalDiceBotColors.current.mutedText,
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("Multipliers (e.g. 5,10,50,100,1000,9900)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tracked_multipliers_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    presets.forEach { (label, csv) ->
                        Surface(
                            onClick = { inputText = csv },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(inputText) },
                modifier = Modifier.testTag("save_tracked_multipliers_button"),
            ) {
                Text("Save List", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
