package com.example.ui.theme

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromRaw(raw: String?): AppThemeMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SYSTEM

        fun resolveDarkTheme(mode: AppThemeMode, systemInDarkTheme: Boolean): Boolean = when (mode) {
            SYSTEM -> systemInDarkTheme
            LIGHT -> false
            DARK -> true
        }

        fun toggledMode(currentlyDark: Boolean): AppThemeMode =
            if (currentlyDark) LIGHT else DARK
    }
}

class ThemePreferenceStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    private val _themeMode = MutableStateFlow(
        AppThemeMode.fromRaw(prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name))
    )
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _showAdminUnitCost = MutableStateFlow(
        prefs.getBoolean(KEY_SHOW_ADMIN_UNIT_COST, true)
    )
    val showAdminUnitCost: StateFlow<Boolean> = _showAdminUnitCost.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun toggleLightDark(isCurrentlyDark: Boolean) {
        setThemeMode(AppThemeMode.toggledMode(isCurrentlyDark))
    }

    fun setShowAdminUnitCost(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_ADMIN_UNIT_COST, show).apply()
        _showAdminUnitCost.value = show
    }

    fun toggleAdminUnitCost() {
        setShowAdminUnitCost(!_showAdminUnitCost.value)
    }

    private companion object {
        const val PREFS_NAME = "tierprice_theme_prefs"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_SHOW_ADMIN_UNIT_COST = "show_admin_unit_cost"
    }
}
