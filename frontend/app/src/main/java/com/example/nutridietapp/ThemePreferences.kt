package com.example.nutridietapp

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/**
 * Stores the user's appearance choice and keeps AppCompat in sync with it.
 */
object ThemePreferences {

    const val MODE_SYSTEM = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    const val MODE_LIGHT = AppCompatDelegate.MODE_NIGHT_NO
    const val MODE_DARK = AppCompatDelegate.MODE_NIGHT_YES

    private const val PREFS_NAME = "nutridiet_preferences"
    private const val KEY_THEME_MODE = "theme_mode"

    private val validModes = setOf(MODE_SYSTEM, MODE_LIGHT, MODE_DARK)

    fun getMode(context: Context): Int {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_THEME_MODE, MODE_SYSTEM)
        return if (saved in validModes) saved else MODE_SYSTEM
    }

    fun applySavedMode(context: Context) {
        AppCompatDelegate.setDefaultNightMode(getMode(context))
    }

    fun setMode(context: Context, mode: Int) {
        val safeMode = if (mode in validModes) mode else MODE_SYSTEM
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_THEME_MODE, safeMode)
            .apply()
        AppCompatDelegate.setDefaultNightMode(safeMode)
    }

    fun label(context: Context, mode: Int = getMode(context)): String = when (mode) {
        MODE_LIGHT -> "Terang"
        MODE_DARK -> "Gelap"
        else -> "Ikuti Perangkat"
    }
}
