package com.example.stocklive

import java.util.Locale

fun parseSymbols(text: String): List<String> =
    text.uppercase(Locale.US).split(',', ' ', '\n')
        .filter { it.matches(Regex("[A-Z0-9.^=-]{1,12}")) }
        .distinct().take(6)

fun percent(price: Double, previous: Double): Double =
    if (previous > 0) (price - previous) / previous * 100 else 0.0

// Heights from 0 (top) to 1 (bottom), scaled so the starting price sits exactly in the middle.
fun chartHeights(closes: List<Double>, start: Double): List<Float> {
    val span = closes.maxOfOrNull { Math.abs(it - start) }?.takeIf { it > 0 } ?: 1.0
    return closes.map { (0.5 - (it - start) / span / 2).toFloat() }
}

// mode: "percent", "dollar", or "total" (both).
fun line(symbol: String, price: Double, previous: Double, mode: String): String {
    val change = price - previous
    val dollar = String.format(Locale.US, "$%,.2f", Math.abs(change))
    val percent = String.format(Locale.US, "%.2f%%", Math.abs(percent(price, previous)))
    val shown = when (mode) { "dollar" -> dollar; "total" -> "$dollar ($percent)"; else -> percent }
    return String.format(Locale.US, "%s  %,.2f  %s %s", symbol, price, if (change < 0) "▼" else "▲", shown)
}
