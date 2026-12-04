package com.example.budgettrackerapp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.budgettrackerapp.data.AppSettings
import com.example.budgettrackerapp.data.BudgetRepository
import com.example.budgettrackerapp.data.CloudBackup
import com.example.budgettrackerapp.data.UserSession
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Holds the Settings screen's logic: changing the theme and currency, cloud backup/restore,
 * and resetting all data.
 * Theme and currency are only changed from this screen, so we simply read them from AppSettings.
 */
class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val settings = AppSettings(app)
    private val repository = BudgetRepository(app)
    private val cloud = CloudBackup(app)

    // True while a backup or restore is running (the screen disables the buttons and shows a bar).
    private val _cloudBusy = MutableStateFlow(false)
    val cloudBusy: StateFlow<Boolean> = _cloudBusy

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

    /** Uploads this account's data to the cloud. [onDone] gets the message to show. */
    fun backUp(onDone: (String) -> Unit) = runCloudTask(onDone) {
        val result = cloud.backUp()
        "Backed up ${result.transactionCount} transactions to the cloud"
    }

    /** Replaces this account's data on the phone with the cloud backup. */
    fun restore(onDone: (String) -> Unit) = runCloudTask(onDone) {
        val result = cloud.restore()
        if (result == null) "No cloud backup found for this account yet"
        else "Restored ${result.transactionCount} transactions from the backup of " +
            DateUtils.fullDate(result.backedUpAt)
    }

    /** Runs [task] (unless one is already running) and turns any error into a friendly message. */
    private fun runCloudTask(onDone: (String) -> Unit, task: suspend () -> String) {
        if (_cloudBusy.value) return
        if (UserSession.isGuest) return onDone("Sign in to back up your data")  // (buttons are hidden for guests)
        _cloudBusy.value = true
        viewModelScope.launch {
            val message = try {
                task()
            } catch (e: TimeoutCancellationException) {
                "Couldn't reach the cloud. Check your internet connection and try again."
            } catch (e: FirebaseFirestoreException) {
                when (e.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                        "The cloud refused access. Check the Firestore security rules."
                    FirebaseFirestoreException.Code.UNAVAILABLE ->
                        "Couldn't reach the cloud. Check your internet connection and try again."
                    FirebaseFirestoreException.Code.NOT_FOUND ->
                        "The cloud database isn't set up yet (create Firestore in the Firebase console)."
                    else -> "Cloud error: ${e.message}"
                }
            } catch (e: CancellationException) {
                throw e  // the screen was closed: stop quietly (this isn't an error to show)
            } catch (e: Exception) {
                "Something went wrong: ${e.message}"
            }
            _cloudBusy.value = false
            onDone(message)
        }
    }

    /** Deletes the current user's data, then calls [onDone] (on the main thread). */
    fun resetAllData(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.resetAllData()
            onDone()
        }
    }
}
