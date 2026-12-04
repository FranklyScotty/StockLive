package com.example.stocklive

import org.junit.Assert.assertEquals
import org.junit.Test

class QuotesTest {
    @Test fun symbols() = assertEquals(listOf("AAPL", "BRK-B", "^GSPC"), parseSymbols(" aapl, brk-b ^gspc,AAPL, a/b "))

    @Test fun chart() {
        assertEquals(listOf(0.5f, 0f, 0.75f), chartHeights(listOf(10.0, 12.0, 9.0), 10.0))
        assertEquals(listOf(0.5f), chartHeights(listOf(10.0), 10.0))
        assertEquals(emptyList<Float>(), chartHeights(emptyList(), 10.0))
    }

    @Test fun marketHours() {
        fun open(utc: String, symbol: String = "SPY") = isMarketOpen(listOf(symbol), java.time.Instant.parse(utc))
        assertEquals(false, open("2026-12-03T14:29:00Z")) // Thursday 9:29 New York
        assertEquals(true, open("2026-12-03T14:30:00Z"))
        assertEquals(true, open("2026-12-03T21:04:00Z"))
        assertEquals(false, open("2026-12-03T21:05:00Z"))
        assertEquals(false, open("2026-12-05T17:00:00Z")) // Saturday
        assertEquals(true, open("2026-07-06T13:30:00Z")) // daylight saving time
        assertEquals(true, open("2026-12-05T17:00:00Z", "BTC-USD"))
    }

    @Test fun schedule() {
        fun at(utc: String) = java.time.Instant.parse(utc)
        assertEquals(false, isShowTime(at("2026-12-03T14:29:59Z")))
        assertEquals(true, isShowTime(at("2026-12-03T14:30:00Z")))
        assertEquals(true, isShowTime(at("2026-12-03T21:29:59Z")))
        assertEquals(false, isShowTime(at("2026-12-03T21:30:00Z")))
        assertEquals(at("2026-12-03T21:30:00Z"), nextChange(at("2026-12-03T14:30:00Z")))
        assertEquals(at("2026-12-07T14:30:00Z"), nextChange(at("2026-12-04T21:30:00Z"))) // Friday to Monday
        assertEquals(at("2026-03-09T13:30:00Z"), nextChange(at("2026-03-06T22:00:00Z"))) // clocks change
    }

    @Test fun staleQuotes() {
        fun stale(trade: String, now: String) = isStale(java.time.Instant.parse(trade), java.time.Instant.parse(now))
        assertEquals(true, stale("2026-12-03T21:00:00Z", "2026-12-04T14:30:00Z")) // at the open, nothing traded yet
        assertEquals(false, stale("2026-12-04T14:30:11Z", "2026-12-04T14:30:56Z"))
        assertEquals(false, stale("2026-12-03T21:00:00Z", "2026-12-04T14:00:00Z")) // before the open
        assertEquals(false, stale("2026-12-04T21:00:00Z", "2026-12-05T17:00:00Z")) // weekend
    }

    @Test fun versions() {
        assertEquals(true, isNewer("v1.10", "1.9"))
        assertEquals(true, isNewer("v1.3.1", "1.3"))
        assertEquals(false, isNewer("v1.3", "1.3"))
        assertEquals(false, isNewer("v1.2", "1.3"))
    }

    @Test fun lines() {
        assertEquals("X  1,100.00  ▲10.00%", line("X", 1100.0, 1000.0, "percent"))
        assertEquals("X  90.00  ▼$10.00", line("X", 90.0, 100.0, "dollar"))
        assertEquals("X  1,100.00", line("X", 1100.0, 1000.0, "total"))
        assertEquals("▼10.00%", chipText(90.0, 100.0, "percent"))
        assertEquals("▲$0.50", chipText(100.5, 100.0, "dollar"))
        assertEquals("1100.00", chipText(1100.0, 1000.0, "total"))
        assertEquals(0.0, percent(5.0, 0.0), 0.0)
    }
}
