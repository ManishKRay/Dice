package com.example.data

import android.content.Context
import com.example.engine.AlertSoundProfile
import com.example.engine.BigMultiplierSuggestionState

/**
 * Ultra-fast synchronous SharedPreferences mirror cache so DiceBot opens on frame 0
 * with the user's exact last saved play settings, theme, coin, balance, hidden tabs,
 * drawer open section/collapse states, auto-vault target/amount, custom suggestion rules,
 * and custom profiles without waiting for asynchronous Jetpack DataStore disk reads.
 */
class FastSettingsCache(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadPersistedPlayStateJson(): String? = prefs.getString(KEY_PLAY_STATE_JSON, null)

    fun savePersistedPlayStateJson(json: String) {
        prefs.edit().putString(KEY_PLAY_STATE_JSON, json).apply()
    }

    fun clearPersistedPlayState() {
        prefs.edit().remove(KEY_PLAY_STATE_JSON).apply()
    }

    fun loadCustomGapMultipliersCsv(): String = prefs.getString(KEY_CUSTOM_GAP_MULTIPLIERS, "") ?: ""

    fun saveCustomGapMultipliersCsv(csv: String) {
        prefs.edit().putString(KEY_CUSTOM_GAP_MULTIPLIERS, csv).apply()
    }

    fun loadTrackedGapMultipliersCsv(): String? = prefs.getString(KEY_TRACKED_GAP_MULTIPLIERS, null)

    fun saveTrackedGapMultipliersCsv(csv: String) {
        prefs.edit().putString(KEY_TRACKED_GAP_MULTIPLIERS, csv).apply()
    }

    fun loadGapAlertFactor(): Double {
        val bits = prefs.getLong(KEY_GAP_ALERT_FACTOR_BITS, java.lang.Double.doubleToRawLongBits(2.5))
        val value = java.lang.Double.longBitsToDouble(bits)
        return if (value.isFinite()) value.coerceIn(1.1, 10.0) else 2.5
    }

    fun saveGapAlertFactor(factor: Double) {
        val safe = if (factor.isFinite()) factor.coerceIn(1.1, 10.0) else 2.5
        prefs.edit().putLong(KEY_GAP_ALERT_FACTOR_BITS, java.lang.Double.doubleToRawLongBits(safe)).apply()
    }

    fun loadCustomSuggestionRulesJson(): String? = prefs.getString(KEY_SUGGESTION_RULES_JSON, null)

    fun saveCustomSuggestionRulesJson(json: String) {
        prefs.edit().putString(KEY_SUGGESTION_RULES_JSON, json).apply()
    }

    fun loadGoalPlanJson(): String? = prefs.getString(KEY_GOAL_PLAN_JSON, null)

    fun saveGoalPlanJson(json: String) {
        prefs.edit().putString(KEY_GOAL_PLAN_JSON, json).apply()
    }

    fun isLegacyDemoCleared(): Boolean = prefs.getBoolean(KEY_LEGACY_DEMO_CLEARED, false)

    fun markLegacyDemoCleared() {
        prefs.edit().putBoolean(KEY_LEGACY_DEMO_CLEARED, true).apply()
    }

    fun loadCachedAppSettings(): AppSettings {
        if (!prefs.getBoolean(KEY_HAS_SETTINGS_SNAPSHOT, false)) {
            return AppSettings()
        }
        val hiddenSet = prefs.getStringSet(KEY_HIDDEN_TABS, emptySet())?.toSet() ?: emptySet()
        val collapsedSet = prefs.getStringSet(KEY_COLLAPSED_DRAWER_SECTIONS, emptySet())?.toSet() ?: emptySet()
        return AppSettings(
            isDarkMode = prefs.getBoolean(KEY_DARK_MODE, true),
            showInrValue = prefs.getBoolean(KEY_SHOW_INR, true),
            showUsdValue = prefs.getBoolean(KEY_SHOW_USD, true),
            hideHistoryTab = hiddenSet.contains(DiceTab.HISTORY.id),
            hideScriptTab = hiddenSet.contains(DiceTab.SCRIPT.id),
            hiddenTabs = hiddenSet,
            hideSliderAndChance = prefs.getBoolean(KEY_HIDE_SLIDER, false),
            selectedCoin = SupportedCoin.fromSymbol(prefs.getString(KEY_COIN, SupportedCoin.USDT.symbol) ?: SupportedCoin.USDT.symbol),
            balance = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_BALANCE_BITS, 0L)).coerceAtLeast(0.0),
            referenceBalance = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_REF_BALANCE_BITS, 0L)).coerceAtLeast(0.0),
            vaultedBalance = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_VAULTED_BITS, 0L)).coerceAtLeast(0.0),
            sitePlatform = SitePlatformAdapter.fromName(prefs.getString(KEY_SITE_PLATFORM, SitePlatformAdapter.STAKE.name) ?: SitePlatformAdapter.STAKE.name),
            siteDomain = prefs.getString(KEY_SITE_DOMAIN, "https://stake.ac") ?: "https://stake.ac",
            siteAccessToken = prefs.getString(KEY_SITE_TOKEN, "") ?: "",
            houseEdgePercent = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_HOUSE_EDGE_BITS, java.lang.Double.doubleToRawLongBits(1.0))).coerceIn(0.0, 10.0),
            autoVaultEnabled = prefs.getBoolean(KEY_AUTO_VAULT_ENABLED, false),
            autoVaultTargetBalance = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_AUTO_VAULT_TARGET_BAL_BITS, 0L)).coerceAtLeast(0.0),
            autoVaultFixedAmount = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_AUTO_VAULT_FIXED_AMT_BITS, 0L)).coerceAtLeast(0.0),
            rotateSeedOnNewSession = prefs.getBoolean(KEY_ROTATE_SEED_NEW_SESSION, false),
            bigMultiplierSuggestionEnabled = prefs.getBoolean(KEY_BIG_MULT_ENABLED, true),
            trackedMultipliersCsv = prefs.getString(KEY_TRACKED_MULT_CSV, BigMultiplierSuggestionState.DEFAULT_MULTIPLIERS_CSV)
                ?: BigMultiplierSuggestionState.DEFAULT_MULTIPLIERS_CSV,
            miniAiAgentEnabled = prefs.getBoolean(KEY_MINI_AI_ENABLED, true),
            allowZeroBalanceBetting = prefs.getBoolean(KEY_ALLOW_ZERO_BET, true),
            bigHitNotifyEnabled = prefs.getBoolean(KEY_BIG_HIT_NOTIFY, true),
            bigHitMinMultiplier = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_BIG_HIT_MULT_BITS, java.lang.Double.doubleToRawLongBits(50.0))).coerceIn(2.0, 9900.0),
            bigHitSoundProfile = prefs.getString(KEY_BIG_HIT_SOUND, AlertSoundProfile.CHIME.id) ?: AlertSoundProfile.CHIME.id,
            targetSoundProfile = prefs.getString(KEY_TARGET_SOUND, AlertSoundProfile.CLASSIC_BELL.id) ?: AlertSoundProfile.CLASSIC_BELL.id,
            stopSoundProfile = prefs.getString(KEY_STOP_SOUND, AlertSoundProfile.DOUBLE_BEEP.id) ?: AlertSoundProfile.DOUBLE_BEEP.id,
            hapticFeedbackEnabled = prefs.getBoolean(KEY_HAPTIC, true),
            audibleAlertOnStop = prefs.getBoolean(KEY_AUDIBLE, true),
            collapsedDrawerSections = collapsedSet,
        )
    }

    fun saveAppSettingsSnapshot(s: AppSettings) {
        prefs.edit()
            .putBoolean(KEY_HAS_SETTINGS_SNAPSHOT, true)
            .putBoolean(KEY_DARK_MODE, s.isDarkMode)
            .putBoolean(KEY_SHOW_INR, s.showInrValue)
            .putBoolean(KEY_SHOW_USD, s.showUsdValue)
            .putStringSet(KEY_HIDDEN_TABS, s.hiddenTabs)
            .putBoolean(KEY_HIDE_SLIDER, s.hideSliderAndChance)
            .putString(KEY_COIN, s.selectedCoin.symbol)
            .putLong(KEY_BALANCE_BITS, java.lang.Double.doubleToRawLongBits(s.balance))
            .putLong(KEY_REF_BALANCE_BITS, java.lang.Double.doubleToRawLongBits(s.referenceBalance))
            .putLong(KEY_VAULTED_BITS, java.lang.Double.doubleToRawLongBits(s.vaultedBalance))
            .putString(KEY_SITE_PLATFORM, s.sitePlatform.name)
            .putString(KEY_SITE_DOMAIN, s.siteDomain)
            .putString(KEY_SITE_TOKEN, s.siteAccessToken)
            .putLong(KEY_HOUSE_EDGE_BITS, java.lang.Double.doubleToRawLongBits(s.houseEdgePercent))
            .putBoolean(KEY_AUTO_VAULT_ENABLED, s.autoVaultEnabled)
            .putLong(KEY_AUTO_VAULT_TARGET_BAL_BITS, java.lang.Double.doubleToRawLongBits(s.autoVaultTargetBalance))
            .putLong(KEY_AUTO_VAULT_FIXED_AMT_BITS, java.lang.Double.doubleToRawLongBits(s.autoVaultFixedAmount))
            .putBoolean(KEY_ROTATE_SEED_NEW_SESSION, s.rotateSeedOnNewSession)
            .putBoolean(KEY_BIG_MULT_ENABLED, s.bigMultiplierSuggestionEnabled)
            .putString(KEY_TRACKED_MULT_CSV, s.trackedMultipliersCsv)
            .putBoolean(KEY_MINI_AI_ENABLED, s.miniAiAgentEnabled)
            .putBoolean(KEY_ALLOW_ZERO_BET, s.allowZeroBalanceBetting)
            .putBoolean(KEY_BIG_HIT_NOTIFY, s.bigHitNotifyEnabled)
            .putLong(KEY_BIG_HIT_MULT_BITS, java.lang.Double.doubleToRawLongBits(s.bigHitMinMultiplier))
            .putString(KEY_BIG_HIT_SOUND, s.bigHitSoundProfile)
            .putString(KEY_TARGET_SOUND, s.targetSoundProfile)
            .putString(KEY_STOP_SOUND, s.stopSoundProfile)
            .putBoolean(KEY_HAPTIC, s.hapticFeedbackEnabled)
            .putBoolean(KEY_AUDIBLE, s.audibleAlertOnStop)
            .putStringSet(KEY_COLLAPSED_DRAWER_SECTIONS, s.collapsedDrawerSections)
            .apply()
    }

    fun clearAllSettingsSnapshot(preserveRules: Boolean = true) {
        val savedRules = if (preserveRules) loadCustomSuggestionRulesJson() else null
        prefs.edit().clear().apply()
        prefs.edit().putBoolean(KEY_LEGACY_DEMO_CLEARED, true).apply()
        if (!savedRules.isNullOrBlank()) {
            saveCustomSuggestionRulesJson(savedRules)
        }
    }

    private companion object {
        const val PREFS_NAME = "dicebot_fast_cache_v1"
        const val KEY_PLAY_STATE_JSON = "play_state_json"
        const val KEY_CUSTOM_GAP_MULTIPLIERS = "custom_gap_multipliers_csv"
        const val KEY_TRACKED_GAP_MULTIPLIERS = "tracked_gap_multipliers_csv_v2"
        const val KEY_GOAL_PLAN_JSON = "goal_plan_json_v1"
        const val KEY_GAP_ALERT_FACTOR_BITS = "gap_alert_factor_bits"
        const val KEY_SUGGESTION_RULES_JSON = "suggestion_rules_json"
        const val KEY_LEGACY_DEMO_CLEARED = "legacy_demo_cleared"
        const val KEY_HAS_SETTINGS_SNAPSHOT = "has_snapshot"
        const val KEY_DARK_MODE = "dark_mode"
        const val KEY_SHOW_INR = "show_inr"
        const val KEY_SHOW_USD = "show_usd"
        const val KEY_HIDDEN_TABS = "hidden_tabs"
        const val KEY_HIDE_SLIDER = "hide_slider"
        const val KEY_COIN = "coin"
        const val KEY_BALANCE_BITS = "balance_bits"
        const val KEY_REF_BALANCE_BITS = "ref_balance_bits"
        const val KEY_VAULTED_BITS = "vaulted_bits"
        const val KEY_SITE_PLATFORM = "site_platform"
        const val KEY_SITE_DOMAIN = "site_domain"
        const val KEY_SITE_TOKEN = "site_token"
        const val KEY_HOUSE_EDGE_BITS = "house_edge_bits"
        const val KEY_AUTO_VAULT_ENABLED = "auto_vault_enabled"
        const val KEY_AUTO_VAULT_TARGET_BAL_BITS = "auto_vault_target_bal_bits"
        const val KEY_AUTO_VAULT_FIXED_AMT_BITS = "auto_vault_fixed_amt_bits"
        const val KEY_ROTATE_SEED_NEW_SESSION = "rotate_seed_new_session"
        const val KEY_BIG_MULT_ENABLED = "big_mult_enabled"
        const val KEY_TRACKED_MULT_CSV = "tracked_mult_csv"
        const val KEY_MINI_AI_ENABLED = "mini_ai_enabled"
        const val KEY_ALLOW_ZERO_BET = "allow_zero_bet"
        const val KEY_BIG_HIT_NOTIFY = "big_hit_notify"
        const val KEY_BIG_HIT_MULT_BITS = "big_hit_mult_bits"
        const val KEY_BIG_HIT_SOUND = "big_hit_sound"
        const val KEY_TARGET_SOUND = "target_sound"
        const val KEY_STOP_SOUND = "stop_sound"
        const val KEY_HAPTIC = "haptic"
        const val KEY_AUDIBLE = "audible"
        const val KEY_COLLAPSED_DRAWER_SECTIONS = "collapsed_drawer_sections"
    }
}
