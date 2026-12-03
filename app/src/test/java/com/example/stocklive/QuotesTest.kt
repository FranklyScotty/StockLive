package com.example.stocklive

import org.junit.Assert.assertEquals
import org.junit.Test

class QuotesTest {
    @Test fun symbols() = assertEquals(listOf("AAPL", "BRK-B", "^GSPC"), parseSymbols(" aapl, brk-b ^gspc,AAPL, a/b "))

    @Test fun lines() {
        assertEquals("X  1,100.00  ▲ 10.00%", line("X", 1100.0, 1000.0))
        assertEquals("X  90.00  ▼ 10.00%", line("X", 90.0, 100.0))
        assertEquals(0.0, percent(5.0, 0.0), 0.0)
    }
}
