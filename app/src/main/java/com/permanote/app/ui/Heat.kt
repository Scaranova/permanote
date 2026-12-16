package com.permanote.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.permanote.app.data.Note
import com.permanote.app.data.NoteStatus
import com.permanote.app.data.effectiveTrigger
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ln

/**
 * Urgency heat, from 0 (a week or more away, blue) to 1 (in the notification shade, red-hot).
 * Null means the note has no urgency at all: no date set, idle or blocked. Undated notes stay
 * neutral even while showing, since there is no deadline to heat up towards.
 */
object Heat {
    val Neutral = Color(0xFF5C6270)

    private val stops = listOf(
        0.00f to Color(0xFF4D7CFE), // blue: a week or more away
        0.30f to Color(0xFF8B5CF6), // violet: a couple of days
        0.45f to Color(0xFFD946EF), // magenta: about a day
        0.65f to Color(0xFFFF9F1A), // amber/orange: a few hours
        0.80f to Color(0xFFFF6A1A), // orange: a couple of hours
        0.90f to Color(0xFFFF3B30), // red: within the hour
        1.00f to Color(0xFFFF2D2D), // red-hot: showing
    )

    /** (minutes until due, heat): heat is interpolated between these points. */
    private val knots = listOf(
        0.0 to 0.95f,
        60.0 to 0.90f, // 1 h
        120.0 to 0.80f, // 2 h
        360.0 to 0.65f, // 6 h
        1440.0 to 0.45f, // 1 day
        2880.0 to 0.30f, // 2 days
        10080.0 to 0.00f, // 1 week: purple starts creeping in below this
    )

    fun of(note: Note, now: Long): Float? {
        if (!note.enabled || note.triggerAt == null) return null
        if (note.status == NoteStatus.SHOWING) return 1f
        if (note.status != NoteStatus.SCHEDULED) return null
        return note.effectiveTrigger?.let { forTrigger(it, now) }
    }

    /** Interpolated on a log time scale, so the last hours change colour faster than the last days. */
    fun forTrigger(triggerAt: Long, now: Long): Float {
        val minutes = ((triggerAt - now) / 60_000.0).coerceAtLeast(0.0)
        if (minutes >= knots.last().first) return 0f
        val upper = knots.indexOfFirst { it.first >= minutes }.coerceAtLeast(1)
        val (m0, h0) = knots[upper - 1]
        val (m1, h1) = knots[upper]
        val t = ((ln(1 + minutes) - ln(1 + m0)) / (ln(1 + m1) - ln(1 + m0))).toFloat()
        return h0 + (h1 - h0) * t
    }

    fun color(heat: Float?): Color {
        if (heat == null) return Neutral
        val upper = stops.indexOfFirst { it.first >= heat }.coerceAtLeast(1)
        val (a, colorA) = stops[upper - 1]
        val (b, colorB) = stops[upper]
        return lerp(colorA, colorB, ((heat - a) / (b - a)).coerceIn(0f, 1f))
    }
}

private val TIME = DateTimeFormatter.ofPattern("HH:mm")
private val FULL = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")
private val DAY = DateTimeFormatter.ofPattern("EEEE")
private val DATE = DateTimeFormatter.ofPattern("EEE d MMM")

fun formatTime(epochMs: Long): String = FULL.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

fun formatClock(epochMs: Long): String = TIME.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

fun localDate(epochMs: Long): LocalDate = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()

fun dayLabel(date: LocalDate, today: LocalDate): String =
    when (ChronoUnit.DAYS.between(today, date)) {
        0L -> "Today"
        1L -> "Tomorrow"
        in 2L..6L -> DAY.format(date)
        else -> DATE.format(date)
    }.replaceFirstChar { it.titlecase() }

/** "in 45 min", "in 2 h 05", "in 3 days", "12 min ago". */
fun relativeTime(target: Long, now: Long): String {
    val diffMin = (target - now) / 60_000
    val minutes = abs(diffMin)
    val text = when {
        minutes < 1 -> return "now"
        minutes < 60 -> "$minutes min"
        minutes < 24 * 60 -> {
            val m = minutes % 60
            if (m == 0L) "${minutes / 60} h" else "${minutes / 60} h ${m.toString().padStart(2, '0')}"
        }
        else -> {
            val days = (minutes + 720) / 1440
            if (days == 1L) "1 day" else "$days days"
        }
    }
    return if (target > now) "in $text" else "$text ago"
}
