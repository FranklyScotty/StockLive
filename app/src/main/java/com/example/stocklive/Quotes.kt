package com.example.stocklive

import java.util.Locale

fun parseSymbols(text: String): List<String> =
    text.uppercase(Locale.US).split(',', ' ', '\n')
        .filter { it.matches(Regex("[A-Z0-9.^=-]{1,12}")) }
        .distinct().take(6)

fun percent(price: Double, previous: Double): Double =
    if (previous > 0) (price - previous) / previous * 100 else 0.0

fun line(symbol: String, price: Double, previous: Double): String {
    val p = percent(price, previous)
    return String.format(Locale.US, "%s  %,.2f  %s %.2f%%", symbol, price, if (p < 0) "▼" else "▲", Math.abs(p))
}
