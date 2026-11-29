package com.example.budgettrackerapp.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** The two allowed values for [TransactionEntity.type]. */
object TransactionType {
    const val EXPENSE = "EXPENSE"
    const val INCOME = "INCOME"
}

/**
 * One income or expense. Named TransactionEntity so it doesn't clash with Room's @Transaction.
 */
@Entity(
    tableName = "transactions",
    // categoryId must point to a real category (or be null for income).
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
        )
    ],
    // Indexes make lookups by user/date and by category fast.
    indices = [Index("userId", "date"), Index("categoryId")]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val userId: String,
    val name: String,
    val amount: Double,          // always positive; `type` says if it's income or expense
    val type: String,            // TransactionType.EXPENSE or TransactionType.INCOME
    val categoryId: Int?,        // required for expenses, null for income
    val date: Long,              // milliseconds since 1970 (System.currentTimeMillis() style)
    val note: String? = null,
)
