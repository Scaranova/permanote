package com.permanote.app.core

import com.permanote.app.data.RepeatRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class RecurrenceTest {

    private val zone = ZoneId.of("Europe/Paris")
    private fun at(y: Int, m: Int, d: Int, h: Int = 16) =
        ZonedDateTime.of(y, m, d, h, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun `no repeat gives no next occurrence`() {
        assertNull(nextOccurrence(at(2026, 1, 1), RepeatRule.NONE, now = at(2026, 1, 2), zone = zone))
    }

    @Test
    fun `daily skips every past occurrence`() {
        val next = nextOccurrence(at(2026, 1, 1), RepeatRule.DAILY, now = at(2026, 1, 10, h = 17), zone = zone)
        assertEquals(at(2026, 1, 11), next)
    }

    @Test
    fun `weekly keeps the weekday`() {
        val next = nextOccurrence(at(2026, 1, 5), RepeatRule.WEEKLY, now = at(2026, 1, 5), zone = zone)
        assertEquals(at(2026, 1, 12), next)
    }

    @Test
    fun `monthly on the 31st does not drift after a short month`() {
        val jan31 = at(2026, 1, 31)
        assertEquals(at(2026, 2, 28), nextOccurrence(jan31, RepeatRule.MONTHLY, now = jan31, zone = zone))
        assertEquals(at(2026, 3, 31), nextOccurrence(jan31, RepeatRule.MONTHLY, now = at(2026, 2, 28), zone = zone))
    }

    @Test
    fun `daily keeps local time across a DST change`() {
        // Paris switches to summer time on 2026-03-29.
        val next = nextOccurrence(at(2026, 3, 28), RepeatRule.DAILY, now = at(2026, 3, 28), zone = zone)
        assertEquals(at(2026, 3, 29), next)
    }
}
