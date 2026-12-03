package com.example.budgettrackerapp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.budgettrackerapp.data.AppSettings
import com.example.budgettrackerapp.data.BudgetRepository
import kotlinx.coroutines.launch

/**
 * Holds the Settings screen's logic: changing the theme and currency, and resetting all data.
 * Theme and currency are only changed from this screen, so we simply read them from AppSettings.
 */
class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val settings = AppSettings(app)
    private val repository = BudgetRepository(app)

    val theme: String get() = settings.theme
    val currency: String get() = settings.currency

    /** Saves the theme and applies it right away (Android redraws the screen). */
    fun chooseTheme(theme: String) {
        if (theme == settings.theme) return  // nothing changed
        settings.theme = theme
        AppSettings.applyTheme(theme)
    }

    /** Saves the currency; every amount shown from now on uses it. */
    fun chooseCurrency(code: String) {
        if (code == settings.currency) return
        settings.currency = code
        setCurrency(code)  // the shared formatter in Money.kt
    }

    /** Deletes the current user's data, then calls [onDone] (on the main thread). */
    fun resetAllData(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.resetAllData()
            onDone()
        }
    }
}
