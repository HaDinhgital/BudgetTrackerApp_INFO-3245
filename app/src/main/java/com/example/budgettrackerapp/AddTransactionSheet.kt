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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * The bottom sheet opened by the "Add" button.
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

        // Restore the step we were on (matters after rotation).
        val type = viewModel.type
        if (type == null) showChooser() else showForm(type)
    }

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
        requireView().findViewById<TextView>(R.id.tv_form_title)
            .setText(if (isExpense) R.string.new_expense else R.string.new_income)
        requireView().findViewById<View>(R.id.group_category).visibility =
            if (isExpense) View.VISIBLE else View.GONE
        stepChoose.visibility = View.GONE
        stepForm.visibility = View.VISIBLE

        // Amount is focused first, with the keyboard open.
        amount.requestFocus()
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
        val chosen = Calendar.getInstance().apply { timeInMillis = viewModel.dateMillis }
        val today = Calendar.getInstance()
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        dateButton.text = when {
            sameDay(chosen, today) -> getString(R.string.today)
            sameDay(chosen, yesterday) -> getString(R.string.yesterday)
            else -> SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(chosen.time)
        }
    }

    private fun sameDay(a: Calendar, b: Calendar) =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    /** Validates and saves. The sheet only closes once the database insert has finished. */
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
                    val message = if (viewModel.type == TransactionType.INCOME) R.string.income_saved
                    else R.string.expense_saved
                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                    dismiss()
                }
            }
        }
    }

    companion object {
        private const val DATE_PICKER_TAG = "date_picker"
    }
}
