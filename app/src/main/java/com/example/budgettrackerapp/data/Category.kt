package com.example.budgettrackerapp.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One spending category (Rent, Food, ...) belonging to one user.
 * Each row in the "categories" table is one Category.
 */
@Entity(
    tableName = "categories",
    // A user can't have two categories with the same name.
    indices = [Index(value = ["userId", "name"], unique = true)]
)
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,  // 0 = let Room pick the next id
    val userId: String,
    val name: String,
    val emoji: String,
    // (Limits are NOT stored here: each month has its own, see CategoryBudget.)
    // True only for "Other", which can never be deleted.
    val isOther: Boolean = false,
)
