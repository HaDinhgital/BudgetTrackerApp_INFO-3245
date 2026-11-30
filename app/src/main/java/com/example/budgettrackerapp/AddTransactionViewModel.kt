package com.example.budgettrackerapp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.budgettrackerapp.data.BudgetRepository
import com.example.budgettrackerapp.data.Category
import com.example.budgettrackerapp.data.TransactionEntity
import com.example.budgettrackerapp.data.TransactionType
import kotlinx.coroutines.flow.Flow
import java.util.Calendar
import java.util.TimeZone

/**
 * Holds the state of the Add sheet (which step, chosen type, date, category) and saves
 * the transaction. Also used to edit an existing transaction (see [loadForEdit]). A ViewModel survives screen rotation, so nothing is lost when the phone turns.
 */
class AddTransactionViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = BudgetRepository(app)

    /** The user's categories from the database, for the chips. Updates live. */
    val categories: Flow<List<Category>> = repository.observeCategories()

    /** null = still on step 1 (choosing). Otherwise TransactionType.EXPENSE or INCOME. */
    var type: String? = null

    /** The transaction's date/time. Defaults to right now ("Today"). */
    var dateMillis: Long = System.currentTimeMillis()
        private set

    /** The chosen category chip (expenses only). */
    var selectedCategoryId: Int? = null

    /** In edit mode: the id of the transaction being edited. null = adding a new one. */
    var editingId: Int? = null
        private set

    /** True once the transaction being edited has been loaded (so rotation doesn't reload it). */
    var editLoaded = false
        private set

    /**
     * Edit mode: loads an existing transaction and copies its type, date and category into this
     * ViewModel. Returns it so the screen can fill in the text boxes, or null if it's gone.
     */
    suspend fun loadForEdit(id: Int): TransactionEntity? {
        val t = repository.getTransaction(id) ?: return null
        editingId = id
        type = t.type
        dateMillis = t.date
        selectedCategoryId = t.categoryId
        editLoaded = true
        return t
    }

    /** What happened when the user tapped Save. */
    enum class SaveResult { SAVED, INVALID_AMOUNT, MISSING_CATEGORY }

    /**
     * The date picker gives back midnight UTC of the chosen day. We keep the chosen
     * year/month/day but use the current local time of day, so entries on the same day
     * stay in the order they were added.
     */
    fun setDateFromPicker(utcMidnight: Long) {
        val picked = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMidnight }
        val local = Calendar.getInstance().apply {
            set(picked.get(Calendar.YEAR), picked.get(Calendar.MONTH), picked.get(Calendar.DAY_OF_MONTH))
        }
        dateMillis = local.timeInMillis
    }

    /** The opposite of setDateFromPicker: the selected local date as midnight UTC, for the picker. */
    fun dateForPicker(): Long {
        val local = Calendar.getInstance().apply { timeInMillis = dateMillis }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    /**
     * Checks the form and saves it to the database.
     * This is a `suspend` function: the caller waits for the save to finish before closing the sheet.
     */
    suspend fun save(amountText: String, nameText: String, noteText: String): SaveResult {
        // parseAmount (Money.kt) accepts "12,50" too and rounds to cents.
        val amount = parseAmount(amountText)
        if (amount == null || amount <= 0.0) return SaveResult.INVALID_AMOUNT

        val isExpense = type == TransactionType.EXPENSE
        val categoryId = if (isExpense) selectedCategoryId else null
        if (isExpense && categoryId == null) return SaveResult.MISSING_CATEGORY

        // Blank name -> use the category's name for expenses, or "Income" for income.
        val name = nameText.trim().ifEmpty {
            if (isExpense) repository.getCategories().firstOrNull { it.id == categoryId }?.name ?: "Expense"
            else "Income"
        }

        val transaction = TransactionEntity(
            id = editingId ?: 0,  // 0 = new row; otherwise the row being edited
            userId = "",          // the repository fills in the current user's id
            name = name,
            amount = amount,
            type = type ?: TransactionType.EXPENSE,
            categoryId = categoryId,
            date = dateMillis,
            note = noteText.trim().ifEmpty { null },  // empty note is saved as "no note"
        )
        // Edit mode updates the existing row; otherwise insert a new one.
        if (editingId != null) repository.updateTransaction(transaction)
        else repository.addTransaction(transaction)
        return SaveResult.SAVED
    }
}
