package dev.gabs.foreverahwatcher.data.prefs

import android.content.Context
import dev.gabs.foreverahwatcher.domain.DEFAULT_SKILL_LEVEL
import dev.gabs.foreverahwatcher.domain.clampSkillLevel
import dev.gabs.foreverahwatcher.domain.skillLevelPrefKey

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun houseKey(): Int? = if (prefs.contains(KEY_HOUSE)) prefs.getInt(KEY_HOUSE, 0) else null

    fun setHouseKey(key: Int) {
        prefs.edit().putInt(KEY_HOUSE, key).apply()
    }

    fun cachedHousesJson(): String? = prefs.getString(KEY_HOUSES, null)

    fun setCachedHousesJson(json: String) {
        prefs.edit().putString(KEY_HOUSES, json).apply()
    }

    fun medianWindow(): String? = prefs.getString(KEY_MEDIAN, null)

    fun setMedianWindow(label: String) {
        prefs.edit().putString(KEY_MEDIAN, label).apply()
    }

    fun lastUpdateCheckEpochMs(): Long? {
        return if (prefs.contains(KEY_UPDATE_CHECK)) prefs.getLong(KEY_UPDATE_CHECK, 0L) else null
    }

    fun setLastUpdateCheckEpochMs(epochMs: Long) {
        prefs.edit().putLong(KEY_UPDATE_CHECK, epochMs).apply()
    }

    fun skillLevel(professionId: String): Int {
        val key = skillLevelPrefKey(professionId)
        return if (prefs.contains(key)) clampSkillLevel(prefs.getInt(key, DEFAULT_SKILL_LEVEL)) else DEFAULT_SKILL_LEVEL
    }

    fun setSkillLevel(professionId: String, level: Int) {
        prefs.edit().putInt(skillLevelPrefKey(professionId), clampSkillLevel(level)).apply()
    }

    fun marginStepMode(): String? = prefs.getString(KEY_MARGIN_STEP, null)

    fun setMarginStepMode(mode: String) {
        prefs.edit().putString(KEY_MARGIN_STEP, mode).apply()
    }

    fun sellTarget(): String? = prefs.getString(KEY_SELL_TARGET, null)

    fun setSellTarget(target: String) {
        prefs.edit().putString(KEY_SELL_TARGET, target).apply()
    }

    companion object {
        private const val NAME = "forever_ah"
        private const val KEY_HOUSE = "house_key"
        private const val KEY_HOUSES = "houses_json"
        private const val KEY_MEDIAN = "median_window"
        private const val KEY_UPDATE_CHECK = "update_check_at"
        private const val KEY_MARGIN_STEP = "margin_step"
        private const val KEY_SELL_TARGET = "craft_sell_target"
    }
}
