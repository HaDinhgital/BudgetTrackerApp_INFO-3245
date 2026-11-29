package com.example.budgettrackerapp.data

import androidx.room.ColumnInfo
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
    // Optional monthly limit; null means "no limit". The column is named limit_amount
    // because LIMIT is a reserved word in SQL.
    @ColumnInfo(name = "limit_amount") val limit: Double? = null,
    // True only for "Other", which can never be deleted.
    val isOther: Boolean = false,
)
