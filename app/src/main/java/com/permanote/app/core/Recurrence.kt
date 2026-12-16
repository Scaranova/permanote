package com.permanote.app.core

import com.permanote.app.data.RepeatRule
import java.time.Instant
import java.time.ZoneId

/** First occurrence of a repeating trigger strictly after [now], or null if it doesn't repeat. */
fun nextOccurrence(
    triggerAt: Long,
    repeat: RepeatRule,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Long? {
    if (repeat == RepeatRule.NONE) return null
    val start = Instant.ofEpochMilli(triggerAt).atZone(zone)
    // Always step from the original date so a monthly "31st" doesn't drift to the 28th forever.
    var step = 0L
    while (true) {
        step++
        val next = when (repeat) {
            RepeatRule.DAILY -> start.plusDays(step)
            RepeatRule.WEEKLY -> start.plusWeeks(step)
            RepeatRule.MONTHLY -> start.plusMonths(step)
            RepeatRule.NONE -> return null
        }.toInstant().toEpochMilli()
        if (next > now) return next
    }
}
