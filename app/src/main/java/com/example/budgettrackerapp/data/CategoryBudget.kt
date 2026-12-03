package com.example.budgettrackerapp.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One category's limit for ONE month (e.g. Food in 2026-11 = $400).
 * A category with no row (or a row with limit = null) has no limit that month.
 */
@Entity(
    tableName = "category_budgets",
    // If a category is deleted, its limits are deleted too (CASCADE).
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    // One limit per category per month, and fast lookups by category.
    indices = [Index(value = ["userId", "month", "categoryId"], unique = true), Index("categoryId")]
)
data class CategoryBudget(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val userId: String,
    val month: String,           // "yyyy-MM"
    val categoryId: Int,
    // null = no limit. The column is named limit_amount because LIMIT is a reserved word in SQL.
    @ColumnInfo(name = "limit_amount") val limit: Double?,
)

/**
 * Not a table: a category together with its limit for the month being shown.
 * The Home and Budgets screens use this.
 */
data class CategoryLimit(
    val category: Category,
    val limit: Double?,          // null = no limit this month
)
