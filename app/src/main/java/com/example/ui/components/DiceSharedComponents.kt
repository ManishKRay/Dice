package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppSettings
import com.example.data.CoinRate
import com.example.data.Formatters
import com.example.data.ModeStats
import com.example.data.RollOutcome
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * FIRST LINE: Show Balance, /value in INR, /value in USD, 1-Click Rotate Pair button + Change Seed button.
 */
@Composable
fun BalanceAndSeedLine(
    settings: AppSettings,
    rate: CoinRate,
    onOpenBalanceDialog: () -> Unit,
    onQuickRotateSeed: () -> Unit,
    onOpenClientSeedDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    val usdValue = settings.balance * rate.usd
    val inrValue = settings.balance * rate.inr

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenBalanceDialog)
                    .padding(vertical = 2.dp, horizontal = 4.dp)
                    .testTag("balance_summary_button"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Wallet,
                        contentDescription = stringResource(R.string.label_balance),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = Formatters.crypto8(settings.balance),
                        style = MonoNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(5.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = settings.selectedCoin.symbol,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }

                if (settings.showInrValue || settings.showUsdValue) {
                    Spacer(Modifier.height(2.dp))
                    val fiatLine = buildString {
                        if (settings.showInrValue) append(Formatters.inr(inrValue))
                        if (settings.showInrValue && settings.showUsdValue) append("  /  ")
                        if (settings.showUsdValue) append(Formatters.usd(usdValue))
                    }
                    Text(
                        text = fiatLine,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = extra.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.width(6.dp))

            // 1-Click Rotate Client Seed & Server Seed Pair button (directly left of Change Seed)
            Surface(
                onClick = onQuickRotateSeed,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("quick_rotate_seed_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Autorenew,
                        contentDescription = "1-Click Rotate Client & Server Seed Pair",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(Modifier.width(5.dp))

            Surface(
                onClick = onOpenClientSeedDialog,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("change_client_seed_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Key,
                        contentDescription = stringResource(R.string.action_change_seed),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Change Seed",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * SECOND LINE: Last rolled number outcomes up to 100 flowing right-to-left with auto-scroll.
 */
@Composable
fun RecentRollsLine(
    rolls: List<RollOutcome>,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    val listState = rememberLazyListState()
    val visibleRolls = remember(rolls) { rolls.take(100) }

    LaunchedEffect(visibleRolls.firstOrNull()?.id) {
        if (visibleRolls.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        if (visibleRolls.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = "Recent roll",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = extra.mutedText,
                )
            }
        } else {
            LazyRow(
                state = listState,
                reverseLayout = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .testTag("recent_rolls_row"),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(items = visibleRolls, key = { it.id }) { roll ->
                    val bg = if (roll.isWin) extra.winGreen else extra.lossGreyPill
                    val fg = if (roll.isWin) extra.onWinGreen else extra.onLossGreyPill
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(bg)
                            .padding(horizontal = 11.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = Formatters.roll2(roll.value),
                            style = MonoNumericStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                            color = fg,
                        )
                    }
                }
            }
        }
    }
}

/**
 * THIRD LINE: Green Streak, Current Streak counter, and Grey Streak on the same line.
 */
@Composable
fun StreakStatsLine(
    stats: ModeStats,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    val currentText = when {
        stats.greenStreak > 0 -> "+${stats.greenStreak}G"
        stats.greyStreak > 0 -> "-${stats.greyStreak}L"
        else -> "0"
    }
    val currentColor = when {
        stats.greenStreak > 0 -> extra.winGreen
        stats.greyStreak > 0 -> MaterialTheme.colorScheme.onSurface
        else -> extra.mutedText
    }
    val currentDotColor = when {
        stats.greenStreak > 0 -> extra.winGreen
        stats.greyStreak > 0 -> extra.lossGreyPill
        else -> extra.mutedText
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Green Streak
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(extra.winGreen),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Green",
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.mutedText,
                        maxLines = 1,
                    )
                }
                Text(
                    text = "${stats.greenStreak} / Max ${stats.maxGreenStreak}",
                    style = MonoNumericStyle.copy(fontSize = 11.sp),
                    color = extra.winGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Current Streak Counter (same line!)
        Surface(
            modifier = Modifier
                .weight(0.95f)
                .testTag("current_streak_counter"),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(currentDotColor),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Current",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = extra.mutedText,
                        maxLines = 1,
                    )
                }
                Text(
                    text = currentText,
                    style = MonoNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = currentColor,
                    maxLines = 1,
                )
            }
        }

        // Grey Streak
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(extra.lossGreyPill),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Grey",
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.mutedText,
                        maxLines = 1,
                    )
                }
                Text(
                    text = "${stats.greyStreak} / Max ${stats.maxGreyStreak}",
                    style = MonoNumericStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * FOURTH LINE: Using % of balance for betting + Target Profit with progress bar and Minimize button.
 */
@Composable
fun BalancePercentAndTargetLine(
    betPercentText: String,
    targetProfitText: String,
    currentProfit: Double,
    coinSymbol: String,
    onPercentChange: (String) -> Unit,
    onTargetProfitChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    val targetVal = targetProfitText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val progress = if (targetVal > 0.0) (currentProfit / targetVal).toFloat().coerceIn(0f, 1f) else 0f
    var isMinimized by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = if (isMinimized) 6.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Compact header bar with Minimize / Expand button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { isMinimized = !isMinimized },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "Bet % & Target",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    if (isMinimized) {
                        Spacer(Modifier.width(6.dp))
                        val pctLabel = "${betPercentText.ifBlank { "0" }}%"
                        val targetSummary = if (targetVal > 0.0) {
                            " • Target ${targetProfitText} $coinSymbol (${(progress * 100).roundToInt()}%)"
                        } else {
                            " • No Target"
                        }
                        Text(
                            text = pctLabel + targetSummary,
                            style = MonoNumericStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                            color = extra.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Surface(
                    onClick = { isMinimized = !isMinimized },
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.testTag("balance_percent_minimize_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isMinimized) "Expand" else "Minimize",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = if (isMinimized) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                            contentDescription = if (isMinimized) "Expand Bet % and Target" else "Minimize Bet % and Target",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = !isMinimized) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Bet % of balance
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bet % of Balance",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = extra.mutedText,
                            )
                            Spacer(Modifier.height(3.dp))
                            CompactNumericInput(
                                value = betPercentText,
                                onValueChange = onPercentChange,
                                suffix = "%",
                                testTag = "bet_percent_input",
                            )
                        }

                        // Target Profit
                        Column(modifier = Modifier.weight(1.25f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.label_target_profit),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = extra.mutedText,
                                )
                                if (targetVal > 0.0) {
                                    Text(
                                        text = "${(progress * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = extra.profitSteady,
                                    )
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            CompactNumericInput(
                                value = targetProfitText,
                                onValueChange = onTargetProfitChange,
                                suffix = coinSymbol,
                                testTag = "target_profit_input",
                            )
                        }
                    }

                    // Quick balance percentage chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf("0.5", "1", "2", "5", "10").forEach { pct ->
                            val selected = betPercentText == pct
                            Surface(
                                onClick = { onPercentChange(pct) },
                                shape = RoundedCornerShape(6.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$pct%",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    if (targetVal > 0.0) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = extra.profitSteady,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Stake-inspired Interactive 0-25-50-75-100 Dice Slider with red/green split track,
 * blue ||| thumb handle, and animated last-roll indicator pill.
 */
@Composable
fun DiceSliderCard(
    target: Double,
    isRollOver: Boolean,
    lastRoll: Double?,
    lastRollWin: Boolean,
    onTargetChanged: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val outerTrackColor = MaterialTheme.colorScheme.surfaceVariant
    val innerTrackBg = extra.inputSurface

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            // Scale markers 0, 25, 50, 75, 100
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("0", "25", "50", "75", "100").forEach { tick ->
                    Text(
                        text = tick,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Floating Last Roll Indicator Badge above track
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
            ) {
                if (lastRoll != null) {
                    val density = LocalDensity.current
                    val maxPx = with(density) { (maxWidth - 48.dp).toPx().coerceAtLeast(1f) }
                    val frac = (lastRoll / 100.0).toFloat().coerceIn(0f, 1f)
                    val offsetX = (frac * maxPx).roundToInt()
                    Surface(
                        modifier = Modifier
                            .offset { IntOffset(offsetX, 0) }
                            .width(48.dp)
                            .height(20.dp),
                        shape = RoundedCornerShape(6.dp),
                        color = if (lastRollWin) extra.winGreen else extra.lossGreyPill,
                        shadowElevation = 2.dp,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = Formatters.roll2(lastRoll),
                                style = MonoNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = if (lastRollWin) extra.onWinGreen else extra.onLossGreyPill,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))

            // Interactive Slider Track & Blue ||| Thumb
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("dice_range_slider")
                    .pointerInput(isRollOver) {
                        detectTapGestures { offset ->
                            val raw = ((offset.x / size.width.coerceAtLeast(1)) * 100.0).coerceIn(2.0, 98.0)
                            onTargetChanged(raw)
                        }
                    }
                    .pointerInput(isRollOver) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val raw = ((change.position.x / size.width.coerceAtLeast(1)) * 100.0).coerceIn(2.0, 98.0)
                            onTargetChanged(raw)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val frac = (target / 100.0).toFloat().coerceIn(0.02f, 0.98f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp),
                ) {
                    val w = size.width
                    val h = size.height
                    val centerY = h / 2f

                    // Outer capsule bezel
                    drawRoundRect(
                        color = outerTrackColor,
                        topLeft = Offset(0f, 0f),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(h / 2f, h / 2f),
                    )

                    // Inner dark channel
                    val padH = 10.dp.toPx()
                    val innerH = 12.dp.toPx()
                    drawRoundRect(
                        color = innerTrackBg,
                        topLeft = Offset(padH, centerY - innerH / 2f),
                        size = Size(w - padH * 2, innerH),
                        cornerRadius = CornerRadius(innerH / 2f, innerH / 2f),
                    )

                    val trackLeft = padH + 3.dp.toPx()
                    val trackWidth = (w - trackLeft * 2).coerceAtLeast(1f)
                    val splitX = trackLeft + trackWidth * frac
                    val barH = 7.dp.toPx()

                    val leftColor = if (isRollOver) extra.sliderLossTrack else extra.sliderWinTrack
                    val rightColor = if (isRollOver) extra.sliderWinTrack else extra.sliderLossTrack

                    // Left colored segment
                    drawRoundRect(
                        color = leftColor,
                        topLeft = Offset(trackLeft, centerY - barH / 2f),
                        size = Size((splitX - trackLeft).coerceAtLeast(0f), barH),
                        cornerRadius = CornerRadius(barH / 2f, barH / 2f),
                    )
                    // Right colored segment
                    drawRoundRect(
                        color = rightColor,
                        topLeft = Offset(splitX, centerY - barH / 2f),
                        size = Size((trackLeft + trackWidth - splitX).coerceAtLeast(0f), barH),
                        cornerRadius = CornerRadius(barH / 2f, barH / 2f),
                    )

                    // Blue square thumb with ||| grip lines
                    val thumbW = 30.dp.toPx()
                    val thumbH = 30.dp.toPx()
                    val thumbX = (splitX - thumbW / 2f).coerceIn(2f, w - thumbW - 2f)
                    val thumbY = centerY - thumbH / 2f
                    drawRoundRect(
                        color = primaryColor,
                        topLeft = Offset(thumbX, thumbY),
                        size = Size(thumbW, thumbH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )

                    val gripHalf = 6.dp.toPx()
                    val cx = thumbX + thumbW / 2f
                    val gap = 4.5.dp.toPx()
                    listOf(-gap, 0f, gap).forEach { dx ->
                        drawLine(
                            color = Color.White.copy(alpha = 0.9f),
                            start = Offset(cx + dx, centerY - gripHalf),
                            end = Offset(cx + dx, centerY + gripHalf),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 3-column Multiplier / Roll Over (or Under) / Win Chance card matching manual.jpeg & auto.jpeg.
 */
@Composable
fun MultiplierRollChanceCard(
    multiplier: Double,
    target: Double,
    winChance: Double,
    isRollOver: Boolean,
    onMultiplierCommit: (Double) -> Unit,
    onFlipRollOver: () -> Unit,
    onChanceCommit: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    var multText by remember { mutableStateOf(Formatters.decimal4(multiplier)) }
    var chanceText by remember { mutableStateOf(Formatters.decimal4(winChance)) }

    LaunchedEffect(multiplier) {
        val current = multText.toDoubleOrNull()
        if (current == null || kotlin.math.abs(current - multiplier) > 0.0005) {
            multText = Formatters.decimal4(multiplier)
        }
    }
    LaunchedEffect(winChance) {
        val current = chanceText.toDoubleOrNull()
        if (current == null || kotlin.math.abs(current - winChance) > 0.0005) {
            chanceText = Formatters.decimal4(winChance)
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Multiplier
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.label_multiplier),
                    style = MaterialTheme.typography.labelMedium,
                    color = extra.mutedText,
                )
                Spacer(Modifier.height(4.dp))
                CompactNumericInput(
                    value = multText,
                    onValueChange = { next ->
                        multText = next
                        next.toDoubleOrNull()?.let { v ->
                            if (v in 1.0102..9900.0) onMultiplierCommit(v)
                        }
                    },
                    suffix = "×",
                    testTag = "multiplier_input",
                )
            }

            // Roll Over / Roll Under clickable flip box
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isRollOver) stringResource(R.string.label_roll_over) else stringResource(R.string.label_roll_under),
                    style = MaterialTheme.typography.labelMedium,
                    color = extra.mutedText,
                )
                Spacer(Modifier.height(4.dp))
                Surface(
                    onClick = onFlipRollOver,
                    shape = RoundedCornerShape(8.dp),
                    color = extra.inputSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .testTag("roll_over_flip_button"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = Formatters.roll2(target),
                            style = MonoNumericStyle.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = stringResource(R.string.action_flip_roll),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // Win Chance
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.label_win_chance),
                    style = MaterialTheme.typography.labelMedium,
                    color = extra.mutedText,
                )
                Spacer(Modifier.height(4.dp))
                CompactNumericInput(
                    value = chanceText,
                    onValueChange = { next ->
                        chanceText = next
                        next.toDoubleOrNull()?.let { v ->
                            if (v in 0.01..98.0) onChanceCommit(v)
                        }
                    },
                    suffix = "%",
                    testTag = "win_chance_input",
                )
            }
        }
    }
}

/**
 * Live Profit Graph & Session Stats card used on Manual, Auto, Bot, and Script tabs.
 * IMPORTANT: Per user request, negative Profit colour MUST NOT change to red!
 */
@Composable
fun LiveProfitGraphAndStatsCard(
    title: String,
    stats: ModeStats,
    coinSymbol: String,
    showGraph: Boolean,
    onToggleGraph: () -> Unit,
    onResetStats: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            // Toolbar header (matches screenshot toolbar icons)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.ShowChart,
                        contentDescription = null,
                        tint = extra.chartLine,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$title Live Stats",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onResetStats,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("reset_stats_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.action_reset_stats),
                            tint = extra.mutedText,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onToggleGraph,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("toggle_graph_button"),
                    ) {
                        Icon(
                            imageVector = if (showGraph) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = stringResource(R.string.action_toggle_graph),
                            tint = extra.mutedText,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showGraph) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(106.dp)
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(extra.inputSurface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    val points = stats.profitHistory
                    val lineColor = extra.chartLine
                    val fillColor = extra.chartFill

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        if (w <= 0f || h <= 0f) return@Canvas

                        val minVal = (points.minOrNull() ?: 0.0).coerceAtMost(0.0)
                        val maxVal = (points.maxOrNull() ?: 0.0).coerceAtLeast(0.0)
                        val range = max(maxVal - minVal, 0.0001)

                        fun yFor(value: Double): Float {
                            val norm = ((value - minVal) / range).toFloat().coerceIn(0f, 1f)
                            return h - (norm * (h - 8f)) - 4f
                        }

                        // Dashed zero baseline
                        val zeroY = yFor(0.0)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, zeroY),
                            end = Offset(w, zeroY),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                        )

                        if (points.size >= 2) {
                            val stepX = w / (points.size - 1).coerceAtLeast(1)
                            val linePath = Path()
                            val fillPath = Path()

                            points.forEachIndexed { idx, value ->
                                val x = idx * stepX
                                val y = yFor(value)
                                if (idx == 0) {
                                    linePath.moveTo(x, y)
                                    fillPath.moveTo(x, zeroY)
                                    fillPath.lineTo(x, y)
                                } else {
                                    linePath.lineTo(x, y)
                                    fillPath.lineTo(x, y)
                                }
                            }
                            fillPath.lineTo(w, zeroY)
                            fillPath.close()

                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(fillColor, Color.Transparent),
                                ),
                            )
                            drawPath(
                                path = linePath,
                                color = lineColor,
                                style = Stroke(
                                    width = 2.2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )

                            val lastY = yFor(points.last())
                            drawCircle(
                                color = lineColor,
                                radius = 3.5.dp.toPx(),
                                center = Offset(w, lastY),
                            )
                        }
                    }

                    if (points.size < 2) {
                        Text(
                            text = "Profit curve updates live as bets run",
                            style = MaterialTheme.typography.labelSmall,
                            color = extra.mutedText,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // 2x2 Stats matching manual.jpeg / auto.jpeg:
            // Profit NEVER changes to red when negative!
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1.35f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${stringResource(R.string.label_profit)}  ",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.mutedText,
                        )
                        Text(
                            text = "${Formatters.cryptoSigned8(stats.profit)} $coinSymbol",
                            style = MonoNumericStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                            color = extra.profitSteady, // Always steady non-red color!
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("stats_profit_value"),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${stringResource(R.string.label_wagered)}  ",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.mutedText,
                        )
                        Text(
                            text = "${Formatters.crypto8(stats.wagered)} $coinSymbol",
                            style = MonoNumericStyle.copy(fontSize = 12.5.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(0.65f),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${stringResource(R.string.label_wins)}  ",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.mutedText,
                        )
                        Text(
                            text = stats.wins.toString(),
                            style = MonoNumericStyle.copy(fontSize = 12.5.sp),
                            color = extra.profitSteady,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${stringResource(R.string.label_losses)}  ",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.mutedText,
                        )
                        Text(
                            text = stats.losses.toString(),
                            style = MonoNumericStyle.copy(fontSize = 12.5.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Bet Amount input matching manual.jpeg & auto.jpeg with live fiat value and ½ | 2× buttons.
 */
@Composable
fun BetAmountField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    coinSymbol: String,
    fiatHint: String,
    onHalf: () -> Unit,
    onDouble: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = extra.mutedText,
            )
            if (fiatHint.isNotEmpty()) {
                Text(
                    text = fiatHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.mutedText,
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(extra.inputSurface)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle = MonoNumericStyle.copy(
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag(testTag),
                    )
                    Text(
                        text = coinSymbol,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = extra.mutedText,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(48.dp)
                    .fillMaxHeight()
                    .clickable(onClick = onHalf)
                    .testTag("${testTag}_half"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "½",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(22.dp)
                    .background(MaterialTheme.colorScheme.outline),
            )

            Box(
                modifier = Modifier
                    .width(48.dp)
                    .fillMaxHeight()
                    .clickable(onClick = onDouble)
                    .testTag("${testTag}_double"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "2×",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
fun CompactNumericInput(
    value: String,
    onValueChange: (String) -> Unit,
    suffix: String = "",
    readOnly: Boolean = false,
    testTag: String = "",
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(extra.inputSurface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = value,
            onValueChange = { if (!readOnly) onValueChange(it) },
            readOnly = readOnly,
            singleLine = true,
            textStyle = MonoNumericStyle.copy(
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier
                .weight(1f)
                .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
        )
        if (suffix.isNotEmpty()) {
            Spacer(Modifier.width(4.dp))
            Text(
                text = suffix,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = extra.mutedText,
            )
        }
    }
}

fun buildFiatHint(amount: Double, settings: AppSettings, rate: CoinRate): String {
    if (!settings.showUsdValue && !settings.showInrValue) return ""
    return buildString {
        if (settings.showUsdValue) append(Formatters.usd(amount * rate.usd))
        if (settings.showUsdValue && settings.showInrValue) append(" • ")
        if (settings.showInrValue) append(Formatters.inr(amount * rate.inr))
    }
}
