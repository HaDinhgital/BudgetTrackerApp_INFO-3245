package com.example.budgettrackerapp.data

import android.content.Context
import androidx.room.withTransaction
import com.example.budgettrackerapp.DateUtils
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Copies the logged-in user's data between Room (this phone) and Firestore (the cloud).
 *
 * The whole backup is ONE Firestore document: backups/{uid}. It holds four lists:
 * categories, transactions, monthlyBudgets and categoryBudgets. The Firestore security rules
 * (firestore.rules in the project folder) only let a user read and write their own document.
 * (A Firestore document can be up to 1 MB, which is several thousand transactions.)
 */
class CloudBackup(private val context: Context) {

    private val db = AppDatabase.get(context)
    private val categoryDao = db.categoryDao()
    private val transactionDao = db.transactionDao()
    private val budgetDao = db.budgetDao()

    /** The current user's backup document in Firestore. */
    private fun backupDocument(): DocumentReference =
        FirebaseFirestore.getInstance().collection("backups").document(UserSession.userId)

    /** What a backup or restore did, so the screen can show a message. */
    data class Result(val transactionCount: Int, val backedUpAt: Long)

    /**
     * Saves everything this user has on the phone to the cloud, replacing their old backup.
     * Throws an exception if it fails (e.g. no internet).
     */
    suspend fun backUp(): Result {
        val uid = UserSession.userId

        // 1. Read everything from Room.
        val categories = categoryDao.getCategories(uid)
        val transactions = transactionDao.getAllForUser(uid)
        val monthlyBudgets = budgetDao.getAllMonthlyBudgets(uid)
        val categoryBudgets = budgetDao.getAllCategoryBudgets(uid)

        // 2. Turn each row into a simple map (key -> value) that Firestore can store.
        //    Category ids are kept so transactions and limits can be linked back on restore.
        val now = System.currentTimeMillis()
        val document = mapOf(
            "backedUpAt" to now,
            "categories" to categories.map {
                mapOf("id" to it.id, "name" to it.name, "emoji" to it.emoji, "isOther" to it.isOther)
            },
            "transactions" to transactions.map {
                mapOf(
                    "name" to it.name, "amount" to it.amount, "type" to it.type,
                    "categoryId" to it.categoryId, "date" to it.date, "note" to it.note,
                )
            },
            "monthlyBudgets" to monthlyBudgets.map {
                mapOf("month" to it.month, "overallBudget" to it.overallBudget)
            },
            "categoryBudgets" to categoryBudgets.map {
                mapOf("month" to it.month, "categoryId" to it.categoryId, "limit" to it.limit)
            },
        )

        // 3. Upload it. set() replaces the whole document. Without internet, Firestore would keep
        //    waiting, so we give up after 20 seconds and show an error instead.
        withTimeout(TIMEOUT_MS) { backupDocument().set(document).await() }
        return Result(transactions.size, now)
    }

    /**
     * Replaces this user's data on the phone with their cloud backup.
     * Returns null if they have no backup yet. Throws an exception if it fails.
     */
    suspend fun restore(): Result? {
        val uid = UserSession.userId

        // 1. Download the backup. Source.SERVER = really ask the cloud (not an old cached copy).
        val snapshot = withTimeout(TIMEOUT_MS) { backupDocument().get(Source.SERVER).await() }
        val data = snapshot.data ?: return null

        val categories = data.listOfMaps("categories")
        val transactions = data.listOfMaps("transactions")
        val monthlyBudgets = data.listOfMaps("monthlyBudgets")
        val categoryBudgets = data.listOfMaps("categoryBudgets")

        // 2. Replace the local data. withTransaction = if anything fails, nothing is changed.
        db.withTransaction {
            // Delete this user's current data (children before the categories they point to).
            transactionDao.deleteAllForUser(uid)
            budgetDao.deleteCategoryBudgetsForUser(uid)
            budgetDao.deleteMonthlyBudgetsForUser(uid)
            categoryDao.deleteAllForUser(uid)

            // Insert the categories. Room gives each one a NEW id (the old ids might be used by
            // another account on this phone), so remember old id -> new id.
            val newCategoryId = mutableMapOf<Long, Int>()
            for (c in categories) {
                val newId = categoryDao.insert(
                    Category(
                        userId = uid,
                        name = c["name"] as String,
                        emoji = c["emoji"] as String,
                        isOther = c["isOther"] as Boolean,
                    )
                )
                newCategoryId[c.long("id")] = newId.toInt()
            }

            // Insert the transactions, pointing to the new category ids (null stays null for income).
            for (t in transactions) {
                transactionDao.insert(
                    TransactionEntity(
                        userId = uid,
                        name = t["name"] as String,
                        amount = t.double("amount"),
                        type = t["type"] as String,
                        categoryId = (t["categoryId"] as Number?)?.let { newCategoryId[it.toLong()] },
                        date = t.long("date"),
                        note = t["note"] as String?,
                    )
                )
            }

            for (m in monthlyBudgets) {
                budgetDao.insertMonthlyBudget(
                    MonthlyBudget(userId = uid, month = m["month"] as String, overallBudget = m.double("overallBudget"))
                )
            }

            budgetDao.insertCategoryBudgets(
                categoryBudgets.mapNotNull { b ->
                    // Skip a limit whose category is missing from the backup (shouldn't happen).
                    val categoryId = newCategoryId[b.long("categoryId")] ?: return@mapNotNull null
                    CategoryBudget(
                        userId = uid,
                        month = b["month"] as String,
                        categoryId = categoryId,
                        limit = (b["limit"] as Number?)?.toDouble(),
                    )
                }
            )
        }

        // 3. Same clean-up as when the app opens: default categories if the backup had none,
        //    and this month's budget copied from the latest month if the backup is older.
        val repository = BudgetRepository(context)
        repository.ensureDefaultCategories()
        repository.ensureMonthBudget(DateUtils.monthKey())

        return Result(transactions.size, data.long("backedUpAt"))
    }

    // ----- Small helpers for reading Firestore values -----
    // Firestore gives numbers back as Long or Double, so we read them as "Number" first.

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.listOfMaps(key: String): List<Map<String, Any?>> =
        (this[key] as? List<Map<String, Any?>>).orEmpty()

    private fun Map<String, Any?>.long(key: String): Long = (this[key] as Number).toLong()

    private fun Map<String, Any?>.double(key: String): Double = (this[key] as Number).toDouble()

    companion object {
        private const val TIMEOUT_MS = 20_000L
    }
}
