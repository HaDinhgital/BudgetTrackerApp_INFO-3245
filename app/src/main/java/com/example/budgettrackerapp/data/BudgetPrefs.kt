package com.example.budgettrackerapp.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Stores the overall monthly budget in SharedPreferences (a small key-value file on the phone).
 * Each user gets their own key, e.g. "monthly_budget_cents_local".
 * The amount is saved in cents (a whole number) so it never gets rounding errors.
 */
class BudgetPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("budget_prefs", Context.MODE_PRIVATE)

    private fun key(userId: String) = "monthly_budget_cents_$userId"

    /** The user's monthly budget, or null if they haven't set one yet. */
    fun getMonthlyBudget(userId: String): Double? {
        val key = key(userId)
        return if (prefs.contains(key)) prefs.getLong(key, 0L) / 100.0 else null
    }

    fun setMonthlyBudget(userId: String, amount: Double) {
        prefs.edit().putLong(key(userId), Math.round(amount * 100)).apply()
    }

    /** Forgets the user's budget (back to "not set"). Used by "Reset all data". */
    fun clearMonthlyBudget(userId: String) {
        prefs.edit().remove(key(userId)).apply()
    }

    /**
     * A Flow that sends the current budget right away, then again every time it changes,
     * so the Home screen updates as soon as the budget is edited.
     */
    fun observeMonthlyBudget(userId: String): Flow<Double?> = callbackFlow {
        trySend(getMonthlyBudget(userId))  // current value first
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
            if (changedKey == key(userId)) trySend(getMonthlyBudget(userId))
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }  // stop listening
    }
}
