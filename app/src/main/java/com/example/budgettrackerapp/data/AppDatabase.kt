package com.example.budgettrackerapp.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The app's Room database (a SQLite file named "budget_tracker.db" on the phone).
 *
 * If you change an entity (add/rename a field), bump `version` by 1. During development the
 * fallback below simply wipes and recreates the database when the version changes.
 */
@Database(
    entities = [
        Category::class, TransactionEntity::class, MonthlyBudget::class, CategoryBudget::class,
    ],
    // Version 2: added monthly_budgets + category_budgets and removed the limit from categories.
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao

    companion object {
        // Only one database object should exist for the whole app.
        @Volatile
        private var instance: AppDatabase? = null

        /** Returns the single shared database, creating it the first time. */
        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "budget_tracker.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
