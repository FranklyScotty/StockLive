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
