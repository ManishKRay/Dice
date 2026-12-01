package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppSettings
import com.example.data.BotSpeedConfig
import com.example.data.Formatters
import com.example.data.ResetSeedRules
import com.example.data.SiteConnectionStatus
import com.example.data.SitePlatformAdapter
import com.example.data.SupportedCoin
import com.example.data.ZigZagRules
import com.example.engine.AlertSoundProfile
import com.example.ui.theme.CodeEditorStyle
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SiteApiTabContent(
    settings: AppSettings,
    siteConnection: SiteConnectionStatus,
    isConnectingSite: Boolean,
    onSelectCoin: (SupportedCoin) -> Unit,
    onSaveAndTestSite: (SitePlatformAdapter, String, String, Double, Long) -> Unit,
    onSaveQuickSite: (SitePlatformAdapter, String, String, Double, Long) -> Unit,
    onSaveAutoVault: (enabled: Boolean, targetBalance: Double, vaultAmount: Double) -> Unit,
    onVaultNow: (Double) -> Unit,
) {
    val extra = LocalDiceBotColors.current
    val coin = settings.selectedCoin.symbol

    var platform by remember { mutableStateOf(settings.sitePlatform) }
    var domainText by remember { mutableStateOf(settings.siteDomain) }
    var tokenText by remember { mutableStateOf(settings.siteAccessToken) }
    var showToken by remember { mutableStateOf(false) }
    var edgeText by remember { mutableStateOf(settings.houseEdgePercent.toString()) }
    var delayMs by remember { mutableStateOf(settings.betDelayMs) }

    var vaultEnabled by remember { mutableStateOf(settings.autoVaultEnabled) }
    var vaultTargetBalanceText by remember { mutableStateOf(Formatters.crypto8(settings.autoVaultTargetBalance)) }
    var vaultFixedAmountText by remember { mutableStateOf(Formatters.crypto8(settings.autoVaultFixedAmount)) }
    var manualVaultAmtText by remember { mutableStateOf("1.00000000") }

    LaunchedEffect(settings.sitePlatform, settings.siteDomain, settings.houseEdgePercent, settings.betDelayMs) {
        platform = settings.sitePlatform
        domainText = settings.siteDomain
        edgeText = settings.houseEdgePercent.toString()
        delayMs = settings.betDelayMs
    }

    LaunchedEffect(settings.autoVaultEnabled, settings.autoVaultTargetBalance, settings.autoVaultFixedAmount) {
        vaultEnabled = settings.autoVaultEnabled
        vaultTargetBalanceText = Formatters.crypto8(settings.autoVaultTargetBalance)
        vaultFixedAmountText = Formatters.crypto8(settings.autoVaultFixedAmount)
    }

    // 1. Platform Adapter & Mirror Connection (Screenshot 2)
    DrawerSectionCard(icon = Icons.Default.Public, title = "Site & Mirror Connection") {
        Text("Platform Adapter", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SitePlatformAdapter.entries.forEach { adapter ->
                val selected = platform == adapter
                SelectableChipPill(
                    text = adapter.label,
                    selected = selected,
                    onClick = {
                        platform = adapter
                        domainText = adapter.defaultDomain
                    },
                    testTag = "site_platform_${adapter.name}",
                )
            }
        }

        OutlinedTextField(
            value = domainText,
            onValueChange = { domainText = it },
            label = { Text("HTTPS Mirror / API Domain") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("site_domain_input"),
        )

        if (platform == SitePlatformAdapter.STAKE) {
            Text("Quick Stake Mirrors", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                SitePlatformAdapter.STAKE_MIRROR_PRESETS.forEach { mirror ->
                    val full = "https://$mirror"
                    SelectableChipPill(
                        text = mirror,
                        selected = domainText.equals(full, ignoreCase = true) || domainText.equals(mirror, ignoreCase = true),
                        onClick = { domainText = full },
                        testTag = "mirror_$mirror",
                    )
                }
            }
        }

        OutlinedTextField(
            value = tokenText,
            onValueChange = { tokenText = it },
            label = { Text("API Access Token (x-access-token)") },
            singleLine = true,
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showToken = !showToken }) {
                    Icon(
                        imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (showToken) "Hide token" else "Show token",
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("site_token_input"),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    val edge = edgeText.toDoubleOrNull()?.coerceIn(0.0, 10.0) ?: 1.0
                    onSaveAndTestSite(platform, domainText, tokenText, edge, delayMs)
                },
                enabled = !isConnectingSite,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .testTag("site_connect_api_button"),
                shape = RoundedCornerShape(8.dp),
            ) {
                if (isConnectingSite) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (isConnectingSite) "Connecting..." else "Connect API")
            }
        }

        // Connection status strip
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = extra.inputSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (siteConnection.isConnected) Icons.Default.CloudDone else Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = if (siteConnection.isConnected) extra.profitSteady else extra.mutedText,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = siteConnection.message,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (siteConnection.isConnected) {
                        Text(
                            text = "Auto-Refresh Active • Syncs balance & seeds every 10s",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = extra.profitSteady,
                        )
                    }
                }
            }
        }
    }

    // 2. Active Currencies, House Edge % & API Bet Pacing Delay
    DrawerSectionCard(icon = Icons.Default.Tune, title = "Currency, Edge & API Pacing") {
        Text("Active Currency", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            SupportedCoin.entries.forEach { c ->
                SelectableChipPill(
                    text = c.symbol,
                    selected = settings.selectedCoin == c,
                    onClick = { onSelectCoin(c) },
                    testTag = "site_coin_${c.symbol}",
                )
            }
        }

        Text("House Edge %", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(1.0, 0.8, 1.5, 2.0).forEach { edgeOption ->
                val selected = kotlin.math.abs((edgeText.toDoubleOrNull() ?: settings.houseEdgePercent) - edgeOption) < 0.01
                SelectableChipPill(
                    text = "${edgeOption}%",
                    selected = selected,
                    onClick = {
                        edgeText = edgeOption.toString()
                        onSaveQuickSite(platform, domainText, tokenText, edgeOption, delayMs)
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "house_edge_$edgeOption",
                )
            }
        }

        Text("API Bet Pacing Delay", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(350L to "350ms", 600L to "600ms", 1000L to "1s", 2000L to "2s").forEach { (ms, label) ->
                SelectableChipPill(
                    text = label,
                    selected = delayMs == ms,
                    onClick = {
                        delayMs = ms
                        val edge = edgeText.toDoubleOrNull()?.coerceIn(0.0, 10.0) ?: 1.0
                        onSaveQuickSite(platform, domainText, tokenText, edge, ms)
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "api_delay_$ms",
                )
            }
        }
    }

    // 3. Auto-Vault at Target Balance (always remembered!)
    DrawerSectionCard(
        icon = Icons.Default.AccountBalanceWallet,
        title = "Auto-Vault at Target Balance",
        sectionKey = "right_auto_vault_at_target_balance",
    ) {
        DrawerSwitchRow(
            title = "Auto-Vault When Balance Reaches Target",
            subtitle = "Automatically vault a fixed amount whenever balance hits your target (amounts remembered)",
            checked = vaultEnabled,
            onCheckedChange = { enabled ->
                vaultEnabled = enabled
                onSaveAutoVault(
                    enabled,
                    vaultTargetBalanceText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                    vaultFixedAmountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                )
            },
            testTag = "auto_vault_switch",
        )

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = extra.inputSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Vaulted Reserve", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                Text(
                    text = "${Formatters.crypto8(settings.vaultedBalance)} $coin",
                    style = MonoNumericStyle.copy(fontSize = 11.5.sp),
                    color = extra.profitSteady,
                )
            }
        }

        Text("If Balance Reaches Amount ($coin)", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
        CompactNumericInput(
            value = vaultTargetBalanceText,
            onValueChange = { vaultTargetBalanceText = it },
            suffix = coin,
            testTag = "auto_vault_target_balance_input",
        )

        Text("Auto-Vault Amount ($coin)", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
        CompactNumericInput(
            value = vaultFixedAmountText,
            onValueChange = { vaultFixedAmountText = it },
            suffix = coin,
            testTag = "auto_vault_fixed_amount_input",
        )

        val previewTarget = vaultTargetBalanceText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val previewAmt = vaultFixedAmountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        if (previewTarget > 0.0 && previewAmt > 0.0) {
            Text(
                text = "Rule: When balance >= ${Formatters.crypto8(previewTarget)} $coin, auto-vault ${Formatters.crypto8(previewAmt)} $coin",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = extra.profitSteady,
            )
        }

        Button(
            onClick = {
                onSaveAutoVault(
                    vaultEnabled,
                    vaultTargetBalanceText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                    vaultFixedAmountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .testTag("auto_vault_save_button"),
            shape = RoundedCornerShape(8.dp),
        ) {
            Text("Save Auto-Vault", fontWeight = FontWeight.Bold)
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactNumericInput(
                value = manualVaultAmtText,
                onValueChange = { manualVaultAmtText = it },
                suffix = coin,
                modifier = Modifier.weight(1f),
                testTag = "manual_vault_amount_input",
            )
            OutlinedButton(
                onClick = { onVaultNow(manualVaultAmtText.toDoubleOrNull() ?: 0.0) },
                modifier = Modifier
                    .height(40.dp)
                    .testTag("vault_now_button"),
            ) {
                Text("Vault Now", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
internal fun BotRulesAndHudTabContent(
    settings: AppSettings,
    resetSeedRules: ResetSeedRules,
    botSpeedConfig: BotSpeedConfig,
    zigZagRules: ZigZagRules,
    onToggleRotateSeedOnNewSession: (Boolean) -> Unit,
    onQuickRotateSeedPair: () -> Unit,
    onUpdateResetSeedRules: ((ResetSeedRules) -> ResetSeedRules) -> Unit,
    onUpdateBotSpeedConfig: ((BotSpeedConfig) -> BotSpeedConfig) -> Unit,
    onUpdateZigZagRules: ((ZigZagRules) -> ZigZagRules) -> Unit,
    onUpdateFeedbackSettings: (Int, Boolean, Boolean) -> Unit,
    onUpdateBackgroundRun: (Boolean, Boolean, Boolean) -> Unit,
    onLaunchAmoledSaver: () -> Unit,
) {
    val extra = LocalDiceBotColors.current
    val context = LocalContext.current
    var haptics by remember { mutableStateOf(settings.hapticFeedbackEnabled) }
    var audible by remember { mutableStateOf(settings.audibleAlertOnStop) }

    LaunchedEffect(settings.hapticFeedbackEnabled, settings.audibleAlertOnStop) {
        haptics = settings.hapticFeedbackEnabled
        audible = settings.audibleAlertOnStop
    }

    // 1. Screen-Off & Always-On Execution Card
    DrawerSectionCard(icon = Icons.Default.PowerSettingsNew, title = "Screen-Off & Always-On Mode") {
        DrawerSwitchRow(
            title = "Run With Screen Off (Foreground)",
            subtitle = "CPU WakeLock + WiFiLock keeps Auto, Bot & Script alive when locked",
            checked = settings.backgroundRunEnabled,
            onCheckedChange = { enabled ->
                onUpdateBackgroundRun(enabled, settings.keepScreenAwake, settings.alwaysKeepAliveBackground)
            },
            testTag = "rules_background_run_switch",
        )

        DrawerSwitchRow(
            title = "Always-On Screen-Off Keep-Alive",
            subtitle = "Stay active in background continuously even between runs",
            checked = settings.alwaysKeepAliveBackground,
            onCheckedChange = { alwaysOn ->
                onUpdateBackgroundRun(
                    if (alwaysOn) true else settings.backgroundRunEnabled,
                    settings.keepScreenAwake,
                    alwaysOn,
                )
            },
            testTag = "rules_always_keep_alive_switch",
        )

        DrawerSwitchRow(
            title = "Keep Screen Awake While Running",
            subtitle = "Prevents screen timeout during active sessions",
            checked = settings.keepScreenAwake,
            onCheckedChange = { awake ->
                onUpdateBackgroundRun(settings.backgroundRunEnabled, awake, settings.alwaysKeepAliveBackground)
            },
            testTag = "rules_keep_awake_switch",
        )

        Button(
            onClick = onLaunchAmoledSaver,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .testTag("rules_launch_amoled_button"),
        ) {
            Icon(Icons.Default.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Launch AMOLED Black Saver", fontWeight = FontWeight.Bold)
        }

        OutlinedButton(
            onClick = {
                try {
                    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(direct)
                } catch (_: Exception) {
                    try {
                        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        try {
                            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(fallback)
                        } catch (_: Exception) {
                            // Ignore on restricted devices
                        }
                    }
                }
            },
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .testTag("rules_battery_settings_button"),
        ) {
            Icon(Icons.Default.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Allow Unrestricted Screen-Off Run", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
        }
    }

    // 2. New Session -> Auto-Rotate Seed Pair + In-App Notification
    DrawerSectionCard(
        icon = Icons.Default.Autorenew,
        title = "New Session Seed Rotation",
        sectionKey = "right_new_session_seed_rotation",
    ) {
        DrawerSwitchRow(
            title = "New Session = New Seed Pair",
            subtitle = "Auto-rotate seed pair on fresh session start / stats reset & notify in-app",
            checked = settings.rotateSeedOnNewSession,
            onCheckedChange = onToggleRotateSeedOnNewSession,
            testTag = "rules_new_session_new_seed_switch",
        )
        OutlinedButton(
            onClick = onQuickRotateSeedPair,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .testTag("rules_quick_rotate_seed_button"),
        ) {
            Icon(Icons.Default.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Rotate Client & Server Seed Now", fontWeight = FontWeight.Bold)
        }
    }

    // 3. Automation Rules: Reset Seed, Bot Speed, Zig Zag / High Low
    ResetSeedRulesCard(
        rules = resetSeedRules,
        onUpdateRules = onUpdateResetSeedRules,
        initiallyExpanded = true,
    )

    BotSpeedCard(
        config = botSpeedConfig,
        onUpdateConfig = onUpdateBotSpeedConfig,
        initiallyExpanded = true,
    )

    ZigZagRulesCard(
        rules = zigZagRules,
        onUpdateRules = onUpdateZigZagRules,
        initiallyExpanded = true,
    )

    // 4. Haptics & Audible Feedback
    DrawerSectionCard(icon = Icons.Default.NotificationsActive, title = "Haptics & Sound") {
        DrawerSwitchRow(
            title = "Haptic Feedback",
            subtitle = "Vibrate subtly on wins and guard stops",
            checked = haptics,
            onCheckedChange = {
                haptics = it
                onUpdateFeedbackSettings(settings.tiltWarnLosses, it, audible)
            },
            testTag = "haptic_feedback_switch",
        )

        DrawerSwitchRow(
            title = "Audible Alert on Stop",
            subtitle = "Play custom tone on Big Hits, Target Profit & Guard stops",
            checked = audible,
            onCheckedChange = {
                audible = it
                onUpdateFeedbackSettings(settings.tiltWarnLosses, haptics, it)
            },
            testTag = "audible_alert_switch",
        )
        Text(
            text = "Customize sound profiles & Big-Hit multiplier alerts in the Alerts tab.",
            style = MaterialTheme.typography.labelSmall,
            color = extra.mutedText,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AlertsAndBackupTabContent(
    settings: AppSettings,
    onUpdateAlertSoundAndBigHit: (Boolean, Double, String, String, String) -> Unit,
    onTestAlertSoundProfile: (AlertSoundProfile) -> Unit,
    onSaveWebhookAlerts: (Boolean, String, String, String) -> Unit,
    onTestWebhookAlerts: (String, String, String) -> Unit,
    onExportConfigJson: () -> String,
    onImportConfigJson: (String) -> Unit,
) {
    val extra = LocalDiceBotColors.current
    val context = LocalContext.current

    var bigHitEnabled by remember { mutableStateOf(settings.bigHitNotifyEnabled) }
    var bigHitMinMultText by remember {
        mutableStateOf(
            if (settings.bigHitMinMultiplier == settings.bigHitMinMultiplier.toInt().toDouble()) {
                settings.bigHitMinMultiplier.toInt().toString()
            } else {
                settings.bigHitMinMultiplier.toString()
            },
        )
    }
    var bigHitSound by remember { mutableStateOf(AlertSoundProfile.fromId(settings.bigHitSoundProfile)) }
    var targetSound by remember { mutableStateOf(AlertSoundProfile.fromId(settings.targetSoundProfile)) }
    var stopSound by remember { mutableStateOf(AlertSoundProfile.fromId(settings.stopSoundProfile)) }

    var alertsEnabled by remember { mutableStateOf(settings.alertsWebhookEnabled) }
    var webhookUrl by remember { mutableStateOf(settings.webhookUrl) }
    var botToken by remember { mutableStateOf(settings.telegramBotToken) }
    var chatId by remember { mutableStateOf(settings.telegramChatId) }

    var showExportDialog by remember { mutableStateOf(false) }
    var exportedJson by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importInput by remember { mutableStateOf("") }

    LaunchedEffect(
        settings.bigHitNotifyEnabled,
        settings.bigHitMinMultiplier,
        settings.bigHitSoundProfile,
        settings.targetSoundProfile,
        settings.stopSoundProfile,
    ) {
        bigHitEnabled = settings.bigHitNotifyEnabled
        bigHitMinMultText = if (settings.bigHitMinMultiplier == settings.bigHitMinMultiplier.toInt().toDouble()) {
            settings.bigHitMinMultiplier.toInt().toString()
        } else {
            settings.bigHitMinMultiplier.toString()
        }
        bigHitSound = AlertSoundProfile.fromId(settings.bigHitSoundProfile)
        targetSound = AlertSoundProfile.fromId(settings.targetSoundProfile)
        stopSound = AlertSoundProfile.fromId(settings.stopSoundProfile)
    }

    LaunchedEffect(settings.alertsWebhookEnabled, settings.webhookUrl, settings.telegramBotToken, settings.telegramChatId) {
        alertsEnabled = settings.alertsWebhookEnabled
        webhookUrl = settings.webhookUrl
        botToken = settings.telegramBotToken
        chatId = settings.telegramChatId
    }

    // 1. Custom Alert Sounds & Big-Hit Notifications
    DrawerSectionCard(icon = Icons.Default.VolumeUp, title = "Alert Sounds & Big-Hit Alerts") {
        DrawerSwitchRow(
            title = "Big-Hit Notifications & Sound",
            subtitle = "Alert with sound, vibration & notification on big multiplier wins",
            checked = bigHitEnabled,
            onCheckedChange = { enabled ->
                bigHitEnabled = enabled
                val minMult = bigHitMinMultText.toDoubleOrNull()?.coerceIn(1.5, 9900.0) ?: 10.0
                onUpdateAlertSoundAndBigHit(enabled, minMult, bigHitSound.id, targetSound.id, stopSound.id)
            },
            testTag = "alerts_big_hit_switch",
        )

        Text("Big-Hit Minimum Multiplier", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            listOf(5.0 to "5x", 10.0 to "10x", 50.0 to "50x", 100.0 to "100x", 500.0 to "500x").forEach { (m, label) ->
                val isSelected = kotlin.math.abs((bigHitMinMultText.toDoubleOrNull() ?: settings.bigHitMinMultiplier) - m) < 0.05
                SelectableChipPill(
                    text = label,
                    selected = isSelected,
                    onClick = {
                        bigHitMinMultText = m.toInt().toString()
                        onUpdateAlertSoundAndBigHit(bigHitEnabled, m, bigHitSound.id, targetSound.id, stopSound.id)
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "big_hit_min_${m.toInt()}x",
                )
            }
        }
        CompactNumericInput(
            value = bigHitMinMultText,
            onValueChange = { bigHitMinMultText = it.filter { c -> c.isDigit() || c == '.' }.take(7) },
            suffix = "x min",
            testTag = "big_hit_min_mult_input",
        )

        SoundProfileSelectorRow(
            label = "Big-Hit Win Tone",
            selected = bigHitSound,
            onSelect = { profile ->
                bigHitSound = profile
                onTestAlertSoundProfile(profile)
            },
            onPreview = { onTestAlertSoundProfile(bigHitSound) },
            tagPrefix = "sound_bighit",
        )

        SoundProfileSelectorRow(
            label = "Target Profit Tone",
            selected = targetSound,
            onSelect = { profile ->
                targetSound = profile
                onTestAlertSoundProfile(profile)
            },
            onPreview = { onTestAlertSoundProfile(targetSound) },
            tagPrefix = "sound_target",
        )

        SoundProfileSelectorRow(
            label = "Guard / Stop Loss Tone",
            selected = stopSound,
            onSelect = { profile ->
                stopSound = profile
                onTestAlertSoundProfile(profile)
            },
            onPreview = { onTestAlertSoundProfile(stopSound) },
            tagPrefix = "sound_stop",
        )

        Button(
            onClick = {
                val minMult = bigHitMinMultText.toDoubleOrNull()?.coerceIn(1.5, 9900.0) ?: 10.0
                onUpdateAlertSoundAndBigHit(bigHitEnabled, minMult, bigHitSound.id, targetSound.id, stopSound.id)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .testTag("alerts_save_sounds_button"),
            shape = RoundedCornerShape(8.dp),
        ) {
            Text("Save Sound & Big-Hit Settings", fontWeight = FontWeight.Bold)
        }
    }

    // 2. Webhook & Telegram Stop Alerts (Screenshot 2)
    DrawerSectionCard(icon = Icons.Default.NotificationsActive, title = "Webhook & Telegram Alerts") {
        DrawerSwitchRow(
            title = "Send Stop Alerts",
            subtitle = "Notify Discord, Slack, or Telegram when bot pauses",
            checked = alertsEnabled,
            onCheckedChange = { alertsEnabled = it },
            testTag = "alerts_webhook_switch",
        )

        OutlinedTextField(
            value = webhookUrl,
            onValueChange = { webhookUrl = it },
            label = { Text("Discord / Slack / Custom Webhook URL") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("webhook_url_input"),
        )

        OutlinedTextField(
            value = botToken,
            onValueChange = { botToken = it },
            label = { Text("Telegram Bot Token") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("telegram_token_input"),
        )

        OutlinedTextField(
            value = chatId,
            onValueChange = { chatId = it },
            label = { Text("Telegram Chat ID") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("telegram_chat_id_input"),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { onSaveWebhookAlerts(alertsEnabled, webhookUrl, botToken, chatId) },
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .testTag("alerts_save_button"),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text("Save")
            }
            OutlinedButton(
                onClick = { onTestWebhookAlerts(webhookUrl, botToken, chatId) },
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .testTag("alerts_test_button"),
                shape = RoundedCornerShape(8.dp),
            ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Test")
            }
        }
    }

    // 2. Config Backup JSON Export / Import (Screenshot 2)
    DrawerSectionCard(icon = Icons.Default.Backup, title = "Config Backup (JSON)") {
        Text(
            text = "Export your current site domain, house edge, guards, speed, and automation rules as JSON or restore from a saved backup.",
            style = MaterialTheme.typography.bodySmall,
            color = extra.mutedText,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    exportedJson = onExportConfigJson()
                    showExportDialog = true
                },
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .testTag("config_export_button"),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text("Export JSON")
            }
            OutlinedButton(
                onClick = {
                    importInput = ""
                    showImportDialog = true
                },
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .testTag("config_import_button"),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text("Import JSON")
            }
        }
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Exported Config JSON") },
            text = {
                OutlinedTextField(
                    value = exportedJson,
                    onValueChange = {},
                    readOnly = true,
                    textStyle = CodeEditorStyle.copy(fontSize = 11.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        try {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("DiceBot Config", exportedJson))
                        } catch (_: Exception) {
                            // Ignore clipboard unavailability
                        }
                        showExportDialog = false
                    },
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Close") }
            },
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Config JSON") },
            text = {
                OutlinedTextField(
                    value = importInput,
                    onValueChange = { importInput = it },
                    placeholder = { Text("Paste exported DiceBot JSON here...") },
                    textStyle = CodeEditorStyle.copy(fontSize = 11.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportConfigJson(importInput)
                        showImportDialog = false
                    },
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundProfileSelectorRow(
    label: String,
    selected: AlertSoundProfile,
    onSelect: (AlertSoundProfile) -> Unit,
    onPreview: () -> Unit,
    tagPrefix: String,
) {
    val extra = LocalDiceBotColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = extra.mutedText)
            Text(
                text = "Test Tone",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onPreview)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("${tagPrefix}_preview"),
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            AlertSoundProfile.entries.forEach { profile ->
                SelectableChipPill(
                    text = profile.label,
                    selected = selected == profile,
                    onClick = { onSelect(profile) },
                    testTag = "${tagPrefix}_${profile.id}",
                )
            }
        }
    }
}

internal data class DrawerCollapseState(
    val collapsedKeys: Set<String> = emptySet(),
    val onToggleCollapsed: ((sectionKey: String, collapsed: Boolean) -> Unit)? = null,
)

internal val LocalDrawerCollapseState = compositionLocalOf { DrawerCollapseState() }

internal fun drawerSectionSlug(title: String): String {
    return title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
}

@Composable
internal fun DrawerSectionCard(
    icon: ImageVector,
    title: String,
    initiallyExpanded: Boolean = true,
    sectionKey: String? = null,
    content: @Composable () -> Unit,
) {
    val safeTag = remember(title) { drawerSectionSlug(title) }
    val persistedKey = sectionKey ?: "right_$safeTag"
    val collapseState = LocalDrawerCollapseState.current
    var localExpanded by remember(persistedKey) { mutableStateOf(initiallyExpanded) }

    val expanded = if (collapseState.onToggleCollapsed != null) {
        persistedKey !in collapseState.collapsedKeys
    } else {
        localExpanded
    }

    val toggleExpanded: () -> Unit = {
        val cb = collapseState.onToggleCollapsed
        if (cb != null) {
            cb(persistedKey, expanded)
        } else {
            localExpanded = !localExpanded
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(if (expanded) 8.dp else 0.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = toggleExpanded),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }

                Spacer(Modifier.width(6.dp))

                Surface(
                    onClick = toggleExpanded,
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("drawer_minimize_$safeTag"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "Minimize $title" else "Expand $title",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
internal fun DrawerSwitchRow(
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
internal fun SelectableChipPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .height(32.dp)
            .testTag(testTag),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}
