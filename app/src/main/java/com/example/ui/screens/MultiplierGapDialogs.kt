package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Formatters
import com.example.engine.GapTablePreset
import com.example.engine.MultiplierGapState
import com.example.engine.MultiplierGapTracker
import com.example.ui.components.CompactNumericInput
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle

@Composable
internal fun EditSingleMultiplierDialog(
    initialMultiplier: Double,
    houseEdgePercent: Double,
    gapFactor: Double,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (newMultiplier: Double) -> Unit,
    onDelete: () -> Unit,
) {
    val extra = LocalDiceBotColors.current
    val focusManager = LocalFocusManager.current
    var inputText by remember(initialMultiplier) {
        mutableStateOf(MultiplierGapTracker.formatMultiplierNumber(initialMultiplier))
    }

    val parsed = remember(inputText) {
        inputText.trim().trimEnd('x', 'X', '×').toDoubleOrNull()
            ?.takeIf { it.isFinite() && it in MultiplierGapState.MIN_MULTIPLIER..MultiplierGapState.MAX_MULTIPLIER }
    }
    val preview = remember(parsed, houseEdgePercent, gapFactor) {
        parsed?.let { MultiplierGapTracker.buildPreviewRow(it, houseEdgePercent, gapFactor) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Edit ${MultiplierGapTracker.formatMultiplier(initialMultiplier)} Multiplier",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Change this row to any multiplier (1.01x – 9900x). Win chance, targets, and gaps update automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.mutedText,
                )

                CompactNumericInput(
                    value = inputText,
                    onValueChange = { next ->
                        inputText = next.filter { it.isDigit() || it == '.' }.take(8)
                    },
                    suffix = "x",
                    testTag = "edit_single_multiplier_input",
                )

                if (preview != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "${MultiplierGapTracker.formatMultiplier(preview.multiplier)} • Win Chance ${Formatters.roll2(preview.winChance)}%",
                                style = MonoNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = Color(0xFFF5C842),
                            )
                            Text(
                                text = "Under < ${Formatters.roll2(preview.underTarget)}  •  Over > ${Formatters.roll2(preview.overTarget)}",
                                style = MonoNumericStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "1 in ${MultiplierGapTracker.formatIntWithCommas(preview.expectedAvg)}  •  Alert ${MultiplierGapTracker.formatIntWithCommas(preview.alertThreshold)}+ misses",
                                style = MonoNumericStyle.copy(fontSize = 10.5.sp),
                                color = extra.mutedText,
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Enter a valid number between 1.01 and 9900.",
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.warningAccent,
                    )
                }

                if (canDelete) {
                    OutlinedButton(
                        onClick = {
                            try {
                                focusManager.clearFocus(force = true)
                            } catch (_: Exception) {
                            }
                            onDelete()
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_single_multiplier_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Remove multiplier row",
                            tint = extra.warningAccent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Remove ${MultiplierGapTracker.formatMultiplier(initialMultiplier)} Row",
                            color = extra.warningAccent,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = parsed ?: return@Button
                    try {
                        focusManager.clearFocus(force = true)
                    } catch (_: Exception) {
                    }
                    onSave(value)
                },
                enabled = parsed != null,
                modifier = Modifier.testTag("save_single_multiplier_button"),
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
internal fun EditMultiplierListDialog(
    currentMultipliers: List<Double>,
    onDismiss: () -> Unit,
    onApplyList: (List<Double>) -> Unit,
) {
    val extra = LocalDiceBotColors.current
    val focusManager = LocalFocusManager.current
    var csvText by remember(currentMultipliers) {
        mutableStateOf(MultiplierGapTracker.formatEditableMultipliersCsv(currentMultipliers))
    }
    val parsedList = remember(csvText) {
        MultiplierGapTracker.parseCustomMultipliersCsv(csvText)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Edit Multiplier List",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Edit, add, or remove any multipliers separated by commas (1.01x – 9900x). All Over/Under targets & alerts recalculate live.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.mutedText,
                )

                OutlinedTextField(
                    value = csvText,
                    onValueChange = { csvText = it.take(400) },
                    label = { Text("Multipliers (comma separated)") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_multiplier_list_input"),
                )

                Text(
                    text = "${parsedList.size} valid multipliers ready",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (parsedList.isNotEmpty()) MaterialTheme.colorScheme.primary else extra.warningAccent,
                )

                Text(
                    text = "Quick Presets",
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.mutedText,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GapTablePreset.entries.forEach { preset ->
                        OutlinedButton(
                            onClick = {
                                csvText = MultiplierGapTracker.formatEditableMultipliersCsv(
                                    MultiplierGapState.presetMultipliers(preset),
                                )
                            },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .testTag("edit_list_preset_${preset.name}"),
                        ) {
                            Text(
                                text = when (preset) {
                                    GapTablePreset.FULL -> "Full (${MultiplierGapState.FULL_TABLE_MULTIPLIERS.size})"
                                    GapTablePreset.COMPACT -> "Compact (${MultiplierGapState.COMPACT_MULTIPLIERS.size})"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (parsedList.isEmpty()) return@Button
                    try {
                        focusManager.clearFocus(force = true)
                    } catch (_: Exception) {
                    }
                    onApplyList(parsedList)
                },
                enabled = parsedList.isNotEmpty(),
                modifier = Modifier.testTag("save_multiplier_list_button"),
            ) {
                Text("Apply (${parsedList.size})", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
