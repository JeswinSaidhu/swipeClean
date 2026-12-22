package com.local.swipeclean.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    fun next(): ThemeMode = when (this) {
        SYSTEM -> DARK
        DARK -> LIGHT
        LIGHT -> SYSTEM
    }
}

class ThemePreferences(context: Context) {
    private val prefs = context.getSharedPreferences("swipeclean_prefs", Context.MODE_PRIVATE)
    private val _themeMode = MutableStateFlow(readMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private fun readMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        return ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun cycleThemeMode() {
        setThemeMode(_themeMode.value.next())
    }

    private companion object {
        const val KEY_THEME_MODE = "theme_mode"
    }
}
