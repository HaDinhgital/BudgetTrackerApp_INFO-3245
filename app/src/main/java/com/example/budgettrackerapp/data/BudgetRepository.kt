package com.example.budgettrackerapp.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * The one place screens (ViewModels) go to read or save data.
 * It hides which DAO is used and always passes the current userId.
 */
class BudgetRepository(context: Context) {

    private val db = AppDatabase.get(context)
    private val categoryDao = db.categoryDao()
    private val transactionDao = db.transactionDao()
    private val budgetDao = db.budgetDao()

    private val userId get() = UserSession.userId

    // ---------- Categories ----------

    fun observeCategories(): Flow<List<Category>> = categoryDao.observeCategories(userId)

    suspend fun getCategories(): List<Category> = categoryDao.getCategories(userId)

    /**
     * Gives the current user the 5 default categories the first time they open the app.
     * Safe to call on every launch: it does nothing if the user already has categories.
     */
    suspend fun ensureDefaultCategories() {
        val uid = userId
        if (categoryDao.countForUser(uid) > 0) return
        categoryDao.insertAll(
            listOf(
                Category(userId = uid, name = "Rent", emoji = "🏠"),
                Category(userId = uid, name = "Food", emoji = "🍔"),
                Category(userId = uid, name = "Transport", emoji = "🚌"),
                Category(userId = uid, name = "Fun", emoji = "🎬"),
                Category(userId = uid, name = "Other", emoji = "📦", isOther = true),
            )
        )
    }

    // ---------- Transactions ----------

    fun observeTransactionsBetween(start: Long, end: Long): Flow<List<TransactionEntity>> =
        transactionDao.observeBetween(userId, start, end)

    fun observeRecentTransactions(count: Int): Flow<List<TransactionEntity>> =
        transactionDao.observeRecent(userId, count)

    suspend fun addTransaction(transaction: TransactionEntity): Long =
        transactionDao.insert(transaction.copy(userId = userId))

    suspend fun getTransaction(id: Int): TransactionEntity? = transactionDao.getById(userId, id)

    fun observeTransaction(id: Int): Flow<TransactionEntity?> = transactionDao.observeById(userId, id)

    /** Saves changes to an existing transaction (matched by its id). */
    suspend fun updateTransaction(transaction: TransactionEntity) =
        transactionDao.update(transaction.copy(userId = userId))

    suspend fun deleteTransaction(transaction: TransactionEntity) = transactionDao.delete(transaction)

    // ---------- Budgets (one set per month, month = "yyyy-MM") ----------

    /** The month's overall budget, or null if that month has none. Updates live. */
    fun observeMonthlyBudget(month: String): Flow<Double?> =
        budgetDao.observeMonthlyBudget(userId, month).map { it?.overallBudget }

    /** Sets the overall budget for [month] (creates the month's row if needed). */
    suspend fun setMonthlyBudget(month: String, amount: Double) {
        ensureMonthBudget(month)
        val existing = budgetDao.getMonthlyBudget(userId, month)
        if (existing == null) {
            budgetDao.insertMonthlyBudget(MonthlyBudget(userId = userId, month = month, overallBudget = amount))
        } else {
            budgetDao.updateMonthlyBudget(existing.copy(overallBudget = amount))
        }
    }

    /**
     * Every category paired with its limit for [month] (null = no limit that month).
     * Updates live when a category or a limit changes.
     */
    fun observeCategoryLimits(month: String): Flow<List<CategoryLimit>> = combine(
        categoryDao.observeCategories(userId),
        budgetDao.observeCategoryBudgets(userId, month),
    ) { categories, limits ->
        val limitByCategory = limits.associateBy { it.categoryId }
        categories.map { CategoryLimit(it, limitByCategory[it.id]?.limit) }
    }

    /** Sets (or with null, removes) a category's limit for [month] only. */
    suspend fun setCategoryLimit(month: String, category: Category, limit: Double?) {
        ensureMonthBudget(month)
        val existing = budgetDao.getCategoryBudgets(userId, month).firstOrNull { it.categoryId == category.id }
        if (existing == null) {
            budgetDao.insertCategoryBudgets(
                listOf(CategoryBudget(userId = userId, month = month, categoryId = category.id, limit = limit))
            )
        } else {
            budgetDao.updateCategoryBudget(existing.copy(limit = limit))
        }
    }

    /** Removes all category limits for [month] only. The overall budget stays. */
    suspend fun clearCategoryLimits(month: String) =
        budgetDao.deleteCategoryBudgetsForMonth(userId, month)

    /**
     * Starts a new month's budget: if [month] has no budget yet, copy the overall budget and the
     * category limits from the most recent earlier month that has one (usually last month).
     * Does nothing if [month] already has a budget, or if there is no earlier budget to copy.
     * Called when the app opens and before any budget edit.
     */
    suspend fun ensureMonthBudget(month: String) {
        val uid = userId
        db.withTransaction {
            if (budgetDao.getMonthlyBudget(uid, month) != null) return@withTransaction
            val previous = budgetDao.getLatestBudgetBefore(uid, month) ?: return@withTransaction

            budgetDao.insertMonthlyBudget(MonthlyBudget(userId = uid, month = month, overallBudget = previous.overallBudget))
            // Same limits, new month. id = 0 so Room gives each copy a new id.
            val copiedLimits = budgetDao.getCategoryBudgets(uid, previous.month)
                .map { it.copy(id = 0, month = month) }
            budgetDao.insertCategoryBudgets(copiedLimits)
        }
    }

    // ---------- Reset ----------

    /**
     * Deletes ALL of the current user's data: transactions, categories and every month's budgets,
     * then gives them the 5 default categories again (like a fresh install).
     * withTransaction = all the database steps happen together, or none of them do.
     * Other users' data and the app settings (theme, currency) are not touched.
     */
    suspend fun resetAllData() {
        val uid = userId
        db.withTransaction {
            transactionDao.deleteAllForUser(uid)
            budgetDao.deleteCategoryBudgetsForUser(uid)
            budgetDao.deleteMonthlyBudgetsForUser(uid)
            categoryDao.deleteAllForUser(uid)
            ensureDefaultCategories()
        }
    }
}
