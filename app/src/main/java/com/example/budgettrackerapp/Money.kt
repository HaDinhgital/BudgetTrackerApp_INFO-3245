package com.example.budgettrackerapp

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

// One shared formatter so every screen shows money the same way, e.g. "$1,234.50".
// It uses Canadian number formatting; the currency symbol follows the Settings choice
// (CAD "$", USD "US$", EUR "€", GBP "£").
private val formatter: NumberFormat = NumberFormat.getCurrencyInstance(Locale.CANADA)

/** Changes which currency [formatMoney] uses, e.g. "USD". Called at startup and from Settings. */
fun setCurrency(code: String) {
    formatter.currency = Currency.getInstance(code)
}

/** The current currency's symbol, e.g. "$" or "€" (used as a prefix in amount boxes). */
fun currencySymbol(): String = formatter.currency?.getSymbol(Locale.CANADA) ?: "$"

/** Formats an amount in the chosen currency. */
fun formatMoney(amount: Double): String = formatter.format(amount)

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
