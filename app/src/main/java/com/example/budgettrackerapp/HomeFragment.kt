package com.example.budgettrackerapp

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.PercentFormatter
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * The Home tab. In Phase 1 everything comes from [SampleData].
 * Phase 4 will move this data into a HomeViewModel backed by the Room database.
 */
class HomeFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_home, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        showMonthHeader(view)
        showBudgetCard(view)

        // Income and expense totals, side by side
        view.findViewById<TextView>(R.id.tv_income).text = formatMoney(SampleData.totalIncome)
        view.findViewById<TextView>(R.id.tv_expenses).text = formatMoney(SampleData.totalSpent)

        setUpPieChart(view.findViewById(R.id.pie_chart), SampleData.categories)

        // Category list and recent transactions use RecyclerViews (see Adapters.kt)
        view.findViewById<RecyclerView>(R.id.rv_categories).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = CategoryAdapter(SampleData.categories)
        }
        view.findViewById<RecyclerView>(R.id.rv_transactions).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = TransactionAdapter(SampleData.transactions)
        }

        // "See all" switches to the Transactions tab by selecting it in the bottom nav.
        view.findViewById<MaterialButton>(R.id.btn_see_all).setOnClickListener {
            requireActivity().findViewById<BottomNavigationView>(R.id.bottom_nav)
                .selectedItemId = R.id.nav_transactions
        }
    }

    /** Shows the current month and year, e.g. "November 2026". */
    private fun showMonthHeader(view: View) {
        val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        view.findViewById<TextView>(R.id.tv_month).text = monthFormat.format(Calendar.getInstance().time)
    }

    /** Fills in the overall budget card: spent, budget, progress bar, remaining, days left. */
    private fun showBudgetCard(view: View) {
        val spent = SampleData.totalSpent
        val budget = SampleData.monthlyBudget
        val percentUsed = ((spent / budget) * 100).toInt()

        view.findViewById<TextView>(R.id.tv_spent).text = formatMoney(spent)
        view.findViewById<TextView>(R.id.tv_budget_caption).text =
            "of ${formatMoney(budget)} monthly budget · $percentUsed% used"

        // Pick color + text from the status, so it's readable without relying on color.
        val (colorRes, remainingText) = when (budgetStatus(spent, budget)) {
            BudgetStatus.OVER -> R.color.over to "⚠ Over budget by ${formatMoney(spent - budget)}"
            BudgetStatus.NEAR -> R.color.warn to "● Near limit · ${formatMoney(budget - spent)} remaining"
            BudgetStatus.OK -> R.color.ok to "✔ OK · ${formatMoney(budget - spent)} remaining"
        }
        val color = ContextCompat.getColor(requireContext(), colorRes)

        view.findViewById<LinearProgressIndicator>(R.id.progress_budget).apply {
            setProgressCompat(percentUsed.coerceAtMost(100), false)
            setIndicatorColor(color)
        }
        view.findViewById<TextView>(R.id.tv_remaining).apply {
            text = remainingText
            setTextColor(color)
        }

        // Days left in the month, counting today (on the last day it says "1 day left").
        val cal = Calendar.getInstance()
        val daysLeft = cal.getActualMaximum(Calendar.DAY_OF_MONTH) - cal.get(Calendar.DAY_OF_MONTH) + 1
        view.findViewById<TextView>(R.id.tv_days_left).text =
            if (daysLeft == 1) "1 day left" else "$daysLeft days left"
    }

    /** Draws a donut-style pie chart with one slice per category that has spending. */
    private fun setUpPieChart(chart: PieChart, categories: List<CategorySpend>) {
        val ctx = requireContext()
        val textPrimary = ContextCompat.getColor(ctx, R.color.text_primary)
        val textSecondary = ContextCompat.getColor(ctx, R.color.text_secondary)

        // One color per category, in the same order as the default categories.
        val palette = listOf(R.color.chart_1, R.color.chart_2, R.color.chart_3, R.color.chart_4, R.color.chart_5)
            .map { ContextCompat.getColor(ctx, it) }

        // Build slices, skipping categories with $0 spent. Each slice keeps its category's color.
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
            valueTypeface = android.graphics.Typeface.DEFAULT_BOLD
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
            setHoleColor(android.graphics.Color.TRANSPARENT)
            centerText = "Spent\n${formatMoney(SampleData.totalSpent)}"
            setCenterTextColor(textPrimary)
            setCenterTextSize(16f)

            // Legend below the chart, wrapping onto several lines if needed
            legend.apply {
                verticalAlignment = Legend.LegendVerticalAlignment.BOTTOM
                horizontalAlignment = Legend.LegendHorizontalAlignment.CENTER
                orientation = Legend.LegendOrientation.HORIZONTAL
                isWordWrapEnabled = true
                textColor = textPrimary
                textSize = 12f
            }

            isRotationEnabled = false
            invalidate()                       // redraw with the new data
        }
    }
}
