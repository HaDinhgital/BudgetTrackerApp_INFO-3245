package com.example.budgettrackerapp

import android.app.Application
import com.example.budgettrackerapp.data.AppSettings
import com.example.budgettrackerapp.data.UserSession

/**
 * Runs once when the app starts, before any screen opens.
 * We use it to apply the saved theme and currency so every screen starts with the right ones.
 * (It's registered with android:name=".BudgetApplication" in AndroidManifest.xml.)
 */
class BudgetApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        UserSession.init(this)  // remembers whether the user chose guest mode
        val settings = AppSettings(this)
        AppSettings.applyTheme(settings.theme)
        setCurrency(settings.currency)
    }
}
