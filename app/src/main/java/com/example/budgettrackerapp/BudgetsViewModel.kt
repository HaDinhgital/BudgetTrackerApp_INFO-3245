package com.example.budgettrackerapp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.budgettrackerapp.data.BudgetRepository
import com.example.budgettrackerapp.data.Category
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Everything the Budgets screen shows. */
data class BudgetsUiState(
    val budget: Double?,             // null = not set yet
    val categories: List<Category>,
    val assigned: Double,            // sum of all category limits that are set
) {
    /** Budget not yet given to any category limit (null if there's no budget). */
    val unassigned: Double? get() = budget?.let { it - assigned }
}

/**
 * Holds the Budgets screen's state and the budget rules:
 *  - the monthly budget is required and must be more than $0
 *  - category limits are optional, but together they can't add up to more than the budget
 * Each "set" function returns an error message to show, or null if it worked.
 */
class BudgetsViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = BudgetRepository(app)

    val uiState: StateFlow<BudgetsUiState?> = combine(
        repository.observeMonthlyBudget(),
        repository.observeCategories(),
    ) { budget, categories ->
        BudgetsUiState(budget, categories, categories.sumOf { it.limit ?: 0.0 })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Saves the overall monthly budget. Returns an error message, or null on success. */
    fun setMonthlyBudget(text: String): String? {
        val amount = parseAmount(text)
        if (amount == null || amount <= 0.0) return "Enter an amount greater than $0"

        // The budget can't be lower than what's already assigned to category limits.
        val assigned = uiState.value?.assigned ?: 0.0
        if (toCents(amount) < toCents(assigned)) {
            return "Your category limits add up to ${formatMoney(assigned)}. " +
                "Lower them first, or enter at least that much."
        }
        repository.setMonthlyBudget(amount)
        return null
    }

    /**
     * The most this category's limit can be: the unassigned budget plus whatever
     * this category already has (because that amount gets replaced). null if there's no budget.
     */
    fun maxLimitFor(category: Category): Double? {
        val state = uiState.value ?: return null
        val unassigned = state.unassigned ?: return null
        return unassigned + (category.limit ?: 0.0)
    }

    /**
     * Sets a category's limit. An empty [text] removes the limit.
     * Returns an error message, or null on success.
     */
    suspend fun setCategoryLimit(category: Category, text: String): String? {
        if (text.isBlank()) {
            repository.setCategoryLimit(category, null)
            return null
        }
        val amount = parseAmount(text)
        if (amount == null || amount <= 0.0) return "Enter an amount greater than $0, or leave it empty for no limit"

        val max = maxLimitFor(category) ?: return "Set your monthly budget first"
        if (toCents(amount) > toCents(max)) return "Only ${formatMoney(max)} left to assign."

        repository.setCategoryLimit(category, amount)
        return null
    }

    suspend fun removeCategoryLimit(category: Category) = repository.setCategoryLimit(category, null)
}
