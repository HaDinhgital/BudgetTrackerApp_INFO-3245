package com.example.budgettrackerapp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.budgettrackerapp.data.BudgetRepository
import com.example.budgettrackerapp.data.CategoryLimit
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the Budgets screen shows (always for the CURRENT month). */
data class BudgetsUiState(
    val monthLabel: String,          // "December 2026"
    val budget: Double?,             // null = not set yet
    val categories: List<CategoryLimit>,
    val assigned: Double,            // sum of all category limits that are set
) {
    /** Budget not yet given to any category limit (null if there's no budget). */
    val unassigned: Double? get() = budget?.let { it - assigned }
}

/**
 * Holds the Budgets screen's state and the budget rules. Every edit only changes the
 * current month; past months keep their own budgets (see the month switcher on Home).
 *  - the monthly budget is required and must be more than $0
 *  - category limits are optional, but together they can't add up to more than the budget
 * Each "set" function returns an error message to show, or null if it worked.
 */
class BudgetsViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = BudgetRepository(app)

    // The month being edited, e.g. "2026-12". Worked out once when the screen opens.
    private val now = System.currentTimeMillis()
    private val month = DateUtils.monthKey(now)

    init {
        // If the month just changed while the app was open, start it from last month's budget.
        viewModelScope.launch { repository.ensureMonthBudget(month) }
    }

    val uiState: StateFlow<BudgetsUiState?> = combine(
        repository.observeMonthlyBudget(month),
        repository.observeCategoryLimits(month),
    ) { budget, categories ->
        BudgetsUiState(
            monthLabel = DateUtils.monthLabel(now),
            budget = budget,
            categories = categories,
            assigned = categories.sumOf { it.limit ?: 0.0 },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Saves this month's overall budget. Returns an error message, or null on success. */
    suspend fun setMonthlyBudget(text: String): String? {
        val amount = parseAmount(text)
        if (amount == null || amount <= 0.0) return "Enter an amount greater than $0"

        // The budget can't be lower than what's already assigned to category limits.
        val assigned = uiState.value?.assigned ?: 0.0
        if (toCents(amount) < toCents(assigned)) {
            return "Your category limits add up to ${formatMoney(assigned)}. " +
                "Lower them first, or enter at least that much."
        }
        repository.setMonthlyBudget(month, amount)
        return null
    }

    /**
     * The most this category's limit can be: the unassigned budget plus whatever
     * this category already has (because that amount gets replaced). null if there's no budget.
     */
    fun maxLimitFor(item: CategoryLimit): Double? {
        val state = uiState.value ?: return null
        val unassigned = state.unassigned ?: return null
        return unassigned + (item.limit ?: 0.0)
    }

    /**
     * Sets a category's limit for this month. An empty [text] removes the limit.
     * Returns an error message, or null on success.
     */
    suspend fun setCategoryLimit(item: CategoryLimit, text: String): String? {
        if (text.isBlank()) {
            repository.setCategoryLimit(month, item.category, null)
            return null
        }
        val amount = parseAmount(text)
        if (amount == null || amount <= 0.0) return "Enter an amount greater than $0, or leave it empty for no limit"

        val max = maxLimitFor(item) ?: return "Set your monthly budget first"
        if (toCents(amount) > toCents(max)) return "Only ${formatMoney(max)} left to assign."

        repository.setCategoryLimit(month, item.category, amount)
        return null
    }

    suspend fun removeCategoryLimit(item: CategoryLimit) =
        repository.setCategoryLimit(month, item.category, null)

    /** Removes every category limit for this month (e.g. to start fresh with a new budget). */
    suspend fun resetAllCategoryLimits() = repository.clearCategoryLimits(month)
}
