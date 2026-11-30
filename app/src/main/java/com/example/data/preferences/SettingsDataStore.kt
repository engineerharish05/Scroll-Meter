package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppSettings
import com.example.domain.model.ConfidenceLevel
import com.example.domain.model.ForegroundBlockerMode
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.SocialMediaApp
import com.example.domain.model.ThemePreference
import com.example.domain.model.VideoQualityPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.scrollMeterDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "scrollmeter_settings"
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val TRACKING_PAUSED = booleanPreferencesKey("tracking_paused")
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val MIN_CONFIDENCE = stringPreferencesKey("min_confidence")
        val OVERLAY_ENABLED = booleanPreferencesKey("overlay_enabled")
        val OVERLAY_EXPANDED = booleanPreferencesKey("overlay_expanded")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val OVERLAY_HIDDEN_UNTIL = longPreferencesKey("overlay_hidden_until")
        val OVERLAY_POS_X = intPreferencesKey("overlay_pos_x")
        val OVERLAY_POS_Y = intPreferencesKey("overlay_pos_y")
        val OVERLAY_SNAP_TO_EDGE = booleanPreferencesKey("overlay_snap_to_edge")
        val ENABLED_PLATFORMS = stringSetPreferencesKey("enabled_platforms")
        val OVERLAY_PLATFORMS = stringSetPreferencesKey("overlay_platforms")
        val WARNING_THRESHOLD_PCT = intPreferencesKey("warning_threshold_pct")
        val EMERGENCY_OVERRIDE_ENABLED = booleanPreferencesKey("emergency_override_enabled")
        val EMERGENCY_OVERRIDE_UNTIL = longPreferencesKey("emergency_override_until")
        val FOREGROUND_BLOCKER_ENABLED = booleanPreferencesKey("foreground_blocker_enabled")
        val FOREGROUND_BLOCKER_MODE = stringPreferencesKey("foreground_blocker_mode")
        val INFINITE_SCROLL_BURST_THRESHOLD = intPreferencesKey("infinite_scroll_burst_threshold")
        val FOREGROUND_BLOCKER_APPS = stringSetPreferencesKey("foreground_blocker_apps")
        val FOREGROUND_SNOOZE_UNTIL = longPreferencesKey("foreground_snooze_until")
        val DAILY_DETOX_GOAL_MIN = intPreferencesKey("daily_detox_goal_min")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val HIDE_EXACT_SHARE = booleanPreferencesKey("hide_exact_share")
        val DATA_USAGE_TRACKING_ENABLED = booleanPreferencesKey("data_usage_tracking_enabled")
        val VIDEO_QUALITY_PRESET = stringPreferencesKey("video_quality_preset")
    }

    val settingsFlow: Flow<AppSettings> = context.scrollMeterDataStore.data.map { prefs ->
        val defaultPlatforms = ShortVideoPlatform.entries.map { it.name }.toSet()
        val defaultGuardedSocialApps = SocialMediaApp.defaultGuardedApps.map { it.name }.toSet()
        AppSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            trackingPaused = prefs[Keys.TRACKING_PAUSED] ?: false,
            themePreference = prefs[Keys.THEME_PREFERENCE]
                ?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() }
                ?: ThemePreference.SYSTEM,
            minConfidenceThreshold = prefs[Keys.MIN_CONFIDENCE]
                ?.let { runCatching { ConfidenceLevel.valueOf(it) }.getOrNull() }
                ?: ConfidenceLevel.MEDIUM,
            overlayEnabled = prefs[Keys.OVERLAY_ENABLED] ?: false,
            overlayExpandedMode = prefs[Keys.OVERLAY_EXPANDED] ?: false,
            overlayOpacity = (prefs[Keys.OVERLAY_OPACITY] ?: 0.92f).coerceIn(0.35f, 1.0f),
            overlayTemporarilyHiddenUntil = prefs[Keys.OVERLAY_HIDDEN_UNTIL] ?: 0L,
            overlayPosX = prefs[Keys.OVERLAY_POS_X] ?: -1,
            overlayPosY = prefs[Keys.OVERLAY_POS_Y] ?: -1,
            overlaySnapToEdge = prefs[Keys.OVERLAY_SNAP_TO_EDGE] ?: true,
            enabledPlatforms = (prefs[Keys.ENABLED_PLATFORMS] ?: defaultPlatforms)
                .mapNotNull { runCatching { ShortVideoPlatform.valueOf(it) }.getOrNull() }
                .toSet(),
            overlayVisiblePlatforms = (prefs[Keys.OVERLAY_PLATFORMS] ?: defaultPlatforms)
                .mapNotNull { runCatching { ShortVideoPlatform.valueOf(it) }.getOrNull() }
                .toSet(),
            warningThresholdPercent = (prefs[Keys.WARNING_THRESHOLD_PCT] ?: 80).coerceIn(50, 95),
            emergencyOverrideEnabled = prefs[Keys.EMERGENCY_OVERRIDE_ENABLED] ?: true,
            emergencyOverrideUntil = prefs[Keys.EMERGENCY_OVERRIDE_UNTIL] ?: 0L,
            foregroundBlockerEnabled = prefs[Keys.FOREGROUND_BLOCKER_ENABLED] ?: false,
            foregroundBlockerMode = prefs[Keys.FOREGROUND_BLOCKER_MODE]
                ?.let { runCatching { ForegroundBlockerMode.valueOf(it) }.getOrNull() }
                ?: ForegroundBlockerMode.AFTER_SCROLL_BURST,
            infiniteScrollBurstThreshold = (prefs[Keys.INFINITE_SCROLL_BURST_THRESHOLD] ?: 10).coerceIn(3, 50),
            foregroundBlockerApps = (prefs[Keys.FOREGROUND_BLOCKER_APPS] ?: defaultGuardedSocialApps)
                .mapNotNull { runCatching { SocialMediaApp.valueOf(it) }.getOrNull() }
                .toSet(),
            foregroundSnoozeUntilMillis = prefs[Keys.FOREGROUND_SNOOZE_UNTIL] ?: 0L,
            dailyDetoxGoalMinutes = prefs[Keys.DAILY_DETOX_GOAL_MIN] ?: 60,
            displayName = prefs[Keys.DISPLAY_NAME] ?: "",
            hideExactBreakdownOnShare = prefs[Keys.HIDE_EXACT_SHARE] ?: false,
            dataUsageTrackingEnabled = prefs[Keys.DATA_USAGE_TRACKING_ENABLED] ?: false,
            videoQualityPreset = prefs[Keys.VIDEO_QUALITY_PRESET]
                ?.let { runCatching { VideoQualityPreset.valueOf(it) }.getOrNull() }
                ?: VideoQualityPreset.STANDARD
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.scrollMeterDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setTrackingPaused(paused: Boolean) {
        context.scrollMeterDataStore.edit { it[Keys.TRACKING_PAUSED] = paused }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.scrollMeterDataStore.edit { it[Keys.THEME_PREFERENCE] = theme.name }
    }

    suspend fun setMinConfidenceThreshold(level: ConfidenceLevel) {
        context.scrollMeterDataStore.edit { it[Keys.MIN_CONFIDENCE] = level.name }
    }

    suspend fun setOverlayEnabled(enabled: Boolean) {
        context.scrollMeterDataStore.edit { it[Keys.OVERLAY_ENABLED] = enabled }
    }

    suspend fun setOverlayExpandedMode(expanded: Boolean) {
        context.scrollMeterDataStore.edit { it[Keys.OVERLAY_EXPANDED] = expanded }
    }

    suspend fun setOverlayOpacity(opacity: Float) {
        context.scrollMeterDataStore.edit { it[Keys.OVERLAY_OPACITY] = opacity.coerceIn(0.35f, 1.0f) }
    }

    suspend fun setOverlayHiddenUntil(untilMillis: Long) {
        context.scrollMeterDataStore.edit { it[Keys.OVERLAY_HIDDEN_UNTIL] = untilMillis }
    }

    suspend fun setOverlayPosition(x: Int, y: Int) {
        context.scrollMeterDataStore.edit {
            it[Keys.OVERLAY_POS_X] = x
            it[Keys.OVERLAY_POS_Y] = y
        }
    }

    suspend fun setOverlaySnapToEdge(snap: Boolean) {
        context.scrollMeterDataStore.edit { it[Keys.OVERLAY_SNAP_TO_EDGE] = snap }
    }

    suspend fun setPlatformEnabled(platform: ShortVideoPlatform, enabled: Boolean) {
        context.scrollMeterDataStore.edit { prefs ->
            val current = (prefs[Keys.ENABLED_PLATFORMS]
                ?: ShortVideoPlatform.entries.map { it.name }.toSet()).toMutableSet()
            if (enabled) current.add(platform.name) else current.remove(platform.name)
            prefs[Keys.ENABLED_PLATFORMS] = current
        }
    }

    suspend fun setOverlayPlatformVisible(platform: ShortVideoPlatform, visible: Boolean) {
        context.scrollMeterDataStore.edit { prefs ->
            val current = (prefs[Keys.OVERLAY_PLATFORMS]
                ?: ShortVideoPlatform.entries.map { it.name }.toSet()).toMutableSet()
            if (visible) current.add(platform.name) else current.remove(platform.name)
            prefs[Keys.OVERLAY_PLATFORMS] = current
        }
    }

    suspend fun setWarningThresholdPercent(percent: Int) {
        context.scrollMeterDataStore.edit { it[Keys.WARNING_THRESHOLD_PCT] = percent.coerceIn(50, 95) }
    }

    suspend fun setEmergencyOverrideEnabled(enabled: Boolean) {
        context.scrollMeterDataStore.edit { it[Keys.EMERGENCY_OVERRIDE_ENABLED] = enabled }
    }

    suspend fun setEmergencyOverrideUntil(untilMillis: Long) {
        context.scrollMeterDataStore.edit { it[Keys.EMERGENCY_OVERRIDE_UNTIL] = untilMillis }
    }

    suspend fun setForegroundBlockerEnabled(enabled: Boolean) {
        context.scrollMeterDataStore.edit { it[Keys.FOREGROUND_BLOCKER_ENABLED] = enabled }
    }

    suspend fun setForegroundBlockerMode(mode: ForegroundBlockerMode) {
        context.scrollMeterDataStore.edit { it[Keys.FOREGROUND_BLOCKER_MODE] = mode.name }
    }

    suspend fun setInfiniteScrollBurstThreshold(threshold: Int) {
        context.scrollMeterDataStore.edit {
            it[Keys.INFINITE_SCROLL_BURST_THRESHOLD] = threshold.coerceIn(3, 50)
        }
    }

    suspend fun setForegroundBlockerAppEnabled(app: SocialMediaApp, enabled: Boolean) {
        context.scrollMeterDataStore.edit { prefs ->
            val current = (prefs[Keys.FOREGROUND_BLOCKER_APPS]
                ?: SocialMediaApp.defaultGuardedApps.map { it.name }.toSet()).toMutableSet()
            if (enabled) current.add(app.name) else current.remove(app.name)
            prefs[Keys.FOREGROUND_BLOCKER_APPS] = current
        }
    }

    suspend fun setForegroundSnoozeUntil(untilMillis: Long) {
        context.scrollMeterDataStore.edit { it[Keys.FOREGROUND_SNOOZE_UNTIL] = untilMillis }
    }

    suspend fun setDailyDetoxGoalMinutes(minutes: Int) {
        context.scrollMeterDataStore.edit { it[Keys.DAILY_DETOX_GOAL_MIN] = minutes.coerceIn(10, 720) }
    }

    suspend fun setDisplayName(name: String) {
        context.scrollMeterDataStore.edit { it[Keys.DISPLAY_NAME] = name.take(30) }
    }

    suspend fun setHideExactBreakdownOnShare(hide: Boolean) {
        context.scrollMeterDataStore.edit { it[Keys.HIDE_EXACT_SHARE] = hide }
    }

    suspend fun setDataUsageTrackingEnabled(enabled: Boolean) {
        context.scrollMeterDataStore.edit { it[Keys.DATA_USAGE_TRACKING_ENABLED] = enabled }
    }

    suspend fun setVideoQualityPreset(preset: VideoQualityPreset) {
        context.scrollMeterDataStore.edit { it[Keys.VIDEO_QUALITY_PRESET] = preset.name }
    }

    suspend fun clearAll() {
        context.scrollMeterDataStore.edit { it.clear() }
    }
}
