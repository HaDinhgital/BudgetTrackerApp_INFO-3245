package com.example.budgettrackerapp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.budgettrackerapp.data.BudgetRepository
import com.example.budgettrackerapp.data.TransactionType
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Everything the Home screen shows, in one object. */
data class HomeUiState(
    val monthLabel: String,              // "November 2026"
    val daysLeft: Int,
    val budget: Double?,                 // null = the user hasn't set a monthly budget yet
    val totalSpent: Double,              // this month's expenses
    val totalIncome: Double,             // this month's income
    val categories: List<CategorySpend>, // every category, with this month's spending
    val recent: List<Transaction>,       // newest transactions (any month)
)

/**
 * Builds [HomeUiState] from the database and the saved budget.
 * Because it combines live Flows, the Home screen updates by itself whenever a transaction
 * is added, a category changes, or the budget is edited.
 */
class HomeViewModel(private val app: Application) : AndroidViewModel(app) {

    private val repository = BudgetRepository(app)

    // This month's start and end, worked out once when the screen opens.
    private val now = System.currentTimeMillis()
    private val month = DateUtils.monthRange(now)

    /** The screen's state. null until the first data arrives (a split second). */
    val uiState: StateFlow<HomeUiState?> = combine(
        repository.observeCategories(),
        repository.observeTransactionsBetween(month.first, month.second),
        repository.observeRecentTransactions(RECENT_COUNT),
        repository.observeMonthlyBudget(),
    ) { categories, monthTransactions, recentTransactions, budget ->

        // Split this month's transactions into expenses and income.
        val expenses = monthTransactions.filter { it.type == TransactionType.EXPENSE }
        val income = monthTransactions.filter { it.type == TransactionType.INCOME }

        // Total spent per category id, e.g. {1: 800.0, 2: 340.0}
        val spentByCategory: Map<Int?, Double> =
            expenses.groupBy { it.categoryId }.mapValues { (_, list) -> list.sumOf { it.amount } }

        // Look up a category by id (used for the recent list's emoji and category name).
        val categoryById = categories.associateBy { it.id }

        HomeUiState(
            monthLabel = DateUtils.monthLabel(now),
            daysLeft = DateUtils.daysLeftInMonth(),
            budget = budget,
            totalSpent = expenses.sumOf { it.amount },
            totalIncome = income.sumOf { it.amount },
            categories = categories.map {
                CategorySpend(it.name, it.emoji, spentByCategory[it.id] ?: 0.0, it.limit)
            },
            recent = recentTransactions.map { t ->
                val category = categoryById[t.categoryId]
                Transaction(
                    name = t.name,
                    emoji = category?.emoji ?: INCOME_EMOJI,
                    category = category?.name,
                    dateText = DateUtils.friendlyDate(app, t.date),
                    amount = t.amount,
                    isIncome = t.type == TransactionType.INCOME,
                    note = t.note,
                )
            },
        )
    }
        // Keep the latest state while the screen is visible (and 5 s after, e.g. during rotation).
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        private const val RECENT_COUNT = 5
        private const val INCOME_EMOJI = "💰"
    }
}
