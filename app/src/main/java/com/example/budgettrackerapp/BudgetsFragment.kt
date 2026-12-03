package com.example.budgettrackerapp

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.budgettrackerapp.data.CategoryLimit
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * The Budgets tab: set the overall monthly budget and (optionally) each category's limit.
 * The rules (limits can't add up to more than the budget, etc.) live in [BudgetsViewModel].
 */
class BudgetsFragment : Fragment() {

    private val viewModel: BudgetsViewModel by viewModels()
    private val adapter = BudgetCategoryAdapter { item -> onCategoryTapped(item) }

    // The popup that's open right now (if any), so we can close it if the screen goes away.
    private var openDialog: AlertDialog? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_budgets, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<RecyclerView>(R.id.rv_budget_categories).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@BudgetsFragment.adapter
        }

        // Tapping the budget card opens the "Monthly budget" popup.
        view.findViewById<View>(R.id.card_monthly_budget).setOnClickListener { editMonthlyBudget() }

        // Red "Reset all category limits" button at the bottom.
        view.findViewById<View>(R.id.btn_reset_limits).setOnClickListener { confirmResetLimits() }

        // Redraw whenever the budget or the categories change.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state -> if (state != null) render(view, state) }
            }
        }
    }

    override fun onDestroyView() {
        openDialog?.dismiss()  // don't leave a popup behind when leaving the tab or rotating
        openDialog = null
        super.onDestroyView()
    }

    private fun render(view: View, state: BudgetsUiState) {
        // "Budget for December 2026": edits here only change this month.
        view.findViewById<TextView>(R.id.tv_budgets_month).text =
            getString(R.string.budget_for_month, state.monthLabel)

        val budget = state.budget
        view.findViewById<TextView>(R.id.tv_budget_amount).text =
            if (budget == null) getString(R.string.not_set) else formatMoney(budget)
        view.findViewById<TextView>(R.id.tv_budget_hint).setText(
            if (budget == null) R.string.tap_to_set_budget else R.string.tap_to_change
        )

        // Assigned vs unassigned card: only makes sense once there's a budget.
        val assignedCard = view.findViewById<View>(R.id.card_assigned)
        val unassigned = state.unassigned
        if (budget == null || unassigned == null) {
            assignedCard.visibility = View.GONE
        } else {
            assignedCard.visibility = View.VISIBLE
            view.findViewById<TextView>(R.id.tv_assigned).text = formatMoney(state.assigned)
            view.findViewById<TextView>(R.id.tv_unassigned).text = formatMoney(unassigned)
            val percent = if (budget > 0) ((state.assigned / budget) * 100).toInt() else 0
            view.findViewById<LinearProgressIndicator>(R.id.progress_assigned)
                .setProgressCompat(percent.coerceIn(0, 100), false)
        }

        adapter.submit(state.categories)

        // Only show the reset button when there is at least one limit to remove.
        view.findViewById<View>(R.id.btn_reset_limits).visibility =
            if (state.categories.any { it.limit != null }) View.VISIBLE else View.GONE
    }

    /** Asks "are you sure?", then removes every category limit for this month. */
    private fun confirmResetLimits() {
        openDialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.reset_limits_title)
            .setMessage(R.string.reset_limits_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.reset) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.resetAllCategoryLimits()
                    Toast.makeText(requireContext(), R.string.limits_reset, Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    /** Popup to set or change the overall monthly budget. */
    private fun editMonthlyBudget() {
        showAmountDialog(
            title = getString(R.string.monthly_budget),
            current = viewModel.uiState.value?.budget,
            helper = null,
            onSave = { text -> viewModel.setMonthlyBudget(text) },
        )
    }

    /** Popup to set, change, or remove one category's limit (this month only). */
    private fun onCategoryTapped(item: CategoryLimit) {
        val category = item.category
        val max = viewModel.maxLimitFor(item)
        if (max == null) {
            // Limits are part of the monthly budget, so the budget has to exist first.
            Toast.makeText(requireContext(), R.string.set_budget_first, Toast.LENGTH_SHORT).show()
            editMonthlyBudget()
            return
        }
        showAmountDialog(
            title = getString(R.string.limit_for, "${category.emoji} ${category.name}"),
            current = item.limit,
            helper = "Up to ${formatMoney(max)} available. Leave empty for no limit.",
            onSave = { text -> viewModel.setCategoryLimit(item, text) },
            // Only offer "Remove limit" if there is one to remove.
            onRemove = if (item.limit != null) {
                { viewLifecycleOwner.lifecycleScope.launch { viewModel.removeCategoryLimit(item) } }
            } else null,
        )
    }

    /**
     * Shows a popup with one amount box.
     * [onSave] returns an error message to show under the box (popup stays open), or null to close.
     */
    private fun showAmountDialog(
        title: String,
        current: Double?,
        helper: String?,
        onSave: suspend (String) -> String?,
        onRemove: (() -> Unit)? = null,
    ) {
        val content = layoutInflater.inflate(R.layout.dialog_amount, null)
        val inputLayout = content.findViewById<TextInputLayout>(R.id.til_amount)
        val input = content.findViewById<TextInputEditText>(R.id.et_dialog_amount)

        inputLayout.helperText = helper
        inputLayout.prefixText = currencySymbol()  // "$", "€", ... from Settings > Currency
        // Pre-fill the current amount, e.g. "2500.00"
        current?.let { input.setText(String.format(Locale.US, "%.2f", it)) }
        input.doAfterTextChanged { inputLayout.error = null }  // clear the error while typing

        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setView(content)
            .setPositiveButton(R.string.save, null)  // listener is set below so we can keep it open
            .setNegativeButton(R.string.cancel, null)
        if (onRemove != null) builder.setNeutralButton(R.string.remove_limit) { _, _ -> onRemove() }

        val dialog = builder.create()
        dialog.setOnShowListener {
            // Replace the Save button's click so the popup only closes if saving worked.
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                viewLifecycleOwner.lifecycleScope.launch {
                    val error = onSave(input.text.toString())
                    if (error == null) dialog.dismiss() else inputLayout.error = error
                }
            }
        }
        dialog.setOnDismissListener { if (openDialog === dialog) openDialog = null }

        // Open with the amount selected and the keyboard showing.
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        openDialog = dialog
        dialog.show()
        input.requestFocus()
        input.selectAll()
    }
}
