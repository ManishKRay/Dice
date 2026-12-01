package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TipsAndUpdates
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppSettings
import com.example.data.CustomSuggestionRule
import com.example.data.CustomSuggestionRuleCodec
import com.example.data.SuggestionTriggerType
import com.example.ui.theme.LocalDiceBotColors
import java.util.UUID

@Composable
internal fun SuggestionsTabContent(
    settings: AppSettings,
    rules: List<CustomSuggestionRule>,
    onAddOrUpdateRule: (CustomSuggestionRule) -> Unit,
    onToggleRule: (String, Boolean) -> Unit,
    onDeleteRule: (String) -> Unit,
    onTestRule: (CustomSuggestionRule) -> Unit,
    onResetTriggeredRules: () -> Unit,
) {
    val extra = LocalDiceBotColors.current
    val focusManager = LocalFocusManager.current
    val coin = settings.selectedCoin.symbol

    var editingRuleId by remember { mutableStateOf<String?>(null) }
    var selectedTrigger by remember { mutableStateOf(SuggestionTriggerType.BALANCE_BELOW_PERCENT) }
    var thresholdText by remember { mutableStateOf("80") }
    var messageText by remember { mutableStateOf("Take a breath, only wager and save asset") }
    var notifyEnabled by remember { mutableStateOf(true) }
    var vibrateEnabled by remember { mutableStateOf(true) }
    var playSoundEnabled by remember { mutableStateOf(true) }
    var pauseBotOnTrigger by remember { mutableStateOf(false) }

    val triggerRows = remember { SuggestionTriggerType.entries.chunked(3) }
    val presetRows = remember { CustomSuggestionRuleCodec.quickMessagePresets.chunked(2) }

    fun resetComposer() {
        editingRuleId = null
        selectedTrigger = SuggestionTriggerType.BALANCE_BELOW_PERCENT
        thresholdText = "80"
        messageText = "Take a breath, only wager and save asset"
        notifyEnabled = true
        vibrateEnabled = true
        playSoundEnabled = true
        pauseBotOnTrigger = false
    }

    // 1. Manual Rule Builder (Notify + Vibrate + Custom Message)
    DrawerSectionCard(
        icon = Icons.Default.AddAlert,
        title = "Add Custom Suggestion Rule",
        sectionKey = "right_add_custom_suggestion_rule",
    ) {
        Text(
            text = "Create your own alert rules (e.g. if balance falls below % or amount, notify & vibrate with your custom reminder).",
            style = MaterialTheme.typography.bodySmall,
            color = extra.mutedText,
        )

        Text(
            text = "1. Trigger Condition",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            triggerRows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    rowItems.forEach { trigger ->
                        SelectableChipPill(
                            text = trigger.shortLabel,
                            selected = selectedTrigger == trigger,
                            onClick = {
                                selectedTrigger = trigger
                                if (editingRuleId == null) {
                                    thresholdText = if (trigger.defaultThreshold == trigger.defaultThreshold.toInt().toDouble()) {
                                        trigger.defaultThreshold.toInt().toString()
                                    } else {
                                        trigger.defaultThreshold.toString()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "suggestion_trigger_${trigger.id}",
                        )
                    }
                    repeat(3 - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        Text(
            text = selectedTrigger.label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
        )

        Text(
            text = "2. Trigger Value (${selectedTrigger.suffixFor(coin)})",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        CompactNumericInput(
            value = thresholdText,
            onValueChange = { next ->
                thresholdText = next.filter { it.isDigit() || it == '.' }.take(14)
            },
            suffix = selectedTrigger.suffixFor(coin),
            testTag = "suggestion_threshold_input",
        )

        Text(
            text = "3. Custom Message",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        OutlinedTextField(
            value = messageText,
            onValueChange = { messageText = it.take(180) },
            placeholder = { Text("Take a breath, only wager and save asset") },
            minLines = 2,
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("suggestion_message_input"),
        )

        Text("Quick Presets", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            presetRows.forEachIndexed { rowIdx, rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    rowPresets.forEachIndexed { colIdx, preset ->
                        val idx = rowIdx * 2 + colIdx
                        SelectableChipPill(
                            text = preset.take(20) + if (preset.length > 20) "…" else "",
                            selected = messageText.equals(preset, ignoreCase = true),
                            onClick = { messageText = preset },
                            modifier = Modifier.weight(1f),
                            testTag = "suggestion_preset_$idx",
                        )
                    }
                    if (rowPresets.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        DrawerSwitchRow(
            title = "Show Notification & Banner",
            subtitle = "In-app banner + system notification when triggered",
            checked = notifyEnabled,
            onCheckedChange = { notifyEnabled = it },
            testTag = "suggestion_notify_switch",
        )
        DrawerSwitchRow(
            title = "Vibrate Device",
            subtitle = "Triple-pulse vibration pattern on trigger",
            checked = vibrateEnabled,
            onCheckedChange = { vibrateEnabled = it },
            testTag = "suggestion_vibrate_switch",
        )
        DrawerSwitchRow(
            title = "Play Alert Tone",
            subtitle = "Play audible alert chime when triggered",
            checked = playSoundEnabled,
            onCheckedChange = { playSoundEnabled = it },
            testTag = "suggestion_sound_switch",
        )
        DrawerSwitchRow(
            title = "Auto-Pause Active Bot / Auto",
            subtitle = "Immediately pause Auto/Bot/Script when this happens",
            checked = pauseBotOnTrigger,
            onCheckedChange = { pauseBotOnTrigger = it },
            testTag = "suggestion_pause_bot_switch",
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    try {
                        focusManager.clearFocus(force = true)
                    } catch (_: Exception) {
                        // Ignore IME focus clear issues
                    }
                    val parsed = thresholdText.trim().toDoubleOrNull()
                    val threshold = if (parsed != null && parsed.isFinite() && parsed > 0.0) {
                        parsed.coerceIn(0.00000001, 1_000_000_000_000.0)
                    } else {
                        selectedTrigger.defaultThreshold
                    }
                    val rule = CustomSuggestionRule(
                        id = editingRuleId ?: UUID.randomUUID().toString(),
                        enabled = true,
                        triggerTypeId = selectedTrigger.id,
                        threshold = threshold,
                        message = messageText.trim().ifEmpty { "Take a breath, only wager and save asset" },
                        notifyEnabled = notifyEnabled,
                        vibrateEnabled = vibrateEnabled,
                        playSoundEnabled = playSoundEnabled,
                        pauseBotOnTrigger = pauseBotOnTrigger,
                    )
                    onAddOrUpdateRule(rule)
                    resetComposer()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .testTag("suggestion_save_rule_button"),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    text = if (editingRuleId != null) "Update Rule" else "Add Suggestion Rule",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (editingRuleId != null) {
                TextButton(
                    onClick = {
                        try {
                            focusManager.clearFocus(force = true)
                        } catch (_: Exception) {
                        }
                        resetComposer()
                    },
                    modifier = Modifier.height(40.dp),
                ) {
                    Text("Cancel")
                }
            }
        }
    }

    // 2. Active Suggestion Rules List
    DrawerSectionCard(
        icon = Icons.Default.TipsAndUpdates,
        title = "Your Suggestion Rules (${rules.size})",
        sectionKey = "right_your_suggestion_rules",
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Triggers once per dip/hit, then re-arms automatically.",
                style = MaterialTheme.typography.labelSmall,
                color = extra.mutedText,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = onResetTriggeredRules,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(30.dp)
                    .testTag("suggestion_rearm_all_button"),
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(3.dp))
                Text("Re-Arm", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            }
        }

        if (rules.isEmpty()) {
            Text(
                text = "No custom suggestion rules yet. Add one above to get notified & vibrated automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = extra.mutedText,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rules.forEach { rule ->
                    SuggestionRuleItemCard(
                        rule = rule,
                        coinSymbol = coin,
                        onToggle = { onToggleRule(rule.id, it) },
                        onTest = { onTestRule(rule) },
                        onEdit = {
                            editingRuleId = rule.id
                            selectedTrigger = rule.triggerType
                            thresholdText = if (rule.threshold.isFinite() && rule.threshold == rule.threshold.toInt().toDouble()) {
                                rule.threshold.toInt().toString()
                            } else {
                                rule.threshold.toString()
                            }
                            messageText = rule.message
                            notifyEnabled = rule.notifyEnabled
                            vibrateEnabled = rule.vibrateEnabled
                            playSoundEnabled = rule.playSoundEnabled
                            pauseBotOnTrigger = rule.pauseBotOnTrigger
                        },
                        onDelete = {
                            if (editingRuleId == rule.id) resetComposer()
                            onDeleteRule(rule.id)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SuggestionRuleItemCard(
    rule: CustomSuggestionRule,
    coinSymbol: String,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val extra = LocalDiceBotColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (rule.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = rule.describeCondition(coinSymbol),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (rule.enabled) MaterialTheme.colorScheme.primary else extra.mutedText,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("suggestion_rule_switch_${rule.id}"),
                )
            }

            Text(
                text = "\"${rule.message}\"",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium, fontSize = 12.5.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (rule.notifyEnabled) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = "Notify enabled",
                            tint = extra.profitSteady,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    if (rule.vibrateEnabled) {
                        Icon(
                            imageVector = Icons.Default.Vibration,
                            contentDescription = "Vibrate enabled",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    if (rule.playSoundEnabled) {
                        Icon(
                            imageVector = Icons.Default.VolumeUp,
                            contentDescription = "Sound enabled",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    if (rule.pauseBotOnTrigger) {
                        Icon(
                            imageVector = Icons.Default.PauseCircle,
                            contentDescription = "Auto-pause enabled",
                            tint = extra.warningAccent,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onTest,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("suggestion_rule_test_${rule.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Test notification & vibration",
                            tint = extra.profitSteady,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("suggestion_rule_edit_${rule.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit rule",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("suggestion_rule_delete_${rule.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete rule",
                            tint = extra.warningAccent,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }
    }
}
