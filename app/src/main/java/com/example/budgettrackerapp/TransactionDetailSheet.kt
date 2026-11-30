package com.example.budgettrackerapp

import android.app.Application
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.example.budgettrackerapp.data.BudgetRepository
import com.example.budgettrackerapp.data.Category
import com.example.budgettrackerapp.data.TransactionEntity
import com.example.budgettrackerapp.data.TransactionType
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the detail sheet shows. [transaction] is null once it has been deleted. */
data class TransactionDetailState(val transaction: TransactionEntity?, val category: Category?)

/**
 * ViewModel for one transaction's detail sheet. The transaction id comes from the sheet's
 * arguments (Android passes fragment arguments into the SavedStateHandle for us).
 */
class TransactionDetailViewModel(app: Application, savedState: SavedStateHandle) : AndroidViewModel(app) {

    private val repository = BudgetRepository(app)
    private val id: Int = savedState[TransactionDetailSheet.ARG_ID] ?: 0

    /** Live: updates after an edit, and becomes (null, null) after a delete. */
    val state: StateFlow<TransactionDetailState?> = combine(
        repository.observeTransaction(id),
        repository.observeCategories(),
    ) { transaction, categories ->
        TransactionDetailState(transaction, categories.firstOrNull { it.id == transaction?.categoryId })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun delete() {
        state.value?.transaction?.let { repository.deleteTransaction(it) }
    }
}

/**
 * Bottom sheet showing one transaction in full (including the whole note),
 * with Edit (opens the Add sheet in edit mode) and Delete (asks first).
 * Open it with: TransactionDetailSheet.newInstance(id).show(fragmentManager, "detail")
 */
class TransactionDetailSheet : BottomSheetDialogFragment() {

    private val viewModel: TransactionDetailViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.bottom_sheet_transaction_detail, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<View>(R.id.btn_edit).setOnClickListener {
            // Swap this sheet for the Add sheet in edit mode.
            val id = requireArguments().getInt(ARG_ID)
            AddTransactionSheet.newEdit(id).show(parentFragmentManager, "edit_transaction")
            dismiss()
        }
        view.findViewById<View>(R.id.btn_delete).setOnClickListener { confirmDelete() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    when {
                        state == null -> Unit                     // still loading
                        state.transaction == null -> dismiss()    // it was deleted
                        else -> render(view, state.transaction, state.category)
                    }
                }
            }
        }
    }

    private fun render(view: View, t: TransactionEntity, category: Category?) {
        val isIncome = t.type == TransactionType.INCOME
        view.findViewById<TextView>(R.id.tv_detail_emoji).text = category?.emoji ?: INCOME_EMOJI
        view.findViewById<TextView>(R.id.tv_detail_name).text = t.name

        view.findViewById<TextView>(R.id.tv_detail_amount).apply {
            text = (if (isIncome) "+" else "−") + formatMoney(t.amount)
            setTextColor(ContextCompat.getColor(context, if (isIncome) R.color.ok else R.color.text_primary))
        }
        view.findViewById<TextView>(R.id.tv_detail_category).text =
            if (isIncome) getString(R.string.filter_income)
            else "${category?.emoji ?: ""} ${category?.name ?: ""} · ${getString(R.string.expense)}".trim()
        view.findViewById<TextView>(R.id.tv_detail_date).text = DateUtils.fullDate(t.date)

        // The full note, or a grey "No note".
        view.findViewById<TextView>(R.id.tv_detail_note).apply {
            val note = t.note
            if (note.isNullOrBlank()) {
                setText(R.string.no_note)
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            } else {
                text = note
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            }
        }
    }

    /** Asks "Delete this transaction?" before deleting. */
    private fun confirmDelete() {
        val t = viewModel.state.value?.transaction ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_title)
            .setMessage(getString(R.string.delete_message, t.name, formatMoney(t.amount)))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                // Use the Activity's scope so the delete finishes even though this sheet closes.
                val appContext = requireContext().applicationContext
                requireActivity().lifecycleScope.launch {
                    viewModel.delete()
                    Toast.makeText(appContext, R.string.transaction_deleted, Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    companion object {
        const val ARG_ID = "transaction_id"

        fun newInstance(transactionId: Int) = TransactionDetailSheet().apply {
            arguments = bundleOf(ARG_ID to transactionId)
        }
    }
}
