package com.example.budgettrackerapp

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.PercentFormatter
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.progressindicator.LinearProgressIndicator
import kotlinx.coroutines.launch

/**
 * The Home tab. It only draws what [HomeViewModel] gives it; the ViewModel does the math.
 * When the database changes (e.g. a new transaction is saved), the ViewModel sends a new
 * state and [render] redraws the screen automatically.
 */
class HomeFragment : Fragment() {

    private val viewModel: HomeViewModel by viewModels()

    // The two lists' adapters. We keep them so we can give them new data later.
    private val categoryAdapter = CategoryAdapter()
    // Tapping a recent transaction opens its detail sheet (same as on the Transactions tab).
    private val transactionAdapter = TransactionAdapter { t ->
        TransactionDetailSheet.newInstance(t.id).show(parentFragmentManager, "transaction_detail")
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_home, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<RecyclerView>(R.id.rv_categories).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = categoryAdapter
        }
        view.findViewById<RecyclerView>(R.id.rv_transactions).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = transactionAdapter
        }

        // Month switcher arrows (past months are view-only; the future is blocked in the ViewModel).
        view.findViewById<View>(R.id.btn_prev_month).setOnClickListener { viewModel.previousMonth() }
        view.findViewById<View>(R.id.btn_next_month).setOnClickListener { viewModel.nextMonth() }

        // "See all" switches to the Transactions tab.
        view.findViewById<View>(R.id.btn_see_all).setOnClickListener { selectTab(R.id.nav_transactions) }

        // Watch the ViewModel's state while the screen is visible and redraw on every change.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state -> if (state != null) render(view, state) }
            }
        }
    }

    /** Switches to another bottom-nav tab, e.g. R.id.nav_budgets. */
    private fun selectTab(tabId: Int) {
        requireActivity().findViewById<BottomNavigationView>(R.id.bottom_nav).selectedItemId = tabId
    }

    /** Fills every part of the screen from [state]. */
    private fun render(view: View, state: HomeUiState) {
        showMonthSwitcher(view, state)
        showBudgetCard(view, state)

        // Income and expense totals, side by side
        view.findViewById<TextView>(R.id.tv_income).text = formatMoney(state.totalIncome)
        view.findViewById<TextView>(R.id.tv_expenses).text = formatMoney(state.totalSpent)

        showPieChart(view.findViewById(R.id.pie_chart), state.categories, state.totalSpent)
        categoryAdapter.submit(state.categories)

        // Recent transactions, or a friendly message if there are none yet.
        view.findViewById<TextView>(R.id.tv_recent_title).text =
            if (state.isCurrentMonth) getString(R.string.recent_transactions)
            else getString(R.string.month_transactions, state.monthLabel)
        transactionAdapter.submit(state.recent)
        view.findViewById<TextView>(R.id.tv_no_transactions).apply {
            visibility = if (state.recent.isEmpty()) View.VISIBLE else View.GONE
            setText(if (state.isCurrentMonth) R.string.no_transactions_yet else R.string.no_transactions_month)
        }
    }

    /** "< November 2026 >" at the top. The next arrow is dimmed on the current month. */
    private fun showMonthSwitcher(view: View, state: HomeUiState) {
        view.findViewById<TextView>(R.id.tv_month).text = state.monthLabel
        view.findViewById<View>(R.id.btn_next_month).apply {
            isEnabled = !state.isCurrentMonth
            alpha = if (state.isCurrentMonth) 0.3f else 1f
        }
        view.findViewById<View>(R.id.tv_read_only).visibility =
            if (state.isCurrentMonth) View.GONE else View.VISIBLE
    }

    /** The overall budget card: spent, budget, progress bar, remaining, days left. */
    private fun showBudgetCard(view: View, state: HomeUiState) {
        val spentView = view.findViewById<TextView>(R.id.tv_spent)
        val caption = view.findViewById<TextView>(R.id.tv_budget_caption)
        val progress = view.findViewById<LinearProgressIndicator>(R.id.progress_budget)
        val remaining = view.findViewById<TextView>(R.id.tv_remaining)
        val card = view.findViewById<View>(R.id.card_budget)

        spentView.text = formatMoney(state.totalSpent)
        view.findViewById<TextView>(R.id.tv_spent_label).text =
            if (state.isCurrentMonth) getString(R.string.spent_this_month)
            else getString(R.string.spent_in_month, state.monthLabel)

        // "Days left" only makes sense for the current month.
        val daysLeftView = view.findViewById<TextView>(R.id.tv_days_left)
        val days = state.daysLeft
        daysLeftView.text = if (days == 1) "1 day left" else "$days days left"
        daysLeftView.visibility = if (state.isCurrentMonth) View.VISIBLE else View.GONE

        // The card is only tappable in one case (current month, no budget), set below.
        card.setOnClickListener(null)
        card.isClickable = false

        val budget = state.budget
        if (budget == null || budget <= 0.0) {
            progress.visibility = View.GONE
            if (state.isCurrentMonth) {
                // No budget yet: tapping the card opens the Budgets tab.
                caption.setText(R.string.no_budget_set)
                remaining.setText(R.string.set_budget_hint)
                remaining.setTextColor(ContextCompat.getColor(requireContext(), R.color.brand))
                card.setOnClickListener { selectTab(R.id.nav_budgets) }
            } else {
                // Past month without a budget: just say so (view only).
                caption.setText(R.string.no_budget_that_month)
                remaining.text = getString(R.string.summary_no_budget, formatMoney(state.totalSpent))
                remaining.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
            }
            return
        }

        val spent = state.totalSpent
        val percentUsed = ((spent / budget) * 100).toInt()
        caption.text = "of ${formatMoney(budget)} monthly budget · $percentUsed% used"

        // Pick color + text from the status, so it's readable without relying on color.
        val (colorRes, remainingText) = when (budgetStatus(spent, budget)) {
            BudgetStatus.OVER -> R.color.over to "⚠ Over budget by ${formatMoney(spent - budget)}"
            BudgetStatus.NEAR -> R.color.warn to "● Near limit · ${formatMoney(budget - spent)} remaining"
            BudgetStatus.OK -> R.color.ok to "✔ OK · ${formatMoney(budget - spent)} remaining"
        }
        val color = ContextCompat.getColor(requireContext(), colorRes)
        progress.visibility = View.VISIBLE
        progress.setProgressCompat(percentUsed.coerceAtMost(100), false)
        progress.setIndicatorColor(color)
        remaining.setTextColor(color)
        remaining.text = if (state.isCurrentMonth) remainingText else pastMonthSummary(spent, budget)

        // A finished month is simply under or over: green if under (or exactly on), red if over.
        if (!state.isCurrentMonth) {
            val pastColor = if (toCents(spent) > toCents(budget)) R.color.over else R.color.ok
            remaining.setTextColor(ContextCompat.getColor(requireContext(), pastColor))
        }
    }

    /** e.g. "Spent $2,180.00 · $120.00 under budget" or "Spent $2,340.00 · $40.00 over budget". */
    private fun pastMonthSummary(spent: Double, budget: Double): String {
        val spentText = formatMoney(spent)
        val difference = toCents(budget) - toCents(spent)   // compare in cents (no rounding errors)
        return when {
            difference > 0 -> getString(R.string.summary_under, spentText, formatMoney(difference / 100.0))
            difference < 0 -> getString(R.string.summary_over, spentText, formatMoney(-difference / 100.0))
            else -> getString(R.string.summary_exact, spentText)
        }
    }

    /** Draws a donut-style pie chart with one slice per category that has spending. */
    private fun showPieChart(chart: PieChart, categories: List<CategorySpend>, totalSpent: Double) {
        val ctx = requireContext()
        val textPrimary = ContextCompat.getColor(ctx, R.color.text_primary)
        val textSecondary = ContextCompat.getColor(ctx, R.color.text_secondary)

        // One color per category, by its position in the list, so a category keeps its color.
        val palette = listOf(R.color.chart_1, R.color.chart_2, R.color.chart_3, R.color.chart_4, R.color.chart_5)
            .map { ContextCompat.getColor(ctx, it) }

        // Build slices, skipping categories with $0 spent.
        val entries = mutableListOf<PieEntry>()
        val colors = mutableListOf<Int>()
        categories.forEachIndexed { index, c ->
            if (c.spent > 0) {
                entries.add(PieEntry(c.spent.toFloat(), "${c.emoji} ${c.name}"))
                colors.add(palette[index % palette.size])
            }
        }

        // Nothing spent yet: show the chart's "no data" message instead of an empty donut.
        chart.setNoDataText(getString(R.string.no_spending_yet))
        chart.setNoDataTextColor(textSecondary)
        if (entries.isEmpty()) {
            chart.clear()
            return
        }

        val dataSet = PieDataSet(entries, "").apply {
            this.colors = colors
            sliceSpace = 2f
            // Percent labels are drawn inside each slice. The "surface" color is white in light
            // mode and dark in dark mode, so it contrasts with the slice colors in both themes.
            valueTextColor = ContextCompat.getColor(ctx, R.color.surface)
            valueTextSize = 12f
            valueTypeface = Typeface.DEFAULT_BOLD
        }

        chart.apply {
            // Show "57.8 %" style labels, but skip tiny slices (under 5%) so labels don't overlap.
            data = PieData(dataSet).apply {
                setValueFormatter(object : PercentFormatter(chart) {
                    override fun getPieLabel(value: Float, pieEntry: PieEntry?): String =
                        if (value < 5f) "" else super.getPieLabel(value, pieEntry)
                })
            }
            setUsePercentValues(true)          // slice values become percentages
            description.isEnabled = false      // hide the small "Description Label" text
            setDrawEntryLabels(false)          // category names go in the legend instead

            // Donut hole with the total in the middle
            isDrawHoleEnabled = true
            holeRadius = 50f
            setTransparentCircleAlpha(0)
            setHoleColor(Color.TRANSPARENT)
            centerText = "Spent\n${formatMoney(totalSpent)}"
            setCenterTextColor(textPrimary)
            setCenterTextSize(16f)

            // Legend below the chart, wrapping onto several lines if needed
            legend.apply {
                verticalAlignment = Legend.LegendVerticalAlignment.BOTTOM
                horizontalAlignment = Legend.LegendHorizontalAlignment.CENTER
                orientation = Legend.LegendOrientation.HORIZONTAL
                isWordWrapEnabled = true
                // Extra gap between entries: the chart library under-measures emoji, which
                // otherwise makes a label touch the next color square.
                xEntrySpace = 16f
                textColor = textPrimary
                textSize = 12f
            }

            isRotationEnabled = false
            invalidate()                       // redraw with the new data
        }
    }
}
