package com.example.budgettrackerapp

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.budgettrackerapp.data.Category
import com.example.budgettrackerapp.data.TransactionType
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch

/**
 * The Transactions tab: every transaction of the chosen month, grouped by day, with a month
 * switcher, search, and type/category filters. Tapping a row opens [TransactionDetailSheet].
 * The ViewModel does the filtering; this class just shows the result and passes on taps.
 */
class TransactionsFragment : Fragment() {

    private val viewModel: TransactionsViewModel by viewModels()
    private val adapter = TransactionListAdapter { t ->
        TransactionDetailSheet.newInstance(t.id).show(parentFragmentManager, "transaction_detail")
    }

    private lateinit var categoryChips: ChipGroup

    // The category ids the chips were last built for, so we only rebuild when categories change.
    private var chipCategoryIds: List<Int>? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_transactions, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        categoryChips = view.findViewById(R.id.chip_filter_categories)

        view.findViewById<RecyclerView>(R.id.rv_all_transactions).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@TransactionsFragment.adapter
        }

        // Month switcher arrows
        view.findViewById<View>(R.id.btn_prev_month).setOnClickListener { viewModel.previousMonth() }
        view.findViewById<View>(R.id.btn_next_month).setOnClickListener { viewModel.nextMonth() }

        // Search: filter as the user types (the X button clears the text, which also triggers this).
        view.findViewById<TextInputEditText>(R.id.et_search)
            .doAfterTextChanged { viewModel.setSearchText(it?.toString() ?: "") }

        // Type chips: All / Expenses / Income
        view.findViewById<ChipGroup>(R.id.chip_type).setOnCheckedStateChangeListener { _, ids ->
            if (ids.isEmpty()) return@setOnCheckedStateChangeListener
            viewModel.setTypeFilter(
                when (ids.first()) {
                    R.id.chip_type_expense -> TransactionType.EXPENSE
                    R.id.chip_type_income -> TransactionType.INCOME
                    else -> null
                }
            )
        }

        // Redraw whenever the data or the filters change.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state -> if (state != null) render(view, state) }
            }
        }
    }

    private fun render(view: View, state: TransactionsUiState) {
        view.findViewById<TextView>(R.id.tv_month).text = state.monthLabel
        // Can't go into the future: dim and disable the "next" arrow on the current month.
        view.findViewById<View>(R.id.btn_next_month).apply {
            isEnabled = !state.isCurrentMonth
            alpha = if (state.isCurrentMonth) 0.3f else 1f
        }
        view.findViewById<TextView>(R.id.tv_month_income).text = "↓ Income ${formatMoney(state.monthIncome)}"
        view.findViewById<TextView>(R.id.tv_month_expenses).text = "↑ Expenses ${formatMoney(state.monthExpenses)}"

        // Category chips only make sense when not filtering to income.
        view.findViewById<View>(R.id.scroll_category_filter).visibility =
            if (state.typeFilter == TransactionType.INCOME) View.GONE else View.VISIBLE
        showCategoryChips(state.categories, state.categoryFilter)

        adapter.submit(state.items)

        // Empty message: different text for "nothing this month" vs "nothing matches".
        view.findViewById<TextView>(R.id.tv_transactions_empty).apply {
            visibility = if (state.items.isEmpty()) View.VISIBLE else View.GONE
            setText(if (state.monthIsEmpty) R.string.no_transactions_month else R.string.no_matches)
        }
    }

    /** Builds the category filter chips (only when the categories change) and checks the chosen ones. */
    private fun showCategoryChips(categories: List<Category>, selectedIds: Set<Int>) {
        val ids = categories.map { it.id }
        if (ids != chipCategoryIds) {
            categoryChips.removeAllViews()
            addCategoryChip(getString(R.string.all_categories), null)
            categories.forEach { addCategoryChip("${it.emoji} ${it.name}", it.id) }
            chipCategoryIds = ids
        }
        checkChips(selectedIds)
    }

    /**
     * Ticks the chips that match [selectedIds]. "All categories" (tag = null) is ticked only
     * when no category is chosen.
     */
    private fun checkChips(selectedIds: Set<Int>) {
        for (i in 0 until categoryChips.childCount) {
            val chip = categoryChips.getChildAt(i) as Chip
            val id = chip.tag as Int?
            chip.isChecked = if (id == null) selectedIds.isEmpty() else id in selectedIds
        }
    }

    /**
     * Adds one filter chip. Several categories can be chosen at once:
     *  - tapping a category adds it to (or removes it from) the chosen ones
     *  - tapping "All categories" clears them all
     */
    private fun addCategoryChip(text: String, categoryId: Int?) {
        val chip = layoutInflater.inflate(R.layout.item_category_chip, categoryChips, false) as Chip
        chip.id = View.generateViewId()
        chip.tag = categoryId
        chip.text = text
        chip.setOnClickListener {
            val current = viewModel.uiState.value?.categoryFilter ?: emptySet()
            val newSelection = when {
                categoryId == null -> emptySet()                 // "All categories"
                categoryId in current -> current - categoryId    // untick
                else -> current + categoryId                     // tick
            }
            viewModel.setCategoryFilter(newSelection)
            // Fix the ticks right away (e.g. tapping "All categories" again must keep it ticked).
            checkChips(newSelection)
        }
        categoryChips.addView(chip)
    }

    override fun onDestroyView() {
        chipCategoryIds = null  // the chips are recreated with the view next time
        super.onDestroyView()
    }
}
