package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppSettings
import com.example.data.Formatters
import com.example.engine.GapStatus
import com.example.engine.GapTablePreset
import com.example.engine.HeatMapBucket
import com.example.engine.MultiplierGapRow
import com.example.engine.MultiplierGapState
import com.example.engine.MultiplierGapTracker
import com.example.ui.components.CompactNumericInput
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import java.util.Locale
import kotlin.math.abs

private val GoldMultiColor = Color(0xFFF5C842)
private val DueGoldColor = Color(0xFFF5C842)
private val OverdueOrangeColor = Color(0xFFF58220)
private val ColdHeatBlue = Color(0xFF38BDF8)
private val HotHeatAmber = Color(0xFFF59E0B)

@Composable
fun MultiplierGapFinderScreen(
    settings: AppSettings,
    gapState: MultiplierGapState,
    activeBoardWinChance: Double,
    activeBoardIsRollOver: Boolean,
    historyRollsCount: Int,
    onSetTargetLive: (multiplier: Double, winChance: Double, isRollOver: Boolean) -> Unit,
    onAddCustomMultiplier: (Double) -> Unit,
    onEditMultiplier: (oldMultiplier: Double, newMultiplier: Double) -> Unit,
    onReplaceMultipliers: (List<Double>) -> Unit,
    onRemoveCustomMultiplier: (Double) -> Unit,
    onSetGapFactor: (Double) -> Unit,
    onResetGapTracker: () -> Unit,
    onLoadHistoryIntoGapTracker: () -> Unit,
    onOpenManualBoard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    val focusManager = LocalFocusManager.current
    val isDark = settings.isDarkMode

    var selectedPreset by remember { mutableStateOf(GapTablePreset.FULL) }
    var showTargetDetails by remember { mutableStateOf(true) }
    var use20Zones by remember { mutableStateOf(false) }
    var customMultInput by remember { mutableStateOf("") }
    var editingRowMultiplier by remember { mutableStateOf<Double?>(null) }
    var showEditListDialog by remember { mutableStateOf(false) }

    val parsedCustomMult = remember(customMultInput) {
        customMultInput.trim().trimEnd('x', 'X', '×').toDoubleOrNull()
            ?.takeIf { it.isFinite() && it in MultiplierGapState.MIN_MULTIPLIER..MultiplierGapState.MAX_MULTIPLIER }
    }
    val previewRow = remember(parsedCustomMult, settings.houseEdgePercent, gapState.gapFactor) {
        parsedCustomMult?.let {
            MultiplierGapTracker.buildPreviewRow(it, settings.houseEdgePercent, gapState.gapFactor)
        }
    }

    val displayedRows = remember(gapState.rows, selectedPreset) {
        when (selectedPreset) {
            GapTablePreset.FULL -> gapState.rows
            GapTablePreset.COMPACT -> gapState.rows.filter { row ->
                row.isCustom || MultiplierGapState.COMPACT_MULTIPLIERS.any { abs(it - row.multiplier) < 0.005 }
            }.ifEmpty { gapState.rows }
        }
    }

    val activeBoardMult = remember(activeBoardWinChance, settings.houseEdgePercent) {
        val payoutBase = (100.0 - settings.houseEdgePercent).coerceAtLeast(50.0)
        payoutBase / activeBoardWinChance.coerceAtLeast(0.01)
    }
    val activeBoardTarget = remember(activeBoardWinChance, activeBoardIsRollOver) {
        if (activeBoardIsRollOver) MultiplierGapTracker.computeOverTarget(activeBoardWinChance)
        else MultiplierGapTracker.computeUnderTarget(activeBoardWinChance)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 620.dp)
            .testTag("multiplier_gap_finder_screen"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. Live Board Status & Quick Actions Header
        item(key = "gap_header_card") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Multiplier Gap Finder",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${MultiplierGapTracker.formatIntWithCommas(gapState.totalRolls)} rolls logged • Edge ${Formatters.roll2(settings.houseEdgePercent)}% • Tap Over/Under to set live",
                                style = MaterialTheme.typography.labelSmall,
                                color = extra.mutedText,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (historyRollsCount > 0) {
                                Surface(
                                    onClick = onLoadHistoryIntoGapTracker,
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.testTag("gap_load_history_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.History,
                                            contentDescription = "Load saved history rolls",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Sync ($historyRollsCount)",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                            Surface(
                                onClick = onResetGapTracker,
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.testTag("gap_reset_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Reset logged rolls and gaps",
                                        tint = extra.mutedText,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "Reset",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    // Active Board Target Live Strip
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "LIVE BOARD TARGET",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "${MultiplierGapTracker.formatMultiplier(activeBoardMult)} • " +
                                        "${if (activeBoardIsRollOver) "▲ Over" else "▼ Under"} ${Formatters.roll2(activeBoardTarget)} " +
                                        "(${Formatters.roll2(activeBoardWinChance)}%)",
                                    style = MonoNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Surface(
                                onClick = onOpenManualBoard,
                                shape = RoundedCornerShape(7.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("gap_open_board_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Board",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Icon(
                                        imageVector = Icons.Default.OpenInNew,
                                        contentDescription = "Open Manual Board",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. MULTIPLIER GAPS Table (Full / Compact + Editable Multipliers)
        item(key = "multiplier_gaps_table_card") {
            val tableBg = if (isDark) Color(0xFF0B0D12) else MaterialTheme.colorScheme.surface
            val tableBorder = if (isDark) Color(0xFF232834) else MaterialTheme.colorScheme.outlineVariant
            val activeRowBorder = if (isDark) Color(0xFF475569) else MaterialTheme.colorScheme.primary
            val subtleText = if (isDark) Color(0xFF8B949E) else extra.mutedText

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tableBg,
                border = BorderStroke(1.dp, tableBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("multiplier_gaps_table"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Top Title + Due / Overdue Legend matching screenshot
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "MULTIPLIER GAPS",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.9.sp,
                            ),
                            color = if (isDark) Color(0xFFD0D7DE) else MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LegendDotLabel(color = DueGoldColor, label = "due")
                            LegendDotLabel(color = OverdueOrangeColor, label = "overdue")
                        }
                    }

                    Text(
                        text = "Bets since each multiplier last paid, betting Over or Under",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                        color = subtleText,
                    )

                    // Preset tabs (Full Table / Compact / Big 5x-9900x)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GapTablePreset.entries.forEach { preset ->
                            val selected = selectedPreset == preset
                            Surface(
                                onClick = { selectedPreset = preset },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.45f else 0.9f),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(30.dp)
                                    .testTag("gap_preset_${preset.name}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    // Alert Gap Factor + Target Details Toggle Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Alert:",
                                style = MaterialTheme.typography.labelSmall,
                                color = subtleText,
                            )
                            listOf(1.5, 2.0, 2.5, 3.0).forEach { factor ->
                                val activeFactor = abs(gapState.gapFactor - factor) < 0.05
                                Surface(
                                    onClick = { onSetGapFactor(factor) },
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (activeFactor) OverdueOrangeColor.copy(alpha = 0.22f) else Color.Transparent,
                                    border = BorderStroke(
                                        1.dp,
                                        if (activeFactor) OverdueOrangeColor else tableBorder,
                                    ),
                                    modifier = Modifier.testTag("gap_factor_${factor}"),
                                ) {
                                    Text(
                                        text = "${factor}x",
                                        style = MonoNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                        color = if (activeFactor) OverdueOrangeColor else subtleText,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                onClick = { showEditListDialog = true },
                                shape = RoundedCornerShape(6.dp),
                                color = GoldMultiColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, GoldMultiColor.copy(alpha = 0.7f)),
                                modifier = Modifier.testTag("gap_edit_multipliers_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit multipliers",
                                        tint = GoldMultiColor,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "Edit",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                        color = GoldMultiColor,
                                    )
                                }
                            }

                            Surface(
                                onClick = { showTargetDetails = !showTargetDetails },
                                shape = RoundedCornerShape(6.dp),
                                color = if (showTargetDetails) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent,
                                border = BorderStroke(
                                    1.dp,
                                    if (showTargetDetails) MaterialTheme.colorScheme.primary else tableBorder,
                                ),
                                modifier = Modifier.testTag("gap_toggle_targets_button"),
                            ) {
                                Text(
                                    text = if (showTargetDetails) "Hide Ranges" else "Show Ranges",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    color = if (showTargetDetails) MaterialTheme.colorScheme.primary else subtleText,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }

                    // Table Column Header: Multi | 1 in | ▲ Over | ▼ Under
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Multi",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = subtleText,
                            modifier = Modifier.weight(1.35f),
                        )
                        Text(
                            text = "1 in",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = subtleText,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.95f),
                        )
                        Text(
                            text = "▲ Over",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = subtleText,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.95f),
                        )
                        Text(
                            text = "▼ Under",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = subtleText,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.95f),
                        )
                    }

                    HorizontalDivider(color = tableBorder, thickness = 0.8.dp)

                    // Multiplier Rows
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        displayedRows.forEach { row ->
                            val isActiveRow = abs(row.winChance - activeBoardWinChance) < 0.025
                            val isActiveOver = isActiveRow && activeBoardIsRollOver
                            val isActiveUnder = isActiveRow && !activeBoardIsRollOver

                            MultiplierGapTableRow(
                                row = row,
                                totalRolls = gapState.totalRolls,
                                isDark = isDark,
                                showTargetDetails = showTargetDetails,
                                isActiveRow = isActiveRow,
                                isActiveOver = isActiveOver,
                                isActiveUnder = isActiveUnder,
                                activeRowBorder = activeRowBorder,
                                subtleText = subtleText,
                                onClickMultiplier = { editingRowMultiplier = row.multiplier },
                                onClickOver = { onSetTargetLive(row.multiplier, row.winChance, true) },
                                onClickUnder = { onSetTargetLive(row.multiplier, row.winChance, false) },
                                onRemoveCustom = if (row.isCustom && gapState.rows.size > 1) {
                                    { onRemoveCustomMultiplier(row.multiplier) }
                                } else {
                                    null
                                },
                            )
                        }
                    }

                    Text(
                        text = "Tip: Tap any multiplier to edit/remove it. Tap ▲ Over or ▼ Under to set live on your board.",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = subtleText,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }

        // 4. Dynamic Custom Multiplier Calculator & Adder
        item(key = "dynamic_custom_multiplier_card") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Dynamic Custom Multiplier",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Type any multiplier (1.01x – 9900x) to auto-compute Win Chance (99/M), Under/Over targets, and Alert (${gapState.gapFactor}x gap) live.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedText,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompactNumericInput(
                            value = customMultInput,
                            onValueChange = { next ->
                                customMultInput = next.filter { it.isDigit() || it == '.' }.take(8)
                            },
                            suffix = "x",
                            testTag = "custom_gap_multiplier_input",
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                val mult = parsedCustomMult ?: return@Button
                                try {
                                    focusManager.clearFocus(force = true)
                                } catch (_: Exception) {
                                }
                                onAddCustomMultiplier(mult)
                                customMultInput = ""
                            },
                            enabled = parsedCustomMult != null,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(40.dp)
                                .testTag("add_custom_gap_multiplier_button"),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (previewRow != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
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
                                        text = "${MultiplierGapTracker.formatMultiplier(previewRow.multiplier)} • Win Chance ${Formatters.roll2(previewRow.winChance)}%",
                                        style = MonoNumericStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                                        color = GoldMultiColor,
                                    )
                                    Text(
                                        text = "1 in ${MultiplierGapTracker.formatIntWithCommas(previewRow.expectedAvg)}",
                                        style = MonoNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Text(
                                    text = "Under < ${Formatters.roll2(previewRow.underTarget)}  •  Over > ${Formatters.roll2(previewRow.overTarget)}  •  Alert: ${MultiplierGapTracker.formatIntWithCommas(previewRow.alertThreshold)}+ misses",
                                    style = MonoNumericStyle.copy(fontSize = 10.5.sp),
                                    color = extra.mutedText,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onSetTargetLive(previewRow.multiplier, previewRow.winChance, true)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp),
                                    ) {
                                        Text(
                                            text = "Set ▲ Over ${Formatters.roll2(previewRow.overTarget)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onSetTargetLive(previewRow.multiplier, previewRow.winChance, false)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp),
                                    ) {
                                        Text(
                                            text = "Set ▼ Under ${Formatters.roll2(previewRow.underTarget)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Roll Heat Map Against Expected Distribution
        item(key = "roll_heat_map_card") {
            RollHeatMapCard(
                gapState = gapState,
                use20Zones = use20Zones,
                onToggleZones = { use20Zones = !use20Zones },
                onTapZone = { bucket ->
                    // Clicking a lower-half zone sets Under target; upper-half zone sets Over target
                    val isUpper = bucket.rangeStart >= 50.0
                    val chance = if (isUpper) (100.0 - bucket.rangeStart).coerceIn(0.01, 98.0)
                    else bucket.rangeEnd.coerceIn(0.01, 98.0)
                    val mult = ((100.0 - settings.houseEdgePercent).coerceAtLeast(50.0)) / chance
                    onSetTargetLive(mult, chance, isUpper)
                },
            )
        }
    }

    val singleEditTarget = editingRowMultiplier
    if (singleEditTarget != null) {
        EditSingleMultiplierDialog(
            initialMultiplier = singleEditTarget,
            houseEdgePercent = settings.houseEdgePercent,
            gapFactor = gapState.gapFactor,
            canDelete = gapState.trackedMultipliers.size > 1,
            onDismiss = { editingRowMultiplier = null },
            onSave = { newMult ->
                editingRowMultiplier = null
                onEditMultiplier(singleEditTarget, newMult)
            },
            onDelete = {
                editingRowMultiplier = null
                onRemoveCustomMultiplier(singleEditTarget)
            },
        )
    }

    if (showEditListDialog) {
        EditMultiplierListDialog(
            currentMultipliers = gapState.trackedMultipliers,
            onDismiss = { showEditListDialog = false },
            onApplyList = { updated ->
                showEditListDialog = false
                selectedPreset = GapTablePreset.FULL
                onReplaceMultipliers(updated)
            },
        )
    }
}

@Composable
private fun LegendDotLabel(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = LocalDiceBotColors.current.mutedText,
        )
    }
}

@Composable
private fun MultiplierGapTableRow(
    row: MultiplierGapRow,
    totalRolls: Int,
    isDark: Boolean,
    showTargetDetails: Boolean,
    isActiveRow: Boolean,
    isActiveOver: Boolean,
    isActiveUnder: Boolean,
    activeRowBorder: Color,
    subtleText: Color,
    onClickMultiplier: () -> Unit,
    onClickOver: () -> Unit,
    onClickUnder: () -> Unit,
    onRemoveCustom: (() -> Unit)?,
) {
    val normalValueColor = if (isDark) Color(0xFFE6EDF3) else MaterialTheme.colorScheme.onSurface
    val overColor = when (row.overStatus) {
        GapStatus.OVERDUE -> OverdueOrangeColor
        GapStatus.DUE -> DueGoldColor
        GapStatus.NORMAL -> normalValueColor
    }
    val underColor = when (row.underStatus) {
        GapStatus.OVERDUE -> OverdueOrangeColor
        GapStatus.DUE -> DueGoldColor
        GapStatus.NORMAL -> normalValueColor
    }

    val overText = when {
        totalRolls == 0 -> "—"
        !row.hasEverPaidOver && row.overGap < row.expectedAvg && row.expectedAvg >= 50 -> "— (${row.overGap})"
        else -> MultiplierGapTracker.formatIntWithCommas(row.overGap)
    }
    val underText = when {
        totalRolls == 0 -> "—"
        !row.hasEverPaidUnder && row.underGap < row.expectedAvg && row.expectedAvg >= 50 -> "— (${row.underGap})"
        else -> MultiplierGapTracker.formatIntWithCommas(row.underGap)
    }

    val rowShape = RoundedCornerShape(8.dp)
    val rowBg = if (isActiveRow) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.25f else 0.5f)
    } else {
        Color.Transparent
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(rowBg)
            .then(
                if (isActiveRow) Modifier.border(1.dp, activeRowBorder, rowShape)
                else Modifier,
            )
            .padding(horizontal = 6.dp, vertical = 5.dp)
            .testTag("gap_row_${MultiplierGapTracker.formatMultiplier(row.multiplier)}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Column 1: Multi (gold bold, tappable to edit!)
            Row(
                modifier = Modifier
                    .weight(1.35f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onClickMultiplier)
                    .padding(vertical = 3.dp, horizontal = 2.dp)
                    .testTag("gap_edit_row_${MultiplierGapTracker.formatMultiplier(row.multiplier)}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = MultiplierGapTracker.formatMultiplier(row.multiplier),
                    style = MonoNumericStyle.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = GoldMultiColor,
                    maxLines = 1,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit ${MultiplierGapTracker.formatMultiplier(row.multiplier)} multiplier",
                    tint = subtleText.copy(alpha = 0.65f),
                    modifier = Modifier.size(11.dp),
                )
                if (onRemoveCustom != null) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove custom multiplier",
                        tint = subtleText,
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onRemoveCustom),
                    )
                }
            }

            // Column 2: 1 in
            Text(
                text = MultiplierGapTracker.formatIntWithCommas(row.expectedAvg),
                style = MonoNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                color = subtleText,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.95f),
                maxLines = 1,
            )

            // Column 3: ▲ Over (clickable to set live Over target!)
            Box(
                modifier = Modifier
                    .weight(0.95f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onClickOver)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("gap_set_over_${MultiplierGapTracker.formatMultiplier(row.multiplier)}"),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = overText,
                    style = MonoNumericStyle.copy(
                        fontSize = 13.5.sp,
                        fontWeight = if (row.overStatus != GapStatus.NORMAL || isActiveOver) FontWeight.Bold else FontWeight.Medium,
                        textDecoration = if (isActiveOver) TextDecoration.Underline else TextDecoration.None,
                    ),
                    color = if (totalRolls == 0) subtleText else overColor,
                    maxLines = 1,
                )
            }

            // Column 4: ▼ Under (clickable to set live Under target!)
            Box(
                modifier = Modifier
                    .weight(0.95f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onClickUnder)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("gap_set_under_${MultiplierGapTracker.formatMultiplier(row.multiplier)}"),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = underText,
                    style = MonoNumericStyle.copy(
                        fontSize = 13.5.sp,
                        fontWeight = if (row.underStatus != GapStatus.NORMAL || isActiveUnder) FontWeight.Bold else FontWeight.Medium,
                        textDecoration = if (isActiveUnder) TextDecoration.Underline else TextDecoration.None,
                    ),
                    color = if (totalRolls == 0) subtleText else underColor,
                    maxLines = 1,
                )
            }
        }

        if (showTargetDetails) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${Formatters.roll2(row.winChance)}% • < ${Formatters.roll2(row.underTarget)} / > ${Formatters.roll2(row.overTarget)}",
                    style = MonoNumericStyle.copy(fontSize = 9.5.sp),
                    color = subtleText.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Alert ${MultiplierGapTracker.formatIntWithCommas(row.alertThreshold)}+",
                    style = MonoNumericStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                    color = if (row.topStatus == GapStatus.OVERDUE) OverdueOrangeColor else subtleText.copy(alpha = 0.82f),
                )
            }
        }
    }
}

