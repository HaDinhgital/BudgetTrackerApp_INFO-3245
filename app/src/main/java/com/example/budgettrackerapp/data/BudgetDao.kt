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

    // ---------- Reset all data ----------

    @Query("DELETE FROM monthly_budgets WHERE userId = :userId")
    suspend fun deleteMonthlyBudgetsForUser(userId: String)

    @Query("DELETE FROM category_budgets WHERE userId = :userId")
    suspend fun deleteCategoryBudgetsForUser(userId: String)
}
