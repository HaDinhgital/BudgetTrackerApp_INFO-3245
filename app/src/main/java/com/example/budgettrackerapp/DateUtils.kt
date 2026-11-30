package com.example.budgettrackerapp

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Small date helpers used by several screens. */
object DateUtils {

    /**
     * Start (inclusive) and end (exclusive) of the month containing [millis], in milliseconds.
     * Example: for any time in November 2026 -> (Nov 1 00:00, Dec 1 00:00).
     */
    fun monthRange(millis: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val start = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        return start.timeInMillis to end.timeInMillis
    }

    /** e.g. "November 2026". */
    fun monthLabel(millis: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(millis)

    /** Days left in the current month, counting today (on the last day it's 1). */
    fun daysLeftInMonth(): Int {
        val cal = Calendar.getInstance()
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH) - cal.get(Calendar.DAY_OF_MONTH) + 1
    }

    /**
     * "Today", "Yesterday", or a short date. The year is only shown if it isn't this year
     * (or always, if [alwaysShowYear] is true), e.g. "Nov 14" or "Nov 14, 2025".
     */
    fun friendlyDate(context: Context, millis: Long, alwaysShowYear: Boolean = false): String {
        val date = Calendar.getInstance().apply { timeInMillis = millis }
        val today = Calendar.getInstance()
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        return when {
            sameDay(date, today) -> context.getString(R.string.today)
            sameDay(date, yesterday) -> context.getString(R.string.yesterday)
            alwaysShowYear || date.get(Calendar.YEAR) != today.get(Calendar.YEAR) ->
                SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(millis)
            else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(millis)
        }
    }

    private fun sameDay(a: Calendar, b: Calendar) =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}