@Composable
private fun RollHeatMapCard(
    gapState: MultiplierGapState,
    use20Zones: Boolean,
    onToggleZones: () -> Unit,
    onTapZone: (HeatMapBucket) -> Unit,
) {
    val extra = LocalDiceBotColors.current
    val buckets = if (use20Zones) gapState.heatMap20 else gapState.heatMap10
    val hottest = remember(buckets, gapState.totalRolls) {
        if (gapState.totalRolls > 0) buckets.maxByOrNull { it.observedCount } else null
    }
    val coldest = remember(buckets, gapState.totalRolls) {
        if (gapState.totalRolls > 0) buckets.minByOrNull { it.observedCount } else null
    }
    val maxObserved = remember(buckets) {
        buckets.maxOfOrNull { it.observedCount }?.coerceAtLeast(1) ?: 1
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("roll_heat_map_card"),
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
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.Whatshot,
                        contentDescription = "Roll Heat Map",
                        tint = HotHeatAmber,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "Roll Heat Map vs Expected",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val expText = if (gapState.totalRolls > 0) {
                            String.format(Locale.US, "Expected %.1f / zone", gapState.totalRolls.toDouble() / buckets.size)
                        } else {
                            "Roll Dice or tap Sync to plot distribution"
                        }
                        Text(
                            text = expText,
                            style = MaterialTheme.typography.labelSmall,
                            color = extra.mutedText,
                        )
                    }
                }
                Surface(
                    onClick = onToggleZones,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("heatmap_zone_toggle"),
                ) {
                    Text(
                        text = if (use20Zones) "20 Zones" else "10 Zones",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }

            // Cold vs Hot Summary
            if (hottest != null && coldest != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        onClick = { onTapZone(coldest) },
                        shape = RoundedCornerShape(8.dp),
                        color = ColdHeatBlue.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ColdHeatBlue.copy(alpha = 0.5f)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text(
                                text = "COLDEST ZONE (DUE)",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                                color = ColdHeatBlue,
                            )
                            Text(
                                text = "${coldest.label} • ${coldest.observedCount} (${String.format(Locale.US, "%+.0f%%", coldest.deviationPercent)})",
                                style = MonoNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Surface(
                        onClick = { onTapZone(hottest) },
                        shape = RoundedCornerShape(8.dp),
                        color = HotHeatAmber.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, HotHeatAmber.copy(alpha = 0.5f)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text(
                                text = "HOTTEST ZONE",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                                color = HotHeatAmber,
                            )
                            Text(
                                text = "${hottest.label} • ${hottest.observedCount} (${String.format(Locale.US, "%+.0f%%", hottest.deviationPercent)})",
                                style = MonoNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Heat Map Grid (5 columns x 2 rows for 10 zones, or 5 columns x 4 rows for 20 zones)
            val rows = remember(buckets) { buckets.chunked(5) }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                rows.forEach { chunk ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        chunk.forEach { bucket ->
                            val heatColor = when {
                                gapState.totalRolls == 0 -> MaterialTheme.colorScheme.surfaceVariant
                                bucket.ratioToExpected >= 1.25 -> OverdueOrangeColor.copy(alpha = 0.32f)
                                bucket.ratioToExpected >= 1.08 -> HotHeatAmber.copy(alpha = 0.22f)
                                bucket.ratioToExpected <= 0.75 -> ColdHeatBlue.copy(alpha = 0.30f)
                                bucket.ratioToExpected <= 0.92 -> ColdHeatBlue.copy(alpha = 0.15f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            }
                            val textAccent = when {
                                gapState.totalRolls == 0 -> extra.mutedText
                                bucket.ratioToExpected >= 1.20 -> OverdueOrangeColor
                                bucket.ratioToExpected <= 0.80 -> ColdHeatBlue
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            val barFill = if (gapState.totalRolls > 0) {
                                (bucket.observedCount.toFloat() / maxObserved.toFloat()).coerceIn(0.08f, 1f)
                            } else {
                                0.08f
                            }

                            Surface(
                                onClick = { onTapZone(bucket) },
                                shape = RoundedCornerShape(8.dp),
                                color = heatColor,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                modifier = Modifier.weight(1f),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = bucket.label,
                                        style = MonoNumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                        color = extra.mutedText,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = if (gapState.totalRolls == 0) "—" else "${bucket.observedCount}",
                                        style = MonoNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                        color = textAccent,
                                        maxLines = 1,
                                    )
                                    if (gapState.totalRolls > 0) {
                                        Text(
                                            text = String.format(Locale.US, "%+.0f%%", bucket.deviationPercent),
                                            style = MonoNumericStyle.copy(fontSize = 8.5.sp),
                                            color = textAccent,
                                            maxLines = 1,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(barFill)
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(textAccent),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Recent Logged Rolls Strip
            if (gapState.recentRolls.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Recent Logged Rolls (Newest Left)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = extra.mutedText,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    gapState.recentRolls.take(25).forEach { roll ->
                        val isExtreme = roll < 2.0 || roll > 97.99
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isExtreme) GoldMultiColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (isExtreme) BorderStroke(1.dp, GoldMultiColor) else null,
                        ) {
                            Text(
                                text = Formatters.roll2(roll),
                                style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                                color = if (isExtreme) GoldMultiColor else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
