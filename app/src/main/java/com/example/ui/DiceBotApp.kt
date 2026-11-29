package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.BetMode
import com.example.data.CoinRate
import com.example.data.DiceTab
import com.example.data.Formatters
import com.example.data.SupportedCoin
import com.example.service.FloatingHudOverlayBridge
import com.example.service.FloatingHudOverlayService
import com.example.ui.components.AdaptiveNavigationRail
import com.example.ui.components.AmoledScreenSaverOverlay
import com.example.ui.components.AppDrawerContent
import com.example.ui.components.AppLockOverlay
import com.example.ui.components.BalanceAndCoinDialog
import com.example.ui.components.ClientSeedDialog
import com.example.ui.components.CompactBottomNavBar
import com.example.ui.components.FloatingMiniHud
import com.example.ui.components.PlayBlockBanner
import com.example.ui.components.RightSafetyDrawerContent
import com.example.ui.components.TenPercentActiveStrip
import com.example.ui.screens.AutoScreen
import com.example.ui.screens.BotScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ManualScreen
import com.example.ui.screens.ScriptScreen
import com.example.ui.screens.StrategyScreen
import com.example.ui.screens.VerifyScreen
import com.example.ui.theme.LocalDiceBotColors
import com.example.viewmodel.DiceBotViewModel
import com.example.viewmodel.RightDrawerSection
import kotlinx.coroutines.launch

