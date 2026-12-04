package com.example.budgettrackerapp.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * DAO = "Data Access Object": the list of database operations for categories.
 * Room writes the actual SQL code for these functions at build time.
 * Every query filters by userId so users never see each other's data.
 */
@Dao
interface CategoryDao {

    /** All of a user's categories, "Other" last. The Flow re-emits whenever the table changes. */
    @Query("SELECT * FROM categories WHERE userId = :userId ORDER BY isOther, id")
    fun observeCategories(userId: String): Flow<List<Category>>

    /** Same list, read once (not live). */
    @Query("SELECT * FROM categories WHERE userId = :userId ORDER BY isOther, id")
    suspend fun getCategories(userId: String): List<Category>

    @Query("SELECT COUNT(*) FROM categories WHERE userId = :userId")
    suspend fun countForUser(userId: String): Int

    /** IGNORE = skip a row if that user already has a category with the same name. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<Category>)

    /** Adds one category and returns its new id (used by "Restore from cloud"). */
    @Insert
    suspend fun insert(category: Category): Long

    @Update
    suspend fun update(category: Category)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: Int)

    /** Gives all of [fromUserId]'s categories to [toUserId] (used when a guest logs in). */
    @Query("UPDATE categories SET userId = :toUserId WHERE userId = :fromUserId")
    suspend fun moveToUser(fromUserId: String, toUserId: String)

    /** Removes all of a user's categories (used by "Reset all data"). */
    @Query("DELETE FROM categories WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}
