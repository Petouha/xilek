package com.petouha.xilek.ui

import android.app.UiModeManager
import android.content.Context

/** "reglages" is French for settings: renaming it would lose what is already saved. */
internal fun preferences(context: Context) = context.getSharedPreferences("reglages", Context.MODE_PRIVATE)

/** The app's theme. Android remembers and applies it; the choice is only kept to show it. */
enum class ThemeChoice(private val mode: Int) {
    // For an app, "auto" means: like the phone.
    Phone(UiModeManager.MODE_NIGHT_AUTO),
    Light(UiModeManager.MODE_NIGHT_NO),
    Dark(UiModeManager.MODE_NIGHT_YES);

    fun apply(context: Context) {
        preferences(context).edit().putString(KEY, name).apply()
        context.getSystemService(UiModeManager::class.java).setApplicationNightMode(mode)
    }

    companion object {
        private const val KEY = "theme"
        fun current(context: Context) = entries.find { it.name == preferences(context).getString(KEY, null) } ?: Phone
    }
}
