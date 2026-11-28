package com.example.ui.components

import androidx.biometric.BiometricManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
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
import com.example.engine.PlayBlockStatus
import com.example.engine.SafetyGuardEngine
import com.example.ui.theme.LocalDiceBotColors
import com.example.ui.theme.MonoNumericStyle
import com.example.viewmodel.RightDrawerSection

@Composable
fun RightSafetyDrawerContent(
    settings: AppSettings,
    selectedSection: RightDrawerSection,
    playBlockStatus: PlayBlockStatus,
    siteConnection: SiteConnectionStatus,
    isConnectingSite: Boolean,
    resetSeedRules: ResetSeedRules,
    botSpeedConfig: BotSpeedConfig,
    zigZagRules: ZigZagRules,
    onSelectSection: (RightDrawerSection) -> Unit,
    onToggleHideSliderChance: (Boolean) -> Unit,
    onToggleTargetCooldown: (Boolean) -> Unit,
    onToggleBelow80Cooldown: (Boolean) -> Unit,
    onSelectCooldownHours: (Int) -> Unit,
    onTakeBreakNow: () -> Unit,
    onResetReferenceBalance: () -> Unit,
    onResetDailyWeeklyNet: () -> Unit,
    onTogglePlayWithTenPercent: (Boolean) -> Unit,
    onSetManualBetDelaySec: (Double) -> Unit,
    onSaveExtendedGuards: (Double, Boolean, Int, Double, Double, Boolean, Double) -> Unit,
    onSaveNightBan: (enabled: Boolean, startH: Int, startM: Int, endH: Int, endM: Int) -> Unit,
    onConfigureAppLock: (enabled: Boolean, biometric: Boolean, newPin: String?) -> Unit,
    onLockAppNow: () -> Unit,
    onSelectCoin: (SupportedCoin) -> Unit,
    onSaveAndTestSite: (SitePlatformAdapter, String, String, Double, Long) -> Unit,
    onSaveQuickSite: (SitePlatformAdapter, String, String, Double, Long) -> Unit,
    onSaveAutoVault: (Boolean, Double, Int) -> Unit,
    onVaultNow: (Double) -> Unit,
    onUpdateResetSeedRules: ((ResetSeedRules) -> ResetSeedRules) -> Unit,
    onUpdateBotSpeedConfig: ((BotSpeedConfig) -> BotSpeedConfig) -> Unit,
    onUpdateZigZagRules: ((ZigZagRules) -> ZigZagRules) -> Unit,
    onUpdateFeedbackAndHud: (Int, Boolean, Boolean, Boolean, Float, Boolean) -> Unit,
    onUpdateBackgroundRun: (Boolean, Boolean) -> Unit,
    onLaunchAmoledSaver: () -> Unit,
    onSaveWebhookAlerts: (Boolean, String, String, String) -> Unit,
    onTestWebhookAlerts: (String, String, String) -> Unit,
    onExportConfigJson: () -> String,
    onImportConfigJson: (String) -> Unit,
    onCloseDrawer: () -> Unit,
    drawerWidth: Dp = 340.dp,
) {
    val extra = LocalDiceBotColors.current

    // Force LTR layout inside the RTL right-side drawer sheet
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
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
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Guard, Site & Bot Rules",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Safety guards, Stake/mirrors, rules & alerts",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.mutedText,
                        )
                    }
                }

                // 4-Tab Bar: Safety | Site | Rules | Alerts
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    RightDrawerSection.entries.forEach { section ->
                        val active = selectedSection == section
                        Surface(
                            onClick = { onSelectSection(section) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .testTag("right_drawer_tab_${section.name}"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = section.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (selectedSection) {
                        RightDrawerSection.SAFETY -> SafetyTabContent(
                            settings = settings,
                            playBlockStatus = playBlockStatus,
                            onToggleHideSliderChance = onToggleHideSliderChance,
                            onToggleTargetCooldown = onToggleTargetCooldown,
                            onToggleBelow80Cooldown = onToggleBelow80Cooldown,
                            onSelectCooldownHours = onSelectCooldownHours,
                            onTakeBreakNow = onTakeBreakNow,
                            onResetReferenceBalance = onResetReferenceBalance,
                            onResetDailyWeeklyNet = onResetDailyWeeklyNet,
                            onTogglePlayWithTenPercent = onTogglePlayWithTenPercent,
                            onSetManualBetDelaySec = onSetManualBetDelaySec,
                            onSaveExtendedGuards = onSaveExtendedGuards,
                            onSaveNightBan = onSaveNightBan,
                            onConfigureAppLock = onConfigureAppLock,
                            onLockAppNow = onLockAppNow,
                            onCloseDrawer = onCloseDrawer,
                        )

                        RightDrawerSection.SITE_API -> SiteApiTabContent(
                            settings = settings,
                            siteConnection = siteConnection,
                            isConnectingSite = isConnectingSite,
                            onSelectCoin = onSelectCoin,
                            onSaveAndTestSite = onSaveAndTestSite,
                            onSaveQuickSite = onSaveQuickSite,
                            onSaveAutoVault = onSaveAutoVault,
                            onVaultNow = onVaultNow,
                        )

                        RightDrawerSection.BOT_RULES -> BotRulesAndHudTabContent(
                            settings = settings,
                            resetSeedRules = resetSeedRules,
                            botSpeedConfig = botSpeedConfig,
                            zigZagRules = zigZagRules,
                            onUpdateResetSeedRules = onUpdateResetSeedRules,
                            onUpdateBotSpeedConfig = onUpdateBotSpeedConfig,
                            onUpdateZigZagRules = onUpdateZigZagRules,
                            onUpdateFeedbackAndHud = onUpdateFeedbackAndHud,
                            onUpdateBackgroundRun = onUpdateBackgroundRun,
                            onLaunchAmoledSaver = {
                                onCloseDrawer()
                                onLaunchAmoledSaver()
                            },
                        )

                        RightDrawerSection.ALERTS -> AlertsAndBackupTabContent(
                            settings = settings,
                            onSaveWebhookAlerts = onSaveWebhookAlerts,
                            onTestWebhookAlerts = onTestWebhookAlerts,
                            onExportConfigJson = onExportConfigJson,
                            onImportConfigJson = onImportConfigJson,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SafetyTabContent(
    settings: AppSettings,
    playBlockStatus: PlayBlockStatus,
    onToggleHideSliderChance: (Boolean) -> Unit,
    onToggleTargetCooldown: (Boolean) -> Unit,
    onToggleBelow80Cooldown: (Boolean) -> Unit,
    onSelectCooldownHours: (Int) -> Unit,
    onTakeBreakNow: () -> Unit,
    onResetReferenceBalance: () -> Unit,
    onResetDailyWeeklyNet: () -> Unit,
    onTogglePlayWithTenPercent: (Boolean) -> Unit,
    onSetManualBetDelaySec: (Double) -> Unit,
    onSaveExtendedGuards: (Double, Boolean, Int, Double, Double, Boolean, Double) -> Unit,
    onSaveNightBan: (enabled: Boolean, startH: Int, startM: Int, endH: Int, endM: Int) -> Unit,
    onConfigureAppLock: (enabled: Boolean, biometric: Boolean, newPin: String?) -> Unit,
    onLockAppNow: () -> Unit,
    onCloseDrawer: () -> Unit,
) {
    val extra = LocalDiceBotColors.current
    val context = LocalContext.current
    val coin = settings.selectedCoin.symbol

    val biometricAvailable = remember(context) {
        try {
            val mgr = BiometricManager.from(context)
            mgr.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK,
            ) == BiometricManager.BIOMETRIC_SUCCESS
        } catch (_: Exception) {
            false
        }
    }

    var customHoursText by remember { mutableStateOf(settings.cooldownHours.toString()) }
    var manualDelayText by remember {
        mutableStateOf(
            if (settings.manualBetDelaySec == settings.manualBetDelaySec.toInt().toDouble()) {
                settings.manualBetDelaySec.toInt().toString()
            } else {
                settings.manualBetDelaySec.toString()
            },
        )
    }
    var nightEnabled by remember { mutableStateOf(settings.nightBanEnabled) }
    var startHour by remember { mutableIntStateOf(settings.nightBanStartHour) }
    var startMin by remember { mutableIntStateOf(settings.nightBanStartMinute) }
    var endHour by remember { mutableIntStateOf(settings.nightBanEndHour) }
    var endMin by remember { mutableIntStateOf(settings.nightBanEndMinute) }

    var bankrollFloorText by remember { mutableStateOf(Formatters.crypto8(settings.bankrollFloor)) }
    var trailingEnabled by remember { mutableStateOf(settings.trailingStopEnabled) }
    var trailingPct by remember { mutableIntStateOf(settings.trailingStopPullbackPercent) }
    var dailyMaxLossText by remember { mutableStateOf(Formatters.crypto8(settings.dailyMaxLoss)) }
    var weeklyMaxLossText by remember { mutableStateOf(Formatters.crypto8(settings.weeklyMaxLoss)) }
    var winGoalLockEnabled by remember { mutableStateOf(settings.winGoalLockEnabled) }
    var dailyWinGoalText by remember { mutableStateOf(Formatters.crypto8(settings.dailyWinGoalTarget)) }

    var pinInput by remember { mutableStateOf("") }
    var lockEnabledDraft by remember { mutableStateOf(settings.appLockEnabled) }
    var bioEnabledDraft by remember { mutableStateOf(settings.biometricLockEnabled) }

    LaunchedEffect(settings) {
        customHoursText = settings.cooldownHours.toString()
        manualDelayText = if (settings.manualBetDelaySec == settings.manualBetDelaySec.toInt().toDouble()) {
            settings.manualBetDelaySec.toInt().toString()
        } else {
            settings.manualBetDelaySec.toString()
        }
        nightEnabled = settings.nightBanEnabled
        startHour = settings.nightBanStartHour
        startMin = settings.nightBanStartMinute
        endHour = settings.nightBanEndHour
        endMin = settings.nightBanEndMinute
        bankrollFloorText = Formatters.crypto8(settings.bankrollFloor)
        trailingEnabled = settings.trailingStopEnabled
        trailingPct = settings.trailingStopPullbackPercent
        dailyMaxLossText = Formatters.crypto8(settings.dailyMaxLoss)
        weeklyMaxLossText = Formatters.crypto8(settings.weeklyMaxLoss)
        winGoalLockEnabled = settings.winGoalLockEnabled
        dailyWinGoalText = Formatters.crypto8(settings.dailyWinGoalTarget)
        lockEnabledDraft = settings.appLockEnabled
        bioEnabledDraft = settings.biometricLockEnabled
    }

    if (playBlockStatus.isBlocked) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = extra.stopActionBg.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, extra.stopActionBg),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = playBlockStatus.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = extra.warningAccent,
                )
                Text(
                    text = playBlockStatus.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Remaining: ${playBlockStatus.remainingText}",
                    style = MonoNumericStyle.copy(fontSize = 12.sp),
                    color = extra.warningAccent,
                )
            }
        }
    }

    // 1. Cooldown Timing Section
    DrawerSectionCard(icon = Icons.Default.Timer, title = "Cooldown Period Controls") {
        DrawerSwitchRow(
            title = "Target Achieved Cooldown",
            subtitle = "Lock play once target profit is reached",
            checked = settings.targetCooldownEnabled,
            onCheckedChange = onToggleTargetCooldown,
            testTag = "safety_target_cooldown_switch",
        )

        DrawerSwitchRow(
            title = "Busted / Below 80% Cooldown",
            subtitle = "Start cooldown if balance hits 0 or <80%",
            checked = settings.below80CooldownEnabled,
            onCheckedChange = onToggleBelow80Cooldown,
            testTag = "safety_below80_cooldown_switch",
        )

        val floor80 = settings.referenceBalance * 0.80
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
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("80% Floor ($coin)", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                    Text(
                        text = Formatters.crypto8(floor80),
                        style = MonoNumericStyle.copy(fontSize = 11.5.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                OutlinedButton(
                    onClick = onResetReferenceBalance,
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("Set Base", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Text("Cooldown Timing (Hours)", style = MaterialTheme.typography.labelMedium, color = extra.mutedText)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            SafetyGuardEngine.COOLDOWN_HOUR_OPTIONS.forEach { hrs ->
                SelectableChipPill(
                    text = "${hrs}h",
                    selected = settings.cooldownHours == hrs,
                    onClick = { onSelectCooldownHours(hrs) },
                    modifier = Modifier.weight(1f),
                    testTag = "cooldown_hours_$hrs",
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactNumericInput(
                value = customHoursText,
                onValueChange = { customHoursText = it.filter { c -> c.isDigit() } },
                suffix = "hrs",
                modifier = Modifier.weight(1f),
                testTag = "cooldown_custom_hours_input",
            )
            OutlinedButton(
                onClick = {
                    val parsed = customHoursText.toIntOrNull()?.coerceIn(1, 72) ?: 6
                    onSelectCooldownHours(parsed)
                },
                modifier = Modifier.height(40.dp),
            ) {
                Text("Set")
            }
        }

        OutlinedButton(
            onClick = onTakeBreakNow,
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .testTag("safety_take_break_now_button"),
            shape = RoundedCornerShape(8.dp),
        ) {
            Icon(Icons.Default.PauseCircle, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Take ${settings.cooldownHours}h Break Now")
        }
    }

    // 2. Global Auto-Pause Guards (Screenshot 3: Bankroll Floor, Trailing Stop, Daily/Weekly Budgets, Win-Goal Vault Lock)
    DrawerSectionCard(icon = Icons.Default.TrendingDown, title = "Global Auto-Pause Guards") {
        Text("Bankroll Floor / Protected Reserve ($coin)", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
        CompactNumericInput(
            value = bankrollFloorText,
            onValueChange = { bankrollFloorText = it },
            suffix = coin,
            testTag = "guard_bankroll_floor_input",
        )

        DrawerSwitchRow(
            title = "Trailing Stop-Profit Lock-In",
            subtitle = "Stop if profit pulls back by % from session peak",
            checked = trailingEnabled,
            onCheckedChange = { trailingEnabled = it },
            testTag = "guard_trailing_stop_switch",
        )

        if (trailingEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                listOf(15, 25, 40, 50).forEach { pct ->
                    SelectableChipPill(
                        text = "$pct%",
                        selected = trailingPct == pct,
                        onClick = { trailingPct = pct },
                        modifier = Modifier.weight(1f),
                        testTag = "trailing_pct_$pct",
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Daily Max Loss", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                CompactNumericInput(
                    value = dailyMaxLossText,
                    onValueChange = { dailyMaxLossText = it },
                    suffix = coin,
                    testTag = "guard_daily_loss_input",
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Weekly Max Loss", style = MaterialTheme.typography.labelSmall, color = extra.mutedText)
                CompactNumericInput(
                    value = weeklyMaxLossText,
                    onValueChange = { weeklyMaxLossText = it },
                    suffix = coin,
                    testTag = "guard_weekly_loss_input",
                )
            }
        }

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
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Day Net: ${Formatters.cryptoSigned8(settings.dailyNetProfit)}",
                        style = MonoNumericStyle.copy(fontSize = 10.5.sp),
                        color = extra.profitSteady,
                    )
                    Text(
                        text = "Week Net: ${Formatters.cryptoSigned8(settings.weeklyNetProfit)}",
                        style = MonoNumericStyle.copy(fontSize = 10.5.sp),
                        color = extra.profitSteady,
                    )
                }
                OutlinedButton(
                    onClick = onResetDailyWeeklyNet,
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("Reset Net", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        DrawerSwitchRow(
            title = "Win-Goal Vault Lock",
            subtitle = "Lock play until midnight when daily goal is hit",
            checked = winGoalLockEnabled,
            onCheckedChange = { winGoalLockEnabled = it },
            testTag = "guard_win_goal_lock_switch",
        )
        if (winGoalLockEnabled) {
            CompactNumericInput(
                value = dailyWinGoalText,
                onValueChange = { dailyWinGoalText = it },
                suffix = coin,
                testTag = "guard_daily_win_goal_input",
            )
        }

        Button(
            onClick = {
                onSaveExtendedGuards(
                    bankrollFloorText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                    trailingEnabled,
                    trailingPct,
                    dailyMaxLossText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                    weeklyMaxLossText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                    winGoalLockEnabled,
                    dailyWinGoalText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .testTag("guard_save_extended_button"),
            shape = RoundedCornerShape(8.dp),
        ) {
            Text("Save Global Guards")
        }
    }

    // 3. Play with 10% of Balance & Hide Slider/Chance
    DrawerSectionCard(icon = Icons.Default.Security, title = "Bankroll & UI Protection") {
        DrawerSwitchRow(
            title = "Play with 10% of Balance",
            subtitle = "Caps bets & play budget at 10% (90% protected)",
            checked = settings.playWithTenPercentBalance,
            onCheckedChange = onTogglePlayWithTenPercent,
            testTag = "safety_ten_percent_switch",
        )

        if (settings.playWithTenPercentBalance) {
            val tenPct = settings.balance * 0.10
            Text(
                text = "Active 10% Cap: ${Formatters.crypto8(tenPct)} $coin",
                style = MonoNumericStyle.copy(fontSize = 11.5.sp),
                color = extra.profitSteady,
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        DrawerSwitchRow(
            title = "Hide Slider & Chance %",
            subtitle = "Hide dice slider and win chance controls",
            checked = settings.hideSliderAndChance,
            onCheckedChange = onToggleHideSliderChance,
            testTag = "safety_hide_slider_switch",
        )
    }

    // 3b. Manual Bet Button Delay (Seconds)
    DrawerSectionCard(icon = Icons.Default.Timer, title = "Manual Bet Button Delay") {
        Text(
            text = "Add a cool-off delay in seconds between Manual Bet clicks to prevent impulsive rapid tapping (0 = Off).",
            style = MaterialTheme.typography.bodySmall,
            color = extra.mutedText,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            listOf(0.0 to "Off", 1.0 to "1s", 3.0 to "3s", 5.0 to "5s", 10.0 to "10s").forEach { (sec, label) ->
                val isSelected = kotlin.math.abs(settings.manualBetDelaySec - sec) < 0.05
                SelectableChipPill(
                    text = label,
                    selected = isSelected,
                    onClick = {
                        manualDelayText = sec.toInt().toString()
                        onSetManualBetDelaySec(sec)
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "manual_delay_preset_${sec.toInt()}",
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactNumericInput(
                value = manualDelayText,
                onValueChange = { manualDelayText = it.filter { c -> c.isDigit() || c == '.' } },
                suffix = "sec",
                modifier = Modifier.weight(1f),
                testTag = "right_safety_manual_delay_input",
            )
            OutlinedButton(
                onClick = {
                    val parsed = manualDelayText.toDoubleOrNull()?.coerceIn(0.0, 300.0) ?: 0.0
                    onSetManualBetDelaySec(parsed)
                },
                modifier = Modifier
                    .height(40.dp)
                    .testTag("right_safety_manual_delay_save"),
            ) {
                Text("Set")
            }
        }
    }

    // 4. Night Period Strictly Play Ban
    DrawerSectionCard(icon = Icons.Default.NightlightRound, title = "Night Period Strictly Ban") {
        DrawerSwitchRow(
            title = "Strict Night Play Ban",
            subtitle = "Blocks all Manual, Auto, Bot & Script play",
            checked = nightEnabled,
            onCheckedChange = { enabled ->
                nightEnabled = enabled
                onSaveNightBan(enabled, startHour, startMin, endHour, endMin)
            },
            testTag = "safety_night_ban_switch",
        )

        TimeStepperRow(
            label = "Ban Start",
            hour = startHour,
            minute = startMin,
            onStepMinutes = { delta ->
                val total = ((startHour * 60 + startMin + delta) % 1440 + 1440) % 1440
                startHour = total / 60
                startMin = total % 60
            },
        )

        TimeStepperRow(
            label = "Ban End",
            hour = endHour,
            minute = endMin,
            onStepMinutes = { delta ->
                val total = ((endHour * 60 + endMin + delta) % 1440 + 1440) % 1440
                endHour = total / 60
                endMin = total % 60
            },
        )

        Button(
            onClick = { onSaveNightBan(nightEnabled, startHour, startMin, endHour, endMin) },
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .testTag("safety_save_night_ban_button"),
            shape = RoundedCornerShape(8.dp),
        ) {
            Text("Save Night Ban Timing")
        }
    }

    // 5. App Lock Setting (Biometric & PIN)
    DrawerSectionCard(icon = Icons.Default.Lock, title = "App Lock (Biometric & PIN)") {
        DrawerSwitchRow(
            title = "Enable App Lock",
            subtitle = if (settings.pinHash.isNotEmpty()) "PIN configured" else "Set a 4-6 digit PIN below",
            checked = lockEnabledDraft,
            onCheckedChange = { lockEnabledDraft = it },
            testTag = "safety_app_lock_switch",
        )

        DrawerSwitchRow(
            title = "Biometric Unlock",
            subtitle = if (biometricAvailable) "Fingerprint / Face unlock ready" else "No biometric enrolled (PIN active)",
            checked = bioEnabledDraft,
            onCheckedChange = { bioEnabledDraft = it },
            testTag = "safety_biometric_switch",
        )

        OutlinedTextField(
            value = pinInput,
            onValueChange = { next -> pinInput = next.filter { it.isDigit() }.take(6) },
            label = { Text(if (settings.pinHash.isEmpty()) "Set 4-6 Digit PIN" else "Change PIN (optional)") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("safety_pin_input"),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    onConfigureAppLock(lockEnabledDraft, bioEnabledDraft, pinInput.takeIf { it.length >= 4 })
                    pinInput = ""
                },
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .testTag("safety_save_lock_button"),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text("Save Lock")
            }

            if (settings.appLockEnabled) {
                OutlinedButton(
                    onClick = {
                        onCloseDrawer()
                        onLockAppNow()
                    },
                    modifier = Modifier
                        .weight(0.9f)
                        .height(40.dp)
                        .testTag("safety_lock_now_button"),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Lock Now", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun TimeStepperRow(
    label: String,
    hour: Int,
    minute: Int,
    onStepMinutes: (Int) -> Unit,
) {
    val extra = LocalDiceBotColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = extra.inputSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = extra.mutedText)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onStepMinutes(-30) }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease time by 30 minutes", modifier = Modifier.size(16.dp))
                }
                Text(
                    text = SafetyGuardEngine.formatTime24(hour, minute),
                    style = MonoNumericStyle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                IconButton(onClick = { onStepMinutes(30) }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Add, contentDescription = "Increase time by 30 minutes", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
