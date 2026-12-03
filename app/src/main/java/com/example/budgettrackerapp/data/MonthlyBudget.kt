package com.example.budgettrackerapp.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A user's overall budget for ONE month. Each month has its own row, so past months keep the
 * budget they had at the time (budget history).
 */
@Entity(
    tableName = "monthly_budgets",
    // One row per user per month.
    indices = [Index(value = ["userId", "month"], unique = true)]
)
data class MonthlyBudget(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val userId: String,
    val month: String,           // "yyyy-MM", e.g. "2026-11" (see DateUtils.monthKey)
    val overallBudget: Double,
)
