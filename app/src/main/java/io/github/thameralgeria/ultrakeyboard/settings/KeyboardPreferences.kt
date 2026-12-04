package io.github.thameralgeria.ultrakeyboard.settings

import android.content.Context
import android.content.SharedPreferences
import io.github.thameralgeria.ultrakeyboard.keyboard.LayoutCatalog

/** Stores keyboard configuration. Text from the active editor is never written here. */
class KeyboardPreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "ultra_keyboard_settings",
        Context.MODE_PRIVATE,
    )
    private val knownIds = LayoutCatalog.layouts.mapTo(hashSetOf()) { it.id }

    fun enabledIds(): List<String> {
        val stored = preferences.getString(ENABLED, null)
            ?.split(',')
            ?.filter { it in knownIds }
            ?.distinct()
        return stored?.takeIf { it.isNotEmpty() } ?: LayoutCatalog.defaultIds.toList()
    }

    fun currentId(): String {
        val enabled = enabledIds()
        return preferences.getString(CURRENT, null)?.takeIf { it in enabled } ?: enabled.first()
    }

    fun setCurrentId(id: String) {
        if (id in enabledIds()) preferences.edit().putString(CURRENT, id).apply()
    }

    internal fun observe(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        preferences.registerOnSharedPreferenceChangeListener(listener)
    }

    internal fun stopObserving(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        preferences.unregisterOnSharedPreferenceChangeListener(listener)
    }

    internal fun setEnabled(id: String, enabled: Boolean): Boolean {
        if (id !in knownIds) return false
        val current = enabledIds()
        val updated = if (enabled) (current + id).distinct() else current - id
        if (updated.isEmpty()) return false
        saveEnabledIds(updated)
        return true
    }

    internal fun moveEnabled(id: String, offset: Int) {
        val enabled = enabledIds().toMutableList()
        val position = enabled.indexOf(id)
        if (position < 0 || position + offset !in enabled.indices) return
        enabled.add(position + offset, enabled.removeAt(position))
        saveEnabledIds(enabled)
    }

    fun themeMode(): String = preferences.getString(THEME, SYSTEM)
        ?.takeIf { it in themeModes } ?: SYSTEM

    internal fun setThemeMode(mode: String) {
        if (mode in themeModes) preferences.edit().putString(THEME, mode).apply()
    }

    fun hapticsEnabled(): Boolean = preferences.getBoolean(HAPTICS, false)

    internal fun setHapticsEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(HAPTICS, enabled).apply()
    }

    fun keyHeightDp(): Int = preferences.getInt(KEY_HEIGHT, DEFAULT_KEY_HEIGHT)
        .coerceIn(MIN_KEY_HEIGHT, MAX_KEY_HEIGHT)

    internal fun setKeyHeightDp(height: Int) {
        preferences.edit().putInt(KEY_HEIGHT, height.coerceIn(MIN_KEY_HEIGHT, MAX_KEY_HEIGHT)).apply()
    }

    private fun saveEnabledIds(ids: List<String>) {
        val selected = currentId().takeIf { it in ids } ?: ids.first()
        preferences.edit()
            .putString(ENABLED, ids.joinToString(","))
            .putString(CURRENT, selected)
            .apply()
    }

    internal companion object {
        const val MIN_KEY_HEIGHT = 44
        const val DEFAULT_KEY_HEIGHT = 52
        const val MAX_KEY_HEIGHT = 64
        const val SYSTEM = "system"
        const val LIGHT = "light"
        const val DARK = "dark"
        val themeModes = listOf(SYSTEM, LIGHT, DARK)

        private const val ENABLED = "enabled_layouts"
        private const val CURRENT = "current_layout"
        private const val THEME = "theme"
        private const val HAPTICS = "haptics"
        private const val KEY_HEIGHT = "key_height"
    }
}
