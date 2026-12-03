package com.example.budgettrackerapp

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.budgettrackerapp.data.Category
import com.example.budgettrackerapp.data.TransactionType
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.datepicker.MaterialDatePicker
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * The bottom sheet opened by the "Add" button (and, via [newEdit], by "Edit" on a transaction).
 * Step 1: choose Expense or Income. Step 2: fill in the form and Save to the database.
 * All state lives in [AddTransactionViewModel] so it survives rotation.
 */
class AddTransactionSheet : BottomSheetDialogFragment() {

    private val viewModel: AddTransactionViewModel by viewModels()

    // Views we use in more than one function
    private lateinit var stepChoose: View
    private lateinit var stepForm: View
    private lateinit var amount: EditText
    private lateinit var chips: ChipGroup
    private lateinit var categoryError: TextView
    private lateinit var dateButton: MaterialButton

    // True while we rebuild the chips, so the "checked" listener ignores those changes.
    private var rebuildingChips = false

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.bottom_sheet_add_transaction, container, false)

    override fun onStart() {
        super.onStart()
        // Open the sheet fully (not half-way) so the whole form is visible above the keyboard.
        (dialog as? BottomSheetDialog)?.behavior?.apply {
            state = BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        stepChoose = view.findViewById(R.id.step_choose)
        stepForm = view.findViewById(R.id.step_form)
        amount = view.findViewById(R.id.et_amount)
        amount.hint = "${currencySymbol()}0.00"  // e.g. "$0.00" or "€0.00" (Settings > Currency)
        chips = view.findViewById(R.id.chip_categories)
        categoryError = view.findViewById(R.id.tv_category_error)
        dateButton = view.findViewById(R.id.btn_date)

        // ----- Step 1: Expense or Income -----
        view.findViewById<MaterialButton>(R.id.btn_choose_expense).setOnClickListener {
            showForm(TransactionType.EXPENSE)
        }
        view.findViewById<MaterialButton>(R.id.btn_choose_income).setOnClickListener {
            showForm(TransactionType.INCOME)
        }
        view.findViewById<View>(R.id.btn_back).setOnClickListener { showChooser() }

        // ----- Category chips -----
        chips.setOnCheckedStateChangeListener { group, checkedIds ->
            if (rebuildingChips || checkedIds.isEmpty()) return@setOnCheckedStateChangeListener
            viewModel.selectedCategoryId = group.findViewById<Chip>(checkedIds.first()).tag as Int
            categoryError.visibility = View.GONE
        }
        // Collect the categories from the database while the sheet is visible.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.categories.collect { showCategoryChips(it) }
            }
        }

        // ----- Date -----
        dateButton.setOnClickListener { openDatePicker() }
        // After rotation the date picker comes back by itself, but loses its listener; re-attach it.
        (childFragmentManager.findFragmentByTag(DATE_PICKER_TAG) as? MaterialDatePicker<*>)
            ?.let { attachDateListener(it) }
        updateDateButton()

        // ----- Save -----
        view.findViewById<MaterialButton>(R.id.btn_save).setOnClickListener { save(it as MaterialButton) }

        val editId = editId
        if (editId != null && !viewModel.editLoaded) {
            // Edit mode, first time: load the transaction and fill in the form.
            stepChoose.visibility = View.GONE  // never show "Expense or Income?" when editing
            viewLifecycleOwner.lifecycleScope.launch {
                val t = viewModel.loadForEdit(editId)
                if (t == null) { dismiss(); return@launch }  // it was deleted meanwhile
                amount.setText(String.format(Locale.US, "%.2f", t.amount))
                view.findViewById<EditText>(R.id.et_name).setText(t.name)
                view.findViewById<EditText>(R.id.et_note).setText(t.note ?: "")
                updateDateButton()
                checkSelectedChip()
                showForm(t.type)
            }
        } else {
            // Restore the step we were on (matters after rotation). Text boxes restore themselves.
            val type = viewModel.type
            if (type == null) showChooser() else showForm(type)
        }
    }

    /** The id of the transaction being edited, or null when adding a new one. */
    private val editId: Int?
        get() = arguments?.takeIf { it.containsKey(ARG_EDIT_ID) }?.getInt(ARG_EDIT_ID)

    /** Step 1. */
    private fun showChooser() {
        viewModel.type = null
        stepForm.visibility = View.GONE
        stepChoose.visibility = View.VISIBLE
        hideKeyboard()
    }

    /** Step 2, for an expense or an income. Income has no category section. */
    private fun showForm(type: String) {
        viewModel.type = type
        val isExpense = type == TransactionType.EXPENSE
        val editing = editId != null
        requireView().findViewById<TextView>(R.id.tv_form_title).setText(
            when {
                editing && isExpense -> R.string.edit_expense
                editing -> R.string.edit_income
                isExpense -> R.string.new_expense
                else -> R.string.new_income
            }
        )
        // When editing, the type can't be changed, so there's no "back to step 1" arrow.
        requireView().findViewById<View>(R.id.btn_back).visibility = if (editing) View.GONE else View.VISIBLE
        requireView().findViewById<View>(R.id.group_category).visibility =
            if (isExpense) View.VISIBLE else View.GONE
        stepChoose.visibility = View.GONE
        stepForm.visibility = View.VISIBLE

        // Amount is focused first, with the keyboard open (when editing, no keyboard until tapped).
        amount.requestFocus()
        amount.setSelection(amount.text.length)  // cursor at the end
        if (editing) return
        amount.post {
            requireContext().getSystemService(InputMethodManager::class.java)
                .showSoftInput(amount, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun hideKeyboard() {
        requireContext().getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(requireView().windowToken, 0)
    }

    /** Creates one chip per category, and re-checks the one the user had picked. */
    private fun showCategoryChips(categories: List<Category>) {
        rebuildingChips = true
        chips.removeAllViews()
        for (category in categories) {
            val chip = layoutInflater.inflate(R.layout.item_category_chip, chips, false) as Chip
            chip.id = View.generateViewId()      // each chip needs its own view id
            chip.tag = category.id               // remember which category this chip is
            chip.text = "${category.emoji} ${category.name}"
            chips.addView(chip)
            if (category.id == viewModel.selectedCategoryId) chips.check(chip.id)
        }
        rebuildingChips = false
    }

    /** Checks the chip of the category stored in the ViewModel (used after loading for edit). */
    private fun checkSelectedChip() {
        rebuildingChips = true
        for (i in 0 until chips.childCount) {
            val chip = chips.getChildAt(i) as Chip
            if (chip.tag == viewModel.selectedCategoryId) chips.check(chip.id)
        }
        rebuildingChips = false
    }

    private fun openDatePicker() {
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.pick_date)
            .setSelection(viewModel.dateForPicker())
            .build()
        attachDateListener(picker)
        picker.show(childFragmentManager, DATE_PICKER_TAG)
    }

    private fun attachDateListener(picker: MaterialDatePicker<*>) {
        picker.addOnPositiveButtonClickListener { selection ->
            viewModel.setDateFromPicker(selection as Long)
            updateDateButton()
        }
    }

    /** Shows "Today", "Yesterday", or a date like "Nov 14, 2026". */
    private fun updateDateButton() {
        dateButton.text = DateUtils.friendlyDate(requireContext(), viewModel.dateMillis, alwaysShowYear = true)
    }

    /** Validates and saves (insert, or update in edit mode). Closes only once saving has finished. */
    private fun save(saveButton: MaterialButton) {
        val view = requireView()
        val name = view.findViewById<EditText>(R.id.et_name).text.toString()
        val note = view.findViewById<EditText>(R.id.et_note).text.toString()

        saveButton.isEnabled = false  // stop double-taps from saving twice
        viewLifecycleOwner.lifecycleScope.launch {
            when (viewModel.save(amount.text.toString(), name, note)) {
                AddTransactionViewModel.SaveResult.INVALID_AMOUNT -> {
                    amount.error = getString(R.string.error_amount)
                    amount.requestFocus()
                    saveButton.isEnabled = true
                }
                AddTransactionViewModel.SaveResult.MISSING_CATEGORY -> {
                    categoryError.visibility = View.VISIBLE
                    saveButton.isEnabled = true
                }
                AddTransactionViewModel.SaveResult.SAVED -> {
                    val message = when {
                        editId != null -> R.string.changes_saved
                        viewModel.type == TransactionType.INCOME -> R.string.income_saved
                        else -> R.string.expense_saved
                    }
                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                    dismiss()
                }
            }
        }
    }

    companion object {
        private const val DATE_PICKER_TAG = "date_picker"
        private const val ARG_EDIT_ID = "edit_id"

        /** Opens the sheet to edit an existing transaction instead of adding a new one. */
        fun newEdit(transactionId: Int) = AddTransactionSheet().apply {
            arguments = androidx.core.os.bundleOf(ARG_EDIT_ID to transactionId)
        }
    }
}
