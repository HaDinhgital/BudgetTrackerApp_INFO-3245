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
)

/** OK / near limit / over limit. Used for both category bars and the overall budget bar. */
enum class BudgetStatus { OK, NEAR, OVER }

/** "Near limit" starts at 85%. "Over" means strictly more than the limit. */
fun budgetStatus(spent: Double, limit: Double): BudgetStatus = when {
    spent > limit -> BudgetStatus.OVER
    spent >= limit * 0.85 -> BudgetStatus.NEAR
    else -> BudgetStatus.OK
}

/** The five states of a CATEGORY limit bar on Home (more detailed than [BudgetStatus]). */
enum class LimitStatus { OK, NEAR, VERY_CLOSE, REACHED, OVER }

/**
 * Category limit status, compared in cents so $40.00 of $40.00 is exactly "reached":
 *  - under 85%            -> OK (green)
 *  - 85% to 90%           -> NEAR (yellow)
 *  - over 90%, under 100% -> VERY_CLOSE (red)
 *  - exactly 100%         -> REACHED (red, with "!")
 *  - over 100%            -> OVER (red + striped overspend)
 */
fun limitStatus(spent: Double, limit: Double): LimitStatus {
    val spentCents = toCents(spent)
    val limitCents = toCents(limit)
    val ratio = if (limitCents == 0L) Double.MAX_VALUE else spentCents.toDouble() / limitCents
    return when {
        spentCents > limitCents -> LimitStatus.OVER
        spentCents == limitCents -> LimitStatus.REACHED
        ratio > 0.90 -> LimitStatus.VERY_CLOSE
        ratio >= 0.85 -> LimitStatus.NEAR
        else -> LimitStatus.OK
    }
}

