package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Formatters
import com.example.data.ModeStats
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import kotlin.math.roundToInt

/**
 * Safe in-app draggable Floating Mini-HUD (no restricted SYSTEM_ALERT_WINDOW permission).
 * Shows Balance, live Profit (non-red steady color), W/L, and quick Play/Stop or Minimize bubble.
 */
@Composable
fun FloatingMiniHud(
    balance: Double,
    coinSymbol: String,
    stats: ModeStats,
    anyRunning: Boolean,
    isPlayBlocked: Boolean,
    opacity: Float,
    startMinimized: Boolean,
    onQuickBetOrStop: () -> Unit,
    onCloseHud: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalDiceBotColors.current
    var offsetX by remember { mutableFloatStateOf(24f) }
    var offsetY by remember { mutableFloatStateOf(160f) }
    var minimized by remember(startMinimized) { mutableStateOf(startMinimized) }

    Box(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .alpha(opacity.coerceIn(0.45f, 1.0f))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX = (offsetX + dragAmount.x).coerceIn(0f, 800f)
                    offsetY = (offsetY + dragAmount.y).coerceIn(60f, 1600f)
                }
            },
    ) {
        if (minimized) {
            Surface(
                onClick = { minimized = false },
                shape = CircleShape,
                color = if (anyRunning) extra.profitSteady else MaterialTheme.colorScheme.primary,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("floating_hud_bubble"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (anyRunning) "RUN" else "HUD",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .width(214.dp)
                    .testTag("floating_hud_card"),
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.DragIndicator,
                                contentDescription = "Drag HUD",
                                tint = extra.mutedText,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = "Mini-HUD",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Row {
                            IconButton(
                                onClick = { minimized = true },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Minimize,
                                    contentDescription = "Minimize HUD",
                                    tint = extra.mutedText,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                            IconButton(
                                onClick = onCloseHud,
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close HUD",
                                    tint = extra.mutedText,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Bal", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                        Text(
                            text = "${Formatters.crypto8(balance)} $coinSymbol",
                            style = MonoNumericStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Profit", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                        // Negative profit stays steady non-red
                        Text(
                            text = Formatters.cryptoSigned8(stats.profit),
                            style = MonoNumericStyle.copy(fontSize = 11.sp),
                            color = extra.profitSteady,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "W:${stats.wins}  L:${stats.losses}",
                            style = MonoNumericStyle.copy(fontSize = 10.5.sp),
                            color = extra.mutedText,
                        )
                        Surface(
                            onClick = onQuickBetOrStop,
                            enabled = anyRunning || !isPlayBlocked,
                            shape = RoundedCornerShape(8.dp),
                            color = if (anyRunning) extra.stopActionBg else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .height(28.dp)
                                .testTag("floating_hud_action_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (anyRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = if (anyRunning) "Stop" else "Bet",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = if (anyRunning) "Stop" else "Bet",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
