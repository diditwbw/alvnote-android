package com.alvnote.app.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemePalette(val label: String) {
    DEFAULT("Midnight Blue"),
    VIOLET("Soft Purple"),
    SAGE("Sage Green"),
    GRAPHITE("Graphite"),
    TERRACOTTA("Terracotta"),
    OCEAN_TEAL("Ocean Teal"),
    ROSE_QUARTZ("Rose Quartz"),
    CHARCOAL_NIGHT("Charcoal Night"),
    SLATE_MONO("Slate Mono"),
}

enum class ThemeMode(val label: String) {
    SYSTEM("Sistem"),
    LIGHT("Terang"),
    DARK("Gelap"),
}

data class AppSettingsState(
    val palette: ThemePalette = ThemePalette.DEFAULT,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val biometricLockEnabled: Boolean = false,
    val customNotebooks: List<String> = emptyList(),
)

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettingsState> = _state.asStateFlow()

    fun setPalette(palette: ThemePalette) {
        prefs.edit().putString(KEY_PALETTE, palette.name).apply()
        _state.value = _state.value.copy(palette = palette)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _state.value = _state.value.copy(themeMode = mode)
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
        _state.value = _state.value.copy(biometricLockEnabled = enabled)
    }

    fun addCustomNotebook(rawPath: String) {
        val clean = rawPath.trim()
            .replace(Regex("\\s*>\\s*"), "/")
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("/")
        if (clean.isEmpty()) return
        val updated = (_state.value.customNotebooks + clean).distinct().sorted()
        prefs.edit().putStringSet(KEY_CUSTOM_NOTEBOOKS, updated.toSet()).apply()
        _state.value = _state.value.copy(customNotebooks = updated)
    }

    private fun load(): AppSettingsState {
        val paletteName = prefs.getString(KEY_PALETTE, ThemePalette.DEFAULT.name)
        val modeName = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val palette = runCatching { ThemePalette.valueOf(paletteName!!) }.getOrDefault(ThemePalette.DEFAULT)
        val mode = runCatching { ThemeMode.valueOf(modeName!!) }.getOrDefault(ThemeMode.SYSTEM)
        val biometric = prefs.getBoolean(KEY_BIOMETRIC, false)
        val notebooks = prefs.getStringSet(KEY_CUSTOM_NOTEBOOKS, emptySet())
            ?.toList()
            ?.sorted()
            ?: emptyList()
        return AppSettingsState(
            palette = palette,
            themeMode = mode,
            biometricLockEnabled = biometric,
            customNotebooks = notebooks,
        )
    }

    companion object {
        private const val PREFS_NAME = "alvnote_app_prefs"
        private const val KEY_PALETTE = "theme_palette"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_BIOMETRIC = "biometric_lock_enabled"
        private const val KEY_CUSTOM_NOTEBOOKS = "custom_notebooks"
    }
}

