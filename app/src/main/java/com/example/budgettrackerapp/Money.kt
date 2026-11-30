package com.example.budgettrackerapp

import java.text.NumberFormat
import java.util.Locale

// One shared formatter so every screen shows money the same way: Canadian dollars, e.g. "$1,234.50".
private val cad: NumberFormat = NumberFormat.getCurrencyInstance(Locale.CANADA)

/** Formats an amount as Canadian dollars. */
fun formatMoney(amount: Double): String = cad.format(amount)

/**
 * Turns what the user typed into an amount rounded to cents, or null if it isn't a number.
 * Accepts "12,50" too, because some keyboards (e.g. on Samsung phones) type a comma.
 */
fun parseAmount(text: String): Double? {
    val value = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
    return Math.round(value * 100) / 100.0
}

/** Converts dollars to whole cents, so we can compare money without rounding errors. */
fun toCents(amount: Double): Long = Math.round(amount * 100)
