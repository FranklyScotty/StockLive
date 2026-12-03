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

// Compares dotted versions such as "v1.10" and "1.9" number by number.
fun isNewer(tag: String, current: String): Boolean {
    fun parts(v: String) = v.removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
    val a = parts(tag)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val difference = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (difference != 0) return difference > 0
    }
    return false
}

// mode: "percent", "dollar", or "total" (both).
fun line(symbol: String, price: Double, previous: Double, mode: String): String {
    val change = price - previous
    val dollar = String.format(Locale.US, "$%,.2f", Math.abs(change))
    val percent = String.format(Locale.US, "%.2f%%", Math.abs(percent(price, previous)))
    val shown = when (mode) { "dollar" -> dollar; "total" -> "$dollar ($percent)"; else -> percent }
    return String.format(Locale.US, "%s  %,.2f  %s %s", symbol, price, if (change < 0) "▼" else "▲", shown)
}
