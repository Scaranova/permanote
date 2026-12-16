package com.permanote.app.ui

import com.permanote.app.data.Note
import com.permanote.app.data.NoteStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeatTest {

    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L

    @Test
    fun `undated notes have no heat, even when showing`() {
        assertNull(Heat.of(Note(title = "x", status = NoteStatus.SHOWING), now))
        assertNull(Heat.of(Note(title = "x", status = NoteStatus.IDLE), now))
    }

    @Test
    fun `dated note in the shade is red-hot`() {
        assertEquals(1f, Heat.of(Note(title = "x", triggerAt = now - hour, status = NoteStatus.SHOWING), now))
    }

    @Test
    fun `blocked notes have no heat`() {
        assertNull(Heat.of(Note(title = "x", triggerAt = now + hour, status = NoteStatus.SCHEDULED, enabled = false), now))
    }

    @Test
    fun `heat rises as the time approaches`() {
        val times = listOf(14 * 24, 7 * 24, 3 * 24, 24, 6, 2, 1).map { Heat.forTrigger(now + it * hour, now) }
        assertEquals(0f, times[0], 0f)
        assertEquals(0f, times[1], 0.001f)
        assertTrue(times.zipWithNext().drop(1).all { (far, near) -> far < near })
    }

    @Test
    fun `less than an hour away is already red`() {
        assertTrue(Heat.forTrigger(now + 43 * 60_000L, now) >= 0.9f)
    }

    @Test
    fun `under a week starts turning purple`() {
        val sixDays = Heat.forTrigger(now + 6 * 24 * hour, now)
        assertTrue(sixDays > 0f && sixDays < 0.3f)
    }
}
