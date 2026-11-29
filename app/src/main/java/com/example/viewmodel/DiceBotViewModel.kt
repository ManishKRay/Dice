package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdvancedRecoveryConfig
import com.example.data.AppDatabase
import com.example.data.AppSettings
import com.example.data.BetMode
import com.example.data.BetRecordEntity
import com.example.data.BettingSystemType
import com.example.data.BotSpeedConfig
import com.example.data.CoinRate
import com.example.data.DefaultPresets
import com.example.data.DiceTab
import com.example.data.ExchangeRateRepository
import com.example.data.Formatters
import com.example.data.ModeStats
import com.example.data.PersistedPlayStateCodec
import com.example.data.ResetSeedRules
import com.example.data.RollOutcome
import com.example.data.SavedScriptEntity
import com.example.data.SettingsDataStore
import com.example.data.SiteApiRepository
import com.example.data.SiteConnectionStatus
import com.example.data.SitePlatformAdapter
import com.example.data.StrategyEntity
import com.example.data.SupportedCoin
import com.example.data.ZigZagRules
import com.example.engine.AutomationRuleCounters
import com.example.engine.AutomationRuleEvaluator
import com.example.engine.BigMultiplierTracker
import com.example.engine.ConditionExecutionRuntime
import com.example.engine.DiceScriptEngine
import com.example.engine.MultiplierDroughtItem
import com.example.engine.OfflineMiniAiAgent
import com.example.engine.PlayBlockStatus
import com.example.engine.ProvablyFairEngine
import com.example.engine.SafetyGuardEngine
import com.example.engine.ScriptExecutionState
import com.example.engine.StrategyConditionEngine
import com.example.service.BackgroundRunCoordinator
import com.example.service.DiceBotForegroundService
import com.example.service.FloatingHudOverlayBridge
import com.example.service.FloatingHudOverlayService
import com.example.service.HudOverlayAction
import com.example.service.HudOverlaySnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.max

class DiceBotViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val betHistoryDao = database.betHistoryDao()
    private val strategyDao = database.strategyDao()
    private val scriptDao = database.scriptDao()
    private val settingsStore = SettingsDataStore(application)
    private val rateRepository = ExchangeRateRepository()
    private val siteApiRepository = SiteApiRepository()

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val betHistory: StateFlow<List<BetRecordEntity>> = betHistoryDao.observeRecentBets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val strategies: StateFlow<List<StrategyEntity>> = strategyDao.observeStrategies()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedScripts: StateFlow<List<SavedScriptEntity>> = scriptDao.observeScripts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _rates = MutableStateFlow(rateRepository.defaultRates())
    val rates: StateFlow<Map<SupportedCoin, CoinRate>> = _rates.asStateFlow()

    private val _uiState = MutableStateFlow(DiceBotUiState())
    val uiState: StateFlow<DiceBotUiState> = _uiState.asStateFlow()

    private var activeRunnerJob: Job? = null
    private var manualDelayJob: Job? = null
    private var isPlacingManualBet = false
    private var rollSequenceCounter = 0L
    private var ruleCounters = AutomationRuleCounters()
    private var eventCounter = 0L
    private var lastServiceUpdateMs = 0L
    private var lastLiveBetSyncMs = 0L
    private var isSyncingSiteNow = false
    private var initialSiteSyncAttempted = false
    @Volatile private var playStateRestored = false
    @Volatile private var isResettingAppSettings = false

    init {
        viewModelScope.launch { settingsStore.clearLegacyDemoBalanceIfNeeded() }
        restoreAndObservePersistedPlayState()
        seedInitialRoomPresets()
        refreshExchangeRates()
        observeSettingsAndSafety()
        startSafetyGuardTicker()
        startAutoRefreshLoop()
        observeBackgroundStopRequests()
        observeFloatingHudActions()
    }

    private fun restoreAndObservePersistedPlayState() {
        viewModelScope.launch {
            val raw = settingsStore.loadPersistedPlayStateJson()
            val saved = PersistedPlayStateCodec.decode(raw)
            if (saved != null) {
                val cfg = settings.value
                _uiState.update { current ->
                    val restored = PersistedPlayStateCodec.applyToUiState(current, saved)
                    val safeTab = if (cfg.isTabHidden(restored.selectedTab)) {
                        DiceTab.entries.firstOrNull { !cfg.isTabHidden(it) } ?: DiceTab.MANUAL
                    } else {
                        restored.selectedTab
                    }
                    restored.copy(selectedTab = safeTab)
                }
            }
            playStateRestored = true

            _uiState
                .map { PersistedPlayStateCodec.fromUiState(it) }
                .distinctUntilChanged()
                .drop(1)
                .collectLatest { snapshot ->
                    if (!playStateRestored || isResettingAppSettings) return@collectLatest
                    delay(150L)
                    if (!isResettingAppSettings) {
                        settingsStore.savePersistedPlayStateJson(PersistedPlayStateCodec.encode(snapshot))
                    }
                }
        }
    }

    fun flushPersistedPlayState() {
        if (!playStateRestored || isResettingAppSettings) return
        val snapshot = PersistedPlayStateCodec.fromUiState(_uiState.value)
        viewModelScope.launch {
            if (!isResettingAppSettings) {
                settingsStore.savePersistedPlayStateJson(PersistedPlayStateCodec.encode(snapshot))
            }
        }
    }

    private fun observeBackgroundStopRequests() {
        viewModelScope.launch {
            BackgroundRunCoordinator.stopRequests.collect { reason ->
                stopAllRunners(reason, emitStopAlert = false)
            }
        }
    }

    private fun observeFloatingHudActions() {
        viewModelScope.launch {
            FloatingHudOverlayBridge.actions.collect { action ->
                when (action) {
                    HudOverlayAction.QuickBetOrStop -> {
                        val ui = _uiState.value
                        if (ui.auto.isRunning || ui.bot.isRunning || ui.script.isRunning) {
                            stopAllRunners("Stopped from Floating Mini-HUD")
                        } else {
                            placeManualBet()
                        }
                    }
                    HudOverlayAction.CloseHud -> {
                        val cfg = settings.value
                        settingsStore.updateFeedbackAndHud(
                            tiltWarnLosses = cfg.tiltWarnLosses,
                            hapticEnabled = cfg.hapticFeedbackEnabled,
                            audibleAlert = cfg.audibleAlertOnStop,
                            floatingHudEnabled = false,
                            floatingHudOpacity = cfg.floatingHudOpacity,
                            floatingHudMinimized = cfg.floatingHudMinimized,
                        )
                        FloatingHudOverlayService.stop(getApplication())
                    }
                }
            }
        }
    }

    private fun startAutoRefreshLoop() {
        viewModelScope.launch {
            var rateTicks = 0
            while (isActive) {
                delay(10_000L)
                rateTicks++
                val cfg = settings.value
                val now = System.currentTimeMillis()
                // Auto-refresh live Stake/site balance & seed state every 10s (skip if a bet just synced within 4s)
                if (cfg.siteAccessToken.isNotBlank() && !isPlacingManualBet && !isSyncingSiteNow && (now - lastLiveBetSyncMs) >= 4_000L) {
                    syncLiveSiteBalance(silent = true)
                }
                // Auto-refresh INR/USD crypto rates every 60s
                if (rateTicks % 6 == 0) {
                    rateRepository.fetchLiveRates().onSuccess { _rates.value = it }
                }
            }
        }
    }

    private fun seedInitialRoomPresets() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (strategyDao.count() == 0) strategyDao.insertAll(DefaultPresets.defaultStrategies)
                if (scriptDao.count() == 0) scriptDao.insertAll(DefaultPresets.defaultScripts)
            } catch (_: Exception) {
                // Safe guard against transient DB lock
            }
        }
    }

    private fun observeSettingsAndSafety() {
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { appSettings ->
                val currentUi = _uiState.value
                val shouldLockOnStart = !currentUi.lockInitialized &&
                    appSettings.appLockEnabled &&
                    (appSettings.pinHash.isNotEmpty() || appSettings.biometricLockEnabled)

                val tab = currentUi.selectedTab
                val safeTab = if (appSettings.isTabHidden(tab)) {
                    DiceTab.entries.firstOrNull { !appSettings.isTabHidden(it) } ?: DiceTab.MANUAL
                } else {
                    tab
                }

                val block = evaluateBlockFor(appSettings)
                val parsedMultipliers = BigMultiplierTracker.parseMultiplierList(appSettings.trackedMultipliersCsv)
                val updatedBigMult = if (parsedMultipliers != currentUi.bigMultiplierState.trackedMultipliers) {
                    BigMultiplierTracker.updateTrackedMultipliers(
                        current = currentUi.bigMultiplierState,
                        newMultipliers = parsedMultipliers,
                        houseEdgePercent = appSettings.houseEdgePercent,
                    )
                } else {
                    currentUi.bigMultiplierState
                }

                val updatedAi = computeMiniAiAdvice(appSettings, currentUi.copy(selectedTab = safeTab, playBlockStatus = block))
                _uiState.update { state ->
                    state.copy(
                        selectedTab = safeTab,
                        playBlockStatus = block,
                        bigMultiplierState = updatedBigMult,
                        miniAiAdvice = updatedAi,
                        isAppLocked = if (!state.lockInitialized) shouldLockOnStart else state.isAppLocked,
                        lockInitialized = true,
                    )
                }
                if (block.isBlocked && (currentUi.auto.isRunning || currentUi.bot.isRunning || currentUi.script.isRunning)) {
                    stopAllRunners(block.title, emitStopAlert = true)
                }
                if (!initialSiteSyncAttempted && appSettings.siteAccessToken.isNotBlank()) {
                    initialSiteSyncAttempted = true
                    syncLiveSiteBalance(silent = true)
                }
                syncFloatingHudService(appSettings)
                if (appSettings.alwaysKeepAliveBackground && appSettings.backgroundRunEnabled) {
                    syncForegroundServiceForActiveRun(force = true)
                }
            }
        }
    }

    private fun startSafetyGuardTicker() {
        viewModelScope.launch {
            while (isActive) {
                val cfg = settings.value
                val block = evaluateBlockFor(cfg)
                _uiState.update { state ->
                    val nextState = state.copy(playBlockStatus = block)
                    nextState.copy(miniAiAdvice = computeMiniAiAdvice(cfg, nextState))
                }
                pushFloatingHudSnapshot(cfg)
                if (block.isBlocked) {
                    val ui = _uiState.value
                    if (ui.auto.isRunning || ui.bot.isRunning || ui.script.isRunning) {
                        stopAllRunners(block.title, emitStopAlert = true)
                    }
                }
                delay(1000L)
            }
        }
    }

    private fun computeMiniAiAdvice(cfg: AppSettings, ui: DiceBotUiState): com.example.engine.MiniAiAgentAdvice {
        val activeMode = when (ui.selectedTab) {
            DiceTab.AUTO -> BetMode.AUTO
            DiceTab.BOT -> BetMode.BOT
            DiceTab.SCRIPT -> BetMode.SCRIPT
            else -> BetMode.MANUAL
        }
        val stats = ui.statsFor(activeMode)
        val currentBet = when (activeMode) {
            BetMode.MANUAL -> ui.manual.betAmount
            BetMode.AUTO -> if (ui.auto.isRunning) ui.auto.currentBetAmount else ui.auto.baseBetAmount
            BetMode.BOT -> if (ui.bot.isRunning) ui.bot.currentBetAmount else (ui.bot.baseBetText.toDoubleOrNull() ?: 0.0)
            BetMode.SCRIPT -> ui.script.currentBet
        }
        val activeChance = when (activeMode) {
            BetMode.MANUAL -> ui.manual.winChance
            BetMode.AUTO -> ui.auto.winChance
            BetMode.BOT -> ui.bot.winChance
            BetMode.SCRIPT -> ui.script.currentChance
        }
        return OfflineMiniAiAgent.evaluate(
            balance = cfg.balance,
            referenceBalance = cfg.referenceBalance,
            sessionProfit = stats.profit,
            peakSessionProfit = stats.peakProfit,
            currentBet = currentBet,
            winChance = activeChance,
            wins = stats.wins,
            losses = stats.losses,
            currentLossStreak = stats.greyStreak,
            lossStreakSuggestThreshold = cfg.tiltWarnLosses,
            playBlockStatus = ui.playBlockStatus,
            coinSymbol = cfg.selectedCoin.symbol,
        )
    }

    fun syncFloatingHudService(cfg: AppSettings = settings.value) {
        pushFloatingHudSnapshot(cfg)
        val app = getApplication<Application>()
        if (cfg.floatingHudEnabled && FloatingHudOverlayService.canDrawOverlays(app)) {
            FloatingHudOverlayService.start(app)
        } else if (!cfg.floatingHudEnabled && FloatingHudOverlayBridge.isOverlayRunning.value) {
            FloatingHudOverlayService.stop(app)
        }
    }

    private fun pushFloatingHudSnapshot(cfg: AppSettings = settings.value) {
        val ui = _uiState.value
        val activeMode = when {
            ui.auto.isRunning -> BetMode.AUTO
            ui.bot.isRunning -> BetMode.BOT
            ui.script.isRunning -> BetMode.SCRIPT
            ui.selectedTab == DiceTab.AUTO -> BetMode.AUTO
            ui.selectedTab == DiceTab.BOT -> BetMode.BOT
            ui.selectedTab == DiceTab.SCRIPT -> BetMode.SCRIPT
            else -> BetMode.MANUAL
        }
        val stats = ui.statsFor(activeMode)
        val streakText = when {
            stats.greenStreak > 0 -> "+${stats.greenStreak}W"
            stats.greyStreak > 0 -> "-${stats.greyStreak}L"
            else -> "0"
        }
        FloatingHudOverlayBridge.updateSnapshot(
            HudOverlaySnapshot(
                balance = cfg.balance,
                coinSymbol = cfg.selectedCoin.symbol,
                profit = stats.profit,
                wins = stats.wins,
                losses = stats.losses,
                streakText = streakText,
                lastRollText = stats.lastRoll?.let { Formatters.roll2(it) } ?: "--",
                lastRollWin = stats.lastRollWin,
                anyRunning = ui.auto.isRunning || ui.bot.isRunning || ui.script.isRunning,
                isPlayBlocked = ui.playBlockStatus.isBlocked,
                opacity = cfg.floatingHudOpacity,
                startMinimized = cfg.floatingHudMinimized,
            ),
        )
    }

    private fun evaluateBlockFor(cfg: AppSettings): PlayBlockStatus {
        return SafetyGuardEngine.evaluatePlayBlock(
            nowEpochMs = System.currentTimeMillis(),
            cooldownUntilEpochMs = cfg.cooldownUntilEpochMs,
            cooldownReason = cfg.cooldownReason,
            nightBanEnabled = cfg.nightBanEnabled,
            nightStartHour = cfg.nightBanStartHour,
            nightStartMinute = cfg.nightBanStartMinute,
            nightEndHour = cfg.nightBanEndHour,
            nightEndMinute = cfg.nightBanEndMinute,
        )
    }

    fun refreshExchangeRates() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingRates = true) }
            rateRepository.fetchLiveRates().onSuccess { _rates.value = it }
            _uiState.update { it.copy(isRefreshingRates = false) }
        }
    }

    fun selectTab(tab: DiceTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectRightDrawerSection(section: RightDrawerSection) {
        _uiState.update { it.copy(rightDrawerSection = section) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    // --- Left Drawer & Core Settings ---

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setDarkMode(enabled) }
    }

    fun setShowInr(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setShowInrValue(enabled) }
    }

    fun setShowUsd(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setShowUsdValue(enabled) }
    }

    fun setHideHistoryTab(hidden: Boolean) {
        setTabHidden(DiceTab.HISTORY, hidden)
    }

    fun setHideScriptTab(hidden: Boolean) {
        setTabHidden(DiceTab.SCRIPT, hidden)
    }

    fun setTabHidden(tab: DiceTab, hidden: Boolean) {
        viewModelScope.launch {
            val currentHiddenCount = DiceTab.entries.count { settings.value.isTabHidden(it) }
            if (hidden && !settings.value.isTabHidden(tab) && currentHiddenCount >= DiceTab.entries.size - 1) {
                postStatus("At least 1 navigation tab must remain visible")
                return@launch
            }
            settingsStore.setTabHidden(tab, hidden)
        }
    }

    fun setHideSliderAndChance(hidden: Boolean) {
        viewModelScope.launch { settingsStore.setHideSliderAndChance(hidden) }
    }

    fun setBigMultiplierSuggestionEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setBigMultiplierSuggestionEnabled(enabled) }
    }

    fun updateTrackedMultipliers(csv: String) {
        val parsed = BigMultiplierTracker.parseMultiplierList(csv)
        val normalized = BigMultiplierTracker.formatMultiplierList(parsed)
        viewModelScope.launch { settingsStore.setTrackedMultipliersCsv(normalized) }
        _uiState.update { state ->
            state.copy(
                bigMultiplierState = BigMultiplierTracker.updateTrackedMultipliers(
                    current = state.bigMultiplierState,
                    newMultipliers = parsed,
                    houseEdgePercent = settings.value.houseEdgePercent,
                ),
            )
        }
        postStatus("Tracking ${parsed.size} multipliers (5x–9900x)")
    }

    fun resetBigMultiplierDroughts() {
        val parsed = BigMultiplierTracker.parseMultiplierList(settings.value.trackedMultipliersCsv)
        _uiState.update { state ->
            state.copy(
                bigMultiplierState = BigMultiplierTracker.createInitial(
                    multipliers = parsed,
                    houseEdgePercent = settings.value.houseEdgePercent,
                ),
            )
        }
        postStatus("Drought gap tracker reset")
    }

    fun applyBigMultiplierSuggestion(item: MultiplierDroughtItem) {
        val tab = _uiState.value.selectedTab
        when (tab) {
            DiceTab.AUTO -> _uiState.update {
                it.copy(auto = it.auto.copy(winChance = item.winChance, isRollOver = item.bestIsOver))
            }
            DiceTab.BOT -> _uiState.update {
                it.copy(bot = it.bot.copy(winChance = item.winChance, isRollOver = item.bestIsOver))
            }
            else -> _uiState.update {
                it.copy(manual = it.manual.copy(winChance = item.winChance, isRollOver = item.bestIsOver))
            }
        }
        val multLabel = BigMultiplierTracker.formatMultiplierLabel(item.multiplier)
        postStatus("Applied ${multLabel}x • ${item.suggestedSideLabel} (${Formatters.roll2(item.winChance)}%)")
    }

    fun setMiniAiAgentEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setMiniAiAgentEnabled(enabled) }
    }

    fun setLossStreakSuggestion(count: Int) {
        val safe = count.coerceIn(0, 50)
        viewModelScope.launch {
            settingsStore.setTiltWarnLosses(safe)
            postStatus(if (safe > 0) "Loss streak suggestion set to ${safe}L" else "Loss streak suggestion turned off")
        }
    }

    fun selectCoin(coin: SupportedCoin) {
        viewModelScope.launch {
            settingsStore.setSelectedCoin(coin)
            val conn = _uiState.value.siteConnection
            if (conn.isConnected) {
                val syncedBal = conn.balances[coin] ?: 0.0
                val syncedVault = conn.vaultBalances[coin] ?: 0.0
                settingsStore.setBalance(syncedBal, updateReference = true)
                settingsStore.setVaultedBalance(syncedVault)
            }
        }
    }

    fun updateBalance(newBalance: Double) {
        val safe = if (newBalance.isNaN() || newBalance.isInfinite()) 0.0 else newBalance.coerceAtLeast(0.0)
        viewModelScope.launch { settingsStore.setBalance(safe, updateReference = true) }
    }

    fun resetReferenceBalanceToCurrent() {
        val current = settings.value.balance
        viewModelScope.launch {
            settingsStore.setReferenceBalance(current)
            postStatus("Baseline balance set to ${Formatters.crypto8(current)}")
        }
    }

    fun resetDailyWeeklyNet() {
        viewModelScope.launch {
            settingsStore.resetDailyWeeklyNet()
            postStatus("Daily & Weekly net profit reset")
        }
    }

    fun vaultNow(amount: Double) {
        val cfg = settings.value
        if (amount <= 0.0 || amount > cfg.balance) {
            postStatus("Enter a valid vault amount within balance")
            return
        }
        viewModelScope.launch {
            val conn = _uiState.value.siteConnection
            if (isLiveStakeAttached(cfg, conn)) {
                val res = siteApiRepository.depositToSiteVault(
                    platform = cfg.sitePlatform,
                    rawDomain = cfg.siteDomain,
                    accessToken = cfg.siteAccessToken,
                    coin = cfg.selectedCoin,
                    amount = amount,
                )
                res.onSuccess { msg ->
                    postStatus(msg)
                    syncLiveSiteBalance(silent = true)
                }.onFailure { err ->
                    postStatus("Site vault failed: ${err.message ?: "error"}")
                }
            } else {
                settingsStore.transferToVault(amount)
                postStatus("Vaulted ${Formatters.crypto8(amount)} ${cfg.selectedCoin.symbol}")
            }
        }
    }

    private fun isLiveStakeAttached(cfg: AppSettings, conn: SiteConnectionStatus): Boolean {
        return conn.isConnected &&
            cfg.siteAccessToken.isNotBlank() &&
            (cfg.sitePlatform == SitePlatformAdapter.STAKE || cfg.sitePlatform == SitePlatformAdapter.PRIMEDICE)
    }

    fun setManualBetDelaySec(seconds: Double) {
        val safe = if (seconds.isNaN() || seconds.isInfinite()) 0.0 else seconds.coerceIn(0.0, 120.0)
        viewModelScope.launch {
            settingsStore.setManualBetDelaySec(safe)
            postStatus(if (safe > 0.0) "Manual bet delay set to ${safe}s" else "Manual bet delay disabled")
        }
    }

    fun updateSafetySettings(
        maxBetLimit: Double,
        globalStopLoss: Double,
        maxLossStreakStop: Int,
        confirmHighBets: Boolean,
        betDelayMs: Long,
        manualBetDelaySec: Double,
    ) {
        viewModelScope.launch {
            settingsStore.updateSafetySettings(maxBetLimit, globalStopLoss, maxLossStreakStop, confirmHighBets, betDelayMs, manualBetDelaySec)
            postStatus("Safety settings saved")
        }
    }

    // --- Site & Mirror Connection (Screenshot 2) ---

    fun saveAndTestSiteConnection(
        platform: SitePlatformAdapter,
        domain: String,
        token: String,
        houseEdgePercent: Double,
        betDelayMs: Long,
    ) {
        viewModelScope.launch {
            settingsStore.updateSiteConfig(platform, domain, token, houseEdgePercent, betDelayMs)
            _uiState.update { it.copy(isConnectingSite = true) }
            val result = siteApiRepository.testSiteConnection(platform, domain, token)
            applySyncedSiteBalances(result)
            _uiState.update {
                it.copy(
                    isConnectingSite = false,
                    siteConnection = result,
                    statusMessage = result.message,
                )
            }
        }
    }

    fun syncLiveSiteBalance(silent: Boolean = false) {
        val cfg = settings.value
        if (cfg.siteAccessToken.isBlank()) {
            if (!silent) postStatus("Connect your Stake / mirror API token first to sync original balance")
            return
        }
        if (isSyncingSiteNow) return
        isSyncingSiteNow = true
        viewModelScope.launch {
            try {
                if (!silent) _uiState.update { it.copy(isConnectingSite = true) }
                val result = siteApiRepository.testSiteConnection(
                    platform = cfg.sitePlatform,
                    rawDomain = cfg.siteDomain,
                    accessToken = cfg.siteAccessToken,
                )
                applySyncedSiteBalances(result)
                _uiState.update {
                    it.copy(
                        isConnectingSite = false,
                        siteConnection = result,
                        lastAutoSyncEpochMs = if (result.isConnected) System.currentTimeMillis() else it.lastAutoSyncEpochMs,
                        statusMessage = if (silent) it.statusMessage else result.message,
                    )
                }
            } finally {
                isSyncingSiteNow = false
            }
        }
    }

    private suspend fun applySyncedSiteBalances(result: SiteConnectionStatus) {
        if (!result.isConnected) return
        val currentCoin = settings.value.selectedCoin
        val currentCoinBal = result.balances[currentCoin] ?: 0.0
        val chosenCoin = if (currentCoinBal > 0.0 || result.balances.isEmpty()) {
            currentCoin
        } else {
            // Auto-switch to the user's funded coin (e.g. INR, USDT, TRX, BTC) when active coin is 0
            result.balances.entries
                .filter { it.value > 0.0 }
                .maxByOrNull { (coin, amount) ->
                    val usdRate = _rates.value[coin]?.usd ?: coin.defaultUsdRate
                    amount * usdRate
                }?.key ?: currentCoin
        }
        val realBalance = result.balances[chosenCoin] ?: 0.0
        val realVault = result.vaultBalances[chosenCoin] ?: 0.0
        if (chosenCoin != currentCoin) {
            settingsStore.setSelectedCoin(chosenCoin)
        }
        settingsStore.setBalance(realBalance, updateReference = true)
        settingsStore.setVaultedBalance(realVault)

        // Attach website's active Client Seed, Server Seed Hash, and Nonce directly to the app
        _uiState.update { state ->
            val updatedSeed = state.seedState.copy(
                clientSeed = result.activeClientSeed?.takeIf { it.isNotBlank() } ?: state.seedState.clientSeed,
                serverSeedHash = result.activeServerSeedHash?.takeIf { it.isNotBlank() } ?: state.seedState.serverSeedHash,
                nonce = result.activeNonce ?: state.seedState.nonce,
            )
            state.copy(seedState = updatedSeed)
        }
    }

    fun updateSiteQuickConfig(
        platform: SitePlatformAdapter,
        domain: String,
        token: String,
        houseEdgePercent: Double,
        betDelayMs: Long,
    ) {
        viewModelScope.launch {
            settingsStore.updateSiteConfig(platform, domain, token, houseEdgePercent, betDelayMs)
            postStatus("Site config saved (${domain.removePrefix("https://")}, ${houseEdgePercent}% edge)")
        }
    }

    // --- Reset Seed, Bot Speed, ZigZag & Advanced Recovery (Screenshots 1 & 3) ---

    fun updateResetSeedRules(transform: (ResetSeedRules) -> ResetSeedRules) {
        _uiState.update { it.copy(resetSeedRules = transform(it.resetSeedRules)) }
    }

    fun updateBotSpeedConfig(transform: (BotSpeedConfig) -> BotSpeedConfig) {
        _uiState.update { it.copy(botSpeedConfig = transform(it.botSpeedConfig)) }
    }

    fun updateZigZagRules(transform: (ZigZagRules) -> ZigZagRules) {
        _uiState.update { it.copy(zigZagRules = transform(it.zigZagRules)) }
    }

    fun updateAdvancedRecovery(transform: (AdvancedRecoveryConfig) -> AdvancedRecoveryConfig) {
        _uiState.update { it.copy(advancedRecovery = transform(it.advancedRecovery)) }
    }

    fun setActiveBettingSystem(system: BettingSystemType) {
        viewModelScope.launch { settingsStore.setActiveBettingSystem(system) }
        val updatedBot = when (system) {
            BettingSystemType.MARTINGALE -> _uiState.value.bot.copy(
                activeStrategyName = system.label,
                onWinReset = true,
                onLossReset = false,
                onLossIncreaseText = "100",
            )
            BettingSystemType.FIBONACCI -> _uiState.value.bot.copy(
                activeStrategyName = system.label,
                onWinReset = true,
                onLossReset = false,
                onLossIncreaseText = "62",
            )
            BettingSystemType.DALEMBERT -> _uiState.value.bot.copy(
                activeStrategyName = system.label,
                onWinReset = true,
                onLossReset = false,
                onLossIncreaseText = "35",
            )
            BettingSystemType.LABOUCHERE -> _uiState.value.bot.copy(
                activeStrategyName = system.label,
                onWinReset = true,
                onLossReset = false,
                onLossIncreaseText = "50",
            )
            BettingSystemType.PAROLI -> _uiState.value.bot.copy(
                activeStrategyName = system.label,
                onWinReset = false,
                onWinIncreaseText = "100",
                onLossReset = true,
                onLossIncreaseText = "0",
            )
            BettingSystemType.OSCARS_GRIND -> _uiState.value.bot.copy(
                activeStrategyName = system.label,
                onWinReset = false,
                onWinIncreaseText = "25",
                onLossReset = true,
                onLossIncreaseText = "0",
            )
            BettingSystemType.PROGRAMMER -> _uiState.value.bot.copy(activeStrategyName = system.label)
        }
        _uiState.update { it.copy(bot = updatedBot) }
        postStatus("Active system: ${system.label}")
    }

    // --- Right Safety Drawer Controls ---

    fun setTargetCooldownEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setTargetCooldownEnabled(enabled) }
    }

    fun setBelow80CooldownEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setBelow80CooldownEnabled(enabled) }
    }

    fun setCooldownHours(hours: Int) {
        setCooldownDuration(hours, 0)
    }

    fun setCooldownDuration(hours: Int, minutes: Int) {
        val safeH = hours.coerceIn(0, 72)
        var safeM = minutes.coerceIn(0, 59)
        if (safeH == 0 && safeM == 0) safeM = 1
        viewModelScope.launch {
            settingsStore.setCooldownDuration(safeH, safeM)
            val label = when {
                safeH > 0 && safeM > 0 -> "${safeH}h ${safeM}m"
                safeH > 0 -> "${safeH}h"
                else -> "${safeM}m"
            }
            postStatus("Cooldown duration set to $label")
        }
    }

    fun takeBreakNow() {
        val cfg = settings.value
        triggerCooldown(cfg.cooldownHours, cfg.cooldownMinutes, "Manual ${cfg.cooldownDurationLabel} break activated")
    }

    fun setPlayWithTenPercent(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                settingsStore.setReferenceBalance(settings.value.balance)
                val tenPct = (settings.value.balance * 0.10).coerceAtLeast(0.0)
                if (_uiState.value.manual.betAmount > tenPct) {
                    _uiState.update { it.copy(manual = it.manual.copy(betAmountText = Formatters.crypto8(tenPct), betPercentText = "10")) }
                }
                if (_uiState.value.auto.baseBetAmount > tenPct) {
                    _uiState.update { it.copy(auto = it.auto.copy(betAmountText = Formatters.crypto8(tenPct), betPercentText = "10")) }
                }
            }
            settingsStore.setPlayWithTenPercent(enabled)
            postStatus(if (enabled) "10% Balance Play Mode enabled (90% protected)" else "10% Balance Play Mode disabled")
        }
    }

    fun updateExtendedGuards(
        bankrollFloor: Double,
        trailingStopEnabled: Boolean,
        trailingStopPullbackPercent: Int,
        dailyMaxLoss: Double,
        weeklyMaxLoss: Double,
        winGoalLockEnabled: Boolean,
        dailyWinGoalTarget: Double,
    ) {
        viewModelScope.launch {
            settingsStore.updateExtendedGuards(
                bankrollFloor = bankrollFloor,
                trailingStopEnabled = trailingStopEnabled,
                trailingStopPullbackPercent = trailingStopPullbackPercent,
                dailyMaxLoss = dailyMaxLoss,
                weeklyMaxLoss = weeklyMaxLoss,
                winGoalLockEnabled = winGoalLockEnabled,
                dailyWinGoalTarget = dailyWinGoalTarget,
            )
            postStatus("Global safety guards saved")
        }
    }

    fun updateAutoVaultConfig(enabled: Boolean, triggerProfit: Double, percent: Int) {
        viewModelScope.launch {
            settingsStore.updateAutoVaultConfig(enabled, triggerProfit, percent)
            postStatus("Auto-Vault settings saved")
        }
    }

    fun updateFeedbackAndHud(
        tiltWarnLosses: Int,
        hapticEnabled: Boolean,
        audibleAlert: Boolean,
        floatingHudEnabled: Boolean,
        floatingHudOpacity: Float,
        floatingHudMinimized: Boolean,
    ) {
        val nextCfg = settings.value.copy(
            tiltWarnLosses = tiltWarnLosses,
            hapticFeedbackEnabled = hapticEnabled,
            audibleAlertOnStop = audibleAlert,
            floatingHudEnabled = floatingHudEnabled,
            floatingHudOpacity = floatingHudOpacity,
            floatingHudMinimized = floatingHudMinimized,
        )
        syncFloatingHudService(nextCfg)
        viewModelScope.launch {
            settingsStore.updateFeedbackAndHud(
                tiltWarnLosses = tiltWarnLosses,
                hapticEnabled = hapticEnabled,
                audibleAlert = audibleAlert,
                floatingHudEnabled = floatingHudEnabled,
                floatingHudOpacity = floatingHudOpacity,
                floatingHudMinimized = floatingHudMinimized,
            )
        }
    }

    fun updateBackgroundRunConfig(
        backgroundRunEnabled: Boolean,
        keepScreenAwake: Boolean,
        alwaysKeepAliveBackground: Boolean = settings.value.alwaysKeepAliveBackground,
    ) {
        viewModelScope.launch {
            settingsStore.updateBackgroundRunConfig(
                backgroundRunEnabled = backgroundRunEnabled,
                keepScreenAwake = keepScreenAwake,
                alwaysKeepAliveBackground = alwaysKeepAliveBackground,
            )
            if (!backgroundRunEnabled) {
                DiceBotForegroundService.stop(getApplication())
            } else {
                syncForegroundServiceForActiveRun(force = true)
            }
            postStatus(
                if (backgroundRunEnabled) {
                    if (alwaysKeepAliveBackground) "Screen-Off Always-On Keep-Alive enabled"
                    else "Screen-Off Foreground Runner enabled"
                } else {
                    "Screen-Off Foreground Runner disabled"
                },
            )
        }
    }

    fun setAmoledSaverActive(active: Boolean) {
        _uiState.update { it.copy(isAmoledSaverActive = active) }
    }

    fun saveWebhookAlerts(enabled: Boolean, webhookUrl: String, botToken: String, chatId: String) {
        viewModelScope.launch {
            settingsStore.updateWebhookAlerts(enabled, webhookUrl, botToken, chatId)
            postStatus("Alert destinations saved")
        }
    }

    fun testWebhookAlerts(webhookUrl: String, botToken: String, chatId: String) {
        viewModelScope.launch {
            val msg = siteApiRepository.sendStopAlert(
                webhookUrl = webhookUrl,
                telegramBotToken = botToken,
                telegramChatId = chatId,
                message = "Test alert from DiceBot v2.4.0",
            )
            postStatus(msg)
        }
    }

    fun setNightBanConfig(enabled: Boolean, startHour: Int, startMinute: Int, endHour: Int, endMinute: Int) {
        viewModelScope.launch {
            settingsStore.setNightBanConfig(enabled, startHour, startMinute, endHour, endMinute)
            val range = "${SafetyGuardEngine.formatTime24(startHour, startMinute)} - ${SafetyGuardEngine.formatTime24(endHour, endMinute)}"
            postStatus(if (enabled) "Night play ban active ($range)" else "Night play ban disabled")
        }
    }

    fun configureAppLock(enabled: Boolean, biometricEnabled: Boolean, newPin: String? = null) {
        viewModelScope.launch {
            val hashed = newPin?.takeIf { it.length >= 4 }?.let { SafetyGuardEngine.hashPin(it) }
            val existingHash = settings.value.pinHash
            if (enabled && hashed.isNullOrEmpty() && existingHash.isEmpty() && !biometricEnabled) {
                postStatus("Set a 4-6 digit PIN or enable Biometric first")
                return@launch
            }
            settingsStore.setAppLockConfig(enabled = enabled, biometricEnabled = biometricEnabled, pinHash = hashed)
            postStatus(if (enabled) "App Lock updated" else "App Lock disabled")
        }
    }

    fun lockAppNow() {
        if (!settings.value.appLockEnabled) {
            postStatus("Enable App Lock in Safety Drawer first")
            return
        }
        stopAllRunners(null)
        _uiState.update { it.copy(isAppLocked = true) }
    }

    fun unlockWithPin(pin: String): Boolean {
        val ok = SafetyGuardEngine.verifyPin(pin, settings.value.pinHash)
        if (ok) _uiState.update { it.copy(isAppLocked = false) }
        return ok
    }

    fun unlockWithBiometric() {
        _uiState.update { it.copy(isAppLocked = false) }
    }

    // --- Config Backup JSON Export/Import ---

    fun exportConfigJson(): String {
        val ui = _uiState.value
        return AutomationRuleEvaluator.exportConfigToJson(
            settings = settings.value,
            resetRules = ui.resetSeedRules,
            zigZagRules = ui.zigZagRules,
            botSpeed = ui.botSpeedConfig,
        )
    }

    fun importConfigJson(rawJson: String) {
        val map = AutomationRuleEvaluator.parseConfigJson(rawJson)
        if (map == null) {
            postStatus("Invalid JSON configuration")
            return
        }
        viewModelScope.launch {
            val cur = settings.value
            val domain = map["siteDomain"]?.takeIf { it.isNotBlank() } ?: cur.siteDomain
            val edge = map["houseEdgePercent"]?.toDoubleOrNull()?.coerceIn(0.0, 10.0) ?: cur.houseEdgePercent
            val delayMs = map["betDelayMs"]?.toLongOrNull()?.coerceIn(50L, 5000L) ?: cur.betDelayMs
            val cooldownHrs = map["cooldownHours"]?.toIntOrNull()?.coerceIn(1, 72) ?: cur.cooldownHours
            val floor = map["bankrollFloor"]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: cur.bankrollFloor
            val trailingOn = map["trailingStopEnabled"]?.toBooleanStrictOrNull() ?: cur.trailingStopEnabled
            val trailingPct = map["trailingStopPullbackPercent"]?.toIntOrNull()?.coerceIn(5, 95) ?: cur.trailingStopPullbackPercent
            val dailyLoss = map["dailyMaxLoss"]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: cur.dailyMaxLoss
            val weeklyLoss = map["weeklyMaxLoss"]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: cur.weeklyMaxLoss
            settingsStore.updateSiteConfig(cur.sitePlatform, domain, cur.siteAccessToken, edge, delayMs)
            settingsStore.setCooldownHours(cooldownHrs)
            settingsStore.updateExtendedGuards(floor, trailingOn, trailingPct, dailyLoss, weeklyLoss, cur.winGoalLockEnabled, cur.dailyWinGoalTarget)
            postStatus("Configuration imported successfully")
        }
    }

    fun resetAppSettings(clearSiteAndAlerts: Boolean = false) {
        stopAllRunners(null)
        val app = getApplication<Application>()
        FloatingHudOverlayService.stop(app)
        FloatingHudOverlayService.clearSavedPosition(app)
        DiceBotForegroundService.stop(app)
        ruleCounters = AutomationRuleCounters()
        isResettingAppSettings = true

        viewModelScope.launch {
            try {
                settingsStore.resetAppSettings(preserveSiteAndAlerts = !clearSiteAndAlerts)
                _uiState.update { state ->
                    state.copy(
                        selectedTab = DiceTab.MANUAL,
                        manual = ManualBetState(),
                        auto = AutoBetState(),
                        bot = BotControlState(),
                        script = ScriptControlState(),
                        resetSeedRules = ResetSeedRules(),
                        botSpeedConfig = BotSpeedConfig(),
                        zigZagRules = ZigZagRules(),
                        advancedRecovery = AdvancedRecoveryConfig(),
                        siteConnection = if (clearSiteAndAlerts) SiteConnectionStatus() else state.siteConnection,
                        bigMultiplierState = BigMultiplierTracker.createInitial(),
                        isAppLocked = false,
                        isAmoledSaverActive = false,
                        pendingHighBetConfirm = null,
                        manualCooldownRemainingMs = 0L,
                        statusMessage = if (clearSiteAndAlerts) {
                            "All app settings, site API & alerts reset to defaults"
                        } else {
                            "App settings reset to defaults (Site API & strategies kept)"
                        },
                    )
                }
            } finally {
                delay(200L)
                isResettingAppSettings = false
            }
        }
    }

    // --- Provably Fair Seed Controls ---

    fun updateClientSeed(newClientSeed: String) {
        val trimmed = newClientSeed.trim()
        if (trimmed.isEmpty()) {
            postStatus("Client seed cannot be empty")
            return
        }
        val cfg = settings.value
        val conn = _uiState.value.siteConnection
        if (isLiveStakeAttached(cfg, conn)) {
            viewModelScope.launch {
                val res = siteApiRepository.changeStakeClientSeed(
                    platform = cfg.sitePlatform,
                    rawDomain = cfg.siteDomain,
                    accessToken = cfg.siteAccessToken,
                    newClientSeed = trimmed,
                )
                if (res.success) {
                    val syncedSeed = res.clientSeed ?: trimmed
                    _uiState.update { state ->
                        state.copy(
                            seedState = state.seedState.copy(clientSeed = syncedSeed),
                            siteConnection = state.siteConnection.copy(activeClientSeed = syncedSeed),
                        )
                    }
                    postStatus(res.message)
                } else {
                    postStatus(res.message)
                }
            }
        } else {
            _uiState.update { state -> state.copy(seedState = state.seedState.copy(clientSeed = trimmed)) }
            postStatus("Client seed updated")
        }
    }

    fun rotateSeedPair(customClientSeed: String? = null, silent: Boolean = false) {
        val current = _uiState.value.seedState
        val newClient = customClientSeed?.trim()?.takeIf { it.isNotEmpty() } ?: ProvablyFairEngine.generateClientSeed()
        val cfg = settings.value
        val conn = _uiState.value.siteConnection

        if (isLiveStakeAttached(cfg, conn)) {
            viewModelScope.launch {
                val res = siteApiRepository.rotateStakeServerSeed(
                    platform = cfg.sitePlatform,
                    rawDomain = cfg.siteDomain,
                    accessToken = cfg.siteAccessToken,
                    nextClientSeed = newClient,
                )
                if (res.success) {
                    val nextHash = res.serverSeedHash ?: current.serverSeedHash
                    val nextNonce = res.nonce ?: 0L
                    val nextClientSeed = res.clientSeed ?: newClient
                    _uiState.update { state ->
                        state.copy(
                            seedState = state.seedState.copy(
                                serverSeedHash = nextHash,
                                clientSeed = nextClientSeed,
                                nonce = nextNonce,
                                previousServerSeedHash = current.serverSeedHash,
                                previousClientSeed = current.clientSeed,
                                previousNonce = current.nonce,
                            ),
                            siteConnection = state.siteConnection.copy(
                                activeClientSeed = nextClientSeed,
                                activeServerSeedHash = nextHash,
                                activeNonce = nextNonce,
                            ),
                        )
                    }
                    if (!silent) postStatus(res.message)
                } else {
                    if (!silent) postStatus(res.message)
                }
            }
            return
        }

        val newServer = ProvablyFairEngine.generateServerSeed()
        _uiState.update { state ->
            state.copy(
                seedState = SeedState(
                    serverSeed = newServer,
                    serverSeedHash = ProvablyFairEngine.sha256(newServer),
                    clientSeed = newClient,
                    nonce = 0L,
                    previousServerSeed = current.serverSeed,
                    previousServerSeedHash = current.serverSeedHash,
                    previousClientSeed = current.clientSeed,
                    previousNonce = current.nonce,
                ),
                verify = state.verify.copy(
                    serverSeed = current.serverSeed,
                    clientSeed = current.clientSeed,
                    nonceText = max(1L, current.nonce).toString(),
                ),
            )
        }
        if (!silent) postStatus("Seed pair rotated. Previous server seed revealed.")
    }

    // --- Manual Tab Updates ---

    fun updateManualChance(chance: Double) {
        val safe = chance.coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE)
        _uiState.update { it.copy(manual = it.manual.copy(winChance = ProvablyFairEngine.round4(safe))) }
    }

    fun updateManualMultiplier(multiplier: Double) {
        val chance = ProvablyFairEngine.chanceFromMultiplier(multiplier, settings.value.houseEdgePercent)
        _uiState.update { it.copy(manual = it.manual.copy(winChance = chance)) }
    }

    fun updateManualTarget(target: Double) {
        val chance = ProvablyFairEngine.chanceFromTarget(target, _uiState.value.manual.isRollOver)
        _uiState.update { it.copy(manual = it.manual.copy(winChance = chance)) }
    }

    fun flipManualRollOver() {
        _uiState.update { it.copy(manual = it.manual.copy(isRollOver = !it.manual.isRollOver)) }
    }

    fun updateManualBetAmountText(text: String) {
        _uiState.update { it.copy(manual = it.manual.copy(betAmountText = text)) }
    }

    fun halveManualBet() {
        val next = (_uiState.value.manual.betAmount / 2.0).coerceAtLeast(0.00000001)
        _uiState.update { it.copy(manual = it.manual.copy(betAmountText = Formatters.crypto8(next))) }
    }

    fun doubleManualBet() {
        val balance = settings.value.balance
        val current = _uiState.value.manual.betAmount.coerceAtLeast(0.00000001)
        val next = (current * 2.0).coerceAtMost(max(balance, current))
        _uiState.update { it.copy(manual = it.manual.copy(betAmountText = Formatters.crypto8(next))) }
    }

    fun applyManualBalancePercent(percentText: String) {
        val pct = percentText.toDoubleOrNull()?.coerceIn(0.0, 100.0)
        val balance = settings.value.balance
        _uiState.update { state ->
            val updatedAmount = if (pct != null && balance > 0.0) {
                Formatters.crypto8((balance * pct / 100.0).coerceAtLeast(0.0))
            } else {
                state.manual.betAmountText
            }
            state.copy(manual = state.manual.copy(betPercentText = percentText, betAmountText = updatedAmount))
        }
    }

    fun updateManualTargetProfit(text: String) {
        _uiState.update { it.copy(manual = it.manual.copy(targetProfitText = text)) }
    }

    fun toggleManualGraph() {
        _uiState.update { it.copy(manual = it.manual.copy(showGraph = !it.manual.showGraph)) }
    }

    fun placeManualBet(bypassHighBetConfirm: Boolean = false) {
        if (_uiState.value.manualCooldownRemainingMs > 0L || isPlacingManualBet) {
            return
        }
        val currentSettings = settings.value
        val manual = _uiState.value.manual
        val bet = manual.betAmount
        if (bet <= 0.0) {
            postStatus("Enter a bet amount greater than 0")
            return
        }
        checkPreBetSafetyGuard(bet)?.let { reason ->
            postStatus(reason)
            return
        }
        if (bet > currentSettings.balance) {
            postStatus("Insufficient balance")
            return
        }
        if (currentSettings.maxBetLimit > 0.0 && bet > currentSettings.maxBetLimit) {
            postStatus("Blocked by Max Bet Limit (${Formatters.crypto8(currentSettings.maxBetLimit)})")
            return
        }
        if (currentSettings.confirmHighBets && !bypassHighBetConfirm && currentSettings.balance > 0.0 && bet >= currentSettings.balance * 0.10) {
            _uiState.update { it.copy(pendingHighBetConfirm = bet) }
            return
        }
        _uiState.update { it.copy(pendingHighBetConfirm = null) }
        isPlacingManualBet = true
        viewModelScope.launch {
            try {
                val executed = executeSingleBet(BetMode.MANUAL, bet, manual.winChance, manual.isRollOver)
                if (executed != null && currentSettings.manualBetDelaySec > 0.0) {
                    startManualDelayCountdown((currentSettings.manualBetDelaySec * 1000.0).toLong().coerceAtLeast(100L))
                }
            } finally {
                isPlacingManualBet = false
            }
        }
    }

    private fun startManualDelayCountdown(totalMs: Long) {
        manualDelayJob?.cancel()
        manualDelayJob = viewModelScope.launch {
            val endTime = System.currentTimeMillis() + totalMs
            while (isActive) {
                val remaining = (endTime - System.currentTimeMillis()).coerceAtLeast(0L)
                _uiState.update { it.copy(manualCooldownRemainingMs = remaining) }
                if (remaining <= 0L) break
                delay(minOf(100L, remaining))
            }
            _uiState.update { it.copy(manualCooldownRemainingMs = 0L) }
        }
    }

    fun dismissHighBetConfirm() {
        _uiState.update { it.copy(pendingHighBetConfirm = null) }
    }

    // --- Auto Tab Updates ---

    fun updateAutoState(transform: (AutoBetState) -> AutoBetState) {
        _uiState.update { it.copy(auto = transform(it.auto)) }
    }

    fun applyAutoBalancePercent(percentText: String) {
        val pct = percentText.toDoubleOrNull()?.coerceIn(0.0, 100.0)
        val balance = settings.value.balance
        _uiState.update { state ->
            val updatedAmount = if (pct != null && balance > 0.0) {
                Formatters.crypto8((balance * pct / 100.0).coerceAtLeast(0.0))
            } else {
                state.auto.betAmountText
            }
            state.copy(auto = state.auto.copy(betPercentText = percentText, betAmountText = updatedAmount))
        }
    }

    fun toggleAutobet() {
        if (_uiState.value.auto.isRunning) {
            stopAllRunners("Autobet stopped")
            return
        }
        stopAllRunners(null)
        val auto = _uiState.value.auto
        val baseBet = auto.baseBetAmount
        if (baseBet <= 0.0) {
            postStatus("Enter a valid base bet amount")
            return
        }
        checkPreBetSafetyGuard(baseBet)?.let { reason ->
            postStatus(reason)
            return
        }
        if (baseBet > settings.value.balance) {
            postStatus("Insufficient balance to start Autobet")
            return
        }

        _uiState.update { it.copy(auto = it.auto.copy(isRunning = true, betsPlacedInRun = 0, currentBetAmount = baseBet)) }
        syncForegroundServiceForActiveRun(force = true)

        activeRunnerJob = viewModelScope.launch {
            var currentBet = baseBet
            var runProfit = 0.0
            var betsDone = 0
            val maxBets = auto.numberOfBetsText.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val stopProfit = auto.stopOnProfitText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val stopLoss = auto.stopOnLossText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val targetProfit = auto.targetProfit
            val onWinInc = auto.onWinIncreaseText.toDoubleOrNull() ?: 0.0
            val onLossInc = auto.onLossIncreaseText.toDoubleOrNull() ?: 0.0
            val conditionRuntime = ConditionExecutionRuntime(
                baseBet = baseBet,
                baseWinChance = auto.winChance,
                currentBet = baseBet,
                currentWinChance = auto.winChance,
                isRollOver = auto.isRollOver,
                balance = settings.value.balance,
            )

            try {
                while (isActive) {
                    val cfg = settings.value
                    val liveAuto = _uiState.value.auto
                    if (!liveAuto.isRunning) break

                    if (cfg.maxBetLimit > 0.0 && currentBet > cfg.maxBetLimit) currentBet = cfg.maxBetLimit
                    if (currentBet <= 0.0 || currentBet > cfg.balance) {
                        stopAllRunners("Autobet stopped: insufficient balance", emitStopAlert = true)
                        break
                    }

                    val outcome = executeSingleBet(BetMode.AUTO, currentBet, liveAuto.winChance, liveAuto.isRollOver, retryOnTransientNetworkError = true) ?: break
                    betsDone++
                    runProfit += outcome.profit

                    if (liveAuto.advancedEnabled && liveAuto.activeConditionBlocks.isNotEmpty()) {
                        conditionRuntime.currentBet = currentBet
                        conditionRuntime.currentWinChance = liveAuto.winChance
                        conditionRuntime.isRollOver = liveAuto.isRollOver
                        StrategyConditionEngine.evaluateTopDown(
                            blocks = liveAuto.activeConditionBlocks,
                            runtime = conditionRuntime,
                            lastBetWasWin = outcome.isWin,
                            betProfit = outcome.profit,
                            balanceAfter = outcome.balanceAfter,
                        )
                        currentBet = conditionRuntime.currentBet.coerceAtLeast(0.00000001)
                        _uiState.update {
                            it.copy(
                                auto = it.auto.copy(
                                    betsPlacedInRun = betsDone,
                                    currentBetAmount = currentBet,
                                    winChance = conditionRuntime.currentWinChance,
                                    isRollOver = conditionRuntime.isRollOver,
                                ),
                            )
                        }
                        if (conditionRuntime.shouldStop) {
                            stopAllRunners(conditionRuntime.stopReason ?: "Stopped by strategy condition", emitStopAlert = true)
                            break
                        }
                    } else {
                        currentBet = if (liveAuto.advancedEnabled) {
                            if (outcome.isWin) {
                                if (liveAuto.onWinReset) baseBet else currentBet * (1.0 + onWinInc / 100.0)
                            } else {
                                if (liveAuto.onLossReset) baseBet else currentBet * (1.0 + onLossInc / 100.0)
                            }
                        } else {
                            baseBet
                        }.coerceAtLeast(0.00000001)

                        _uiState.update { it.copy(auto = it.auto.copy(betsPlacedInRun = betsDone, currentBetAmount = currentBet)) }
                    }

                    val modeStats = _uiState.value.statsFor(BetMode.AUTO)
                    val stopReason = checkPostRunStops(
                        cfg = cfg,
                        stats = modeStats,
                        runProfit = runProfit,
                        stopProfit = stopProfit,
                        targetProfit = targetProfit,
                        stopLoss = stopLoss,
                        maxBets = maxBets,
                        betsDone = betsDone,
                    )
                    if (stopReason != null) {
                        stopAllRunners(stopReason, emitStopAlert = true)
                        break
                    }

                    val delayMs = AutomationRuleEvaluator.computeDelayMs(_uiState.value.botSpeedConfig, cfg.betDelayMs)
                    delay(delayMs)
                }
            } catch (_: CancellationException) {
                // Clean cancellation
            } finally {
                _uiState.update { it.copy(auto = it.auto.copy(isRunning = false)) }
                if (!settings.value.alwaysKeepAliveBackground) {
                    DiceBotForegroundService.stop(getApplication())
                }
            }
        }
    }

    // --- Bot Tab Updates ---

    fun updateBotState(transform: (BotControlState) -> BotControlState) {
        _uiState.update { it.copy(bot = transform(it.bot)) }
    }

    fun applyBotBalancePercent(percentText: String) {
        val pct = percentText.toDoubleOrNull()?.coerceIn(0.0, 100.0)
        val balance = settings.value.balance
        _uiState.update { state ->
            val updatedAmount = if (pct != null && balance > 0.0) {
                Formatters.crypto8((balance * pct / 100.0).coerceAtLeast(0.0))
            } else {
                state.bot.baseBetText
            }
            state.copy(bot = state.bot.copy(betPercentText = percentText, baseBetText = updatedAmount))
        }
    }

    fun toggleBotRunner() {
        if (_uiState.value.bot.isRunning) {
            stopAllRunners("Bot stopped")
            return
        }
        stopAllRunners(null)
        val bot = _uiState.value.bot
        val baseBet = bot.baseBetText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        if (baseBet <= 0.0 || baseBet > settings.value.balance) {
            postStatus("Check Bot base bet and balance")
            return
        }
        checkPreBetSafetyGuard(baseBet)?.let { reason ->
            postStatus(reason)
            return
        }

        appendBotLog("Started [${bot.activeStrategyName}] Base=${Formatters.crypto8(baseBet)}")
        _uiState.update { it.copy(bot = it.bot.copy(isRunning = true, currentBetAmount = baseBet)) }
        syncForegroundServiceForActiveRun(force = true)

        activeRunnerJob = viewModelScope.launch {
            var currentBet = baseBet
            var runProfit = 0.0
            var lossCounterForFlip = 0
            var progressionLosses = 0
            val baseChance = bot.winChance
            val onWinInc = bot.onWinIncreaseText.toDoubleOrNull() ?: 0.0
            val onLossInc = bot.onLossIncreaseText.toDoubleOrNull() ?: 100.0
            val switchStreak = bot.switchOnLossStreakText.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val stopProfit = bot.stopOnProfitText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val stopLoss = bot.stopOnLossText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val conditionRuntime = ConditionExecutionRuntime(
                baseBet = baseBet,
                baseWinChance = bot.winChance,
                currentBet = baseBet,
                currentWinChance = bot.winChance,
                isRollOver = bot.isRollOver,
                balance = settings.value.balance,
            )

            try {
                while (isActive) {
                    val cfg = settings.value
                    val liveBot = _uiState.value.bot
                    val recovery = _uiState.value.advancedRecovery
                    if (!liveBot.isRunning) break

                    // Pre-Bet Preroll Mode: bet tiny unit until N consecutive losses before scaling
                    val betToPlace = if (recovery.prerollEnabled && progressionLosses < recovery.prerollLossesBeforeScale) {
                        (baseBet * 0.05).coerceAtLeast(0.00000001)
                    } else {
                        currentBet
                    }.let { b ->
                        if (cfg.maxBetLimit > 0.0 && b > cfg.maxBetLimit) cfg.maxBetLimit else b
                    }

                    // Chance Shifting / Adaptive Payout
                    val activeChance = if (recovery.chanceShiftingEnabled && progressionLosses >= recovery.shiftAfterLosses) {
                        recovery.shiftedChance
                    } else {
                        liveBot.winChance
                    }

                    if (betToPlace > cfg.balance) {
                        appendBotLog("Stopped: balance below next bet")
                        stopAllRunners("Bot stopped: insufficient balance", emitStopAlert = true)
                        break
                    }

                    val outcome = executeSingleBet(BetMode.BOT, betToPlace, activeChance, liveBot.isRollOver, retryOnTransientNetworkError = true) ?: break
                    runProfit += outcome.profit

                    if (liveBot.activeConditionBlocks.isNotEmpty()) {
                        conditionRuntime.currentBet = currentBet
                        conditionRuntime.currentWinChance = liveBot.winChance
                        conditionRuntime.isRollOver = liveBot.isRollOver
                        val condLogs = StrategyConditionEngine.evaluateTopDown(
                            blocks = liveBot.activeConditionBlocks,
                            runtime = conditionRuntime,
                            lastBetWasWin = outcome.isWin,
                            betProfit = outcome.profit,
                            balanceAfter = outcome.balanceAfter,
                        )
                        condLogs.forEach { appendBotLog(it) }
                        currentBet = conditionRuntime.currentBet.coerceAtLeast(0.00000001)
                        _uiState.update {
                            it.copy(
                                bot = it.bot.copy(
                                    currentBetAmount = currentBet,
                                    winChance = conditionRuntime.currentWinChance,
                                    isRollOver = conditionRuntime.isRollOver,
                                ),
                            )
                        }
                        if (conditionRuntime.shouldStop) {
                            stopAllRunners(conditionRuntime.stopReason ?: "Stopped by strategy condition", emitStopAlert = true)
                            break
                        }
                    } else {
                        if (outcome.isWin) {
                            lossCounterForFlip = 0
                            progressionLosses = 0
                            currentBet = if (liveBot.onWinReset) baseBet else currentBet * (1.0 + onWinInc / 100.0)
                            if (recovery.chanceShiftingEnabled && liveBot.winChance != baseChance) {
                                _uiState.update { s -> s.copy(bot = s.bot.copy(winChance = baseChance)) }
                            }
                        } else {
                            lossCounterForFlip++
                            progressionLosses++
                            currentBet = when {
                                liveBot.onLossReset -> baseBet
                                recovery.insuranceCapEnabled && progressionLosses >= recovery.maxProgressionLosses -> {
                                    appendBotLog("Insurance cap reached (${recovery.maxProgressionLosses}L)")
                                    if (recovery.insuranceResetToBase) baseBet else currentBet
                                }
                                else -> currentBet * (1.0 + onLossInc / 100.0)
                            }
                            if (switchStreak > 0 && lossCounterForFlip >= switchStreak) {
                                lossCounterForFlip = 0
                                _uiState.update { s -> s.copy(bot = s.bot.copy(isRollOver = !s.bot.isRollOver)) }
                                appendBotLog("Flipped Over/Under after $switchStreak losses")
                            }
                            if (recovery.pauseOnStreakEnabled && recovery.pauseAfterLosses > 0 && progressionLosses % recovery.pauseAfterLosses == 0) {
                                appendBotLog("Micro-break: pausing ${recovery.pauseDurationSeconds}s after ${progressionLosses}L")
                                delay(recovery.pauseDurationSeconds.coerceIn(1, 60) * 1000L)
                            }
                        }
                        currentBet = currentBet.coerceAtLeast(0.00000001)
                        _uiState.update { it.copy(bot = it.bot.copy(currentBetAmount = currentBet)) }
                    }

                    val stats = _uiState.value.statsFor(BetMode.BOT)
                    if (recovery.wagerRaceEnabled && recovery.wagerRaceTarget > 0.0 && stats.wagered >= recovery.wagerRaceTarget) {
                        appendBotLog("Wager Race target reached (${Formatters.crypto8(stats.wagered)})")
                        stopAllRunners("Wager Race milestone reached!", emitStopAlert = true)
                        break
                    }

                    val stopReason = checkPostRunStops(
                        cfg = cfg,
                        stats = stats,
                        runProfit = runProfit,
                        stopProfit = stopProfit,
                        targetProfit = liveBot.targetProfitText.toDoubleOrNull() ?: 0.0,
                        stopLoss = stopLoss,
                        maxBets = 0,
                        betsDone = stats.totalBets,
                    )
                    if (stopReason != null) {
                        appendBotLog(stopReason)
                        stopAllRunners(stopReason, emitStopAlert = true)
                        break
                    }

                    val botSpeed = _uiState.value.botSpeedConfig
                    val delayMs = if (botSpeed.enabled) {
                        AutomationRuleEvaluator.computeDelayMs(botSpeed, cfg.betDelayMs)
                    } else {
                        (1000.0 / liveBot.betsPerSecond.coerceIn(1f, 20f)).toLong().coerceAtLeast(45L)
                    }
                    delay(delayMs)
                }
            } catch (_: CancellationException) {
                // Clean cancellation
            } finally {
                _uiState.update { it.copy(bot = it.bot.copy(isRunning = false)) }
                if (!settings.value.alwaysKeepAliveBackground) {
                    DiceBotForegroundService.stop(getApplication())
                }
            }
        }
    }

    private fun appendBotLog(message: String) {
        _uiState.update { state -> state.copy(bot = state.bot.copy(logs = (state.bot.logs + message).takeLast(30))) }
    }

    // --- Script Tab Updates ---

    fun updateScriptCode(code: String) {
        _uiState.update { it.copy(script = it.script.copy(code = code)) }
    }

    fun updateScriptName(name: String) {
        _uiState.update { it.copy(script = it.script.copy(scriptName = name)) }
    }

    fun loadSavedScript(script: SavedScriptEntity) {
        stopAllRunners(null)
        _uiState.update {
            it.copy(script = it.script.copy(scriptName = script.name, code = script.code, logs = listOf("Loaded script: ${script.name}")))
        }
    }

    fun saveCurrentScript() {
        val current = _uiState.value.script
        val name = current.scriptName.trim().ifEmpty { "Custom Script" }
        viewModelScope.launch(Dispatchers.IO) {
            scriptDao.insert(SavedScriptEntity(name = name, code = current.code))
        }
        postStatus("Script '$name' saved")
    }

    fun toggleScriptGraph() {
        _uiState.update { it.copy(script = it.script.copy(showGraph = !it.script.showGraph)) }
    }

    fun toggleBotGraph() {
        _uiState.update { it.copy(bot = it.bot.copy(showGraph = !it.bot.showGraph)) }
    }

    fun toggleScriptRunner() {
        if (_uiState.value.script.isRunning) {
            stopAllRunners("Script stopped")
            return
        }
        stopAllRunners(null)
        val code = _uiState.value.script.code
        val execState = ScriptExecutionState(balance = settings.value.balance)
        try {
            DiceScriptEngine.initialize(code, execState)
        } catch (e: Exception) {
            postStatus("Script syntax error: ${e.message ?: "invalid expression"}")
            return
        }
        checkPreBetSafetyGuard(execState.nextbet)?.let { reason ->
            postStatus(reason)
            return
        }

        _uiState.update {
            it.copy(
                script = it.script.copy(
                    isRunning = true,
                    currentBet = execState.nextbet,
                    currentChance = execState.chance,
                    logs = listOf("Running '${it.script.scriptName}' (basebet=${Formatters.crypto8(execState.basebet)}, chance=${execState.chance}%)"),
                ),
            )
        }
        syncForegroundServiceForActiveRun(force = true)

        activeRunnerJob = viewModelScope.launch {
            try {
                while (isActive && !execState.shouldStop) {
                    val cfg = settings.value
                    if (!_uiState.value.script.isRunning) break

                    var nextBet = execState.nextbet
                    if (cfg.maxBetLimit > 0.0 && nextBet > cfg.maxBetLimit) nextBet = cfg.maxBetLimit
                    if (nextBet <= 0.0 || nextBet > cfg.balance) {
                        appendScriptLog("Stopped: insufficient balance")
                        stopAllRunners("Script stopped: insufficient balance", emitStopAlert = true)
                        break
                    }

                    val outcome = executeSingleBet(BetMode.SCRIPT, nextBet, execState.chance, execState.bethigh, retryOnTransientNetworkError = true) ?: break
                    execState.previousbet = nextBet
                    execState.win = outcome.isWin
                    execState.lastroll = outcome.rolledNumber
                    execState.currentprofit = outcome.profit
                    execState.profit += outcome.profit
                    execState.balance = outcome.balanceAfter
                    execState.bets++
                    if (outcome.isWin) {
                        execState.wins++
                        execState.currentstreak = if (execState.currentstreak > 0) execState.currentstreak + 1 else 1
                    } else {
                        execState.losses++
                        execState.currentstreak = if (execState.currentstreak < 0) execState.currentstreak - 1 else -1
                    }

                    val prevLogCount = execState.logs.size
                    DiceScriptEngine.stepDoBet(code, execState)
                    if (execState.shouldResetSeed) rotateSeedPair(silent = true)
                    if (execState.logs.size > prevLogCount) {
                        execState.logs.subList(prevLogCount, execState.logs.size).forEach { appendScriptLog(it) }
                    }

                    _uiState.update {
                        it.copy(script = it.script.copy(currentBet = execState.nextbet, currentChance = execState.chance))
                    }

                    val stats = _uiState.value.statsFor(BetMode.SCRIPT)
                    val stopReason = checkPostRunStops(
                        cfg = cfg,
                        stats = stats,
                        runProfit = execState.profit,
                        stopProfit = execState.targetprofit,
                        targetProfit = execState.targetprofit,
                        stopLoss = execState.stoploss,
                        maxBets = 0,
                        betsDone = execState.bets,
                    )
                    if (stopReason != null) {
                        appendScriptLog(stopReason)
                        stopAllRunners(stopReason, emitStopAlert = true)
                        break
                    }

                    val delayMs = AutomationRuleEvaluator.computeDelayMs(_uiState.value.botSpeedConfig, cfg.betDelayMs)
                    delay(delayMs)
                }
            } catch (_: CancellationException) {
                // Clean stop
            } catch (e: Exception) {
                appendScriptLog("Script stopped: ${e.message ?: "runtime guard"}")
            } finally {
                _uiState.update { it.copy(script = it.script.copy(isRunning = false)) }
                if (!settings.value.alwaysKeepAliveBackground) {
                    DiceBotForegroundService.stop(getApplication())
                }
            }
        }
    }

    private fun appendScriptLog(message: String) {
        _uiState.update { state -> state.copy(script = state.script.copy(logs = (state.script.logs + message).takeLast(30))) }
    }

    // --- Strategy & Verify & History ---

    fun applyStrategyToAuto(strategy: StrategyEntity) {
        val balance = settings.value.balance
        val baseBet = if (balance > 0.0) (balance * strategy.baseBetPercent / 100.0).coerceAtLeast(0.00000001) else 0.01
        val blocks = StrategyConditionEngine.deserialize(strategy.conditionsJson)
        stopAllRunners(null)
        applyStrategyExtras(strategy)
        _uiState.update { state ->
            state.copy(
                selectedTab = DiceTab.AUTO,
                auto = state.auto.copy(
                    winChance = strategy.winChance,
                    isRollOver = strategy.isRollOver,
                    betPercentText = strategy.baseBetPercent.toString(),
                    betAmountText = Formatters.crypto8(baseBet),
                    numberOfBetsText = strategy.targetBetsCount.coerceAtLeast(0).toString(),
                    advancedEnabled = true,
                    onWinReset = strategy.onWinReset,
                    onWinIncreaseText = strategy.onWinIncreasePercent.toString(),
                    onLossReset = strategy.onLossReset,
                    onLossIncreaseText = strategy.onLossIncreasePercent.toString(),
                    stopOnProfitText = Formatters.crypto8(strategy.stopOnProfit),
                    stopOnLossText = Formatters.crypto8(strategy.stopOnLoss),
                    targetProfitText = Formatters.crypto8(strategy.stopOnProfit),
                    activeStrategyName = strategy.name,
                    activeConditionBlocks = blocks,
                ),
            )
        }
        val condNote = if (blocks.isNotEmpty()) " (${blocks.size} condition blocks)" else ""
        postStatus("Applied '${strategy.name}'$condNote to Auto")
    }

    fun applyStrategyToBot(strategy: StrategyEntity) {
        val balance = settings.value.balance
        val baseBet = if (balance > 0.0) (balance * strategy.baseBetPercent / 100.0).coerceAtLeast(0.00000001) else 0.01
        val blocks = StrategyConditionEngine.deserialize(strategy.conditionsJson)
        stopAllRunners(null)
        applyStrategyExtras(strategy)
        _uiState.update { state ->
            state.copy(
                selectedTab = DiceTab.BOT,
                bot = state.bot.copy(
                    activeStrategyName = strategy.name,
                    winChance = strategy.winChance,
                    isRollOver = strategy.isRollOver,
                    betPercentText = strategy.baseBetPercent.toString(),
                    baseBetText = Formatters.crypto8(baseBet),
                    onWinReset = strategy.onWinReset,
                    onWinIncreaseText = strategy.onWinIncreasePercent.toString(),
                    onLossReset = strategy.onLossReset,
                    onLossIncreaseText = strategy.onLossIncreasePercent.toString(),
                    switchOnLossStreakText = strategy.switchOnLossStreak.toString(),
                    stopOnProfitText = Formatters.crypto8(strategy.stopOnProfit),
                    stopOnLossText = Formatters.crypto8(strategy.stopOnLoss),
                    targetProfitText = Formatters.crypto8(strategy.stopOnProfit),
                    betsPerSecond = strategy.betsPerSecond.coerceIn(1f, 20f),
                    activeConditionBlocks = blocks,
                ),
            )
        }
        val condNote = if (blocks.isNotEmpty()) " (${blocks.size} condition blocks)" else ""
        postStatus("Applied '${strategy.name}'$condNote to Bot")
    }

    private fun applyStrategyExtras(strategy: StrategyEntity) {
        val sys = BettingSystemType.fromName(strategy.bettingSystem)
        viewModelScope.launch {
            settingsStore.setActiveBettingSystem(sys)
            if (strategy.maxBetCap > 0.0 || strategy.maxConsecutiveLossesStop > 0) {
                val cur = settings.value
                settingsStore.updateSafetySettings(
                    maxBetLimit = if (strategy.maxBetCap > 0.0) strategy.maxBetCap else cur.maxBetLimit,
                    globalStopLoss = cur.globalStopLoss,
                    maxLossStreakStop = if (strategy.maxConsecutiveLossesStop > 0) strategy.maxConsecutiveLossesStop else cur.maxLossStreakStop,
                    confirmHighBets = cur.confirmHighBets,
                    betDelayMs = cur.betDelayMs,
                    manualBetDelaySec = cur.manualBetDelaySec,
                )
            }
        }
        if (strategy.resetSeedEveryBets > 0) {
            _uiState.update {
                it.copy(
                    resetSeedRules = it.resetSeedRules.copy(
                        afterBetsEnabled = true,
                        afterBetsCount = strategy.resetSeedEveryBets,
                    ),
                )
            }
        }
    }

    fun saveStrategy(strategy: StrategyEntity) {
        viewModelScope.launch(Dispatchers.IO) { strategyDao.insert(strategy) }
        postStatus("Strategy '${strategy.name}' saved")
    }

    fun deleteStrategy(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { strategyDao.deleteById(id) }
        postStatus("Strategy deleted")
    }

    fun importSharedStrategy(strategy: StrategyEntity) {
        val clean = strategy.copy(id = 0, isCustom = true)
        viewModelScope.launch(Dispatchers.IO) { strategyDao.insert(clean) }
        postStatus("Imported strategy '${clean.name}'")
    }

    fun postStrategyToDiscord(strategy: StrategyEntity) {
        val cfg = settings.value
        val msg = com.example.engine.StrategyShareCodec.buildDiscordMessage(
            strategy = strategy,
            houseEdgePercent = cfg.houseEdgePercent,
            coinSymbol = cfg.selectedCoin.symbol,
        )
        viewModelScope.launch {
            val result = siteApiRepository.postToDiscordWebhook(cfg.webhookUrl, msg)
            postStatus(result.getOrElse { it.message ?: "Discord post failed" })
        }
    }

    fun postStrategyToTelegram(strategy: StrategyEntity) {
        val cfg = settings.value
        val msg = com.example.engine.StrategyShareCodec.buildTelegramMessage(
            strategy = strategy,
            houseEdgePercent = cfg.houseEdgePercent,
            coinSymbol = cfg.selectedCoin.symbol,
        )
        viewModelScope.launch {
            val result = siteApiRepository.postToTelegramBot(
                telegramBotToken = cfg.telegramBotToken,
                telegramChatId = cfg.telegramChatId,
                message = msg,
            )
            postStatus(result.getOrElse { it.message ?: "Telegram post failed" })
        }
    }

    fun updateVerifyInputs(serverSeed: String, clientSeed: String, nonceText: String) {
        _uiState.update { it.copy(verify = it.verify.copy(serverSeed = serverSeed, clientSeed = clientSeed, nonceText = nonceText)) }
    }

    fun runVerification() {
        val input = _uiState.value.verify
        if (input.serverSeed.isBlank() || input.clientSeed.isBlank()) {
            postStatus("Enter both Server Seed and Client Seed")
            return
        }
        val nonce = input.nonceText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val result = ProvablyFairEngine.computeRoll(input.serverSeed.trim(), input.clientSeed.trim(), nonce)
        _uiState.update { it.copy(verify = it.verify.copy(result = result)) }
    }

    fun openHistoryBetInVerifier(record: BetRecordEntity) {
        val seed = _uiState.value.seedState
        val resolved = when (record.serverSeedHash) {
            seed.previousServerSeedHash -> seed.previousServerSeed ?: ""
            seed.serverSeedHash -> seed.serverSeed
            else -> ""
        }
        val result = if (resolved.isNotEmpty()) ProvablyFairEngine.computeRoll(resolved, record.clientSeed, record.nonce) else null
        _uiState.update {
            it.copy(
                selectedTab = DiceTab.VERIFY,
                verify = VerifyInputState(resolved, record.clientSeed, record.nonce.toString(), result),
            )
        }
    }

    fun resetModeStats(mode: BetMode) {
        _uiState.update { state ->
            val updated = state.modeStats.toMutableMap()
            updated[mode] = ModeStats()
            state.copy(modeStats = updated)
        }
        postStatus("${mode.label} stats reset")
    }

    fun clearAllHistory() {
        viewModelScope.launch(Dispatchers.IO) { betHistoryDao.clearAll() }
        postStatus("Bet history cleared")
    }

    fun stopAllRunners(reason: String? = null, emitStopAlert: Boolean = false) {
        activeRunnerJob?.cancel()
        activeRunnerJob = null
        if (!settings.value.alwaysKeepAliveBackground) {
            DiceBotForegroundService.stop(getApplication())
        }
        eventCounter++
        _uiState.update { state ->
            state.copy(
                auto = state.auto.copy(isRunning = false),
                bot = state.bot.copy(isRunning = false),
                script = state.script.copy(isRunning = false),
                lastStopAlertEventId = if (emitStopAlert) eventCounter else state.lastStopAlertEventId,
            )
        }
        pushFloatingHudSnapshot()
        if (reason != null) {
            postStatus(reason)
            if (emitStopAlert && settings.value.alertsWebhookEnabled) {
                val cfg = settings.value
                viewModelScope.launch {
                    siteApiRepository.sendStopAlert(cfg.webhookUrl, cfg.telegramBotToken, cfg.telegramChatId, reason)
                }
            }
        }
    }

    // --- Safety & Core Bet Execution ---

    private fun triggerCooldown(hours: Int, minutes: Int, reason: String) {
        val totalMinutes = (hours.coerceIn(0, 72) * 60L + minutes.coerceIn(0, 59)).coerceAtLeast(1L)
        val durationMs = totalMinutes * 60_000L
        val label = when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes.coerceAtLeast(1)}m"
        }
        val until = System.currentTimeMillis() + durationMs
        stopAllRunners(null, emitStopAlert = true)
        viewModelScope.launch { settingsStore.activateCooldown(until, reason) }
        val block = PlayBlockStatus(
            isBlocked = true,
            title = "Cooldown Period Active",
            reason = reason,
            remainingText = SafetyGuardEngine.formatDurationRemaining(durationMs),
        )
        _uiState.update { state ->
            val next = state.copy(playBlockStatus = block, statusMessage = "$reason ($label cooldown)")
            next.copy(miniAiAdvice = computeMiniAiAdvice(settings.value, next))
        }
    }

    private fun triggerUntilMidnightLock(reason: String) {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val until = cal.timeInMillis
        val durationMs = (until - System.currentTimeMillis()).coerceAtLeast(60_000L)
        stopAllRunners(null, emitStopAlert = true)
        viewModelScope.launch { settingsStore.activateCooldown(until, reason) }
        val block = PlayBlockStatus(
            isBlocked = true,
            title = "Win-Goal Vault Lock Active",
            reason = reason,
            remainingText = SafetyGuardEngine.formatDurationRemaining(durationMs),
        )
        _uiState.update { it.copy(playBlockStatus = block, statusMessage = reason) }
    }

    private fun checkPreBetSafetyGuard(betAmount: Double): String? {
        val cfg = settings.value
        val block = evaluateBlockFor(cfg)
        if (block.isBlocked) {
            _uiState.update { it.copy(playBlockStatus = block) }
            return "${block.title}: ${block.reason}"
        }
        if (cfg.playWithTenPercentBalance) {
            val maxSingleBet = cfg.balance * 0.10
            if (betAmount > maxSingleBet + 1e-9) {
                return "10% Balance Rule: Max bet is ${Formatters.crypto8(maxSingleBet)} ${cfg.selectedCoin.symbol}"
            }
            if (cfg.referenceBalance > 0.0 && cfg.balance <= cfg.referenceBalance * 0.90) {
                return "10% Balance Rule: 10% play budget reached (90% protected)"
            }
        }
        if (cfg.bankrollFloor > 0.0 && (cfg.balance - betAmount) < cfg.bankrollFloor) {
            return "Bankroll Floor Guard: Cannot drop below ${Formatters.crypto8(cfg.bankrollFloor)} ${cfg.selectedCoin.symbol}"
        }
        if (cfg.dailyMaxLoss > 0.0 && -cfg.dailyNetProfit >= cfg.dailyMaxLoss) {
            return "Daily Max Loss budget reached (${Formatters.crypto8(cfg.dailyMaxLoss)})"
        }
        if (cfg.weeklyMaxLoss > 0.0 && -cfg.weeklyNetProfit >= cfg.weeklyMaxLoss) {
            return "Weekly Max Loss budget reached (${Formatters.crypto8(cfg.weeklyMaxLoss)})"
        }
        return null
    }

    private fun checkPostRunStops(
        cfg: AppSettings,
        stats: ModeStats,
        runProfit: Double,
        stopProfit: Double,
        targetProfit: Double,
        stopLoss: Double,
        maxBets: Int,
        betsDone: Int,
    ): String? {
        if (maxBets > 0 && betsDone >= maxBets) return "Run completed ($betsDone bets)"
        if (stopProfit > 0.0 && runProfit >= stopProfit) return "Stop on Profit reached (+${Formatters.crypto8(runProfit)})"
        if (targetProfit > 0.0 && stats.profit >= targetProfit) return "Target Profit reached"
        if (stopLoss > 0.0 && -runProfit >= stopLoss) return "Stop on Loss triggered"
        if (cfg.globalStopLoss > 0.0 && -runProfit >= cfg.globalStopLoss) return "Global Stop Loss triggered"
        if (cfg.maxLossStreakStop > 0 && stats.greyStreak >= cfg.maxLossStreakStop) {
            return "Max Loss Streak (${cfg.maxLossStreakStop}) triggered"
        }
        if (AutomationRuleEvaluator.isTrailingStopTriggered(cfg.trailingStopEnabled, cfg.trailingStopPullbackPercent, stats.peakProfit, stats.profit)) {
            return "Trailing Stop-Profit Lock-In (${cfg.trailingStopPullbackPercent}% pullback from peak)"
        }
        return null
    }

    private suspend fun executeSingleBet(
        mode: BetMode,
        betAmount: Double,
        winChance: Double,
        isRollOver: Boolean,
        retryOnTransientNetworkError: Boolean = false,
    ): BetRecordEntity? {
        val currentSettings = settings.value
        checkPreBetSafetyGuard(betAmount)?.let { reason ->
            postStatus(reason)
            return null
        }

        val currentBalance = currentSettings.balance
        if (betAmount <= 0.0 || betAmount > currentBalance) return null

        val safeChance = winChance.coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE)
        val fallbackMultiplier = ProvablyFairEngine.multiplierFromChance(safeChance, currentSettings.houseEdgePercent)
        val target = ProvablyFairEngine.targetFromChance(safeChance, isRollOver)

        val seedState = _uiState.value.seedState
        val conn = _uiState.value.siteConnection
        val liveAttached = isLiveStakeAttached(currentSettings, conn)

        val rolled: Double
        val isWin: Boolean
        val profit: Double
        val effectiveMultiplier: Double
        val nextNonce: Long
        val newBalance: Double
        var updatedSiteBalances: Map<SupportedCoin, Double>? = null

        if (liveAttached) {
            var liveRes = siteApiRepository.placeStakeDiceBet(
                platform = currentSettings.sitePlatform,
                rawDomain = currentSettings.siteDomain,
                accessToken = currentSettings.siteAccessToken,
                amount = betAmount,
                coin = currentSettings.selectedCoin,
                target = target,
                isRollOver = isRollOver,
            )
            if (!liveRes.success && retryOnTransientNetworkError) {
                delay(1500L)
                liveRes = siteApiRepository.placeStakeDiceBet(
                    platform = currentSettings.sitePlatform,
                    rawDomain = currentSettings.siteDomain,
                    accessToken = currentSettings.siteAccessToken,
                    amount = betAmount,
                    coin = currentSettings.selectedCoin,
                    target = target,
                    isRollOver = isRollOver,
                )
            }
            if (!liveRes.success) {
                postStatus(liveRes.errorMessage ?: "Site bet failed")
                return null
            }
            lastLiveBetSyncMs = System.currentTimeMillis()
            rolled = liveRes.rolledNumber
            isWin = liveRes.isWin
            profit = liveRes.profit
            effectiveMultiplier = if (liveRes.payoutMultiplier > 0.0) liveRes.payoutMultiplier else fallbackMultiplier
            nextNonce = liveRes.nonce ?: (seedState.nonce + 1L)
            updatedSiteBalances = liveRes.updatedBalances.takeIf { it.isNotEmpty() }
            newBalance = liveRes.updatedBalances[currentSettings.selectedCoin]
                ?: (currentBalance + profit).coerceAtLeast(0.0)
        } else {
            nextNonce = seedState.nonce + 1L
            val verification = ProvablyFairEngine.computeRoll(seedState.serverSeed, seedState.clientSeed, nextNonce)
            rolled = verification.roll
            isWin = ProvablyFairEngine.isWinningRoll(rolled, target, isRollOver)
            effectiveMultiplier = fallbackMultiplier
            profit = if (isWin) ProvablyFairEngine.profitOnWin(betAmount, effectiveMultiplier) else -betAmount
            newBalance = (currentBalance + profit).coerceAtLeast(0.0)
        }

        settingsStore.setBalance(newBalance)
        settingsStore.recordNetDelta(profit)

        val record = BetRecordEntity(
            mode = mode.name,
            coinSymbol = currentSettings.selectedCoin.symbol,
            betAmount = betAmount,
            multiplier = effectiveMultiplier,
            winChance = safeChance,
            target = target,
            isRollOver = isRollOver,
            rolledNumber = rolled,
            isWin = isWin,
            profit = profit,
            balanceAfter = newBalance,
            serverSeedHash = seedState.serverSeedHash,
            clientSeed = seedState.clientSeed,
            nonce = nextNonce,
        )

        viewModelScope.launch(Dispatchers.IO) {
            try {
                betHistoryDao.insertBet(record)
            } catch (_: Exception) {
                // Never crash on DB write
            }
        }

        rollSequenceCounter++
        val outcomePill = RollOutcome(id = rollSequenceCounter, value = rolled, isWin = isWin)
        var computedNewModeProfit = 0.0
        var computedGreenStreak = 0
        var computedGreyStreak = 0

        _uiState.update { state ->
            val currentStats = state.statsFor(mode)
            val newGreenStreak = if (isWin) currentStats.greenStreak + 1 else 0
            val newGreyStreak = if (!isWin) currentStats.greyStreak + 1 else 0
            val newProfit = currentStats.profit + profit
            val newPeak = max(currentStats.peakProfit, newProfit)
            computedNewModeProfit = newProfit
            computedGreenStreak = newGreenStreak
            computedGreyStreak = newGreyStreak

            val updatedStats = currentStats.copy(
                profit = newProfit,
                peakProfit = newPeak,
                wagered = currentStats.wagered + betAmount,
                wins = currentStats.wins + if (isWin) 1 else 0,
                losses = currentStats.losses + if (!isWin) 1 else 0,
                greenStreak = newGreenStreak,
                maxGreenStreak = max(currentStats.maxGreenStreak, newGreenStreak),
                greyStreak = newGreyStreak,
                maxGreyStreak = max(currentStats.maxGreyStreak, newGreyStreak),
                lastRoll = rolled,
                lastRollWin = isWin,
                last20Rolls = (listOf(outcomePill) + currentStats.last20Rolls).take(100),
                profitHistory = appendProfitPoint(currentStats.profitHistory, newProfit),
            )

            val newMap = state.modeStats.toMutableMap()
            newMap[mode] = updatedStats
            eventCounter++

            val updatedConn = if (liveAttached) {
                val mergedBalances = state.siteConnection.balances.toMutableMap().apply {
                    updatedSiteBalances?.let { putAll(it) }
                    put(currentSettings.selectedCoin, newBalance)
                }
                state.siteConnection.copy(
                    balances = mergedBalances,
                    activeNonce = nextNonce,
                )
            } else {
                state.siteConnection
            }

            val updatedBigMult = BigMultiplierTracker.recordRoll(
                current = state.bigMultiplierState,
                rolledNumber = rolled,
                houseEdgePercent = currentSettings.houseEdgePercent,
            )

            val updatedState = state.copy(
                seedState = state.seedState.copy(nonce = nextNonce),
                siteConnection = updatedConn,
                modeStats = newMap,
                bigMultiplierState = updatedBigMult,
                lastAutoSyncEpochMs = if (liveAttached) System.currentTimeMillis() else state.lastAutoSyncEpochMs,
                lastWinEventId = if (isWin) eventCounter else state.lastWinEventId,
            )
            updatedState.copy(
                miniAiAdvice = computeMiniAiAdvice(currentSettings.copy(balance = newBalance), updatedState),
            )
        }
        pushFloatingHudSnapshot(currentSettings.copy(balance = newBalance))

        // Evaluate Screenshot 1 Reset Seed (7 rules) & Zig Zag / High Low (5 rules)
        val eval = AutomationRuleEvaluator.evaluateAfterBet(
            isWin = isWin,
            betProfit = profit,
            currentWinStreak = computedGreenStreak,
            currentLossStreak = computedGreyStreak,
            counters = ruleCounters,
            resetRules = _uiState.value.resetSeedRules,
            zigZagRules = _uiState.value.zigZagRules,
        )
        ruleCounters = eval.updatedCounters
        if (eval.shouldResetSeed) {
            rotateSeedPair(silent = true)
            if (mode == BetMode.BOT) appendBotLog(eval.resetReason ?: "Seed rotated")
        }
        if (eval.shouldFlipHighLow) {
            when (mode) {
                BetMode.MANUAL -> flipManualRollOver()
                BetMode.AUTO -> updateAutoState { it.copy(isRollOver = !it.isRollOver) }
                BetMode.BOT -> {
                    updateBotState { it.copy(isRollOver = !it.isRollOver) }
                    appendBotLog(eval.flipReason ?: "ZigZag flipped")
                }
                BetMode.SCRIPT -> Unit
            }
        }

        // Tilt warning check
        if (currentSettings.tiltWarnLosses > 0 && computedGreyStreak == currentSettings.tiltWarnLosses) {
            postStatus("Tilt Warning: $computedGreyStreak losses in a row — consider a short break")
        }

        // Auto-Vault excess profit check
        if (currentSettings.autoVaultEnabled && currentSettings.autoVaultTriggerProfit > 0.0 && computedNewModeProfit >= currentSettings.autoVaultTriggerProfit) {
            val excess = computedNewModeProfit * (currentSettings.autoVaultPercent / 100.0)
            if (excess > 0.0 && excess <= newBalance) {
                if (liveAttached) {
                    viewModelScope.launch {
                        siteApiRepository.depositToSiteVault(
                            platform = currentSettings.sitePlatform,
                            rawDomain = currentSettings.siteDomain,
                            accessToken = currentSettings.siteAccessToken,
                            coin = currentSettings.selectedCoin,
                            amount = excess,
                        ).onSuccess { syncLiveSiteBalance(silent = true) }
                    }
                } else {
                    viewModelScope.launch { settingsStore.transferToVault(excess) }
                }
            }
        }

        // Post-bet Cooldown & Win-Goal Triggers
        val uiNow = _uiState.value
        val activeTargetProfit = when (mode) {
            BetMode.MANUAL -> uiNow.manual.targetProfit
            BetMode.AUTO -> uiNow.auto.targetProfit
            BetMode.BOT -> uiNow.bot.targetProfitText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            BetMode.SCRIPT -> 0.0
        }

        val updatedDailyNet = currentSettings.dailyNetProfit + profit
        if (currentSettings.winGoalLockEnabled && currentSettings.dailyWinGoalTarget > 0.0 && updatedDailyNet >= currentSettings.dailyWinGoalTarget) {
            triggerUntilMidnightLock("Daily Win-Goal hit (+${Formatters.crypto8(updatedDailyNet)} ${currentSettings.selectedCoin.symbol}) — locked until midnight")
        } else if (currentSettings.targetCooldownEnabled && activeTargetProfit > 0.0 && computedNewModeProfit >= activeTargetProfit) {
            triggerCooldown(
                hours = currentSettings.cooldownHours,
                minutes = currentSettings.cooldownMinutes,
                reason = "Target profit achieved (+${Formatters.crypto8(computedNewModeProfit)} ${currentSettings.selectedCoin.symbol})",
            )
        } else if (currentSettings.below80CooldownEnabled) {
            val isBusted = newBalance <= 0.00000001
            val isBelow80 = currentSettings.referenceBalance > 0.0 && newBalance < (currentSettings.referenceBalance * 0.80)
            if (isBusted) {
                triggerCooldown(currentSettings.cooldownHours, currentSettings.cooldownMinutes, "Balance busted — safety cooldown started")
            } else if (isBelow80) {
                val pctRemaining = (newBalance / currentSettings.referenceBalance) * 100.0
                triggerCooldown(
                    currentSettings.cooldownHours,
                    currentSettings.cooldownMinutes,
                    "Balance dropped below 80% (${Formatters.roll2(pctRemaining)}% remaining)",
                )
            }
        }

        // Keep persistent screen-off notification updated (throttled to ~1/sec)
        if (mode != BetMode.MANUAL || currentSettings.alwaysKeepAliveBackground) {
            syncForegroundServiceForActiveRun(force = false)
        }

        return record
    }

    private fun syncForegroundServiceForActiveRun(force: Boolean) {
        val cfg = settings.value
        if (!cfg.backgroundRunEnabled) return
        val ui = _uiState.value
        val activeMode = when {
            ui.auto.isRunning -> BetMode.AUTO
            ui.bot.isRunning -> BetMode.BOT
            ui.script.isRunning -> BetMode.SCRIPT
            cfg.alwaysKeepAliveBackground -> BetMode.MANUAL
            else -> null
        } ?: return

        val now = System.currentTimeMillis()
        if (!force && (now - lastServiceUpdateMs) < 900L) return
        lastServiceUpdateMs = now

        val stats = ui.statsFor(activeMode)
        val coin = cfg.selectedCoin.symbol
        val label = if (ui.auto.isRunning || ui.bot.isRunning || ui.script.isRunning) activeMode.label else "Always-On"
        DiceBotForegroundService.startOrUpdate(
            context = getApplication(),
            modeLabel = label,
            balanceText = "${Formatters.crypto8(cfg.balance)} $coin",
            profitText = Formatters.cryptoSigned8(stats.profit),
            wins = stats.wins,
            losses = stats.losses,
        )
    }

    private fun appendProfitPoint(existing: List<Double>, newValue: Double): List<Double> {
        val next = existing + newValue
        if (next.size <= 240) return next
        val sampled = ArrayList<Double>(125)
        sampled.add(next.first())
        for (i in 1 until next.size - 1 step 2) sampled.add(next[i])
        sampled.add(next.last())
        return sampled
    }

    private fun postStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    override fun onCleared() {
        super.onCleared()
        activeRunnerJob?.cancel()
        DiceBotForegroundService.stop(getApplication())
    }
}
