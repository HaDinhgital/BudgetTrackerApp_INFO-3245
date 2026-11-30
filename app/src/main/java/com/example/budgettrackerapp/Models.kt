package com.example.budgettrackerapp

import com.example.budgettrackerapp.data.Category
import com.example.budgettrackerapp.data.TransactionEntity
import com.example.budgettrackerapp.data.TransactionType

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
    val note: String? = null,    // optional note; lists only show an icon if it exists
    val id: Int = 0,             // database id, used to open the transaction when tapped
)

/** Emoji shown for income, which has no category. */
const val INCOME_EMOJI = "💰"

/**
 * Turns a database row into the display [Transaction] used by the lists.
 * [categoryById] is used to look up the category's emoji and name.
 */
fun TransactionEntity.toDisplay(categoryById: Map<Int, Category>, dateText: String): Transaction {
    val category = categoryById[categoryId]
    return Transaction(
        name = name,
        emoji = category?.emoji ?: INCOME_EMOJI,
        category = category?.name,
        dateText = dateText,
        amount = amount,
        isIncome = type == TransactionType.INCOME,
        note = note,
        id = id,
    )
}

/** One entry in the Transactions screen's list: either a date header or a transaction row. */
sealed class TransactionListItem {
    data class Header(val label: String) : TransactionListItem()
    data class Row(val transaction: Transaction) : TransactionListItem()
}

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

