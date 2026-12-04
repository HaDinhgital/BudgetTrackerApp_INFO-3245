package com.example.budgettrackerapp.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Database operations for transactions. Every query filters by userId. */
@Dao
interface TransactionDao {

    /** A user's transactions between two dates (start inclusive, end exclusive), newest first. */
    @Query(
        "SELECT * FROM transactions WHERE userId = :userId AND date >= :start AND date < :end " +
            "ORDER BY date DESC, id DESC"
    )
    fun observeBetween(userId: String, start: Long, end: Long): Flow<List<TransactionEntity>>

    /** The newest [count] transactions of any month, newest first (for "Recent transactions"). */
    @Query("SELECT * FROM transactions WHERE userId = :userId ORDER BY date DESC, id DESC LIMIT :count")
    fun observeRecent(userId: String, count: Int): Flow<List<TransactionEntity>>

    /** One transaction by id (null if it doesn't exist or belongs to another user). */
    @Query("SELECT * FROM transactions WHERE userId = :userId AND id = :id")
    suspend fun getById(userId: String, id: Int): TransactionEntity?

    /** Same, but live: emits again when it's edited, and null once it's deleted. */
    @Query("SELECT * FROM transactions WHERE userId = :userId AND id = :id")
    fun observeById(userId: String, id: Int): Flow<TransactionEntity?>

    /** Every transaction a user has, oldest first (used by "Back up to cloud"). */
    @Query("SELECT * FROM transactions WHERE userId = :userId ORDER BY date, id")
    suspend fun getAllForUser(userId: String): List<TransactionEntity>

    /** Returns the new row's id. */
    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Delete
    suspend fun delete(transaction: TransactionEntity)

    /** Removes all of a user's transactions (used by "Reset all data"). */
    @Query("DELETE FROM transactions WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}
