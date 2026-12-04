package com.example.stocklive

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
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

// US regular hours, plus 5 minutes so the closing price settles. Crypto never closes.
// shortcut: exchange holidays and early closes count as open (harmless extra checks), and
// non-US exchanges follow US hours; use each quote's trading period if that matters.
fun isMarketOpen(symbols: List<String>, now: Instant): Boolean {
    if (symbols.any { it.endsWith("-USD") }) return true
    val ny = now.atZone(ZoneId.of("America/New_York"))
    val time = ny.toLocalTime()
    return ny.dayOfWeek != DayOfWeek.SATURDAY && ny.dayOfWeek != DayOfWeek.SUNDAY &&
        time >= LocalTime.of(9, 30) && time < LocalTime.of(16, 5)
}

private val NEW_YORK = ZoneId.of("America/New_York")
private val SHOW: LocalTime = LocalTime.of(9, 30)
private val HIDE: LocalTime = LocalTime.of(16, 30)

private fun isWeekday(day: DayOfWeek) = day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY

// The notification is scheduled from the open until 30 minutes after the close.
fun isShowTime(now: Instant): Boolean {
    val ny = now.atZone(NEW_YORK)
    return isWeekday(ny.dayOfWeek) && ny.toLocalTime() >= SHOW && ny.toLocalTime() < HIDE
}

// The next weekday show or hide time strictly after now.
fun nextChange(now: Instant): Instant {
    val today = now.atZone(NEW_YORK).toLocalDate()
    return generateSequence(today) { it.plusDays(1) }
        .filter { isWeekday(it.dayOfWeek) }
        .flatMap { sequenceOf(SHOW, HIDE).map { time -> it.atTime(time).atZone(NEW_YORK).toInstant() } }
        .first { it > now }
}

// True once today's session has opened but the quote's last trade is from an earlier day,
// so its change is still the previous session's.
fun isStale(lastTrade: Instant, now: Instant): Boolean {
    val ny = now.atZone(NEW_YORK)
    return isWeekday(ny.dayOfWeek) && ny.toLocalTime() >= SHOW &&
        lastTrade.atZone(NEW_YORK).toLocalDate() < ny.toLocalDate()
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

// mode: "percent" or "dollar" for the day's change, "total" for just the price of one share.
private fun change(price: Double, previous: Double, mode: String): String {
    val arrow = if (price < previous) "▼" else "▲"
    return arrow + if (mode == "dollar") String.format(Locale.US, "$%,.2f", Math.abs(price - previous))
    else String.format(Locale.US, "%.2f%%", Math.abs(percent(price, previous)))
}

// The status bar chip has room for about 7 characters, so it shows one value only.
fun chipText(price: Double, previous: Double, mode: String): String =
    if (mode == "total") String.format(Locale.US, "%.2f", price) else change(price, previous, mode)

fun line(symbol: String, price: Double, previous: Double, mode: String): String {
    val shown = if (mode == "total") "" else "  " + change(price, previous, mode)
    return String.format(Locale.US, "%s  %,.2f%s", symbol, price, shown)
}
