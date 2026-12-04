package com.example.budgettrackerapp.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Database operations for the month-by-month budgets:
 * the overall budget (MonthlyBudget) and the category limits (CategoryBudget).
 * Every query filters by userId and month ("yyyy-MM").
 */
@Dao
interface BudgetDao {

    // ---------- Overall monthly budget ----------

    /** The month's budget row, live (null if that month has no budget). */
    @Query("SELECT * FROM monthly_budgets WHERE userId = :userId AND month = :month")
    fun observeMonthlyBudget(userId: String, month: String): Flow<MonthlyBudget?>

    @Query("SELECT * FROM monthly_budgets WHERE userId = :userId AND month = :month")
    suspend fun getMonthlyBudget(userId: String, month: String): MonthlyBudget?

    /**
     * The newest budget from BEFORE [month] (null if there is none).
     * "yyyy-MM" text sorts in date order, so "<" and ORDER BY work on it.
     */
    @Query(
        "SELECT * FROM monthly_budgets WHERE userId = :userId AND month < :month " +
            "ORDER BY month DESC LIMIT 1"
    )
    suspend fun getLatestBudgetBefore(userId: String, month: String): MonthlyBudget?

    @Insert
    suspend fun insertMonthlyBudget(budget: MonthlyBudget)

    @Update
    suspend fun updateMonthlyBudget(budget: MonthlyBudget)

    // ---------- Category limits ----------

    /** All category limit rows for one month, live. */
    @Query("SELECT * FROM category_budgets WHERE userId = :userId AND month = :month")
    fun observeCategoryBudgets(userId: String, month: String): Flow<List<CategoryBudget>>

    @Query("SELECT * FROM category_budgets WHERE userId = :userId AND month = :month")
    suspend fun getCategoryBudgets(userId: String, month: String): List<CategoryBudget>

    /** IGNORE = skip a row if that category already has a limit row for that month. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoryBudgets(budgets: List<CategoryBudget>)

    @Update
    suspend fun updateCategoryBudget(budget: CategoryBudget)

    /** Removes every category limit for one month (other months are not touched). */
    @Query("DELETE FROM category_budgets WHERE userId = :userId AND month = :month")
    suspend fun deleteCategoryBudgetsForMonth(userId: String, month: String)

    // ---------- Cloud backup (all months at once) ----------

    @Query("SELECT * FROM monthly_budgets WHERE userId = :userId ORDER BY month")
    suspend fun getAllMonthlyBudgets(userId: String): List<MonthlyBudget>

    @Query("SELECT * FROM category_budgets WHERE userId = :userId ORDER BY month")
    suspend fun getAllCategoryBudgets(userId: String): List<CategoryBudget>

    // ---------- Moving guest data to an account ----------

    @Query("SELECT COUNT(*) FROM monthly_budgets WHERE userId = :userId")
    suspend fun countMonthlyBudgets(userId: String): Int

    @Query("UPDATE category_budgets SET categoryId = :toCategoryId WHERE categoryId = :fromCategoryId")
    suspend fun changeCategory(fromCategoryId: Int, toCategoryId: Int)

    /** Deletes [fromUserId]'s limits for months where [toUserId] already has a budget. */
    @Query(
        "DELETE FROM category_budgets WHERE userId = :fromUserId AND month IN " +
            "(SELECT month FROM monthly_budgets WHERE userId = :toUserId)"
    )
    suspend fun deleteCategoryBudgetsInOverlappingMonths(fromUserId: String, toUserId: String)

    /** Deletes [fromUserId]'s budgets for months where [toUserId] already has one. */
    @Query(
        "DELETE FROM monthly_budgets WHERE userId = :fromUserId AND month IN " +
            "(SELECT month FROM monthly_budgets WHERE userId = :toUserId)"
    )
    suspend fun deleteMonthlyBudgetsInOverlappingMonths(fromUserId: String, toUserId: String)

    // OR IGNORE = skip a row that would clash with a row the account already has.
    @Query("UPDATE OR IGNORE monthly_budgets SET userId = :toUserId WHERE userId = :fromUserId")
    suspend fun moveMonthlyBudgetsToUser(fromUserId: String, toUserId: String)

    @Query("UPDATE OR IGNORE category_budgets SET userId = :toUserId WHERE userId = :fromUserId")
    suspend fun moveCategoryBudgetsToUser(fromUserId: String, toUserId: String)

    // ---------- Reset all data ----------

    @Query("DELETE FROM monthly_budgets WHERE userId = :userId")
    suspend fun deleteMonthlyBudgetsForUser(userId: String)

    @Query("DELETE FROM category_budgets WHERE userId = :userId")
    suspend fun deleteCategoryBudgetsForUser(userId: String)
}
