package com.example.budgettrackerapp

// ---------------------------------------------------------------------------
// "Display" models: simple classes holding exactly what a list row shows.
// ViewModels build these from the database entities (see HomeViewModel).
// ---------------------------------------------------------------------------

/** One income or expense row in a transaction list. */
data class Transaction(
    val name: String,
    val emoji: String,
    val category: String?,       // null for income (income has no category)
    val dateText: String,        // e.g. "Today" or "Nov 15"
    val amount: Double,          // always positive; isIncome decides + or -
    val isIncome: Boolean,
    val note: String? = null,    // optional note; Home only shows an icon if it exists
)

/** How much was spent in a category this month, and its (optional) limit. */
data class CategorySpend(
    val name: String,
    val emoji: String,
    val spent: Double,
    val limit: Double?,          // null = no limit set, so no progress bar is shown
) {
    /** Percent of the limit used (0 if there's no limit). */
    val percent: Int
        get() = if (limit == null || limit == 0.0) 0 else ((spent / limit) * 100).toInt()
}

/** OK / near limit / over limit. Used for both category bars and the overall budget bar. */
enum class BudgetStatus { OK, NEAR, OVER }

/** "Near limit" starts at 85%. "Over" means strictly more than the limit. */
fun budgetStatus(spent: Double, limit: Double): BudgetStatus = when {
    spent > limit -> BudgetStatus.OVER
    spent >= limit * 0.85 -> BudgetStatus.NEAR
    else -> BudgetStatus.OK
}
