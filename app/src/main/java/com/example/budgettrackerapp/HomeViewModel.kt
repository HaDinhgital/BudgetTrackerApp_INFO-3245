package com.example.budgettrackerapp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.budgettrackerapp.data.BudgetRepository
import com.example.budgettrackerapp.data.TransactionType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the Home screen shows for one month, in one object. */
data class HomeUiState(
    val monthLabel: String,              // "November 2026"
    val isCurrentMonth: Boolean,         // false = a past month, shown read-only
    val daysLeft: Int,                   // only used for the current month
    val budget: Double?,                 // that month's budget; null = none was set
    val totalSpent: Double,              // that month's expenses
    val totalIncome: Double,             // that month's income
    val categories: List<CategorySpend>, // every category, with that month's spending and limit
    val recent: List<Transaction>,       // current month: newest of any month; past: that month's
)

/**
 * Builds [HomeUiState] for the month picked with the month switcher (this month by default).
 * Because it combines live Flows, the Home screen updates by itself whenever a transaction
 * is added, a category changes, or the budget is edited.
 */
@OptIn(ExperimentalCoroutinesApi::class)  // needed for flatMapLatest below
class HomeViewModel(private val app: Application) : AndroidViewModel(app) {

    private val repository = BudgetRepository(app)

    // The first moment of the month being shown. Starts at the current month.
    private val monthStart = MutableStateFlow(DateUtils.monthRange().first)

    init {
        // If the month just changed while the app was open, start it from last month's budget.
        viewModelScope.launch { repository.ensureMonthBudget(DateUtils.monthKey()) }
    }

    /** The screen's state. null until the first data arrives (a split second). */
    val uiState: StateFlow<HomeUiState?> = monthStart
        // Whenever the month changes, switch to watching that month's data.
        .flatMapLatest { start -> observeMonth(start) }
        // Keep the latest state while the screen is visible (and 5 s after, e.g. during rotation).
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Live data for the month that starts at [start]. */
    private fun observeMonth(start: Long): Flow<HomeUiState> {
        val end = DateUtils.monthRange(start).second
        val month = DateUtils.monthKey(start)                 // "2026-11", for the budget tables
        val isCurrentMonth = start >= DateUtils.monthRange().first

        // Current month: the newest transactions of any month (as before).
        // Past month: the newest transactions of THAT month.
        val recentFlow =
            if (isCurrentMonth) repository.observeRecentTransactions(RECENT_COUNT)
            else repository.observeTransactionsBetween(start, end).map { it.take(RECENT_COUNT) }

        return combine(
            repository.observeCategoryLimits(month),
            repository.observeTransactionsBetween(start, end),
            recentFlow,
            repository.observeMonthlyBudget(month),
        ) { categoryLimits, monthTransactions, recentTransactions, budget ->

            // Split the month's transactions into expenses and income.
            val expenses = monthTransactions.filter { it.type == TransactionType.EXPENSE }
            val income = monthTransactions.filter { it.type == TransactionType.INCOME }

            // Total spent per category id, e.g. {1: 800.0, 2: 340.0}
            val spentByCategory: Map<Int?, Double> =
                expenses.groupBy { it.categoryId }.mapValues { (_, list) -> list.sumOf { it.amount } }

            // Look up a category by id (used for the recent list's emoji and category name).
            val categoryById = categoryLimits.associate { it.category.id to it.category }

            HomeUiState(
                monthLabel = DateUtils.monthLabel(start),
                isCurrentMonth = isCurrentMonth,
                daysLeft = DateUtils.daysLeftInMonth(),
                budget = budget,
                totalSpent = expenses.sumOf { it.amount },
                totalIncome = income.sumOf { it.amount },
                categories = categoryLimits.map { (c, limit) ->
                    CategorySpend(c.name, c.emoji, spentByCategory[c.id] ?: 0.0, limit)
                },
                recent = recentTransactions.map { t ->
                    t.toDisplay(categoryById, DateUtils.friendlyDate(app, t.date))
                },
            )
        }
    }

    // ----- Month switcher -----

    fun previousMonth() { monthStart.value = DateUtils.shiftMonth(monthStart.value, -1) }

    fun nextMonth() {
        // Don't go into the future.
        val next = DateUtils.shiftMonth(monthStart.value, 1)
        if (next <= DateUtils.monthRange().first) monthStart.value = next
    }

    companion object {
        private const val RECENT_COUNT = 5
    }
}
