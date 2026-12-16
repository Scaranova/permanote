package com.permanote.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ConvertersTest {

    private val converters = Converters()

    @Test
    fun `reminder offsets round-trip`() {
        val offsets = listOf(5, 60, 10080)
        assertEquals(offsets, converters.toInts(converters.fromInts(offsets)))
    }

    @Test
    fun `empty list round-trips`() {
        assertEquals(emptyList<Int>(), converters.toInts(converters.fromInts(emptyList())))
    }
}