@Composable
fun DiceBotApp(
    viewModel: DiceBotViewModel,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val rates by viewModel.rates.collectAsStateWithLifecycle()
    val betHistory by viewModel.betHistory.collectAsStateWithLifecycle()
    val strategies by viewModel.strategies.collectAsStateWithLifecycle()
    val savedScripts by viewModel.savedScripts.collectAsStateWithLifecycle()
    val isSystemOverlayRunning by FloatingHudOverlayBridge.isOverlayRunning.collectAsStateWithLifecycle()

    val leftDrawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val rightDrawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        // Foreground service still runs safely even if user declines Android 13+ notification visibility
    }

    val ensureNotificationPermissionIfNeeded = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    var canDrawOverApps by remember { mutableStateOf(FloatingHudOverlayService.canDrawOverlays(context)) }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        canDrawOverApps = FloatingHudOverlayService.canDrawOverlays(context)
        viewModel.syncFloatingHudService()
        // Android 11+ / OEMs can take ~300-450ms after returning from Settings to update Settings.canDrawOverlays
        scope.launch {
            kotlinx.coroutines.delay(450L)
            canDrawOverApps = FloatingHudOverlayService.canDrawOverlays(context)
            viewModel.syncFloatingHudService()
            if (canDrawOverApps) {
                ensureNotificationPermissionIfNeeded()
            }
        }
    }

    val requestOverlayPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !FloatingHudOverlayService.canDrawOverlays(context)) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                )
                overlayPermissionLauncher.launch(intent)
            } catch (_: Exception) {
                // Fallback handled by in-app Mini-HUD
            }
        } else {
            canDrawOverApps = true
            viewModel.syncFloatingHudService()
        }
    }

    val toggleFloatingHudWithPermission: (Boolean) -> Unit = { enable ->
        val hasOverlayPerm = FloatingHudOverlayService.canDrawOverlays(context)
        canDrawOverApps = hasOverlayPerm
        viewModel.updateFeedbackAndHud(
            tiltWarnLosses = settings.tiltWarnLosses,
            hapticEnabled = settings.hapticFeedbackEnabled,
            audibleAlert = settings.audibleAlertOnStop,
            floatingHudEnabled = enable,
            floatingHudOpacity = settings.floatingHudOpacity,
            floatingHudMinimized = settings.floatingHudMinimized,
        )
        if (enable) {
            if (!hasOverlayPerm) {
                // Launch overlay permission ALONE so it never collides with Android 13+ notification prompt
                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = "Enable 'Display over other apps' so the Floating Icon & Mini-HUD shows over any app",
                        duration = SnackbarDuration.Short,
                    )
                }
                requestOverlayPermission()
            } else {
                ensureNotificationPermissionIfNeeded()
            }
        }
    }

    // Keep system Floating Icon/HUD synchronized and flush saved play settings when switching apps
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestFloatingHudEnabled by rememberUpdatedState(settings.floatingHudEnabled)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    canDrawOverApps = FloatingHudOverlayService.canDrawOverlays(context)
                    viewModel.syncFloatingHudService()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.flushPersistedPlayState()
                    if (latestFloatingHudEnabled &&
                        FloatingHudOverlayService.canDrawOverlays(context) &&
                        !FloatingHudOverlayBridge.isOverlayRunning.value
                    ) {
                        FloatingHudOverlayService.start(context)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showSeedDialog by remember { mutableStateOf(false) }
    var showBalanceDialog by remember { mutableStateOf(false) }

    val activeRate = rates[settings.selectedCoin] ?: if (settings.selectedCoin == SupportedCoin.INR) {
        CoinRate(1.0 / SupportedCoin.DEFAULT_USD_TO_INR, 1.0)
    } else {
        CoinRate(settings.selectedCoin.defaultUsdRate, settings.selectedCoin.defaultUsdRate * SupportedCoin.DEFAULT_USD_TO_INR)
    }
    val anyRunning = uiState.auto.isRunning || uiState.bot.isRunning || uiState.script.isRunning
    val activeRunningMode = when {
        uiState.bot.isRunning -> BetMode.BOT
        uiState.auto.isRunning -> BetMode.AUTO
        uiState.script.isRunning -> BetMode.SCRIPT
        uiState.selectedTab == DiceTab.AUTO -> BetMode.AUTO
        uiState.selectedTab == DiceTab.BOT -> BetMode.BOT
        uiState.selectedTab == DiceTab.SCRIPT -> BetMode.SCRIPT
        else -> BetMode.MANUAL
    }
    val safetyHighlight = uiState.playBlockStatus.isBlocked ||
        settings.playWithTenPercentBalance ||
        settings.nightBanEnabled ||
        settings.appLockEnabled ||
        settings.trailingStopEnabled ||
        settings.bankrollFloor > 0.0 ||
        settings.manualBetDelaySec > 0.0

    val openRightDrawerAt: (RightDrawerSection) -> Unit = { section ->
        viewModel.selectRightDrawerSection(section)
        scope.launch { rightDrawerState.open() }
    }

    val firstVisibleTab = DiceTab.entries.firstOrNull { !settings.isTabHidden(it) } ?: DiceTab.MANUAL

    // Close drawers or return to first visible tab cleanly on Android Back button
    BackHandler(enabled = !uiState.isAppLocked && (rightDrawerState.isOpen || leftDrawerState.isOpen || uiState.selectedTab != firstVisibleTab)) {
        when {
            rightDrawerState.isOpen -> scope.launch { rightDrawerState.close() }
            leftDrawerState.isOpen -> scope.launch { leftDrawerState.close() }
            else -> viewModel.selectTab(firstVisibleTab)
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
            viewModel.clearStatusMessage()
        }
    }

    // Safe Haptic Feedback on Wins
    LaunchedEffect(uiState.lastWinEventId) {
        if (uiState.lastWinEventId > 0L && settings.hapticFeedbackEnabled) {
            try {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } catch (_: Exception) {
                // Ignore device without vibrator
            }
        }
    }

    // Safe Haptic & Audible Beep Alert on Stop
    LaunchedEffect(uiState.lastStopAlertEventId) {
        if (uiState.lastStopAlertEventId > 0L) {
            if (settings.hapticFeedbackEnabled) {
                try {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                } catch (_: Exception) {
                    // Ignore
                }
            }
            if (settings.audibleAlertOnStop) {
                try {
                    val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
                    tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 220)
                    kotlinx.coroutines.delay(300L)
                    tg.release()
                } catch (_: Exception) {
                    // Ignore audio hardware restrictions
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isNarrowPhone = maxWidth < 380.dp
        val isExpandedScreen = maxWidth >= 600.dp
        val leftDrawerWidth = minOf(316.dp, maxWidth * 0.86f)
        val rightDrawerWidth = minOf(340.dp, maxWidth * 0.90f)

        // Outer Right-Edge Navigation Drawer (Safety, Site/Login, Bot Rules, Alerts/Backup)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            ModalNavigationDrawer(
                drawerState = rightDrawerState,
                gesturesEnabled = rightDrawerState.isOpen || !leftDrawerState.isOpen,
                drawerContent = {
                    RightSafetyDrawerContent(
                        settings = settings,
                        selectedSection = uiState.rightDrawerSection,
                        playBlockStatus = uiState.playBlockStatus,
                        siteConnection = uiState.siteConnection,
                        isConnectingSite = uiState.isConnectingSite,
                        resetSeedRules = uiState.resetSeedRules,
                        botSpeedConfig = uiState.botSpeedConfig,
                        zigZagRules = uiState.zigZagRules,
                        onSelectSection = viewModel::selectRightDrawerSection,
                        onSaveBetSafetyLimits = viewModel::updateSafetySettings,
                        onSetLossStreakSuggestion = viewModel::setLossStreakSuggestion,
                        onToggleTargetCooldown = viewModel::setTargetCooldownEnabled,
                        onToggleBelow80Cooldown = viewModel::setBelow80CooldownEnabled,
                        onSetCooldownDuration = viewModel::setCooldownDuration,
                        onTakeBreakNow = viewModel::takeBreakNow,
                        onResetReferenceBalance = viewModel::resetReferenceBalanceToCurrent,
                        onResetDailyWeeklyNet = viewModel::resetDailyWeeklyNet,
                        onTogglePlayWithTenPercent = viewModel::setPlayWithTenPercent,
                        onSetManualBetDelaySec = viewModel::setManualBetDelaySec,
                        onSaveExtendedGuards = viewModel::updateExtendedGuards,
                        onSaveNightBan = viewModel::setNightBanConfig,
                        onConfigureAppLock = viewModel::configureAppLock,
                        onLockAppNow = viewModel::lockAppNow,
                        onSelectCoin = viewModel::selectCoin,
                        onSaveAndTestSite = viewModel::saveAndTestSiteConnection,
                        onSaveQuickSite = viewModel::updateSiteQuickConfig,
                        onSaveAutoVault = viewModel::updateAutoVaultConfig,
                        onVaultNow = viewModel::vaultNow,
                        onUpdateResetSeedRules = viewModel::updateResetSeedRules,
                        onUpdateBotSpeedConfig = viewModel::updateBotSpeedConfig,
                        onUpdateZigZagRules = viewModel::updateZigZagRules,
                        onToggleFloatingHud = toggleFloatingHudWithPermission,
                        onUpdateFeedbackAndHud = viewModel::updateFeedbackAndHud,
                        onUpdateBackgroundRun = { bgEnabled, keepAwake, alwaysKeepAlive ->
                            if (bgEnabled || alwaysKeepAlive) ensureNotificationPermissionIfNeeded()
                            viewModel.updateBackgroundRunConfig(bgEnabled, keepAwake, alwaysKeepAlive)
                        },
                        onRequestOverlayPermission = requestOverlayPermission,
                        onLaunchAmoledSaver = { viewModel.setAmoledSaverActive(true) },
                        onSaveWebhookAlerts = viewModel::saveWebhookAlerts,
                        onTestWebhookAlerts = viewModel::testWebhookAlerts,
                        onExportConfigJson = viewModel::exportConfigJson,
                        onImportConfigJson = viewModel::importConfigJson,
                        onResetAppSettings = viewModel::resetAppSettings,
                        onCloseDrawer = { scope.launch { rightDrawerState.close() } },
                        drawerWidth = rightDrawerWidth,
                    )
                },
            ) {
                // Restore LTR for the left drawer and entire app UI
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    ModalNavigationDrawer(
                        drawerState = leftDrawerState,
                        gesturesEnabled = !rightDrawerState.isOpen,
                        drawerContent = {
                            AppDrawerContent(
                                settings = settings,
                                onToggleDarkMode = viewModel::setDarkMode,
                                onToggleShowInr = viewModel::setShowInr,
                                onToggleShowUsd = viewModel::setShowUsd,
                                onToggleHideSliderChance = viewModel::setHideSliderAndChance,
                                onToggleBigMultiplierSuggestion = viewModel::setBigMultiplierSuggestionEnabled,
                                onToggleMiniAiAgent = viewModel::setMiniAiAgentEnabled,
                                onToggleFloatingHud = toggleFloatingHudWithPermission,
                                onToggleTabHidden = viewModel::setTabHidden,
                                drawerWidth = leftDrawerWidth,
                            )
                        },
                    ) {
                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            containerColor = MaterialTheme.colorScheme.background,
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                            topBar = {
                                DiceBotTopBar(
                                    siteDomain = settings.siteDomain,
                                    isSiteConnected = uiState.siteConnection.isConnected,
                                    isDarkMode = settings.isDarkMode,
                                    anyRunning = anyRunning,
                                    floatingHudEnabled = settings.floatingHudEnabled,
                                    safetyActiveBadge = safetyHighlight,
                                    isPlayBlocked = uiState.playBlockStatus.isBlocked,
                                    isNarrowPhone = isNarrowPhone,
                                    onOpenLeftDrawer = { scope.launch { leftDrawerState.open() } },
                                    onOpenSiteLogin = { openRightDrawerAt(RightDrawerSection.SITE_API) },
                                    onLaunchAmoledSaver = { viewModel.setAmoledSaverActive(true) },
                                    onToggleFloatingHud = { toggleFloatingHudWithPermission(!settings.floatingHudEnabled) },
                                    onOpenRightSafetyDrawer = { openRightDrawerAt(RightDrawerSection.SAFETY) },
                                    onToggleDarkMode = { viewModel.setDarkMode(!settings.isDarkMode) },
                                    onEmergencyStop = { viewModel.stopAllRunners("All active runs stopped") },
                                )
                            },
                            bottomBar = {
                                if (!isExpandedScreen) {
                                    CompactBottomNavBar(
                                        selectedTab = uiState.selectedTab,
                                        hiddenTabs = settings.hiddenTabs,
                                        onSelectTab = viewModel::selectTab,
                                    )
                                }
                            },
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding),
                            ) {
                                if (isExpandedScreen) {
                                    AdaptiveNavigationRail(
                                        selectedTab = uiState.selectedTab,
                                        hiddenTabs = settings.hiddenTabs,
                                        onSelectTab = viewModel::selectTab,
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    if (uiState.playBlockStatus.isBlocked) {
                                        PlayBlockBanner(
                                            status = uiState.playBlockStatus,
                                            onOpenSafetyDrawer = { openRightDrawerAt(RightDrawerSection.SAFETY) },
                                        )
                                    } else if (settings.playWithTenPercentBalance) {
                                        TenPercentActiveStrip(
                                            balance = settings.balance,
                                            coinSymbol = settings.selectedCoin.symbol,
                                            onOpenSafetyDrawer = { openRightDrawerAt(RightDrawerSection.SAFETY) },
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth(),
                                        contentAlignment = Alignment.TopCenter,
                                    ) {
                                        when (uiState.selectedTab) {
                                            DiceTab.MANUAL -> ManualScreen(
                                                settings = settings,
                                                rate = activeRate,
                                                state = uiState.manual,
                                                stats = uiState.statsFor(BetMode.MANUAL),
                                                isPlayBlocked = uiState.playBlockStatus.isBlocked,
                                                manualCooldownRemainingMs = uiState.manualCooldownRemainingMs,
                                                bigMultiplierState = uiState.bigMultiplierState,
                                                miniAiAdvice = uiState.miniAiAdvice,
                                                anyRunning = anyRunning,
                                                onOpenBalanceDialog = { showBalanceDialog = true },
                                                onOpenClientSeedDialog = { showSeedDialog = true },
                                                onToggleHideSliderChance = { viewModel.setHideSliderAndChance(!settings.hideSliderAndChance) },
                                                onPercentChange = viewModel::applyManualBalancePercent,
                                                onTargetProfitChange = viewModel::updateManualTargetProfit,
                                                onTargetChanged = viewModel::updateManualTarget,
                                                onMultiplierCommit = viewModel::updateManualMultiplier,
                                                onFlipRollOver = viewModel::flipManualRollOver,
                                                onChanceCommit = viewModel::updateManualChance,
                                                onToggleGraph = viewModel::toggleManualGraph,
                                                onResetStats = { viewModel.resetModeStats(BetMode.MANUAL) },
                                                onBetAmountChange = viewModel::updateManualBetAmountText,
                                                onHalfBet = viewModel::halveManualBet,
                                                onDoubleBet = viewModel::doubleManualBet,
                                                onPlaceBet = { viewModel.placeManualBet() },
                                                onStopRun = { viewModel.stopAllRunners("Stopped by Offline Mini AI Agent") },
                                                onTakeBreak = viewModel::takeBreakNow,
                                                onApplyBigMultiplier = viewModel::applyBigMultiplierSuggestion,
                                                onUpdateTrackedMultipliers = viewModel::updateTrackedMultipliers,
                                                onResetBigMultiplierDroughts = viewModel::resetBigMultiplierDroughts,
                                            )

                                            DiceTab.AUTO -> AutoScreen(
                                                settings = settings,
                                                rate = activeRate,
                                                state = uiState.auto,
                                                stats = uiState.statsFor(BetMode.AUTO),
                                                isPlayBlocked = uiState.playBlockStatus.isBlocked,
                                                bigMultiplierState = uiState.bigMultiplierState,
                                                miniAiAdvice = uiState.miniAiAdvice,
                                                anyRunning = anyRunning,
                                                onOpenBalanceDialog = { showBalanceDialog = true },
                                                onOpenClientSeedDialog = { showSeedDialog = true },
                                                onToggleHideSliderChance = { viewModel.setHideSliderAndChance(!settings.hideSliderAndChance) },
                                                onApplyBalancePercent = viewModel::applyAutoBalancePercent,
                                                onUpdateAutoState = viewModel::updateAutoState,
                                                onResetStats = { viewModel.resetModeStats(BetMode.AUTO) },
                                                onToggleAutobet = viewModel::toggleAutobet,
                                                onStopRun = { viewModel.stopAllRunners("Stopped by Offline Mini AI Agent") },
                                                onTakeBreak = viewModel::takeBreakNow,
                                                onApplyBigMultiplier = viewModel::applyBigMultiplierSuggestion,
                                                onUpdateTrackedMultipliers = viewModel::updateTrackedMultipliers,
                                                onResetBigMultiplierDroughts = viewModel::resetBigMultiplierDroughts,
                                            )

                                            DiceTab.BOT -> BotScreen(
                                                settings = settings,
                                                rate = activeRate,
                                                state = uiState.bot,
                                                stats = uiState.statsFor(BetMode.BOT),
                                                isPlayBlocked = uiState.playBlockStatus.isBlocked,
                                                resetSeedRules = uiState.resetSeedRules,
                                                botSpeedConfig = uiState.botSpeedConfig,
                                                zigZagRules = uiState.zigZagRules,
                                                bigMultiplierState = uiState.bigMultiplierState,
                                                miniAiAdvice = uiState.miniAiAdvice,
                                                anyRunning = anyRunning,
                                                onOpenBalanceDialog = { showBalanceDialog = true },
                                                onOpenClientSeedDialog = { showSeedDialog = true },
                                                onApplyBalancePercent = viewModel::applyBotBalancePercent,
                                                onUpdateBotState = viewModel::updateBotState,
                                                onUpdateResetSeedRules = viewModel::updateResetSeedRules,
                                                onUpdateBotSpeedConfig = viewModel::updateBotSpeedConfig,
                                                onUpdateZigZagRules = viewModel::updateZigZagRules,
                                                onToggleGraph = viewModel::toggleBotGraph,
                                                onResetStats = { viewModel.resetModeStats(BetMode.BOT) },
                                                onToggleBot = viewModel::toggleBotRunner,
                                                onStopRun = { viewModel.stopAllRunners("Stopped by Offline Mini AI Agent") },
                                                onTakeBreak = viewModel::takeBreakNow,
                                                onApplyBigMultiplier = viewModel::applyBigMultiplierSuggestion,
                                                onUpdateTrackedMultipliers = viewModel::updateTrackedMultipliers,
                                                onResetBigMultiplierDroughts = viewModel::resetBigMultiplierDroughts,
                                            )

                                            DiceTab.SCRIPT -> ScriptScreen(
                                                settings = settings,
                                                rate = activeRate,
                                                state = uiState.script,
                                                stats = uiState.statsFor(BetMode.SCRIPT),
                                                isPlayBlocked = uiState.playBlockStatus.isBlocked,
                                                savedScripts = savedScripts,
                                                onOpenBalanceDialog = { showBalanceDialog = true },
                                                onOpenClientSeedDialog = { showSeedDialog = true },
                                                onToggleGraph = viewModel::toggleScriptGraph,
                                                onResetStats = { viewModel.resetModeStats(BetMode.SCRIPT) },
                                                onLoadScript = viewModel::loadSavedScript,
                                                onNameChange = viewModel::updateScriptName,
                                                onCodeChange = viewModel::updateScriptCode,
                                                onSaveScript = viewModel::saveCurrentScript,
                                                onToggleRun = viewModel::toggleScriptRunner,
                                            )

                                            DiceTab.STRATEGY -> StrategyScreen(
                                                strategies = strategies,
                                                activeBettingSystem = settings.activeBettingSystem,
                                                advancedRecovery = uiState.advancedRecovery,
                                                houseEdgePercent = settings.houseEdgePercent,
                                                coinSymbol = settings.selectedCoin.symbol,
                                                hasDiscordWebhook = settings.webhookUrl.isNotBlank(),
                                                hasTelegramBot = settings.telegramBotToken.isNotBlank() && settings.telegramChatId.isNotBlank(),
                                                onSelectBettingSystem = viewModel::setActiveBettingSystem,
                                                onUpdateAdvancedRecovery = viewModel::updateAdvancedRecovery,
                                                onApplyToAuto = viewModel::applyStrategyToAuto,
                                                onApplyToBot = viewModel::applyStrategyToBot,
                                                onSaveStrategy = viewModel::saveStrategy,
                                                onDeleteStrategy = viewModel::deleteStrategy,
                                                onImportStrategy = viewModel::importSharedStrategy,
                                                onPostStrategyToDiscord = viewModel::postStrategyToDiscord,
                                                onPostStrategyToTelegram = viewModel::postStrategyToTelegram,
                                                onOpenAlertsSetup = { openRightDrawerAt(RightDrawerSection.ALERTS) },
                                            )

                                        DiceTab.VERIFY -> VerifyScreen(
                                            seedState = uiState.seedState,
                                            verifyState = uiState.verify,
                                            onRotateSeedPair = { viewModel.rotateSeedPair() },
                                            onUpdateVerifyInputs = viewModel::updateVerifyInputs,
                                            onRunVerification = viewModel::runVerification,
                                        )

                                            DiceTab.HISTORY -> HistoryScreen(
                                                records = betHistory,
                                                onVerifyBet = viewModel::openHistoryBetInVerifier,
                                                onClearHistory = viewModel::clearAllHistory,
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

        // In-App Draggable Floating Mini-HUD fallback (shown only if system overlay is not active)
        if (settings.floatingHudEnabled && !isSystemOverlayRunning && !uiState.isAppLocked && !uiState.isAmoledSaverActive) {
            FloatingMiniHud(
                balance = settings.balance,
                coinSymbol = settings.selectedCoin.symbol,
                stats = uiState.statsFor(activeRunningMode),
                anyRunning = anyRunning,
                isPlayBlocked = uiState.playBlockStatus.isBlocked,
                opacity = settings.floatingHudOpacity,
                startMinimized = settings.floatingHudMinimized,
                canDrawOverApps = canDrawOverApps,
                onRequestOverlayPermission = requestOverlayPermission,
                onQuickBetOrStop = {
                    if (anyRunning) {
                        viewModel.stopAllRunners("Stopped from Mini-HUD")
                    } else {
                        viewModel.placeManualBet()
                    }
                },
                onCloseHud = {
                    viewModel.updateFeedbackAndHud(
                        tiltWarnLosses = settings.tiltWarnLosses,
                        hapticEnabled = settings.hapticFeedbackEnabled,
                        audibleAlert = settings.audibleAlertOnStop,
                        floatingHudEnabled = false,
                        floatingHudOpacity = settings.floatingHudOpacity,
                        floatingHudMinimized = settings.floatingHudMinimized,
                    )
                },
            )
        }

        // Pure #000000 AMOLED Black Screen Saver overlay
        if (uiState.isAmoledSaverActive && !uiState.isAppLocked) {
            AmoledScreenSaverOverlay(
                modeLabel = activeRunningMode.label.uppercase(),
                balance = settings.balance,
                coinSymbol = settings.selectedCoin.symbol,
                stats = uiState.statsFor(activeRunningMode),
                anyRunning = anyRunning,
                onStopRun = { viewModel.stopAllRunners("Stopped from AMOLED Saver") },
                onExitSaver = { viewModel.setAmoledSaverActive(false) },
            )
        }

        // Fullscreen Biometric & PIN Lock Overlay when App Lock is engaged
        if (uiState.isAppLocked) {
            AppLockOverlay(
                biometricEnabled = settings.biometricLockEnabled,
                hasPinConfigured = settings.pinHash.isNotEmpty(),
                onUnlockWithPin = viewModel::unlockWithPin,
                onUnlockWithBiometric = viewModel::unlockWithBiometric,
            )
        }
    }

    if (showSeedDialog) {
        ClientSeedDialog(
            seedState = uiState.seedState,
            siteConnection = uiState.siteConnection,
            onDismiss = { showSeedDialog = false },
            onUpdateClientSeed = viewModel::updateClientSeed,
            onRotateSeedPair = { custom -> viewModel.rotateSeedPair(custom) },
        )
    }

    if (showBalanceDialog) {
        BalanceAndCoinDialog(
            settings = settings,
            rates = rates,
            siteConnection = uiState.siteConnection,
            isRefreshingRates = uiState.isRefreshingRates,
            isSyncingBalance = uiState.isConnectingSite,
            onRefreshRates = viewModel::refreshExchangeRates,
            onSyncLiveBalance = { viewModel.syncLiveSiteBalance(silent = false) },
            onOpenSiteLogin = { openRightDrawerAt(RightDrawerSection.SITE_API) },
            onSelectCoin = viewModel::selectCoin,
            onUpdateBalance = viewModel::updateBalance,
            onDismiss = { showBalanceDialog = false },
        )
    }

    uiState.pendingHighBetConfirm?.let { pendingBet ->
        AlertDialog(
            onDismissRequest = viewModel::dismissHighBetConfirm,
            title = { Text("Confirm High Bet") },
            text = {
                Text(
                    "You are about to bet ${Formatters.crypto8(pendingBet)} ${settings.selectedCoin.symbol}, " +
                        "which is 10% or more of your current balance.",
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.placeManualBet(bypassHighBetConfirm = true) }) {
                    Text("Place Bet")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissHighBetConfirm) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun DiceBotTopBar(
    siteDomain: String,
    isSiteConnected: Boolean,
    isDarkMode: Boolean,
    anyRunning: Boolean,
    floatingHudEnabled: Boolean,
    safetyActiveBadge: Boolean,
    isPlayBlocked: Boolean,
    isNarrowPhone: Boolean,
    onOpenLeftDrawer: () -> Unit,
    onOpenSiteLogin: () -> Unit,
    onLaunchAmoledSaver: () -> Unit,
    onToggleFloatingHud: () -> Unit,
    onOpenRightSafetyDrawer: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onEmergencyStop: () -> Unit,
) {
    val extra = LocalDiceBotColors.current
    val hostLabel = remember(siteDomain) {
        siteDomain.removePrefix("https://").removePrefix("http://").substringBefore("/").ifEmpty { "stake.ac" }
    }
    val actionBtnSize = if (isNarrowPhone) 34.dp else 38.dp
    val actionIconSize = if (isNarrowPhone) 18.dp else 20.dp

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    // Top-left 3-bar Navigation Drawer Icon (☰)
                    IconButton(
                        onClick = onOpenLeftDrawer,
                        modifier = Modifier
                            .size(if (isNarrowPhone) 38.dp else 44.dp)
                            .testTag("drawer_menu_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = stringResource(R.string.drawer_menu_cd),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    if (!isNarrowPhone) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = Color.White,
                            modifier = Modifier.size(24.dp),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_dicebot_logo),
                                contentDescription = null,
                                modifier = Modifier.padding(2.dp),
                            )
                        }
                        Spacer(Modifier.width(5.dp))
                    }

                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = if (isNarrowPhone) 14.sp else 16.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )

                    Spacer(Modifier.width(5.dp))

                    // Site / Mirror Login pill right beside DiceBot (opens Top-Right Drawer -> Site tab)
                    Surface(
                        onClick = onOpenSiteLogin,
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSiteConnected) extra.winGreen.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (isSiteConnected) extra.profitSteady else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .height(28.dp)
                            .testTag("topbar_site_login_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (isNarrowPhone) 5.dp else 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.VpnKey,
                                contentDescription = "Site Login & Mirrors",
                                tint = if (isSiteConnected) extra.profitSteady else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = hostLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = if (isNarrowPhone) 9.5.sp else 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (anyRunning) {
                        Surface(
                            onClick = onEmergencyStop,
                            shape = RoundedCornerShape(8.dp),
                            color = extra.stopActionBg,
                            modifier = Modifier
                                .height(28.dp)
                                .testTag("topbar_stop_all_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.StopCircle,
                                    contentDescription = "Stop active bot",
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    text = "STOP",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                )
                            }
                        }
                    }

                    // One-tap AMOLED Black Screen Saver button
                    IconButton(
                        onClick = onLaunchAmoledSaver,
                        modifier = Modifier
                            .size(actionBtnSize)
                            .testTag("topbar_amoled_saver_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bedtime,
                            contentDescription = "Launch AMOLED Black Screen Saver",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(actionIconSize),
                        )
                    }

                    // Floating Mini-HUD quick toggle button
                    IconButton(
                        onClick = onToggleFloatingHud,
                        modifier = Modifier
                            .size(actionBtnSize)
                            .testTag("topbar_floating_hud_toggle"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureInPictureAlt,
                            contentDescription = "Toggle Floating Mini-HUD",
                            tint = if (floatingHudEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(actionIconSize),
                        )
                    }

                    IconButton(
                        onClick = onToggleDarkMode,
                        modifier = Modifier
                            .size(actionBtnSize)
                            .testTag("topbar_theme_toggle"),
                    ) {
                        Icon(
                            imageVector = if (isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = stringResource(R.string.drawer_dark_mode),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(actionIconSize),
                        )
                    }

                    // Top-right Safety / Site / Rules Navigation Drawer Icon (Shield)
                    IconButton(
                        onClick = onOpenRightSafetyDrawer,
                        modifier = Modifier
                            .size(if (isNarrowPhone) 38.dp else 44.dp)
                            .testTag("right_safety_drawer_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Open Safety, Site & Rules Drawer",
                                tint = if (isPlayBlocked) extra.warningAccent else MaterialTheme.colorScheme.primary,
                            )
                            if (safetyActiveBadge) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isPlayBlocked) extra.warningAccent else extra.profitSteady),
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
