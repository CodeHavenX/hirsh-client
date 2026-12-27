package com.cramsan.hirsh.ui.screens.servicebeds

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BedNumbersTest {

    @Test
    fun `single beds and lists are taken as written without repeats`() {
        assertEquals(listOf("A-12"), parseBedNumbers(" A-12 "))
        assertEquals(listOf("01", "02", "5B"), parseBedNumbers("01, 02,,5B, 01,"))
        assertEquals(emptyList(), parseBedNumbers("  "))
    }

    @Test
    fun `a range keeps the leading zeros of its first number`() {
        assertEquals(listOf("08", "09", "10", "11"), parseBedNumbers("08-11"))
        assertEquals(listOf("8", "9", "10", "15"), parseBedNumbers("8 - 10, 15"))
        assertEquals(100, parseBedNumbers("1-100")?.size)
    }

    @Test
    fun `an unusable range is refused rather than read as a bed's name`() {
        listOf("12-01", "1-101", "1-99999999999", "1-60, 101-160").forEach { assertNull(parseBedNumbers(it), it) }
    }
}
