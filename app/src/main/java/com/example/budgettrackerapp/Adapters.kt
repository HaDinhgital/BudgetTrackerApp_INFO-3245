package com.example.budgettrackerapp

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.budgettrackerapp.data.Category

/**
 * Shows each category's spending on the Home screen.
 * - With a limit: "spent / limit", a colored [LimitBar], and a status line
 *   (OK / Near limit / Very close / Limit reached / Over limit - see [limitStatus]).
 * - Without a limit: just the amount spent, no bar.
 */
class CategoryAdapter : RecyclerView.Adapter<CategoryAdapter.VH>() {

    private var items: List<CategorySpend> = emptyList()

    /** Replaces the rows shown with [newItems] and redraws the list. */
    @android.annotation.SuppressLint("NotifyDataSetChanged")
    fun submit(newItems: List<CategorySpend>) {
        items = newItems
        notifyDataSetChanged()
    }

    // Holds references to the views in one row (item_category.xml) so we don't look them up every time.
    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val name: TextView = v.findViewById(R.id.tv_category_name)
        val amount: TextView = v.findViewById(R.id.tv_category_amount)
        val progress: LimitBar = v.findViewById(R.id.progress_category)
        val status: TextView = v.findViewById(R.id.tv_category_status)
    }

    override fun onCreateViewHolder(p: ViewGroup, t: Int) =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_category, p, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, i: Int) {
        val c = items[i]
        val ctx = h.itemView.context
        h.name.text = "${c.emoji} ${c.name}"

        val limit = c.limit
        if (limit == null) {
            // No limit: show only the amount spent and hide the bar + status line.
            h.amount.text = formatMoney(c.spent)
            h.progress.visibility = View.GONE
            h.status.visibility = View.GONE
            return
        }

        // Has a limit: show "spent / limit" and the progress bar.
        h.amount.text = "${formatMoney(c.spent)} / ${formatMoney(limit)}"
        h.progress.visibility = View.VISIBLE
        h.status.visibility = View.VISIBLE

        // Pick a bar color, a text color AND a text label, so the status isn't shown by color alone.
        val left = formatMoney(limit - c.spent)
        val (barColorRes, textColorRes, label) = when (limitStatus(c.spent, limit)) {
            LimitStatus.OK -> Triple(R.color.ok, R.color.ok, "✔ OK · $left left")
            LimitStatus.NEAR -> Triple(R.color.near_bar, R.color.near_text, "● Near limit · $left left")
            LimitStatus.VERY_CLOSE -> Triple(R.color.over, R.color.over, "● Very close to limit · $left left")
            LimitStatus.REACHED -> Triple(R.color.over, R.color.over, "❗ Limit reached · nothing left")
            LimitStatus.OVER -> Triple(
                R.color.over, R.color.over,
                "⚠ Over limit by ${formatMoney(c.spent - limit)} · you've spent more than this category's limit"
            )
        }
        h.progress.setProgress((c.spent / limit).toFloat(), ContextCompat.getColor(ctx, barColorRes))
        h.status.setTextColor(ContextCompat.getColor(ctx, textColorRes))
        h.status.text = label
    }
}

/**
 * Shows recent transactions: emoji, name, "category · date", and the amount.
 * Income is "+" in green, expenses are "−". A small note icon appears if the transaction has a note.
 */
class TransactionAdapter : RecyclerView.Adapter<TransactionAdapter.VH>() {

    private var items: List<Transaction> = emptyList()

    /** Replaces the rows shown with [newItems] and redraws the list. */
    @android.annotation.SuppressLint("NotifyDataSetChanged")
    fun submit(newItems: List<Transaction>) {
        items = newItems
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val emoji: TextView = v.findViewById(R.id.tv_emoji)
        val title: TextView = v.findViewById(R.id.tv_title)
        val noteIcon: ImageView = v.findViewById(R.id.iv_note)
        val subtitle: TextView = v.findViewById(R.id.tv_subtitle)
        val amount: TextView = v.findViewById(R.id.tv_amount)
    }

    override fun onCreateViewHolder(p: ViewGroup, t: Int) =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_transaction, p, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, i: Int) {
        val t = items[i]
        h.emoji.text = t.emoji
        h.title.text = t.name
        // Income has no category, so label it "Income" instead.
        h.subtitle.text = "${t.category ?: "Income"} · ${t.dateText}"

        // Only show the note icon (never the note text) on Home.
        h.noteIcon.visibility = if (t.note.isNullOrBlank()) View.GONE else View.VISIBLE

        val sign = if (t.isIncome) "+" else "−"
        h.amount.text = "$sign${formatMoney(t.amount)}"
        h.amount.setTextColor(
            ContextCompat.getColor(
                h.itemView.context,
                if (t.isIncome) R.color.ok else R.color.text_primary
            )
        )
    }
}

/**
 * Category rows on the Budgets screen: name on the left, the limit (or "No limit") on the right.
 * Tapping a row calls [onClick] so the screen can open the "set limit" popup.
 */
class BudgetCategoryAdapter(private val onClick: (Category) -> Unit) :
    RecyclerView.Adapter<BudgetCategoryAdapter.VH>() {

    private var items: List<Category> = emptyList()

    @android.annotation.SuppressLint("NotifyDataSetChanged")
    fun submit(newItems: List<Category>) {
        items = newItems
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val name: TextView = v.findViewById(R.id.tv_budget_category_name)
        val limit: TextView = v.findViewById(R.id.tv_budget_category_limit)
    }

    override fun onCreateViewHolder(p: ViewGroup, t: Int) =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_budget_category, p, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, i: Int) {
        val c = items[i]
        val ctx = h.itemView.context
        h.name.text = "${c.emoji} ${c.name}"
        val limit = c.limit
        if (limit == null) {
            h.limit.setText(R.string.no_limit)
            h.limit.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
        } else {
            h.limit.text = formatMoney(limit)
            h.limit.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
        }
        h.itemView.setOnClickListener { onClick(c) }
    }
}
