package com.example.budgettrackerapp.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow

/**
 * The one place screens (ViewModels) go to read or save data.
 * It hides which DAO is used and always passes the current userId.
 */
class BudgetRepository(context: Context) {

    private val db = AppDatabase.get(context)
    private val categoryDao = db.categoryDao()
    private val transactionDao = db.transactionDao()
    private val budgetPrefs = BudgetPrefs(context)

    private val userId get() = UserSession.userId

    // ---------- Categories ----------

    fun observeCategories(): Flow<List<Category>> = categoryDao.observeCategories(userId)

    suspend fun getCategories(): List<Category> = categoryDao.getCategories(userId)

    /** Sets (or with null, removes) a category's monthly limit. */
    suspend fun setCategoryLimit(category: Category, limit: Double?) =
        categoryDao.update(category.copy(limit = limit))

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

    // ---------- Monthly budget (SharedPreferences) ----------

    /** The overall monthly budget, or null if not set yet. Updates live. */
    fun observeMonthlyBudget(): Flow<Double?> = budgetPrefs.observeMonthlyBudget(userId)

    fun setMonthlyBudget(amount: Double) = budgetPrefs.setMonthlyBudget(userId, amount)

    // ---------- Reset ----------

    /**
     * Deletes ALL of the current user's data: transactions, categories and the monthly budget,
     * then gives them the 5 default categories again (like a fresh install).
     * withTransaction = all the database steps happen together, or none of them do.
     * Other users' data and the app settings (theme, currency) are not touched.
     */
    suspend fun resetAllData() {
        val uid = userId
        db.withTransaction {
            transactionDao.deleteAllForUser(uid)
            categoryDao.deleteAllForUser(uid)
            ensureDefaultCategories()
        }
        budgetPrefs.clearMonthlyBudget(uid)
    }
}
