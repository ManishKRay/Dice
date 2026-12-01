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
import com.example.data.CustomSuggestionEvaluator
import com.example.data.CustomSuggestionRule
import com.example.data.CustomSuggestionRuleCodec
import com.example.data.DefaultPresets
import com.example.data.DiceTab
import com.example.data.ExchangeRateRepository
import com.example.data.FastSettingsCache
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
import com.example.engine.AlertSoundEngine
import com.example.engine.AlertSoundProfile
import com.example.engine.AlertVibrationType
import com.example.engine.AutomationRuleCounters
import com.example.engine.AutomationRuleEvaluator
import com.example.engine.BigMultiplierTracker
import com.example.engine.ConditionExecutionRuntime
import com.example.engine.DiceScriptEngine
import com.example.engine.GoalDayLog
import com.example.engine.GoalPlanCodec
import com.example.engine.GoalPlanState
import com.example.engine.GoalTrackerEngine
import com.example.engine.MultiplierDroughtItem
import com.example.engine.MultiplierGapState
import com.example.engine.MultiplierGapTracker
import com.example.engine.OfflineMiniAiAgent
import com.example.engine.PlayBlockStatus
import com.example.engine.ProvablyFairEngine
import com.example.engine.SafetyGuardEngine
import com.example.engine.ScriptExecutionState
import com.example.engine.StrategyConditionEngine
import com.example.service.BackgroundRunCoordinator
import com.example.service.DiceBotForegroundService
import java.util.Collections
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

    private val database by lazy { AppDatabase.getInstance(application) }
    private val betHistoryDao by lazy { database.betHistoryDao() }
    private val strategyDao by lazy { database.strategyDao() }
    private val scriptDao by lazy { database.scriptDao() }
    private val fastCache = FastSettingsCache(application)
    private val settingsStore = SettingsDataStore(application)
    private val rateRepository by lazy { ExchangeRateRepository() }
    private val siteApiRepository by lazy { SiteApiRepository() }

    private val cachedInitialSettings: AppSettings = try {
        fastCache.loadCachedAppSettings()
    } catch (_: Exception) {
        AppSettings()
    }

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, cachedInitialSettings)

    private val _betHistory = MutableStateFlow<List<BetRecordEntity>>(emptyList())
    val betHistory: StateFlow<List<BetRecordEntity>> = _betHistory.asStateFlow()

    private val _strategies = MutableStateFlow<List<StrategyEntity>>(emptyList())
    val strategies: StateFlow<List<StrategyEntity>> = _strategies.asStateFlow()

    private val _savedScripts = MutableStateFlow<List<SavedScriptEntity>>(emptyList())
    val savedScripts: StateFlow<List<SavedScriptEntity>> = _savedScripts.asStateFlow()

    private val _rates = MutableStateFlow(ExchangeRateRepository.defaultRates())
    val rates: StateFlow<Map<SupportedCoin, CoinRate>> = _rates.asStateFlow()

    private val _uiState = MutableStateFlow(buildInitialUiStateSync())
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
    private var newSessionSeedRotated = false
    @Volatile private var playStateRestored = true
    @Volatile private var isResettingAppSettings = false
    @Volatile private var userChangedTabSinceLaunch = false
    @Volatile private var liveTrackedBalance: Double = cachedInitialSettings.balance
    @Volatile private var liveTrackedCoin: SupportedCoin = cachedInitialSettings.selectedCoin
    @Volatile private var isExecutingBetNow = false
    @Volatile private var isAutoVaulting = false
    private val modeStatsByCoin = mutableMapOf<SupportedCoin, Map<BetMode, ModeStats>>()
    private val triggeredSuggestionRuleIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    init {
        if (!fastCache.isLegacyDemoCleared()) {
            viewModelScope.launch {
                settingsStore.clearLegacyDemoBalanceIfNeeded()
                fastCache.markLegacyDemoCleared()
            }
        }
        observeRoomStreamsAsync()
        restoreAndObservePersistedPlayState()
        seedInitialRoomPresets()
        refreshExchangeRates()
        observeSettingsAndSafety()
        startSafetyGuardTicker()
        startAutoRefreshLoop()
        observeBackgroundStopRequests()
    }

    private fun observeRoomStreamsAsync() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                betHistoryDao.observeRecentBets().collect { _betHistory.value = it }
            } catch (_: Exception) {
                // Safe guard against transient Room initialization error
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                strategyDao.observeStrategies().collect { _strategies.value = it }
            } catch (_: Exception) {
                // Safe guard against transient Room initialization error
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                scriptDao.observeScripts().collect { _savedScripts.value = it }
            } catch (_: Exception) {
                // Safe guard against transient Room initialization error
            }
        }
    }

    private fun buildInitialUiStateSync(): DiceBotUiState {
        return try {
            val loadedSuggestionRules = CustomSuggestionRuleCodec.decode(fastCache.loadCustomSuggestionRulesJson())
                ?: CustomSuggestionRuleCodec.defaultStarterRules
            val loadedTrackedRaw = fastCache.loadTrackedGapMultipliersCsv()
            val loadedTracked = MultiplierGapTracker.parseCustomMultipliersCsv(loadedTrackedRaw)
            val loadedCustomGaps = MultiplierGapTracker.parseCustomMultipliersCsv(fastCache.loadCustomGapMultipliersCsv())
            val loadedGapFactor = fastCache.loadGapAlertFactor()
            val loadedGoalPlan = GoalPlanCodec.decode(fastCache.loadGoalPlanJson()) ?: GoalPlanState()
            val base = DiceBotUiState(
                multiplierGapState = MultiplierGapTracker.createInitial(
                    customMultipliers = loadedCustomGaps,
                    houseEdgePercent = cachedInitialSettings.houseEdgePercent,
                    gapFactor = loadedGapFactor,
                    trackedMultipliers = loadedTracked.takeIf { it.isNotEmpty() },
                ),
                customSuggestionRules = loadedSuggestionRules,
                goalPlan = loadedGoalPlan,
            )
            val rawPlayState = fastCache.loadPersistedPlayStateJson()
            val saved = PersistedPlayStateCodec.decode(rawPlayState) ?: return base
            val restored = PersistedPlayStateCodec.applyToUiState(base, saved)
            val safeTab = if (cachedInitialSettings.isTabHidden(restored.selectedTab)) {
                DiceTab.entries.firstOrNull { !cachedInitialSettings.isTabHidden(it) } ?: DiceTab.MANUAL
            } else {
                restored.selectedTab
            }
            restored.copy(selectedTab = safeTab)
        } catch (_: Exception) {
            DiceBotUiState()
        }
    }

    private fun restoreAndObservePersistedPlayState() {
        viewModelScope.launch {
            // One-time migration from legacy DataStore key only if fast cache has nothing yet
            if (fastCache.loadPersistedPlayStateJson().isNullOrBlank()) {
                val legacyRaw = settingsStore.loadPersistedPlayStateJson()
                val saved = PersistedPlayStateCodec.decode(legacyRaw)
                if (saved != null) {
                    fastCache.savePersistedPlayStateJson(legacyRaw!!)
                    val cfg = settings.value
                    _uiState.update { current ->
                        val restored = PersistedPlayStateCodec.applyToUiState(current, saved)
                        val desiredTab = if (userChangedTabSinceLaunch) current.selectedTab else restored.selectedTab
                        val safeTab = if (cfg.isTabHidden(desiredTab)) {
                            DiceTab.entries.firstOrNull { !cfg.isTabHidden(it) } ?: DiceTab.MANUAL
                        } else {
                            desiredTab
                        }
                        restored.copy(selectedTab = safeTab)
                    }
                }
            }
            playStateRestored = true

            // Save directly to synchronous SharedPreferences fast cache (0ms load on next launch, zero DataStore ping-pong)
            _uiState
                .map { PersistedPlayStateCodec.fromUiState(it) }
                .distinctUntilChanged()
                .drop(1)
                .collectLatest { snapshot ->
                    if (!playStateRestored || isResettingAppSettings) return@collectLatest
                    delay(120L)
                    if (!isResettingAppSettings) {
                        fastCache.savePersistedPlayStateJson(PersistedPlayStateCodec.encode(snapshot))
                    }
                }
        }
    }

    fun flushPersistedPlayState() {
        if (!playStateRestored || isResettingAppSettings) return
        val snapshot = PersistedPlayStateCodec.fromUiState(_uiState.value)
        fastCache.savePersistedPlayStateJson(PersistedPlayStateCodec.encode(snapshot))
    }

    private fun observeBackgroundStopRequests() {
        viewModelScope.launch {
            BackgroundRunCoordinator.stopRequests.collect { reason ->
                stopAllRunners(reason, emitStopAlert = false)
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
                fastCache.saveAppSettingsSnapshot(appSettings)
                if (!isExecutingBetNow) {
                    liveTrackedBalance = appSettings.balance
                }
                if (appSettings.selectedCoin != liveTrackedCoin) {
                    switchLiveStatsCoinIfNeeded(appSettings.selectedCoin)
                }
                val block = evaluateBlockFor(appSettings)
                val parsedMultipliers = BigMultiplierTracker.parseMultiplierList(appSettings.trackedMultipliersCsv)

                _uiState.update { state ->
                    val shouldLockOnStart = !state.lockInitialized &&
                        appSettings.appLockEnabled &&
                        (appSettings.pinHash.isNotEmpty() || appSettings.biometricLockEnabled)

                    // Always read live state.selectedTab inside update to prevent stale tab-snap race conditions
                    // and never kick user out of Verify tab while verifying a bet!
                    val safeTab = if (state.selectedTab != DiceTab.VERIFY && appSettings.isTabHidden(state.selectedTab)) {
                        DiceTab.entries.firstOrNull { !appSettings.isTabHidden(it) } ?: DiceTab.MANUAL
                    } else {
                        state.selectedTab
                    }

                    val updatedBigMult = if (parsedMultipliers != state.bigMultiplierState.trackedMultipliers) {
                        BigMultiplierTracker.updateTrackedMultipliers(
                            current = state.bigMultiplierState,
                            newMultipliers = parsedMultipliers,
                            houseEdgePercent = appSettings.houseEdgePercent,
                        )
                    } else {
                        state.bigMultiplierState
                    }

                    val updatedGapState = if (kotlin.math.abs(state.multiplierGapState.houseEdgePercent - appSettings.houseEdgePercent) > 0.0001) {
                        MultiplierGapTracker.updateConfig(
                            current = state.multiplierGapState,
                            houseEdgePercent = appSettings.houseEdgePercent,
                        )
                    } else {
                        state.multiplierGapState
                    }

                    val next = state.copy(
                        selectedTab = safeTab,
                        playBlockStatus = block,
                        bigMultiplierState = updatedBigMult,
                        multiplierGapState = updatedGapState,
                        isAppLocked = if (!state.lockInitialized) shouldLockOnStart else state.isAppLocked,
                        lockInitialized = true,
                    )
                    next.copy(miniAiAdvice = computeMiniAiAdvice(appSettings, next))
                }

                val uiAfter = _uiState.value
                if (block.isBlocked && (uiAfter.auto.isRunning || uiAfter.bot.isRunning || uiAfter.script.isRunning)) {
                    stopAllRunners(block.title, emitStopAlert = true)
                }
                if (!initialSiteSyncAttempted && appSettings.siteAccessToken.isNotBlank()) {
                    initialSiteSyncAttempted = true
                    syncLiveSiteBalance(silent = true)
                } else if (!newSessionSeedRotated && appSettings.rotateSeedOnNewSession && appSettings.siteAccessToken.isBlank()) {
                    newSessionSeedRotated = true
                    rotateSeedPair(silent = false, reasonPrefix = "New session: ")
                }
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

    private fun switchLiveStatsCoinIfNeeded(newCoin: SupportedCoin) {
        val prevCoin = liveTrackedCoin
        if (newCoin == prevCoin) return
        modeStatsByCoin[prevCoin] = _uiState.value.modeStats
        liveTrackedCoin = newCoin
        val restoredStats = modeStatsByCoin[newCoin] ?: BetMode.entries.associateWith { ModeStats() }
        _uiState.update { it.copy(modeStats = restoredStats) }
    }

    private fun round8(value: Double): Double {
        if (value.isNaN() || value.isInfinite()) return 0.0
        return kotlin.math.round(value * 100_000_000.0) / 100_000_000.0
    }

    private fun sanitizeZero(value: Double): Double {
        return if (kotlin.math.abs(value) < 1e-10) 0.0 else value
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
        userChangedTabSinceLaunch = true
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectRightDrawerSection(section: RightDrawerSection) {
        _uiState.update { it.copy(rightDrawerSection = section) }
        flushPersistedPlayState()
    }

    fun setDrawerSectionCollapsed(sectionKey: String, collapsed: Boolean) {
        viewModelScope.launch {
            settingsStore.setDrawerSectionCollapsed(sectionKey, collapsed)
        }
    }

    fun setDrawerSectionsCollapsed(sectionKeys: Collection<String>, collapsed: Boolean) {
        viewModelScope.launch {
            settingsStore.setDrawerSectionsCollapsed(sectionKeys, collapsed)
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun dismissSuggestionBanner() {
        _uiState.update { it.copy(activeSuggestionBanner = null) }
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
        switchLiveStatsCoinIfNeeded(coin)
        viewModelScope.launch {
            settingsStore.setSelectedCoin(coin)
            val conn = _uiState.value.siteConnection
            if (conn.isConnected) {
                val syncedBal = conn.balances[coin] ?: 0.0
                val syncedVault = conn.vaultBalances[coin] ?: 0.0
                liveTrackedBalance = syncedBal
                settingsStore.setBalance(syncedBal, updateReference = true)
                settingsStore.setVaultedBalance(syncedVault)
            }
        }
    }

    fun updateBalance(newBalance: Double) {
        val safe = if (newBalance.isNaN() || newBalance.isInfinite()) 0.0 else round8(newBalance.coerceAtLeast(0.0))
        liveTrackedBalance = safe
        viewModelScope.launch { settingsStore.setBalance(safe, updateReference = true) }
    }

    fun resetReferenceBalanceToCurrent() {
        val current = liveTrackedBalance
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
        val curBal = liveTrackedBalance
        if (amount <= 0.0 || amount > curBal) {
            postStatus("Enter a valid vault amount within balance")
            return
        }
        val cleanAmt = round8(amount)
        viewModelScope.launch {
            val conn = _uiState.value.siteConnection
            if (isLiveStakeAttached(cfg, conn)) {
                val res = siteApiRepository.depositToSiteVault(
                    platform = cfg.sitePlatform,
                    rawDomain = cfg.siteDomain,
                    accessToken = cfg.siteAccessToken,
                    coin = cfg.selectedCoin,
                    amount = cleanAmt,
                )
                res.onSuccess { msg ->
                    postStatus(msg)
                    syncLiveSiteBalance(silent = true)
                }.onFailure { err ->
                    postStatus("Site vault failed: ${err.message ?: "error"}")
                }
            } else {
                liveTrackedBalance = round8((liveTrackedBalance - cleanAmt).coerceAtLeast(0.0))
                settingsStore.transferToVault(cleanAmt)
                postStatus("Vaulted ${Formatters.crypto8(cleanAmt)} ${cfg.selectedCoin.symbol}")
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
            switchLiveStatsCoinIfNeeded(chosenCoin)
            settingsStore.setSelectedCoin(chosenCoin)
        }
        liveTrackedBalance = realBalance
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

        val cfgNow = settings.value.copy(selectedCoin = chosenCoin, balance = realBalance)
        if (!newSessionSeedRotated && cfgNow.rotateSeedOnNewSession) {
            newSessionSeedRotated = true
            rotateSeedPair(silent = false, reasonPrefix = "New session: ")
        }
        evaluateAutoVaultIfNeeded(cfgNow, realBalance, liveAttached = isLiveStakeAttached(cfgNow, result))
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

    fun updateAutoVaultConfig(enabled: Boolean, targetBalance: Double, vaultAmount: Double) {
        val safeTarget = round8(targetBalance.coerceAtLeast(0.0))
        val safeAmount = round8(vaultAmount.coerceAtLeast(0.0))
        viewModelScope.launch {
            settingsStore.updateAutoVaultConfig(enabled, safeTarget, safeAmount)
            val coin = settings.value.selectedCoin.symbol
            postStatus(
                if (enabled && safeTarget > 0.0 && safeAmount > 0.0) {
                    "Auto-Vault saved: at ${Formatters.crypto8(safeTarget)} $coin -> vault ${Formatters.crypto8(safeAmount)} $coin"
                } else {
                    "Auto-Vault settings saved"
                },
            )
        }
    }

    fun setRotateSeedOnNewSession(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setRotateSeedOnNewSession(enabled)
            postStatus(
                if (enabled) "New Session -> Auto-Rotate Seed enabled"
                else "New Session -> Auto-Rotate Seed disabled",
            )
        }
    }

    fun updateFeedbackSettings(
        tiltWarnLosses: Int,
        hapticEnabled: Boolean,
        audibleAlert: Boolean,
    ) {
        viewModelScope.launch {
            settingsStore.updateFeedbackSettings(
                tiltWarnLosses = tiltWarnLosses,
                hapticEnabled = hapticEnabled,
                audibleAlert = audibleAlert,
            )
        }
    }

    // --- Custom Suggestion Rules (Top-Right Drawer -> Suggest Tab) ---

    fun addOrUpdateSuggestionRule(rule: CustomSuggestionRule) {
        val cleanMessage = rule.message.trim().ifEmpty { "Take a breath, only wager and save asset" }
        val safeThreshold = if (rule.threshold.isFinite() && rule.threshold > 0.0) {
            rule.threshold.coerceIn(0.00000001, 1_000_000_000_000.0)
        } else {
            rule.triggerType.defaultThreshold
        }
        val sanitized = rule.copy(
            threshold = safeThreshold,
            message = cleanMessage,
        )
        val current = _uiState.value.customSuggestionRules
        val exists = current.any { it.id == sanitized.id }
        val updated = if (exists) {
            current.map { if (it.id == sanitized.id) sanitized else it }
        } else {
            listOf(sanitized) + current
        }
        triggeredSuggestionRuleIds.remove(sanitized.id)
        try {
            fastCache.saveCustomSuggestionRulesJson(CustomSuggestionRuleCodec.encode(updated))
        } catch (_: Exception) {
            // Keep UI update resilient even if persistence fails
        }
        _uiState.update { it.copy(customSuggestionRules = updated) }
        postStatus(if (exists) "Suggestion rule updated" else "Suggestion rule added")
    }

    fun toggleSuggestionRule(ruleId: String, enabled: Boolean) {
        val updated = _uiState.value.customSuggestionRules.map {
            if (it.id == ruleId) it.copy(enabled = enabled) else it
        }
        if (!enabled) triggeredSuggestionRuleIds.remove(ruleId)
        try {
            fastCache.saveCustomSuggestionRulesJson(CustomSuggestionRuleCodec.encode(updated))
        } catch (_: Exception) {
        }
        _uiState.update { it.copy(customSuggestionRules = updated) }
    }

    fun deleteSuggestionRule(ruleId: String) {
        val updated = _uiState.value.customSuggestionRules.filterNot { it.id == ruleId }
        triggeredSuggestionRuleIds.remove(ruleId)
        try {
            fastCache.saveCustomSuggestionRulesJson(CustomSuggestionRuleCodec.encode(updated))
        } catch (_: Exception) {
        }
        _uiState.update { it.copy(customSuggestionRules = updated) }
        postStatus("Suggestion rule removed")
    }

    fun resetTriggeredSuggestionRules() {
        triggeredSuggestionRuleIds.clear()
        postStatus("All suggestion alerts re-armed")
    }

    fun testSuggestionRule(rule: CustomSuggestionRule) {
        val cfg = settings.value
        val msg = rule.message.trim().ifEmpty { "Take a breath, only wager and save asset" }
        if (rule.notifyEnabled) {
            _uiState.update { it.copy(activeSuggestionBanner = msg) }
            AlertSoundEngine.postCustomSuggestionNotification(
                context = getApplication(),
                title = "DiceBot Suggestion • ${rule.triggerType.shortLabel}",
                message = msg,
                notificationKey = "test_${rule.id}",
            )
        }
        if (rule.vibrateEnabled || rule.playSoundEnabled) {
            AlertSoundEngine.playAlert(
                context = getApplication(),
                profile = AlertSoundProfile.fromId(cfg.stopSoundProfile),
                hapticEnabled = rule.vibrateEnabled,
                audibleEnabled = rule.playSoundEnabled,
                vibrationType = AlertVibrationType.CUSTOM_SUGGESTION,
            )
        }
        postStatus("Test alert: $msg")
    }

    private fun evaluateCustomSuggestionRules(
        cfg: AppSettings,
        balance: Double,
        sessionProfit: Double,
        sessionWagered: Double,
        winStreak: Int,
        lossStreak: Int,
        lastBetWasWin: Boolean,
        lastBetMultiplier: Double,
        betAmount: Double,
    ) {
        val rules = _uiState.value.customSuggestionRules
        if (rules.isEmpty()) return

        for (rule in rules) {
            val met = CustomSuggestionEvaluator.isConditionMet(
                rule = rule,
                balance = balance,
                referenceBalance = cfg.referenceBalance,
                sessionProfit = sessionProfit,
                sessionWagered = sessionWagered,
                winStreak = winStreak,
                lossStreak = lossStreak,
                lastBetWasWin = lastBetWasWin,
                lastBetMultiplier = lastBetMultiplier,
                betAmount = betAmount,
            )
            if (!met) {
                triggeredSuggestionRuleIds.remove(rule.id)
                continue
            }
            if (triggeredSuggestionRuleIds.add(rule.id)) {
                val msg = rule.message.trim().ifEmpty { "Take a breath, only wager and save asset" }
                if (rule.notifyEnabled) {
                    _uiState.update { it.copy(activeSuggestionBanner = msg) }
                    postStatus(msg)
                    AlertSoundEngine.postCustomSuggestionNotification(
                        context = getApplication(),
                        title = "DiceBot Suggestion • ${rule.triggerType.shortLabel}",
                        message = msg,
                        notificationKey = rule.id,
                    )
                }
                if (rule.vibrateEnabled || rule.playSoundEnabled) {
                    AlertSoundEngine.playAlert(
                        context = getApplication(),
                        profile = AlertSoundProfile.fromId(cfg.stopSoundProfile),
                        hapticEnabled = rule.vibrateEnabled,
                        audibleEnabled = rule.playSoundEnabled,
                        vibrationType = AlertVibrationType.CUSTOM_SUGGESTION,
                    )
                }
                if (rule.pauseBotOnTrigger) {
                    stopAllRunners("Paused by suggestion: $msg", emitStopAlert = false)
                }
            }
        }
    }

    private fun evaluateAutoVaultIfNeeded(
        cfg: AppSettings,
        currentBalance: Double,
        liveAttached: Boolean,
    ) {
        if (!cfg.autoVaultEnabled || isAutoVaulting) return
        val target = cfg.autoVaultTargetBalance
        val vaultAmt = round8(cfg.autoVaultFixedAmount)
        if (target <= 0.0 || vaultAmt <= 0.0) return
        if (currentBalance + 1e-10 < target || currentBalance + 1e-10 < vaultAmt) return

        isAutoVaulting = true
        val coin = cfg.selectedCoin.symbol
        if (liveAttached) {
            viewModelScope.launch {
                try {
                    val res = siteApiRepository.depositToSiteVault(
                        platform = cfg.sitePlatform,
                        rawDomain = cfg.siteDomain,
                        accessToken = cfg.siteAccessToken,
                        coin = cfg.selectedCoin,
                        amount = vaultAmt,
                    )
                    res.onSuccess {
                        val msg = "Auto-Vaulted ${Formatters.crypto8(vaultAmt)} $coin (balance reached ${Formatters.crypto8(target)} $coin)"
                        _uiState.update { it.copy(activeSuggestionBanner = msg) }
                        postStatus(msg)
                        AlertSoundEngine.playAlert(
                            context = getApplication(),
                            profile = AlertSoundProfile.fromId(cfg.targetSoundProfile),
                            hapticEnabled = cfg.hapticFeedbackEnabled,
                            audibleEnabled = cfg.audibleAlertOnStop,
                            vibrationType = AlertVibrationType.TARGET_PROFIT,
                        )
                        syncLiveSiteBalance(silent = true)
                    }.onFailure { err ->
                        postStatus("Auto-Vault failed: ${err.message ?: "error"}")
                    }
                } finally {
                    isAutoVaulting = false
                }
            }
        } else {
            liveTrackedBalance = round8((liveTrackedBalance - vaultAmt).coerceAtLeast(0.0))
            viewModelScope.launch {
                try {
                    settingsStore.transferToVault(vaultAmt)
                    val msg = "Auto-Vaulted ${Formatters.crypto8(vaultAmt)} $coin (balance reached ${Formatters.crypto8(target)} $coin)"
                    _uiState.update { it.copy(activeSuggestionBanner = msg) }
                    postStatus(msg)
                    AlertSoundEngine.playAlert(
                        context = getApplication(),
                        profile = AlertSoundProfile.fromId(cfg.targetSoundProfile),
                        hapticEnabled = cfg.hapticFeedbackEnabled,
                        audibleEnabled = cfg.audibleAlertOnStop,
                        vibrationType = AlertVibrationType.TARGET_PROFIT,
                    )
                } finally {
                    isAutoVaulting = false
                }
            }
        }
    }

    fun setAllowZeroBalanceBetting(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setAllowZeroBalanceBetting(enabled)
            postStatus(
                if (enabled) "Zero-balance (0.00000000) betting allowed"
                else "Zero-balance betting disabled",
            )
        }
    }

    fun updateAlertSoundAndBigHit(
        bigHitNotifyEnabled: Boolean,
        bigHitMinMultiplier: Double,
        bigHitSoundProfile: String,
        targetSoundProfile: String,
        stopSoundProfile: String,
    ) {
        viewModelScope.launch {
            settingsStore.updateAlertSoundAndBigHit(
                bigHitNotifyEnabled = bigHitNotifyEnabled,
                bigHitMinMultiplier = bigHitMinMultiplier,
                bigHitSoundProfile = bigHitSoundProfile,
                targetSoundProfile = targetSoundProfile,
                stopSoundProfile = stopSoundProfile,
            )
            postStatus("Alert sounds & Big-Hit settings saved")
        }
    }

    fun testAlertSoundProfile(profile: AlertSoundProfile) {
        AlertSoundEngine.playPreview(getApplication(), profile)
        postStatus("Previewing sound: ${profile.label}")
    }

    // --- Multiplier Gap Finder & Big Multiplier Hunter (Gaps Tab) ---

    fun applyGapFinderTargetLive(multiplier: Double, winChance: Double, isRollOver: Boolean) {
        val safeChance = ProvablyFairEngine.round4(
            winChance.coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE),
        )
        val target = if (isRollOver) {
            MultiplierGapTracker.computeOverTarget(safeChance)
        } else {
            MultiplierGapTracker.computeUnderTarget(safeChance)
        }
        _uiState.update { state ->
            state.copy(
                manual = state.manual.copy(winChance = safeChance, isRollOver = isRollOver),
                auto = state.auto.copy(winChance = safeChance, isRollOver = isRollOver),
                bot = state.bot.copy(winChance = safeChance, isRollOver = isRollOver),
            )
        }
        flushPersistedPlayState()
        val multLabel = MultiplierGapTracker.formatMultiplier(multiplier)
        val sideLabel = if (isRollOver) "▲ Over ${Formatters.roll2(target)}" else "▼ Under ${Formatters.roll2(target)}"
        postStatus("Live board set: $multLabel • $sideLabel (${Formatters.roll2(safeChance)}%)")
    }

    fun addCustomGapMultiplier(multiplier: Double) {
        if (!multiplier.isFinite() || multiplier !in MultiplierGapState.MIN_MULTIPLIER..MultiplierGapState.MAX_MULTIPLIER) {
            postStatus("Enter a multiplier between 1.01x and 9900x")
            return
        }
        val rounded = (multiplier * 100.0).toInt() / 100.0
        var updatedTracked: List<Double> = emptyList()
        _uiState.update { state ->
            val nextGap = MultiplierGapTracker.addMultiplier(
                current = state.multiplierGapState,
                multiplier = rounded,
                houseEdgePercent = settings.value.houseEdgePercent,
            )
            updatedTracked = nextGap.trackedMultipliers
            state.copy(multiplierGapState = nextGap)
        }
        if (updatedTracked.isNotEmpty()) {
            fastCache.saveTrackedGapMultipliersCsv(MultiplierGapTracker.formatCustomMultipliersCsv(updatedTracked))
        }
        postStatus("Added ${MultiplierGapTracker.formatMultiplier(rounded)} to Gap Finder")
    }

    fun editGapMultiplier(oldMultiplier: Double, newMultiplier: Double) {
        if (!newMultiplier.isFinite() || newMultiplier !in MultiplierGapState.MIN_MULTIPLIER..MultiplierGapState.MAX_MULTIPLIER) {
            postStatus("Enter a multiplier between 1.01x and 9900x")
            return
        }
        var updatedTracked: List<Double> = emptyList()
        _uiState.update { state ->
            val nextGap = MultiplierGapTracker.editMultiplier(
                current = state.multiplierGapState,
                oldMultiplier = oldMultiplier,
                newMultiplier = newMultiplier,
                houseEdgePercent = settings.value.houseEdgePercent,
            )
            updatedTracked = nextGap.trackedMultipliers
            state.copy(multiplierGapState = nextGap)
        }
        if (updatedTracked.isNotEmpty()) {
            fastCache.saveTrackedGapMultipliersCsv(MultiplierGapTracker.formatCustomMultipliersCsv(updatedTracked))
        }
        postStatus(
            "Updated ${MultiplierGapTracker.formatMultiplier(oldMultiplier)} → ${MultiplierGapTracker.formatMultiplier(newMultiplier)}",
        )
    }

    fun replaceGapMultipliers(multipliers: List<Double>) {
        val clean = MultiplierGapTracker.sanitizeMultipliers(multipliers)
        if (clean.isEmpty()) {
            postStatus("Keep at least 1 valid multiplier (1.01x – 9900x)")
            return
        }
        fastCache.saveTrackedGapMultipliersCsv(MultiplierGapTracker.formatCustomMultipliersCsv(clean))
        _uiState.update { state ->
            state.copy(
                multiplierGapState = MultiplierGapTracker.replaceMultipliers(
                    current = state.multiplierGapState,
                    newMultipliers = clean,
                    houseEdgePercent = settings.value.houseEdgePercent,
                ),
            )
        }
        postStatus("Saved ${clean.size} editable multipliers")
    }

    fun removeCustomGapMultiplier(multiplier: Double) {
        val current = _uiState.value.multiplierGapState
        if (current.trackedMultipliers.size <= 1) {
            postStatus("At least 1 multiplier must remain in the table")
            return
        }
        var updatedTracked: List<Double> = emptyList()
        _uiState.update { state ->
            val nextGap = MultiplierGapTracker.removeMultiplier(
                current = state.multiplierGapState,
                multiplier = multiplier,
                houseEdgePercent = settings.value.houseEdgePercent,
            )
            updatedTracked = nextGap.trackedMultipliers
            state.copy(multiplierGapState = nextGap)
        }
        if (updatedTracked.isNotEmpty()) {
            fastCache.saveTrackedGapMultipliersCsv(MultiplierGapTracker.formatCustomMultipliersCsv(updatedTracked))
        }
        postStatus("Removed ${MultiplierGapTracker.formatMultiplier(multiplier)}")
    }

    fun setGapAlertFactor(factor: Double) {
        val safe = factor.coerceIn(1.1, 10.0)
        fastCache.saveGapAlertFactor(safe)
        _uiState.update { state ->
            state.copy(
                multiplierGapState = MultiplierGapTracker.updateConfig(
                    current = state.multiplierGapState,
                    gapFactor = safe,
                    houseEdgePercent = settings.value.houseEdgePercent,
                ),
            )
        }
        postStatus("Gap alert factor set to ${Formatters.roll2(safe)}x")
    }

    fun resetMultiplierGapTracker() {
        val cur = _uiState.value.multiplierGapState
        _uiState.update { state ->
            state.copy(
                multiplierGapState = MultiplierGapTracker.createInitial(
                    trackedMultipliers = cur.trackedMultipliers,
                    houseEdgePercent = settings.value.houseEdgePercent,
                    gapFactor = cur.gapFactor,
                ),
            )
        }
        postStatus("Multiplier gaps & roll heat map reset")
    }

    fun loadHistoryIntoGapTracker() {
        val records = betHistory.value
        if (records.isEmpty()) {
            postStatus("No saved bet history rolls yet")
            return
        }
        val chronological = records.asReversed().map { it.rolledNumber }
        val cur = _uiState.value.multiplierGapState
        val replayed = MultiplierGapTracker.replayRolls(
            rollsChronological = chronological,
            trackedMultipliers = cur.trackedMultipliers,
            houseEdgePercent = settings.value.houseEdgePercent,
            gapFactor = cur.gapFactor,
        )
        _uiState.update { it.copy(multiplierGapState = replayed) }
        postStatus("Loaded ${chronological.size} history rolls into Gap Finder")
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
        DiceBotForegroundService.stop(app)
        ruleCounters = AutomationRuleCounters()
        triggeredSuggestionRuleIds.clear()
        modeStatsByCoin.clear()
        isResettingAppSettings = true

        viewModelScope.launch {
            try {
                fastCache.clearAllSettingsSnapshot(preserveRules = true)
                settingsStore.resetAppSettings(preserveSiteAndAlerts = !clearSiteAndAlerts)
                _uiState.update { state ->
                    state.copy(
                        selectedTab = DiceTab.MANUAL,
                        rightDrawerSection = RightDrawerSection.SAFETY,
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
                        multiplierGapState = MultiplierGapTracker.createInitial(),
                        activeSuggestionBanner = null,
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

    fun quickRotateClientAndSeedPair() {
        val randomClient = ProvablyFairEngine.generateClientSeed()
        rotateSeedPair(
            customClientSeed = randomClient,
            silent = false,
            reasonPrefix = "1-Click Rotate: ",
        )
    }

    fun rotateSeedPair(
        customClientSeed: String? = null,
        silent: Boolean = false,
        reasonPrefix: String = "",
    ) {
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
                    val upcomingPreviewSeed = ProvablyFairEngine.generateServerSeed()
                    val bannerMsg = "${reasonPrefix}Seed pair has been changed! Client: ${nextClientSeed.take(12)}"
                    _uiState.update { state ->
                        state.copy(
                            seedState = state.seedState.copy(
                                serverSeedHash = nextHash,
                                clientSeed = nextClientSeed,
                                nonce = nextNonce,
                                nextServerSeed = upcomingPreviewSeed,
                                nextServerSeedHash = ProvablyFairEngine.sha256(upcomingPreviewSeed),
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
                    if (!silent) postStatus(bannerMsg)
                } else {
                    if (!silent) postStatus(res.message)
                }
            }
            return
        }

        val promotedServer = current.nextServerSeed.ifBlank { ProvablyFairEngine.generateServerSeed() }
        val upcomingNextServer = ProvablyFairEngine.generateServerSeed()
        val bannerMsg = "${reasonPrefix}Seed pair has been changed! Client: ${newClient.take(12)}"
        _uiState.update { state ->
            state.copy(
                seedState = SeedState(
                    serverSeed = promotedServer,
                    serverSeedHash = ProvablyFairEngine.sha256(promotedServer),
                    clientSeed = newClient,
                    nonce = 0L,
                    nextServerSeed = upcomingNextServer,
                    nextServerSeedHash = ProvablyFairEngine.sha256(upcomingNextServer),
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
        if (!silent) postStatus(bannerMsg)
    }

    // --- 365-Day Compounding Goal Tracker Controls ---

    fun updateGoalPlanConfig(
        startingBankroll: Double,
        dailyTargetPercent: Double,
        totalDays: Int,
        startEpochDay: Long,
    ) {
        val safeBankroll = startingBankroll.coerceAtLeast(0.0001)
        val safePct = dailyTargetPercent.coerceIn(0.05, 100.0)
        val safeDays = totalDays.coerceIn(1, 365)
        val safeStart = startEpochDay.coerceAtLeast(0L)
        val updated = _uiState.value.goalPlan.copy(
            startingBankroll = safeBankroll,
            dailyTargetPercent = safePct,
            totalDays = safeDays,
            startEpochDay = safeStart,
        )
        _uiState.update { it.copy(goalPlan = updated) }
        fastCache.saveGoalPlanJson(GoalPlanCodec.encode(updated))
        postStatus("Goal plan saved (${safeDays}d • +${GoalTrackerEngine.formatPercent(safePct)}/day)")
    }

    fun logGoalDayProgress(
        day: Int,
        actualAchieved: Double?,
        achievedEpochDay: Long?,
    ) {
        val current = _uiState.value.goalPlan
        if (day !in 1..current.totalDays) return
        val nextLogs = current.logsByDay.toMutableMap()
        if (actualAchieved == null && achievedEpochDay == null) {
            nextLogs.remove(day)
        } else {
            val safeDate = achievedEpochDay ?: GoalTrackerEngine.todayEpochDay()
            nextLogs[day] = GoalDayLog(
                day = day,
                actualAchieved = actualAchieved?.coerceAtLeast(0.0),
                achievedEpochDay = safeDate,
            )
        }
        val updated = current.copy(logsByDay = nextLogs)
        _uiState.update { it.copy(goalPlan = updated) }
        fastCache.saveGoalPlanJson(GoalPlanCodec.encode(updated))
        if (actualAchieved == null && achievedEpochDay == null) {
            postStatus("Cleared Day $day log")
        } else {
            postStatus("Logged Day $day (${GoalTrackerEngine.formatEpochDayShort(achievedEpochDay ?: GoalTrackerEngine.todayEpochDay())})")
        }
    }

    fun clearAllGoalLogs() {
        val updated = _uiState.value.goalPlan.copy(logsByDay = emptyMap())
        _uiState.update { it.copy(goalPlan = updated) }
        fastCache.saveGoalPlanJson(GoalPlanCodec.encode(updated))
        postStatus("Cleared all Goal Tracker daily logs")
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
        val minBet = if (settings.value.allowZeroBalanceBetting) 0.0 else 0.00000001
        val next = (_uiState.value.manual.betAmount / 2.0).let { if (it < 0.000000005) minBet else it }
        _uiState.update { it.copy(manual = it.manual.copy(betAmountText = Formatters.crypto8(next))) }
    }

    fun doubleManualBet() {
        val balance = settings.value.balance
        val current = _uiState.value.manual.betAmount
        val next = if (current <= 0.0) {
            if (balance > 0.0) minOf(0.00000001, balance) else 0.0
        } else {
            (current * 2.0).coerceAtMost(max(balance, current))
        }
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
        if (bet < 0.0 || (!currentSettings.allowZeroBalanceBetting && bet <= 0.0)) {
            postStatus("Enter a bet amount greater than 0")
            return
        }
        checkPreBetSafetyGuard(bet)?.let { reason ->
            postStatus(reason)
            return
        }
        if (bet > 0.0 && bet > currentSettings.balance) {
            postStatus("Insufficient balance")
            return
        }
        if (currentSettings.maxBetLimit > 0.0 && bet > currentSettings.maxBetLimit) {
            postStatus("Blocked by Max Bet Limit (${Formatters.crypto8(currentSettings.maxBetLimit)})")
            return
        }
        if (currentSettings.confirmHighBets && !bypassHighBetConfirm && bet > 0.0 && currentSettings.balance > 0.0 && bet >= currentSettings.balance * 0.10) {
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
        val cfgAtStart = settings.value
        val baseBet = auto.baseBetAmount
        val allowZero = cfgAtStart.allowZeroBalanceBetting
        if (baseBet < 0.0 || (!allowZero && baseBet <= 0.0)) {
            postStatus("Enter a valid base bet amount")
            return
        }
        checkPreBetSafetyGuard(baseBet)?.let { reason ->
            postStatus(reason)
            return
        }
        if (baseBet > 0.0 && baseBet > cfgAtStart.balance) {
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
                    val zeroAllowedNow = cfg.allowZeroBalanceBetting
                    if (currentBet < 0.0 || (!zeroAllowedNow && currentBet <= 0.0) || (currentBet > 0.0 && currentBet > liveTrackedBalance)) {
                        stopAllRunners("Autobet stopped: insufficient balance", emitStopAlert = true)
                        break
                    }

                    val outcome = executeSingleBet(BetMode.AUTO, currentBet, liveAuto.winChance, liveAuto.isRollOver, retryOnTransientNetworkError = true) ?: break
                    betsDone++
                    runProfit += outcome.profit

                    val minNextBet = if (baseBet == 0.0 && zeroAllowedNow) 0.0 else 0.00000001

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
                        currentBet = conditionRuntime.currentBet.coerceAtLeast(minNextBet)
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
                        }.coerceAtLeast(minNextBet)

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
        val cfgAtStart = settings.value
        val baseBet = bot.baseBetText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val allowZero = cfgAtStart.allowZeroBalanceBetting
        if (baseBet < 0.0 || (!allowZero && baseBet <= 0.0) || (baseBet > 0.0 && baseBet > cfgAtStart.balance)) {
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

                    val zeroAllowedNow = cfg.allowZeroBalanceBetting
                    val minNextBet = if (baseBet == 0.0 && zeroAllowedNow) 0.0 else 0.00000001

                    // Pre-Bet Preroll Mode: bet tiny unit until N consecutive losses before scaling
                    val betToPlace = if (recovery.prerollEnabled && progressionLosses < recovery.prerollLossesBeforeScale) {
                        (baseBet * 0.05).coerceAtLeast(minNextBet)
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

                    if (betToPlace < 0.0 || (!zeroAllowedNow && betToPlace <= 0.0) || (betToPlace > 0.0 && betToPlace > liveTrackedBalance)) {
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
                        currentBet = conditionRuntime.currentBet.coerceAtLeast(minNextBet)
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
                        currentBet = currentBet.coerceAtLeast(minNextBet)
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
                    if (nextBet < 0.0 || (!cfg.allowZeroBalanceBetting && nextBet <= 0.0) || (nextBet > 0.0 && nextBet > liveTrackedBalance)) {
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
        _uiState.update {
            it.copy(
                verify = it.verify.copy(
                    serverSeed = serverSeed,
                    clientSeed = clientSeed,
                    nonceText = nonceText,
                    errorMessage = null,
                ),
            )
        }
    }

    fun loadActiveSeedIntoVerifier() {
        val seed = _uiState.value.seedState
        _uiState.update {
            it.copy(
                verify = VerifyInputState(
                    serverSeed = seed.serverSeed,
                    clientSeed = seed.clientSeed,
                    nonceText = max(1L, seed.nonce).toString(),
                    result = null,
                    errorMessage = null,
                ),
            )
        }
    }

    fun loadPreviousSeedIntoVerifier() {
        val seed = _uiState.value.seedState
        val prev = seed.previousServerSeed
        if (prev.isNullOrBlank()) {
            postStatus("Rotate seed pair first to reveal previous server seed")
            return
        }
        _uiState.update {
            it.copy(
                verify = VerifyInputState(
                    serverSeed = prev,
                    clientSeed = seed.previousClientSeed ?: seed.clientSeed,
                    nonceText = max(1L, seed.previousNonce).toString(),
                    result = null,
                    errorMessage = null,
                ),
            )
        }
    }

    fun runVerification() {
        val input = _uiState.value.verify
        val cleanServer = input.serverSeed.trim()
        val cleanClient = input.clientSeed.trim()
        if (cleanServer.isEmpty() || cleanClient.isEmpty()) {
            _uiState.update {
                it.copy(verify = it.verify.copy(errorMessage = "Enter both Server Seed (unhashed) and Client Seed"))
            }
            postStatus("Enter both Server Seed and Client Seed")
            return
        }
        val nonce = input.nonceText.trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        try {
            val result = ProvablyFairEngine.computeRoll(cleanServer, cleanClient, nonce)
            _uiState.update {
                it.copy(
                    selectedTab = DiceTab.VERIFY,
                    verify = it.verify.copy(
                        serverSeed = cleanServer,
                        clientSeed = cleanClient,
                        nonceText = nonce.toString(),
                        result = result,
                        errorMessage = null,
                    ),
                )
            }
        } catch (e: Exception) {
            val msg = "Verification failed: ${e.message ?: "invalid seed format"}"
            _uiState.update { it.copy(verify = it.verify.copy(errorMessage = msg)) }
            postStatus(msg)
        }
    }

    fun openHistoryBetInVerifier(record: BetRecordEntity) {
        val seed = _uiState.value.seedState
        val resolved = when (record.serverSeedHash) {
            seed.previousServerSeedHash -> seed.previousServerSeed ?: ""
            seed.serverSeedHash -> seed.serverSeed
            else -> ""
        }
        val result = if (resolved.isNotBlank() && record.clientSeed.isNotBlank()) {
            try {
                ProvablyFairEngine.computeRoll(resolved, record.clientSeed, record.nonce)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        userChangedTabSinceLaunch = true
        if (settings.value.isTabHidden(DiceTab.VERIFY)) {
            viewModelScope.launch { settingsStore.setTabHidden(DiceTab.VERIFY, false) }
        }
        _uiState.update {
            it.copy(
                selectedTab = DiceTab.VERIFY,
                verify = VerifyInputState(
                    serverSeed = resolved,
                    clientSeed = record.clientSeed,
                    nonceText = record.nonce.toString(),
                    result = result,
                    errorMessage = if (resolved.isBlank()) {
                        "Paste the unhashed Server Seed for this bet and tap Calculate & Verify Roll."
                    } else {
                        null
                    },
                ),
            )
        }
    }

    fun resetModeStats(mode: BetMode) {
        _uiState.update { state ->
            val updated = state.modeStats.toMutableMap()
            updated[mode] = ModeStats()
            modeStatsByCoin[settings.value.selectedCoin] = updated
            state.copy(modeStats = updated)
        }
        triggeredSuggestionRuleIds.clear()
        if (settings.value.rotateSeedOnNewSession) {
            rotateSeedPair(silent = false, reasonPrefix = "New ${mode.label} session: ")
        } else {
            postStatus("${mode.label} stats reset")
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch(Dispatchers.IO) { betHistoryDao.clearAll() }
        postStatus("Bet history cleared")
    }

    fun stopAllRunners(reason: String? = null, emitStopAlert: Boolean = false) {
        activeRunnerJob?.cancel()
        activeRunnerJob = null
        val cfg = settings.value
        if (!cfg.alwaysKeepAliveBackground) {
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
        if (emitStopAlert) {
            val isTargetWin = reason != null && (
                reason.contains("Target", ignoreCase = true) ||
                    reason.contains("Profit", ignoreCase = true) ||
                    reason.contains("Win-Goal", ignoreCase = true)
                )
            val soundProfile = AlertSoundProfile.fromId(
                if (isTargetWin) cfg.targetSoundProfile else cfg.stopSoundProfile,
            )
            AlertSoundEngine.playAlert(
                context = getApplication(),
                profile = soundProfile,
                hapticEnabled = cfg.hapticFeedbackEnabled,
                audibleEnabled = cfg.audibleAlertOnStop,
                vibrationType = if (isTargetWin) AlertVibrationType.TARGET_PROFIT else AlertVibrationType.STOP_GUARD,
            )
            if (reason != null) {
                AlertSoundEngine.postGuardStopNotification(getApplication(), reason)
            }
        }
        if (reason != null) {
            postStatus(reason)
            if (emitStopAlert && cfg.alertsWebhookEnabled) {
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
        if (cfg.playWithTenPercentBalance && betAmount > 0.0) {
            val maxSingleBet = cfg.balance * 0.10
            if (betAmount > maxSingleBet + 1e-9) {
                return "10% Balance Rule: Max bet is ${Formatters.crypto8(maxSingleBet)} ${cfg.selectedCoin.symbol}"
            }
            if (cfg.referenceBalance > 0.0 && cfg.balance <= cfg.referenceBalance * 0.90) {
                return "10% Balance Rule: 10% play budget reached (90% protected)"
            }
        }
        if (cfg.bankrollFloor > 0.0 && betAmount > 0.0 && (cfg.balance - betAmount) < cfg.bankrollFloor) {
            return "Bankroll Floor Guard: Cannot drop below ${Formatters.crypto8(cfg.bankrollFloor)} ${cfg.selectedCoin.symbol}"
        }
        if (cfg.dailyMaxLoss > 0.0 && betAmount > 0.0 && -cfg.dailyNetProfit >= cfg.dailyMaxLoss) {
            return "Daily Max Loss budget reached (${Formatters.crypto8(cfg.dailyMaxLoss)})"
        }
        if (cfg.weeklyMaxLoss > 0.0 && betAmount > 0.0 && -cfg.weeklyNetProfit >= cfg.weeklyMaxLoss) {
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

        isExecutingBetNow = true
        try {
            val currentBalance = liveTrackedBalance
            if (betAmount < 0.0 || (!currentSettings.allowZeroBalanceBetting && betAmount <= 0.0) || (betAmount > 0.0 && betAmount > currentBalance + 1e-10)) {
                return null
            }

            val safeChance = winChance.coerceIn(ProvablyFairEngine.MIN_WIN_CHANCE, ProvablyFairEngine.MAX_WIN_CHANCE)
            val fallbackMultiplier = ProvablyFairEngine.multiplierFromChance(safeChance, currentSettings.houseEdgePercent)
            val target = ProvablyFairEngine.targetFromChance(safeChance, isRollOver)

            val seedState = _uiState.value.seedState
            val conn = _uiState.value.siteConnection
            val liveAttached = isLiveStakeAttached(currentSettings, conn)

            val rolled: Double
            val isWin: Boolean
            val actualBetAmount: Double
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
                actualBetAmount = if (liveRes.actualBetAmount > 0.0) round8(liveRes.actualBetAmount) else round8(betAmount)
                profit = sanitizeZero(round8(liveRes.profit))
                effectiveMultiplier = if (liveRes.payoutMultiplier > 0.0) liveRes.payoutMultiplier else fallbackMultiplier
                nextNonce = liveRes.nonce ?: (seedState.nonce + 1L)
                updatedSiteBalances = liveRes.updatedBalances.takeIf { it.isNotEmpty() }
                newBalance = liveRes.updatedBalances[currentSettings.selectedCoin]
                    ?: round8((currentBalance + profit).coerceAtLeast(0.0))
            } else {
                nextNonce = seedState.nonce + 1L
                val verification = ProvablyFairEngine.computeRoll(seedState.serverSeed, seedState.clientSeed, nextNonce)
                rolled = verification.roll
                isWin = ProvablyFairEngine.isWinningRoll(rolled, target, isRollOver)
                effectiveMultiplier = fallbackMultiplier
                actualBetAmount = round8(betAmount)
                val rawProfit = if (isWin) ProvablyFairEngine.profitOnWin(actualBetAmount, effectiveMultiplier) else -actualBetAmount
                profit = sanitizeZero(round8(rawProfit))
                newBalance = round8((currentBalance + profit).coerceAtLeast(0.0))
            }

            liveTrackedBalance = newBalance
            settingsStore.setBalance(newBalance)
            settingsStore.recordNetDelta(profit)

            val record = BetRecordEntity(
                mode = mode.name,
                coinSymbol = currentSettings.selectedCoin.symbol,
                betAmount = actualBetAmount,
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
            var computedNewModeWagered = 0.0
            var computedGreenStreak = 0
            var computedGreyStreak = 0

            _uiState.update { state ->
                val currentStats = state.statsFor(mode)
                val newGreenStreak = if (isWin) currentStats.greenStreak + 1 else 0
                val newGreyStreak = if (!isWin) currentStats.greyStreak + 1 else 0
                val newProfit = sanitizeZero(round8(currentStats.profit + profit))
                val newWagered = round8(currentStats.wagered + actualBetAmount)
                val newPeak = max(currentStats.peakProfit, newProfit)
                computedNewModeProfit = newProfit
                computedNewModeWagered = newWagered
                computedGreenStreak = newGreenStreak
                computedGreyStreak = newGreyStreak

                val updatedStats = currentStats.copy(
                    profit = newProfit,
                    peakProfit = newPeak,
                    wagered = newWagered,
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
                modeStatsByCoin[currentSettings.selectedCoin] = newMap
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
                val updatedGapState = MultiplierGapTracker.recordRoll(
                    current = state.multiplierGapState,
                    rolledNumber = rolled,
                    houseEdgePercent = currentSettings.houseEdgePercent,
                )

                val updatedState = state.copy(
                    seedState = state.seedState.copy(nonce = nextNonce),
                    siteConnection = updatedConn,
                    modeStats = newMap,
                    bigMultiplierState = updatedBigMult,
                    multiplierGapState = updatedGapState,
                    lastAutoSyncEpochMs = if (liveAttached) System.currentTimeMillis() else state.lastAutoSyncEpochMs,
                    lastWinEventId = if (isWin) eventCounter else state.lastWinEventId,
                )
                updatedState.copy(
                    miniAiAdvice = computeMiniAiAdvice(currentSettings.copy(balance = newBalance), updatedState),
                )
            }

            // Evaluate Reset Seed (7 rules) & Zig Zag / High Low (5 rules)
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
                rotateSeedPair(silent = false, reasonPrefix = "Auto-Rule: ")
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

            // Big-Hit Multiplier Custom Alert Sound, Vibration & System Notification (works when screen is off)
            if (isWin && currentSettings.bigHitNotifyEnabled && effectiveMultiplier >= currentSettings.bigHitMinMultiplier) {
                val bigHitProfile = AlertSoundProfile.fromId(currentSettings.bigHitSoundProfile)
                AlertSoundEngine.playAlert(
                    context = getApplication(),
                    profile = bigHitProfile,
                    hapticEnabled = currentSettings.hapticFeedbackEnabled,
                    audibleEnabled = currentSettings.audibleAlertOnStop,
                    vibrationType = AlertVibrationType.BIG_HIT,
                )
                AlertSoundEngine.postBigHitNotification(
                    context = getApplication(),
                    multiplier = effectiveMultiplier,
                    rolledNumber = rolled,
                    profit = profit,
                    coinSymbol = currentSettings.selectedCoin.symbol,
                )
                postStatus("BIG HIT ${Formatters.roll2(effectiveMultiplier)}x! Roll ${Formatters.roll2(rolled)} (${Formatters.cryptoSigned8(profit)} ${currentSettings.selectedCoin.symbol})")
            }

            // Custom Suggestion Rules (Notify + Vibrate + Optional Auto-Pause)
            evaluateCustomSuggestionRules(
                cfg = currentSettings.copy(balance = newBalance),
                balance = newBalance,
                sessionProfit = computedNewModeProfit,
                sessionWagered = computedNewModeWagered,
                winStreak = computedGreenStreak,
                lossStreak = computedGreyStreak,
                lastBetWasWin = isWin,
                lastBetMultiplier = effectiveMultiplier,
                betAmount = actualBetAmount,
            )

            // Tilt warning check
            if (currentSettings.tiltWarnLosses > 0 && computedGreyStreak == currentSettings.tiltWarnLosses) {
                postStatus("Tilt Warning: $computedGreyStreak losses in a row — consider a short break")
            }

            // Auto-Vault when balance reaches target amount
            evaluateAutoVaultIfNeeded(
                cfg = currentSettings.copy(balance = newBalance),
                currentBalance = newBalance,
                liveAttached = liveAttached,
            )

            // Post-bet Cooldown & Win-Goal Triggers (skip "Balance busted" during 0-bet zero-balance mode)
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
            } else if (currentSettings.below80CooldownEnabled && actualBetAmount > 0.0) {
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
        } finally {
            isExecutingBetNow = false
        }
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
