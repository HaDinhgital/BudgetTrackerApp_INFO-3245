package com.example.budgettrackerapp.data

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate

/**
 * App-wide settings (theme and currency), saved in SharedPreferences.
 * These belong to the phone, not to a user, so they are NOT keyed by userId
 * and "Reset all data" does not change them.
 */
class AppSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    /** "system", "light" or "dark". */
    var theme: String
        get() = prefs.getString(KEY_THEME, THEME_SYSTEM) ?: THEME_SYSTEM
        set(value) = prefs.edit().putString(KEY_THEME, value).apply()

    /** A currency code like "CAD" or "USD". */
    var currency: String
        get() = prefs.getString(KEY_CURRENCY, DEFAULT_CURRENCY) ?: DEFAULT_CURRENCY
        set(value) = prefs.edit().putString(KEY_CURRENCY, value).apply()

    companion object {
        private const val KEY_THEME = "theme"
        private const val KEY_CURRENCY = "currency"

        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"

        const val DEFAULT_CURRENCY = "CAD"

        /** The currencies the user can choose from in Settings. */
        val CURRENCIES = listOf("CAD", "USD", "EUR", "GBP")

        /**
         * Switches the whole app to light, dark, or "follow the phone".
         * If the theme actually changes, Android redraws the open screen automatically.
         */
        fun applyTheme(theme: String) {
            AppCompatDelegate.setDefaultNightMode(
                when (theme) {
                    THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                    THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
                    else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                }
            )
        }
    }
}
