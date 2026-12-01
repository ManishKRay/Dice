package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.diceBotDataStore: DataStore<Preferences> by preferencesDataStore(name = "dicebot_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val DARK_MODE = booleanPreferencesKey("is_dark_mode")
        val SHOW_INR = booleanPreferencesKey("show_inr_value")
        val SHOW_USD = booleanPreferencesKey("show_usd_value")
        val HIDE_HISTORY = booleanPreferencesKey("hide_history_tab")
        val HIDE_SCRIPT = booleanPreferencesKey("hide_script_tab")
        val HIDDEN_TABS = stringSetPreferencesKey("hidden_tabs_set")
        val HIDE_SLIDER_CHANCE = booleanPreferencesKey("hide_slider_and_chance")
        val SELECTED_COIN = stringPreferencesKey("selected_coin")
        val BALANCE = doublePreferencesKey("balance")
        val REFERENCE_BALANCE = doublePreferencesKey("reference_balance")
        val VAULTED_BALANCE = doublePreferencesKey("vaulted_balance")
        val MAX_BET_LIMIT = doublePreferencesKey("max_bet_limit")
        val GLOBAL_STOP_LOSS = doublePreferencesKey("global_stop_loss")
        val MAX_LOSS_STREAK_STOP = intPreferencesKey("max_loss_streak_stop")
        val CONFIRM_HIGH_BETS = booleanPreferencesKey("confirm_high_bets")
        val BET_DELAY_MS = longPreferencesKey("bet_delay_ms")

        val SITE_PLATFORM = stringPreferencesKey("site_platform")
        val SITE_DOMAIN = stringPreferencesKey("site_domain")
        val SITE_TOKEN = stringPreferencesKey("site_access_token")
        val HOUSE_EDGE = doublePreferencesKey("house_edge_percent")

        val AUTO_VAULT_ENABLED = booleanPreferencesKey("auto_vault_enabled")
        val AUTO_VAULT_TARGET_BALANCE = doublePreferencesKey("auto_vault_target_balance")
        val AUTO_VAULT_FIXED_AMOUNT = doublePreferencesKey("auto_vault_fixed_amount")
        val AUTO_VAULT_TRIGGER = doublePreferencesKey("auto_vault_trigger_profit")
        val AUTO_VAULT_PERCENT = intPreferencesKey("auto_vault_percent")
        val ROTATE_SEED_NEW_SESSION = booleanPreferencesKey("rotate_seed_new_session")

        val TARGET_COOLDOWN_ENABLED = booleanPreferencesKey("target_cooldown_enabled")
        val BELOW_80_COOLDOWN_ENABLED = booleanPreferencesKey("below_80_cooldown_enabled")
        val COOLDOWN_HOURS = intPreferencesKey("cooldown_hours")
        val COOLDOWN_MINUTES = intPreferencesKey("cooldown_minutes")
        val COOLDOWN_UNTIL_MS = longPreferencesKey("cooldown_until_ms")
        val COOLDOWN_REASON = stringPreferencesKey("cooldown_reason")
        val PLAY_WITH_10_PERCENT = booleanPreferencesKey("play_with_10_percent")
        val BANKROLL_FLOOR = doublePreferencesKey("bankroll_floor")
        val TRAILING_STOP_ENABLED = booleanPreferencesKey("trailing_stop_enabled")
        val TRAILING_STOP_PULLBACK = intPreferencesKey("trailing_stop_pullback")
        val DAILY_MAX_LOSS = doublePreferencesKey("daily_max_loss")
        val WEEKLY_MAX_LOSS = doublePreferencesKey("weekly_max_loss")
        val DAILY_NET_PROFIT = doublePreferencesKey("daily_net_profit")
        val WEEKLY_NET_PROFIT = doublePreferencesKey("weekly_net_profit")
        val WIN_GOAL_LOCK_ENABLED = booleanPreferencesKey("win_goal_lock_enabled")
        val DAILY_WIN_GOAL = doublePreferencesKey("daily_win_goal")

        val NIGHT_BAN_ENABLED = booleanPreferencesKey("night_ban_enabled")
        val NIGHT_BAN_START_HOUR = intPreferencesKey("night_ban_start_hour")
        val NIGHT_BAN_START_MINUTE = intPreferencesKey("night_ban_start_minute")
        val NIGHT_BAN_END_HOUR = intPreferencesKey("night_ban_end_hour")
        val NIGHT_BAN_END_MINUTE = intPreferencesKey("night_ban_end_minute")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")

        val TILT_WARN_LOSSES = intPreferencesKey("tilt_warn_losses")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        val AUDIBLE_ALERT = booleanPreferencesKey("audible_alert_on_stop")
        val ALERTS_WEBHOOK_ENABLED = booleanPreferencesKey("alerts_webhook_enabled")
        val WEBHOOK_URL = stringPreferencesKey("webhook_url")
        val TELEGRAM_TOKEN = stringPreferencesKey("telegram_bot_token")
        val TELEGRAM_CHAT_ID = stringPreferencesKey("telegram_chat_id")
        val BETTING_SYSTEM = stringPreferencesKey("active_betting_system")
        val BACKGROUND_RUN_ENABLED = booleanPreferencesKey("background_run_enabled")
        val ALWAYS_KEEP_ALIVE_BG = booleanPreferencesKey("always_keep_alive_bg")
        val KEEP_SCREEN_AWAKE = booleanPreferencesKey("keep_screen_awake")
        val MANUAL_BET_DELAY_SEC = doublePreferencesKey("manual_bet_delay_sec")
        val DEMO_BALANCE_CLEARED = booleanPreferencesKey("demo_balance_cleared_v1")
        val BIG_MULT_SUGGEST_ENABLED = booleanPreferencesKey("big_mult_suggest_enabled")
        val TRACKED_MULTIPLIERS_CSV = stringPreferencesKey("tracked_multipliers_csv")
        val MINI_AI_AGENT_ENABLED = booleanPreferencesKey("mini_ai_agent_enabled")
        val PERSISTED_PLAY_STATE_JSON = stringPreferencesKey("persisted_play_state_json_v1")
        val ALLOW_ZERO_BALANCE_BET = booleanPreferencesKey("allow_zero_balance_betting")
        val BIG_HIT_NOTIFY_ENABLED = booleanPreferencesKey("big_hit_notify_enabled")
        val BIG_HIT_MIN_MULTIPLIER = doublePreferencesKey("big_hit_min_multiplier")
        val BIG_HIT_SOUND_PROFILE = stringPreferencesKey("big_hit_sound_profile")
        val TARGET_SOUND_PROFILE = stringPreferencesKey("target_sound_profile")
        val STOP_SOUND_PROFILE = stringPreferencesKey("stop_sound_profile")
        val COLLAPSED_DRAWER_SECTIONS = stringSetPreferencesKey("collapsed_drawer_sections")
    }

    val settingsFlow: Flow<AppSettings> = context.diceBotDataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences()) else throw ex
        }
        .map { prefs ->
            val currentBal = (prefs[Keys.BALANCE] ?: 0.0).coerceAtLeast(0.0)
            AppSettings(
                isDarkMode = prefs[Keys.DARK_MODE] ?: true,
                showInrValue = prefs[Keys.SHOW_INR] ?: true,
                showUsdValue = prefs[Keys.SHOW_USD] ?: true,
                hideHistoryTab = prefs[Keys.HIDE_HISTORY] ?: false,
                hideScriptTab = prefs[Keys.HIDE_SCRIPT] ?: false,
                hiddenTabs = buildSet {
                    prefs[Keys.HIDDEN_TABS]?.let { addAll(it) }
                    if (prefs[Keys.HIDE_HISTORY] == true) add(DiceTab.HISTORY.id)
                    if (prefs[Keys.HIDE_SCRIPT] == true) add(DiceTab.SCRIPT.id)
                },
                hideSliderAndChance = prefs[Keys.HIDE_SLIDER_CHANCE] ?: false,
                selectedCoin = SupportedCoin.fromSymbol(prefs[Keys.SELECTED_COIN] ?: SupportedCoin.USDT.symbol),
                balance = currentBal,
                referenceBalance = (prefs[Keys.REFERENCE_BALANCE] ?: currentBal).coerceAtLeast(0.0),
                vaultedBalance = (prefs[Keys.VAULTED_BALANCE] ?: 0.0).coerceAtLeast(0.0),
                maxBetLimit = (prefs[Keys.MAX_BET_LIMIT] ?: 0.0).coerceAtLeast(0.0),
                globalStopLoss = (prefs[Keys.GLOBAL_STOP_LOSS] ?: 0.0).coerceAtLeast(0.0),
                maxLossStreakStop = (prefs[Keys.MAX_LOSS_STREAK_STOP] ?: 0).coerceAtLeast(0),
                confirmHighBets = prefs[Keys.CONFIRM_HIGH_BETS] ?: false,
                betDelayMs = (prefs[Keys.BET_DELAY_MS] ?: 350L).coerceIn(25L, 5000L),
                sitePlatform = SitePlatformAdapter.fromName(prefs[Keys.SITE_PLATFORM] ?: SitePlatformAdapter.STAKE.name),
                siteDomain = prefs[Keys.SITE_DOMAIN] ?: "https://stake.ac",
                siteAccessToken = prefs[Keys.SITE_TOKEN] ?: "",
                houseEdgePercent = (prefs[Keys.HOUSE_EDGE] ?: 1.0).coerceIn(0.0, 10.0),
                autoVaultEnabled = prefs[Keys.AUTO_VAULT_ENABLED] ?: false,
                autoVaultTargetBalance = (prefs[Keys.AUTO_VAULT_TARGET_BALANCE] ?: 0.0).coerceAtLeast(0.0),
                autoVaultFixedAmount = (prefs[Keys.AUTO_VAULT_FIXED_AMOUNT] ?: 0.0).coerceAtLeast(0.0),
                autoVaultTriggerProfit = (prefs[Keys.AUTO_VAULT_TRIGGER] ?: 0.0).coerceAtLeast(0.0),
                autoVaultPercent = (prefs[Keys.AUTO_VAULT_PERCENT] ?: 50).coerceIn(5, 100),
                rotateSeedOnNewSession = prefs[Keys.ROTATE_SEED_NEW_SESSION] ?: false,
                targetCooldownEnabled = prefs[Keys.TARGET_COOLDOWN_ENABLED] ?: true,
                below80CooldownEnabled = prefs[Keys.BELOW_80_COOLDOWN_ENABLED] ?: true,
                cooldownHours = (prefs[Keys.COOLDOWN_HOURS] ?: 6).coerceIn(0, 72),
                cooldownMinutes = (prefs[Keys.COOLDOWN_MINUTES] ?: 0).coerceIn(0, 59),
                cooldownUntilEpochMs = (prefs[Keys.COOLDOWN_UNTIL_MS] ?: 0L).coerceAtLeast(0L),
                cooldownReason = prefs[Keys.COOLDOWN_REASON] ?: "",
                playWithTenPercentBalance = prefs[Keys.PLAY_WITH_10_PERCENT] ?: false,
                bankrollFloor = (prefs[Keys.BANKROLL_FLOOR] ?: 0.0).coerceAtLeast(0.0),
                trailingStopEnabled = prefs[Keys.TRAILING_STOP_ENABLED] ?: false,
                trailingStopPullbackPercent = (prefs[Keys.TRAILING_STOP_PULLBACK] ?: 25).coerceIn(5, 90),
                dailyMaxLoss = (prefs[Keys.DAILY_MAX_LOSS] ?: 0.0).coerceAtLeast(0.0),
                weeklyMaxLoss = (prefs[Keys.WEEKLY_MAX_LOSS] ?: 0.0).coerceAtLeast(0.0),
                dailyNetProfit = prefs[Keys.DAILY_NET_PROFIT] ?: 0.0,
                weeklyNetProfit = prefs[Keys.WEEKLY_NET_PROFIT] ?: 0.0,
                winGoalLockEnabled = prefs[Keys.WIN_GOAL_LOCK_ENABLED] ?: false,
                dailyWinGoalTarget = (prefs[Keys.DAILY_WIN_GOAL] ?: 0.0).coerceAtLeast(0.0),
                nightBanEnabled = prefs[Keys.NIGHT_BAN_ENABLED] ?: false,
                nightBanStartHour = (prefs[Keys.NIGHT_BAN_START_HOUR] ?: 22).coerceIn(0, 23),
                nightBanStartMinute = (prefs[Keys.NIGHT_BAN_START_MINUTE] ?: 0).coerceIn(0, 59),
                nightBanEndHour = (prefs[Keys.NIGHT_BAN_END_HOUR] ?: 6).coerceIn(0, 23),
                nightBanEndMinute = (prefs[Keys.NIGHT_BAN_END_MINUTE] ?: 0).coerceIn(0, 59),
                appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
                biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: false,
                pinHash = prefs[Keys.PIN_HASH] ?: "",
                tiltWarnLosses = (prefs[Keys.TILT_WARN_LOSSES] ?: 6).coerceIn(0, 50),
                hapticFeedbackEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
                audibleAlertOnStop = prefs[Keys.AUDIBLE_ALERT] ?: true,
                alertsWebhookEnabled = prefs[Keys.ALERTS_WEBHOOK_ENABLED] ?: false,
                webhookUrl = prefs[Keys.WEBHOOK_URL] ?: "",
                telegramBotToken = prefs[Keys.TELEGRAM_TOKEN] ?: "",
                telegramChatId = prefs[Keys.TELEGRAM_CHAT_ID] ?: "",
                activeBettingSystem = BettingSystemType.fromName(prefs[Keys.BETTING_SYSTEM] ?: BettingSystemType.MARTINGALE.name),
                backgroundRunEnabled = prefs[Keys.BACKGROUND_RUN_ENABLED] ?: true,
                alwaysKeepAliveBackground = prefs[Keys.ALWAYS_KEEP_ALIVE_BG] ?: false,
                keepScreenAwake = prefs[Keys.KEEP_SCREEN_AWAKE] ?: true,
                manualBetDelaySec = (prefs[Keys.MANUAL_BET_DELAY_SEC] ?: 0.0).coerceIn(0.0, 120.0),
                bigMultiplierSuggestionEnabled = prefs[Keys.BIG_MULT_SUGGEST_ENABLED] ?: true,
                trackedMultipliersCsv = prefs[Keys.TRACKED_MULTIPLIERS_CSV].let { raw ->
                    if (raw.isNullOrBlank() || raw == com.example.engine.BigMultiplierSuggestionState.LEGACY_DEFAULT_CSV) {
                        com.example.engine.BigMultiplierSuggestionState.DEFAULT_MULTIPLIERS_CSV
                    } else {
                        raw
                    }
                },
                miniAiAgentEnabled = prefs[Keys.MINI_AI_AGENT_ENABLED] ?: true,
                allowZeroBalanceBetting = prefs[Keys.ALLOW_ZERO_BALANCE_BET] ?: true,
                bigHitNotifyEnabled = prefs[Keys.BIG_HIT_NOTIFY_ENABLED] ?: true,
                bigHitMinMultiplier = (prefs[Keys.BIG_HIT_MIN_MULTIPLIER] ?: 50.0).coerceIn(2.0, 9900.0),
                bigHitSoundProfile = prefs[Keys.BIG_HIT_SOUND_PROFILE] ?: com.example.engine.AlertSoundProfile.CHIME.id,
                targetSoundProfile = prefs[Keys.TARGET_SOUND_PROFILE] ?: com.example.engine.AlertSoundProfile.CLASSIC_BELL.id,
                stopSoundProfile = prefs[Keys.STOP_SOUND_PROFILE] ?: com.example.engine.AlertSoundProfile.DOUBLE_BEEP.id,
                collapsedDrawerSections = prefs[Keys.COLLAPSED_DRAWER_SECTIONS]?.toSet() ?: emptySet(),
            )
        }

    suspend fun setDarkMode(enabled: Boolean) {
        context.diceBotDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setShowInrValue(enabled: Boolean) {
        context.diceBotDataStore.edit { it[Keys.SHOW_INR] = enabled }
    }

    suspend fun setShowUsdValue(enabled: Boolean) {
        context.diceBotDataStore.edit { it[Keys.SHOW_USD] = enabled }
    }

    suspend fun setHideHistoryTab(hidden: Boolean) {
        setTabHidden(DiceTab.HISTORY, hidden)
    }

    suspend fun setHideScriptTab(hidden: Boolean) {
        setTabHidden(DiceTab.SCRIPT, hidden)
    }

    suspend fun setTabHidden(tab: DiceTab, hidden: Boolean) {
        context.diceBotDataStore.edit { prefs ->
            val current = buildSet {
                prefs[Keys.HIDDEN_TABS]?.let { addAll(it) }
                if (prefs[Keys.HIDE_HISTORY] == true) add(DiceTab.HISTORY.id)
                if (prefs[Keys.HIDE_SCRIPT] == true) add(DiceTab.SCRIPT.id)
            }.toMutableSet()

            if (hidden) {
                // Keep at least 1 tab visible at all times
                if (current.size < DiceTab.entries.size - 1) {
                    current.add(tab.id)
                }
            } else {
                current.remove(tab.id)
            }
            prefs[Keys.HIDDEN_TABS] = current
            prefs[Keys.HIDE_HISTORY] = current.contains(DiceTab.HISTORY.id)
            prefs[Keys.HIDE_SCRIPT] = current.contains(DiceTab.SCRIPT.id)
        }
    }

    suspend fun setHideSliderAndChance(hidden: Boolean) {
        context.diceBotDataStore.edit { it[Keys.HIDE_SLIDER_CHANCE] = hidden }
    }

    suspend fun setBigMultiplierSuggestionEnabled(enabled: Boolean) {
        context.diceBotDataStore.edit { it[Keys.BIG_MULT_SUGGEST_ENABLED] = enabled }
    }

    suspend fun setTrackedMultipliersCsv(csv: String) {
        context.diceBotDataStore.edit { it[Keys.TRACKED_MULTIPLIERS_CSV] = csv }
    }

    suspend fun setMiniAiAgentEnabled(enabled: Boolean) {
        context.diceBotDataStore.edit { it[Keys.MINI_AI_AGENT_ENABLED] = enabled }
    }

    suspend fun setTiltWarnLosses(count: Int) {
        context.diceBotDataStore.edit { it[Keys.TILT_WARN_LOSSES] = count.coerceIn(0, 50) }
    }

    suspend fun setSelectedCoin(coin: SupportedCoin) {
        context.diceBotDataStore.edit { it[Keys.SELECTED_COIN] = coin.symbol }
    }

    suspend fun clearLegacyDemoBalanceIfNeeded() {
        context.diceBotDataStore.edit { prefs ->
            if (prefs[Keys.DEMO_BALANCE_CLEARED] != true) {
                prefs[Keys.DEMO_BALANCE_CLEARED] = true
                val existing = prefs[Keys.BALANCE]
                val hasToken = !prefs[Keys.SITE_TOKEN].isNullOrBlank()
                if (existing == null || (!hasToken && existing == 100.0)) {
                    prefs[Keys.BALANCE] = 0.0
                    prefs[Keys.REFERENCE_BALANCE] = 0.0
                }
            }
        }
    }

    suspend fun setBalance(balance: Double, updateReference: Boolean = false) {
        val safe = if (balance.isNaN() || balance.isInfinite()) 0.0 else balance.coerceAtLeast(0.0)
        context.diceBotDataStore.edit {
            it[Keys.DEMO_BALANCE_CLEARED] = true
            it[Keys.BALANCE] = safe
            if (updateReference) it[Keys.REFERENCE_BALANCE] = safe
        }
    }

    suspend fun setVaultedBalance(amount: Double) {
        val safe = if (amount.isNaN() || amount.isInfinite()) 0.0 else amount.coerceAtLeast(0.0)
        context.diceBotDataStore.edit { it[Keys.VAULTED_BALANCE] = safe }
    }

    suspend fun setReferenceBalance(referenceBalance: Double) {
        val safe = if (referenceBalance.isNaN() || referenceBalance.isInfinite()) 0.0 else referenceBalance.coerceAtLeast(0.0)
        context.diceBotDataStore.edit { it[Keys.REFERENCE_BALANCE] = safe }
    }

    suspend fun recordNetDelta(profitDelta: Double) {
        if (profitDelta.isNaN() || profitDelta.isInfinite()) return
        context.diceBotDataStore.edit {
            it[Keys.DAILY_NET_PROFIT] = (it[Keys.DAILY_NET_PROFIT] ?: 0.0) + profitDelta
            it[Keys.WEEKLY_NET_PROFIT] = (it[Keys.WEEKLY_NET_PROFIT] ?: 0.0) + profitDelta
        }
    }

    suspend fun resetDailyWeeklyNet() {
        context.diceBotDataStore.edit {
            it[Keys.DAILY_NET_PROFIT] = 0.0
            it[Keys.WEEKLY_NET_PROFIT] = 0.0
        }
    }

    suspend fun transferToVault(amount: Double) {
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) return
        context.diceBotDataStore.edit {
            val bal = (it[Keys.BALANCE] ?: 0.0).coerceAtLeast(0.0)
            val safeAmt = amount.coerceAtMost(bal)
            it[Keys.BALANCE] = (bal - safeAmt).coerceAtLeast(0.0)
            it[Keys.VAULTED_BALANCE] = (it[Keys.VAULTED_BALANCE] ?: 0.0) + safeAmt
        }
    }

    suspend fun updateSiteConfig(
        platform: SitePlatformAdapter,
        domain: String,
        token: String,
        houseEdgePercent: Double,
        betDelayMs: Long,
    ) {
        context.diceBotDataStore.edit {
            it[Keys.SITE_PLATFORM] = platform.name
            it[Keys.SITE_DOMAIN] = domain.trim().ifEmpty { platform.defaultDomain }
            it[Keys.SITE_TOKEN] = token.trim()
            it[Keys.HOUSE_EDGE] = houseEdgePercent.coerceIn(0.0, 10.0)
            it[Keys.BET_DELAY_MS] = betDelayMs.coerceIn(25L, 5000L)
        }
    }

    suspend fun updateAutoVaultConfig(enabled: Boolean, targetBalance: Double, vaultAmount: Double) {
        val safeTarget = if (targetBalance.isNaN() || targetBalance.isInfinite()) 0.0 else targetBalance.coerceAtLeast(0.0)
        val safeAmt = if (vaultAmount.isNaN() || vaultAmount.isInfinite()) 0.0 else vaultAmount.coerceAtLeast(0.0)
        context.diceBotDataStore.edit {
            it[Keys.AUTO_VAULT_ENABLED] = enabled
            it[Keys.AUTO_VAULT_TARGET_BALANCE] = safeTarget
            it[Keys.AUTO_VAULT_FIXED_AMOUNT] = safeAmt
        }
    }

    suspend fun setRotateSeedOnNewSession(enabled: Boolean) {
        context.diceBotDataStore.edit { it[Keys.ROTATE_SEED_NEW_SESSION] = enabled }
    }

    suspend fun setDrawerSectionCollapsed(sectionKey: String, collapsed: Boolean) {
        context.diceBotDataStore.edit { prefs ->
            val current = (prefs[Keys.COLLAPSED_DRAWER_SECTIONS] ?: emptySet()).toMutableSet()
            if (collapsed) current.add(sectionKey) else current.remove(sectionKey)
            prefs[Keys.COLLAPSED_DRAWER_SECTIONS] = current
        }
    }

    suspend fun setDrawerSectionsCollapsed(sectionKeys: Collection<String>, collapsed: Boolean) {
        context.diceBotDataStore.edit { prefs ->
            val current = (prefs[Keys.COLLAPSED_DRAWER_SECTIONS] ?: emptySet()).toMutableSet()
            if (collapsed) current.addAll(sectionKeys) else current.removeAll(sectionKeys.toSet())
            prefs[Keys.COLLAPSED_DRAWER_SECTIONS] = current
        }
    }

    suspend fun updateExtendedGuards(
        bankrollFloor: Double,
        trailingStopEnabled: Boolean,
        trailingStopPullbackPercent: Int,
        dailyMaxLoss: Double,
        weeklyMaxLoss: Double,
        winGoalLockEnabled: Boolean,
        dailyWinGoalTarget: Double,
    ) {
        context.diceBotDataStore.edit {
            it[Keys.BANKROLL_FLOOR] = bankrollFloor.coerceAtLeast(0.0)
            it[Keys.TRAILING_STOP_ENABLED] = trailingStopEnabled
            it[Keys.TRAILING_STOP_PULLBACK] = trailingStopPullbackPercent.coerceIn(5, 90)
            it[Keys.DAILY_MAX_LOSS] = dailyMaxLoss.coerceAtLeast(0.0)
            it[Keys.WEEKLY_MAX_LOSS] = weeklyMaxLoss.coerceAtLeast(0.0)
            it[Keys.WIN_GOAL_LOCK_ENABLED] = winGoalLockEnabled
            it[Keys.DAILY_WIN_GOAL] = dailyWinGoalTarget.coerceAtLeast(0.0)
        }
    }

    suspend fun updateFeedbackSettings(
        tiltWarnLosses: Int,
        hapticEnabled: Boolean,
        audibleAlert: Boolean,
    ) {
        context.diceBotDataStore.edit {
            it[Keys.TILT_WARN_LOSSES] = tiltWarnLosses.coerceIn(0, 50)
            it[Keys.HAPTIC_ENABLED] = hapticEnabled
            it[Keys.AUDIBLE_ALERT] = audibleAlert
        }
    }

    suspend fun setAllowZeroBalanceBetting(enabled: Boolean) {
        context.diceBotDataStore.edit { it[Keys.ALLOW_ZERO_BALANCE_BET] = enabled }
    }

    suspend fun updateAlertSoundAndBigHit(
        bigHitNotifyEnabled: Boolean,
        bigHitMinMultiplier: Double,
        bigHitSoundProfile: String,
        targetSoundProfile: String,
        stopSoundProfile: String,
    ) {
        val safeMult = if (bigHitMinMultiplier.isNaN() || bigHitMinMultiplier.isInfinite()) {
            50.0
        } else {
            bigHitMinMultiplier.coerceIn(2.0, 9900.0)
        }
        context.diceBotDataStore.edit {
            it[Keys.BIG_HIT_NOTIFY_ENABLED] = bigHitNotifyEnabled
            it[Keys.BIG_HIT_MIN_MULTIPLIER] = safeMult
            it[Keys.BIG_HIT_SOUND_PROFILE] = bigHitSoundProfile
            it[Keys.TARGET_SOUND_PROFILE] = targetSoundProfile
            it[Keys.STOP_SOUND_PROFILE] = stopSoundProfile
        }
    }

    suspend fun updateWebhookAlerts(
        enabled: Boolean,
        webhookUrl: String,
        telegramToken: String,
        telegramChatId: String,
    ) {
        context.diceBotDataStore.edit {
            it[Keys.ALERTS_WEBHOOK_ENABLED] = enabled
            it[Keys.WEBHOOK_URL] = webhookUrl.trim()
            it[Keys.TELEGRAM_TOKEN] = telegramToken.trim()
            it[Keys.TELEGRAM_CHAT_ID] = telegramChatId.trim()
        }
    }

    suspend fun setActiveBettingSystem(system: BettingSystemType) {
        context.diceBotDataStore.edit { it[Keys.BETTING_SYSTEM] = system.name }
    }

    suspend fun updateBackgroundRunConfig(
        backgroundRunEnabled: Boolean,
        keepScreenAwake: Boolean,
        alwaysKeepAliveBackground: Boolean = false,
    ) {
        context.diceBotDataStore.edit {
            it[Keys.BACKGROUND_RUN_ENABLED] = backgroundRunEnabled
            it[Keys.KEEP_SCREEN_AWAKE] = keepScreenAwake
            it[Keys.ALWAYS_KEEP_ALIVE_BG] = alwaysKeepAliveBackground
        }
    }

    suspend fun setManualBetDelaySec(seconds: Double) {
        val safe = if (seconds.isNaN() || seconds.isInfinite()) 0.0 else seconds.coerceIn(0.0, 120.0)
        context.diceBotDataStore.edit { it[Keys.MANUAL_BET_DELAY_SEC] = safe }
    }

    suspend fun updateSafetySettings(
        maxBetLimit: Double,
        globalStopLoss: Double,
        maxLossStreakStop: Int,
        confirmHighBets: Boolean,
        betDelayMs: Long,
        manualBetDelaySec: Double,
    ) {
        val safeManualSec = if (manualBetDelaySec.isNaN() || manualBetDelaySec.isInfinite()) 0.0 else manualBetDelaySec.coerceIn(0.0, 120.0)
        context.diceBotDataStore.edit { prefs ->
            prefs[Keys.MAX_BET_LIMIT] = maxBetLimit.coerceAtLeast(0.0)
            prefs[Keys.GLOBAL_STOP_LOSS] = globalStopLoss.coerceAtLeast(0.0)
            prefs[Keys.MAX_LOSS_STREAK_STOP] = maxLossStreakStop.coerceAtLeast(0)
            prefs[Keys.CONFIRM_HIGH_BETS] = confirmHighBets
            prefs[Keys.BET_DELAY_MS] = betDelayMs.coerceIn(25L, 5000L)
            prefs[Keys.MANUAL_BET_DELAY_SEC] = safeManualSec
        }
    }

    suspend fun setTargetCooldownEnabled(enabled: Boolean) {
        context.diceBotDataStore.edit { it[Keys.TARGET_COOLDOWN_ENABLED] = enabled }
    }

    suspend fun setBelow80CooldownEnabled(enabled: Boolean) {
        context.diceBotDataStore.edit { it[Keys.BELOW_80_COOLDOWN_ENABLED] = enabled }
    }

    suspend fun setCooldownHours(hours: Int) {
        setCooldownDuration(hours, 0)
    }

    suspend fun setCooldownDuration(hours: Int, minutes: Int) {
        val safeH = hours.coerceIn(0, 72)
        var safeM = minutes.coerceIn(0, 59)
        if (safeH == 0 && safeM == 0) safeM = 1
        context.diceBotDataStore.edit {
            it[Keys.COOLDOWN_HOURS] = safeH
            it[Keys.COOLDOWN_MINUTES] = safeM
        }
    }

    suspend fun activateCooldown(untilEpochMs: Long, reason: String) {
        context.diceBotDataStore.edit {
            it[Keys.COOLDOWN_UNTIL_MS] = untilEpochMs
            it[Keys.COOLDOWN_REASON] = reason
        }
    }

    suspend fun setPlayWithTenPercent(enabled: Boolean) {
        context.diceBotDataStore.edit { it[Keys.PLAY_WITH_10_PERCENT] = enabled }
    }

    suspend fun setNightBanConfig(
        enabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
    ) {
        context.diceBotDataStore.edit {
            it[Keys.NIGHT_BAN_ENABLED] = enabled
            it[Keys.NIGHT_BAN_START_HOUR] = startHour.coerceIn(0, 23)
            it[Keys.NIGHT_BAN_START_MINUTE] = startMinute.coerceIn(0, 59)
            it[Keys.NIGHT_BAN_END_HOUR] = endHour.coerceIn(0, 23)
            it[Keys.NIGHT_BAN_END_MINUTE] = endMinute.coerceIn(0, 59)
        }
    }

    suspend fun setAppLockConfig(
        enabled: Boolean,
        biometricEnabled: Boolean,
        pinHash: String? = null,
    ) {
        context.diceBotDataStore.edit {
            it[Keys.APP_LOCK_ENABLED] = enabled
            it[Keys.BIOMETRIC_LOCK_ENABLED] = biometricEnabled
            if (pinHash != null) it[Keys.PIN_HASH] = pinHash
        }
    }

    suspend fun loadPersistedPlayStateJson(): String? {
        return context.diceBotDataStore.data
            .catch { ex -> if (ex is IOException) emit(emptyPreferences()) else throw ex }
            .map { it[Keys.PERSISTED_PLAY_STATE_JSON] }
            .firstOrNull()
    }

    suspend fun savePersistedPlayStateJson(json: String) {
        context.diceBotDataStore.edit { prefs ->
            prefs[Keys.PERSISTED_PLAY_STATE_JSON] = json
        }
    }

    suspend fun resetAppSettings(preserveSiteAndAlerts: Boolean = true) {
        context.diceBotDataStore.edit { prefs ->
            val savedPlatform = prefs[Keys.SITE_PLATFORM]
            val savedDomain = prefs[Keys.SITE_DOMAIN]
            val savedToken = prefs[Keys.SITE_TOKEN]
            val savedCoin = prefs[Keys.SELECTED_COIN]
            val savedBalance = prefs[Keys.BALANCE]
            val savedReferenceBalance = prefs[Keys.REFERENCE_BALANCE]
            val savedVaultedBalance = prefs[Keys.VAULTED_BALANCE]
            val savedWebhook = prefs[Keys.WEBHOOK_URL]
            val savedTgToken = prefs[Keys.TELEGRAM_TOKEN]
            val savedTgChatId = prefs[Keys.TELEGRAM_CHAT_ID]

            prefs.clear()
            prefs[Keys.DEMO_BALANCE_CLEARED] = true

            if (preserveSiteAndAlerts) {
                if (!savedPlatform.isNullOrBlank()) prefs[Keys.SITE_PLATFORM] = savedPlatform
                if (!savedDomain.isNullOrBlank()) prefs[Keys.SITE_DOMAIN] = savedDomain
                if (!savedToken.isNullOrBlank()) prefs[Keys.SITE_TOKEN] = savedToken
                if (!savedCoin.isNullOrBlank()) prefs[Keys.SELECTED_COIN] = savedCoin
                if (savedBalance != null) prefs[Keys.BALANCE] = savedBalance
                if (savedReferenceBalance != null) prefs[Keys.REFERENCE_BALANCE] = savedReferenceBalance
                if (savedVaultedBalance != null) prefs[Keys.VAULTED_BALANCE] = savedVaultedBalance
                if (!savedWebhook.isNullOrBlank()) prefs[Keys.WEBHOOK_URL] = savedWebhook
                if (!savedTgToken.isNullOrBlank()) prefs[Keys.TELEGRAM_TOKEN] = savedTgToken
                if (!savedTgChatId.isNullOrBlank()) prefs[Keys.TELEGRAM_CHAT_ID] = savedTgChatId
            }
        }
    }
}
