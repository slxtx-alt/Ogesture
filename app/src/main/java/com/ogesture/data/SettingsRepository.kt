package com.ogesture.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Locale

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository private constructor(appContext: Context) {

    private val store = appContext.dataStore

    val masterEnabled: Flow<Boolean> =
        store.data.map { it[KEY_MASTER] ?: DEFAULT_MASTER }.distinctUntilChanged()

    /** The user's own choice, which always cancels a pending auto-restore. */
    suspend fun setMasterEnabled(enabled: Boolean) {
        store.edit {
            it[KEY_MASTER] = enabled
            it[KEY_AUTO_DISABLED] = false
        }
    }

    suspend fun isMasterEnabled(): Boolean = store.data.first()[KEY_MASTER] ?: DEFAULT_MASTER

    suspend fun disableForMissingRequirement(): Boolean {
        var announce = false
        store.edit {
            announce = it[KEY_MASTER] == true
            if (it[KEY_MASTER] ?: DEFAULT_MASTER) {
                it[KEY_MASTER] = false
                it[KEY_AUTO_DISABLED] = true
            }
        }
        return announce
    }

    /**
     * Turns gestures back on iff the app was the one that turned them off. Returns true only
     * for the caller that actually made the change: several watchers can notice the missing
     * permission return at once, and only one of them should announce it.
     */
    suspend fun restoreIfAutoDisabled(): Boolean {
        var restored = false
        store.edit {
            // Assigned, never merely set to true, so the answer stays right for the caller
            // even if this transform is ever evaluated more than once.
            restored = it[KEY_AUTO_DISABLED] == true
            if (restored) {
                it[KEY_MASTER] = true
                it[KEY_AUTO_DISABLED] = false
            }
        }
        return restored
    }

    /** Packages the user turned Ogesture off for. Empty by default: gestures everywhere. */
    val excludedApps: Flow<Set<String>> = store.data.map { it[KEY_EXCLUDED_APPS] ?: emptySet() }

    suspend fun setAppExcluded(packageName: String, excluded: Boolean) {
        store.edit { prefs ->
            val current = prefs[KEY_EXCLUDED_APPS] ?: emptySet()
            prefs[KEY_EXCLUDED_APPS] = if (excluded) current + packageName else current - packageName
        }
    }

    /** What the user chose about the gestures. */
    val gestureSettings: Flow<GestureSettings> =
        store.data.map { it.toGestureSettings() }.distinctUntilChanged()

    /** Applied to the stored value, so two quick changes can't overwrite each other. */
    suspend fun updateGestureSettings(change: (GestureSettings) -> GestureSettings) {
        store.edit {
            val new = change(it.toGestureSettings()).clamped()
            it[KEY_HOME] = new.home
            it[KEY_RECENTS] = new.recents
            it[KEY_BACK] = new.back
            it[KEY_SWITCH_APPS] = new.switchApps
            it[KEY_HOME_SWIPE_DP] = new.homeSwipeDp
            it[KEY_HOLD_MS] = new.holdMs
            it[KEY_HOLD_MOVEMENT_DP] = new.holdMovementDp
            it[KEY_BOTTOM_HEIGHT_DP] = new.bottomHeightDp
            it[KEY_BOTTOM_WIDTH_PERCENT] = new.bottomWidthPercent
            it[KEY_SWITCH_SWIPE_DP] = new.switchSwipeDp
            it[KEY_SKIP_CLOSED_APPS] = new.skipClosedApps
            it[KEY_BACK_SWIPE_DP] = new.backSwipeDp
            it[KEY_SIDE_THICKNESS_DP] = new.sideThicknessDp
            it[KEY_SIDE_LENGTH_PERCENT] = new.sideLengthPercent
            it[KEY_INDICATOR_MODE] = new.indicatorMode.name
            for ((mode, size) in new.bottomSizes) it[sizeKey("bottom", mode)] = size
            for ((mode, size) in new.sideSizes) it[sizeKey("side", mode)] = size
            it[KEY_INDICATOR_OPACITY_PERCENT] = new.indicatorOpacityPercent
            it[KEY_INDICATOR_COLOR] = new.indicatorColor
            if (new.customColor != null) {
                it[KEY_CUSTOM_COLOR] = new.customColor
            } else {
                it.remove(KEY_CUSTOM_COLOR)
            }
            it[KEY_ANIMATION_SPEED_PERCENT] = new.animationSpeedPercent
            it[KEY_VIBRATION_PERCENT] = new.vibrationPercent
        }
    }

    /** The touch zones to tint, while the settings that shape them are open. Never stored. */
    val shownZones = MutableStateFlow(emptySet<ZoneId>())

    private fun Preferences.toGestureSettings(): GestureSettings {
        val d = GestureSettings()
        return GestureSettings(
            home = this[KEY_HOME] ?: d.home,
            recents = this[KEY_RECENTS] ?: d.recents,
            back = this[KEY_BACK] ?: d.back,
            switchApps = this[KEY_SWITCH_APPS] ?: d.switchApps,
            homeSwipeDp = this[KEY_HOME_SWIPE_DP] ?: d.homeSwipeDp,
            holdMs = this[KEY_HOLD_MS] ?: d.holdMs,
            holdMovementDp = this[KEY_HOLD_MOVEMENT_DP] ?: d.holdMovementDp,
            bottomHeightDp = this[KEY_BOTTOM_HEIGHT_DP] ?: d.bottomHeightDp,
            bottomWidthPercent = this[KEY_BOTTOM_WIDTH_PERCENT] ?: d.bottomWidthPercent,
            switchSwipeDp = this[KEY_SWITCH_SWIPE_DP] ?: d.switchSwipeDp,
            skipClosedApps = this[KEY_SKIP_CLOSED_APPS] ?: d.skipClosedApps,
            backSwipeDp = this[KEY_BACK_SWIPE_DP] ?: d.backSwipeDp,
            sideThicknessDp = this[KEY_SIDE_THICKNESS_DP] ?: d.sideThicknessDp,
            sideLengthPercent = this[KEY_SIDE_LENGTH_PERCENT] ?: d.sideLengthPercent,
            indicatorMode = IndicatorMode.fromName(this[KEY_INDICATOR_MODE]),
            bottomSizes = d.bottomSizes.mapValues { (mode, size) -> this[sizeKey("bottom", mode)] ?: size },
            sideSizes = d.sideSizes.mapValues { (mode, size) -> this[sizeKey("side", mode)] ?: size },
            indicatorOpacityPercent = this[KEY_INDICATOR_OPACITY_PERCENT] ?: d.indicatorOpacityPercent,
            indicatorColor = this[KEY_INDICATOR_COLOR] ?: d.indicatorColor,
            customColor = this[KEY_CUSTOM_COLOR],
            animationSpeedPercent = this[KEY_ANIMATION_SPEED_PERCENT] ?: d.animationSpeedPercent,
            vibrationPercent = this[KEY_VIBRATION_PERCENT] ?: d.vibrationPercent,
        ).clamped()
    }

    companion object {
        private const val DEFAULT_MASTER = true

        private val KEY_MASTER = booleanPreferencesKey("master_enabled")
        private val KEY_AUTO_DISABLED = booleanPreferencesKey("auto_disabled")
        private val KEY_EXCLUDED_APPS = stringSetPreferencesKey("excluded_apps")

        private val KEY_HOME = booleanPreferencesKey("home")
        private val KEY_RECENTS = booleanPreferencesKey("recents")
        private val KEY_BACK = booleanPreferencesKey("back")
        private val KEY_SWITCH_APPS = booleanPreferencesKey("switch_apps")
        private val KEY_HOME_SWIPE_DP = intPreferencesKey("home_swipe_dp")
        private val KEY_HOLD_MS = intPreferencesKey("hold_ms")
        private val KEY_HOLD_MOVEMENT_DP = intPreferencesKey("hold_movement_dp")
        private val KEY_BOTTOM_HEIGHT_DP = intPreferencesKey("bottom_height_dp")
        private val KEY_BOTTOM_WIDTH_PERCENT = intPreferencesKey("bottom_width_percent")
        private val KEY_SWITCH_SWIPE_DP = intPreferencesKey("switch_swipe_dp")
        private val KEY_SKIP_CLOSED_APPS = booleanPreferencesKey("skip_closed_apps")
        private val KEY_BACK_SWIPE_DP = intPreferencesKey("back_swipe_dp")
        private val KEY_SIDE_THICKNESS_DP = intPreferencesKey("side_thickness_dp")
        private val KEY_SIDE_LENGTH_PERCENT = intPreferencesKey("side_length_percent")
        private val KEY_INDICATOR_MODE = stringPreferencesKey("indicator_mode")
        private fun sizeKey(place: String, mode: IndicatorMode) =
            intPreferencesKey("${place}_size_percent_${mode.name.lowercase(Locale.ROOT)}")
        private val KEY_INDICATOR_OPACITY_PERCENT = intPreferencesKey("indicator_opacity_percent")
        private val KEY_INDICATOR_COLOR = intPreferencesKey("indicator_color")
        private val KEY_CUSTOM_COLOR = intPreferencesKey("custom_color")
        private val KEY_ANIMATION_SPEED_PERCENT = intPreferencesKey("animation_speed_percent")
        private val KEY_VIBRATION_PERCENT = intPreferencesKey("vibration_percent")

        @Volatile private var INSTANCE: SettingsRepository? = null

        fun get(context: Context): SettingsRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: SettingsRepository(context.applicationContext).also { INSTANCE = it }
            }
    }
}
