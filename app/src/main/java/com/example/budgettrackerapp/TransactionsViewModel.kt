package com.example.budgettrackerapp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.budgettrackerapp.data.BudgetRepository
import com.example.budgettrackerapp.data.Category
import com.example.budgettrackerapp.data.TransactionType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Everything the Transactions screen shows. */
data class TransactionsUiState(
    val monthLabel: String,              // "November 2026"
    val isCurrentMonth: Boolean,         // true = the "next month" arrow is disabled
    val monthIncome: Double,             // totals for the whole month (filters don't change these)
    val monthExpenses: Double,
    val items: List<TransactionListItem>,// date headers + rows, after search and filters
    val monthIsEmpty: Boolean,           // no transactions at all this month
    val categories: List<Category>,      // for the category filter chips
    val typeFilter: String?,             // null = all, or TransactionType.EXPENSE / INCOME
    val categoryFilter: Set<Int>,        // ids of the chosen categories; empty = all categories
)

/**
 * Holds the Transactions screen's choices (month, search text, filters) and turns this
 * month's transactions into a list grouped by day. Everything updates live.
 */
@OptIn(ExperimentalCoroutinesApi::class)  // needed for flatMapLatest below
class TransactionsViewModel(private val app: Application) : AndroidViewModel(app) {

    private val repository = BudgetRepository(app)

    // The user's current choices. Each is a "StateFlow": a value that the screen can watch.
    private val monthStart = MutableStateFlow(DateUtils.monthRange().first)
    private val searchText = MutableStateFlow("")
    private val typeFilter = MutableStateFlow<String?>(null)
    private val categoryFilter = MutableStateFlow<Set<Int>>(emptySet())  // empty = all

    // Whenever the month changes, switch to watching that month's transactions.
    private val monthTransactions = monthStart.flatMapLatest { start ->
        val end = DateUtils.monthRange(start).second
        repository.observeTransactionsBetween(start, end).map { list -> start to list }
    }

    // The three filters bundled together, so we can combine them with the data below.
    private data class Filters(val text: String, val type: String?, val categoryIds: Set<Int>)
    private val filters = combine(searchText, typeFilter, categoryFilter, ::Filters)

    val uiState: StateFlow<TransactionsUiState?> = combine(
        monthTransactions,
        repository.observeCategories(),
        filters,
    ) { (start, transactions), categories, f ->
        val categoryById = categories.associateBy { it.id }
        val query = f.text.trim()

        // Keep only the transactions that match the type, category and search text.
        val shown = transactions.filter { t ->
            (f.type == null || t.type == f.type) &&
                // No categories chosen = show all; otherwise the transaction's category must be one of them.
                (f.categoryIds.isEmpty() || t.categoryId in f.categoryIds) &&
                (query.isEmpty() ||
                    t.name.contains(query, ignoreCase = true) ||
                    t.note?.contains(query, ignoreCase = true) == true)
        }

        // Group by day (the list is already newest first): a header, then that day's rows.
        val items = mutableListOf<TransactionListItem>()
        var lastDay = -1
        for (t in shown) {
            val day = DateUtils.dayKey(t.date)
            if (day != lastDay) {
                items.add(TransactionListItem.Header(DateUtils.dayHeader(app, t.date)))
                lastDay = day
            }
            // In this list the date is in the header, so the row's subtitle is just the category.
            items.add(TransactionListItem.Row(t.toDisplay(categoryById, dateText = "")))
        }

        TransactionsUiState(
            monthLabel = DateUtils.monthLabel(start),
            isCurrentMonth = start >= DateUtils.monthRange().first,
            monthIncome = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount },
            monthExpenses = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount },
            items = items,
            monthIsEmpty = transactions.isEmpty(),
            categories = categories,
            typeFilter = f.type,
            categoryFilter = f.categoryIds,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ----- Called by the screen when the user changes something -----

    fun previousMonth() { monthStart.value = DateUtils.shiftMonth(monthStart.value, -1) }

    fun nextMonth() {
        // Don't go past the current month.
        val next = DateUtils.shiftMonth(monthStart.value, 1)
        if (next <= DateUtils.monthRange().first) monthStart.value = next
    }

    fun setSearchText(text: String) { searchText.value = text }

    /** null = all types. Picking Income clears the category filter (income has no category). */
    fun setTypeFilter(type: String?) {
        typeFilter.value = type
        if (type == TransactionType.INCOME) categoryFilter.value = emptySet()
    }

    /** Sets which categories to show. An empty set means "All categories". */
    fun setCategoryFilter(categoryIds: Set<Int>) { categoryFilter.value = categoryIds }
}
