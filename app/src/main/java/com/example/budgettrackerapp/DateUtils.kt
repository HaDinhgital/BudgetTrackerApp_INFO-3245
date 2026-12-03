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

    /**
     * The month as text for the database, e.g. "2026-11". Always uses Locale.US so the
     * digits are the same on every phone (this text is a key, not something users read).
     */
    fun monthKey(millis: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(millis)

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

    /** Header for a day in the Transactions list: "Today", "Yesterday", or e.g. "Sat, Nov 14". */
    fun dayHeader(context: Context, millis: Long): String {
        val date = Calendar.getInstance().apply { timeInMillis = millis }
        val today = Calendar.getInstance()
        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        return when {
            sameDay(date, today) -> context.getString(R.string.today)
            sameDay(date, yesterday) -> context.getString(R.string.yesterday)
            date.get(Calendar.YEAR) != today.get(Calendar.YEAR) ->
                SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).format(millis)
            else -> SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(millis)
        }
    }

    /** Full date for the detail screen, e.g. "Monday, November 30, 2026". */
    fun fullDate(millis: Long): String =
        SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(millis)

    /** A number that is the same for every time on the same day, e.g. 20261130. Used for grouping. */
    fun dayKey(millis: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    /** Moves a month start by [months] (e.g. -1 = previous month) and returns the new month start. */
    fun shiftMonth(monthStart: Long, months: Int): Long {
        val c = Calendar.getInstance().apply { timeInMillis = monthStart; add(Calendar.MONTH, months) }
        return monthRange(c.timeInMillis).first
    }

    private fun sameDay(a: Calendar, b: Calendar) =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}
