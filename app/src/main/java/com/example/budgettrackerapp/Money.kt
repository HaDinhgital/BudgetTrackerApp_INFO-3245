package com.example.budgettrackerapp

import java.text.NumberFormat
import java.util.Locale

// One shared formatter so every screen shows money the same way: Canadian dollars, e.g. "$1,234.50".
private val cad: NumberFormat = NumberFormat.getCurrencyInstance(Locale.CANADA)

/** Formats an amount as Canadian dollars. */
fun formatMoney(amount: Double): String = cad.format(amount)
