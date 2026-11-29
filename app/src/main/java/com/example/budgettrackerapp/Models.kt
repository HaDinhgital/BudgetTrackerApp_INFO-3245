package com.example.budgettrackerapp

// ---------------------------------------------------------------------------
// Phase 1 models. These are simple "display" classes filled with hardcoded
// sample data. In Phases 2-4 they get replaced by Room entities + ViewModels.
// ---------------------------------------------------------------------------

/** One income or expense shown in the "Recent transactions" list. */
data class Transaction(
    val name: String,
    val emoji: String,
    val category: String?,       // null for income (income has no category)
    val dateText: String,        // e.g. "Today" or "Nov 15" (a real date comes in Phase 3)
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

/** Hardcoded data so the Home screen has something to show before the database exists. */
object SampleData {
    // Overall monthly budget (Phase 5 will let the user set this; stored in SharedPreferences).
    const val monthlyBudget = 2500.00

    // The 5 default categories. Food and Other have no limit to show the "no bar" style.
    // Rent = near limit, Transport = over limit, Fun = OK.
    val categories = listOf(
        CategorySpend("Rent", "🏠", 800.0, 850.0),
        CategorySpend("Food", "🍔", 340.0, null),
        CategorySpend("Transport", "🚌", 140.0, 120.0),
        CategorySpend("Fun", "🎬", 60.0, 150.0),
        CategorySpend("Other", "📦", 45.0, null),
    )

    val transactions = listOf(
        Transaction("Starbucks", "☕", "Food", "Today", 6.45, isIncome = false),
        Transaction("Paycheque", "💼", null, "Nov 15", 1600.00, isIncome = true),
        Transaction("Save-On-Foods", "🛒", "Food", "Nov 14", 82.30, isIncome = false,
            note = "Milk, eggs, bread"),
        Transaction("Compass Card reload", "🚌", "Transport", "Nov 12", 50.00, isIncome = false),
        Transaction("Cineplex", "🎬", "Fun", "Nov 10", 24.00, isIncome = false,
            note = "Movie night with roommates"),
    )

    // Totals for the month, calculated from the sample lists above.
    val totalSpent get() = categories.sumOf { it.spent }
    const val totalIncome = 3200.00
}
