package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.AppSettings
import com.example.ui.theme.LocalDiceBotColors

@Composable
fun AppDrawerContent(
    settings: AppSettings,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleShowInr: (Boolean) -> Unit,
    onToggleShowUsd: (Boolean) -> Unit,
    onToggleHideHistory: (Boolean) -> Unit,
    onToggleHideScript: (Boolean) -> Unit,
    onSaveSafetySettings: (
        maxBetLimit: Double,
        globalStopLoss: Double,
        maxLossStreakStop: Int,
        confirmHighBets: Boolean,
        betDelayMs: Long,
        manualBetDelaySec: Double,
    ) -> Unit,
    onCloseDrawer: () -> Unit,
    drawerWidth: androidx.compose.ui.unit.Dp = 316.dp,
) {
    val context = LocalContext.current
    val extra = LocalDiceBotColors.current

    var maxBetText by remember { mutableStateOf(if (settings.maxBetLimit > 0.0) settings.maxBetLimit.toString() else "0") }
    var stopLossText by remember { mutableStateOf(if (settings.globalStopLoss > 0.0) settings.globalStopLoss.toString() else "0") }
    var maxStreakText by remember { mutableStateOf(settings.maxLossStreakStop.toString()) }
    var delayMsText by remember { mutableStateOf(settings.betDelayMs.toString()) }
    var manualDelaySecText by remember { mutableStateOf(if (settings.manualBetDelaySec > 0.0) settings.manualBetDelaySec.toString() else "0") }
    var confirmHighBets by remember { mutableStateOf(settings.confirmHighBets) }

    LaunchedEffect(settings) {
        maxBetText = if (settings.maxBetLimit > 0.0) settings.maxBetLimit.toString() else "0"
        stopLossText = if (settings.globalStopLoss > 0.0) settings.globalStopLoss.toString() else "0"
        maxStreakText = settings.maxLossStreakStop.toString()
        delayMsText = settings.betDelayMs.toString()
        manualDelaySecText = if (settings.manualBetDelaySec > 0.0) settings.manualBetDelaySec.toString() else "0"
        confirmHighBets = settings.confirmHighBets
    }

    ModalDrawerSheet(
        modifier = Modifier.width(drawerWidth),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top App Name + Version + Icon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = androidx.compose.ui.graphics.Color.White,
                    shadowElevation = 2.dp,
                    modifier = Modifier.size(48.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_dicebot_logo),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier
                            .size(48.dp)
                            .padding(4.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedText,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Scrollable Settings Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Dark Mode Switch
                DrawerToggleRow(
                    title = stringResource(R.string.drawer_dark_mode),
                    subtitle = if (settings.isDarkMode) "Dark theme active" else "Light theme active",
                    checked = settings.isDarkMode,
                    onCheckedChange = onToggleDarkMode,
                    testTag = "drawer_dark_mode_switch",
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Display & Tabs Toggles (exact items requested)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.drawer_display_settings),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                DrawerToggleRow(
                    title = "Value of INR",
                    subtitle = "Enable / disable INR fiat display",
                    checked = settings.showInrValue,
                    onCheckedChange = onToggleShowInr,
                    testTag = "drawer_inr_switch",
                )

                DrawerToggleRow(
                    title = "Value of USD",
                    subtitle = "Enable / disable USD fiat display",
                    checked = settings.showUsdValue,
                    onCheckedChange = onToggleShowUsd,
                    testTag = "drawer_usd_switch",
                )

                DrawerToggleRow(
                    title = "Hide History Tab",
                    subtitle = "Hide History tab from bottom bar",
                    checked = settings.hideHistoryTab,
                    onCheckedChange = onToggleHideHistory,
                    testTag = "drawer_hide_history_switch",
                )

                DrawerToggleRow(
                    title = "Hide Script Tab",
                    subtitle = "Hide Script tab from bottom bar",
                    checked = settings.hideScriptTab,
                    onCheckedChange = onToggleHideScript,
                    testTag = "drawer_hide_script_switch",
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Safety Settings Section
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.drawer_safety_settings),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SafetyInputRow(
                            label = "Max Bet Limit (0 = off)",
                            value = maxBetText,
                            suffix = settings.selectedCoin.symbol,
                            onValueChange = { maxBetText = it },
                        )
                        SafetyInputRow(
                            label = "Global Stop Loss (0 = off)",
                            value = stopLossText,
                            suffix = settings.selectedCoin.symbol,
                            onValueChange = { stopLossText = it },
                        )
                        SafetyInputRow(
                            label = "Max Loss Streak Auto-Stop",
                            value = maxStreakText,
                            suffix = "x",
                            onValueChange = { maxStreakText = it },
                        )
                        SafetyInputRow(
                            label = "Auto / Script Delay",
                            value = delayMsText,
                            suffix = "ms",
                            onValueChange = { delayMsText = it },
                        )
                        SafetyInputRow(
                            label = "Manual Bet Button Delay (0 = off)",
                            value = manualDelaySecText,
                            suffix = "sec",
                            onValueChange = { manualDelaySecText = it },
                        )

                        DrawerToggleRow(
                            title = "Confirm High Bets",
                            subtitle = "Confirm bets >= 10% of balance",
                            checked = confirmHighBets,
                            onCheckedChange = { confirmHighBets = it },
                            testTag = "drawer_confirm_high_bets_switch",
                        )

                        Button(
                            onClick = {
                                onSaveSafetySettings(
                                    maxBetText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                    stopLossText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                    maxStreakText.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                    confirmHighBets,
                                    delayMsText.toLongOrNull()?.coerceIn(25L, 5000L) ?: 350L,
                                    manualDelaySecText.toDoubleOrNull()?.coerceIn(0.0, 120.0) ?: 0.0,
                                )
                                onCloseDrawer()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .testTag("drawer_save_safety_button"),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text("Save Safety Settings")
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Pinned Bottom Footer with exact credit & social links
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.drawer_footer_credit),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                SocialLinkRow(
                    url = stringResource(R.string.drawer_github_url),
                    onClick = { safeOpenUrl(context, "https://github.com/ManishKRay") },
                )
                SocialLinkRow(
                    url = stringResource(R.string.drawer_instagram_url),
                    onClick = { safeOpenUrl(context, "https://instagram.com/imanishkray") },
                )
                SocialLinkRow(
                    url = stringResource(R.string.drawer_facebook_url),
                    onClick = { safeOpenUrl(context, "https://facebook.com/imanishkray") },
                )
            }
        }
    }
}

@Composable
private fun DrawerToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    val extra = LocalDiceBotColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = extra.mutedText,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun SafetyInputRow(
    label: String,
    value: String,
    suffix: String,
    onValueChange: (String) -> Unit,
) {
    val extra = LocalDiceBotColors.current
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = extra.mutedText,
        )
        CompactNumericInput(
            value = value,
            onValueChange = onValueChange,
            suffix = suffix,
        )
    }
}

@Composable
private fun SocialLinkRow(
    url: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = url,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.sp,
                textDecoration = TextDecoration.Underline,
            ),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Default.OpenInNew,
            contentDescription = "Open $url",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(13.dp),
        )
    }
}

private fun safeOpenUrl(context: Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        // Safely ignore if no browser handler is installed
    }
}
