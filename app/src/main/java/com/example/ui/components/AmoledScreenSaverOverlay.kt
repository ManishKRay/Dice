package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Formatters
import com.example.data.ModeStats
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import kotlinx.coroutines.delay

/**
 * Pure #000000 AMOLED Black Screen Saver overlay with anti-burn-in pixel shift.
 * Keeps Auto/Bot/Script sessions visible at minimal power draw while preventing
 * accidental pocket single-taps. Double-tap anywhere or tap "Wake Screen" to exit.
 */
@Composable
fun AmoledScreenSaverOverlay(
    modeLabel: String,
    balance: Double,
    coinSymbol: String,
    stats: ModeStats,
    anyRunning: Boolean,
    onStopRun: () -> Unit,
    onExitSaver: () -> Unit,
) {
    val extra = LocalDiceBotColors.current
    // Subtle anti-burn-in vertical pixel drift every 30 seconds
    var shiftStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            shiftStep = (shiftStep + 1) % 5
        }
    }
    val verticalShiftDp = when (shiftStep) {
        0 -> (-24).dp
        1 -> (-12).dp
        2 -> 0.dp
        3 -> 12.dp
        else -> 24.dp
    }

    BackHandler { onExitSaver() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { onExitSaver() },
                )
            }
            .testTag("amoled_screen_saver_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .offset(y = verticalShiftDp)
                .widthIn(max = 360.dp)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF101418),
                border = BorderStroke(1.dp, Color(0xFF1E262E)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Bedtime,
                        contentDescription = null,
                        tint = Color(0xFF6B7C8F),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (anyRunning) "AMOLED SAVER • $modeLabel ACTIVE" else "AMOLED SAVER • STANDBY",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF8EA1B4),
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "BALANCE",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF5A6875),
                )
                Text(
                    text = "${Formatters.crypto8(balance)} $coinSymbol",
                    style = MonoNumericStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                    color = Color(0xFFB4C3D1),
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "SESSION PROFIT",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF5A6875),
                )
                // Negative profit stays steady non-red (dimmed for OLED)
                Text(
                    text = "${Formatters.cryptoSigned8(stats.profit)} $coinSymbol",
                    style = MonoNumericStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                    color = extra.profitSteady.copy(alpha = 0.78f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                AmoledMiniStat("WINS", stats.wins.toString())
                AmoledMiniStat("LOSSES", stats.losses.toString())
                AmoledMiniStat("G-STREAK", stats.greenStreak.toString())
                AmoledMiniStat("L-STREAK", stats.greyStreak.toString())
            }

            Spacer(Modifier.height(6.dp))

            if (anyRunning) {
                Button(
                    onClick = onStopRun,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extra.stopActionBg.copy(alpha = 0.72f),
                        contentColor = Color(0xFFEAEAEA),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("amoled_stop_run_button"),
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("STOP $modeLabel RUN", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }

            OutlinedButton(
                onClick = onExitSaver,
                border = BorderStroke(1.dp, Color(0xFF2B3540)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("amoled_wake_screen_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.TouchApp,
                    contentDescription = null,
                    tint = Color(0xFF8EA1B4),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Wake Screen (or Double-Tap anywhere)",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF8EA1B4),
                )
            }
        }
    }
}

@Composable
private fun AmoledMiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = Color(0xFF52606D),
        )
        Text(
            text = value,
            style = MonoNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = Color(0xFF9AAAB9),
        )
    }
}
