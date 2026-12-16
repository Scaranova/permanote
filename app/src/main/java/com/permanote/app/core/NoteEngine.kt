package com.permanote.app.core

import android.content.Context
import com.permanote.app.data.AppDatabase
import com.permanote.app.data.DismissMode
import com.permanote.app.data.Folder
import com.permanote.app.data.Note
import com.permanote.app.data.NoteStatus
import com.permanote.app.data.effectiveTrigger
import com.permanote.app.notify.AlarmScheduler
import com.permanote.app.notify.Notifier
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Single source of truth: every state change goes through here, gets written to the database,
 * then the alarms and the notification shade are brought in line with it.
 */
class NoteEngine(context: Context, db: AppDatabase) {

    val notes = db.noteDao()
    val folders = db.folderDao()
    private val notifier = Notifier(context)
    private val scheduler = AlarmScheduler(context)
    private val mutex = Mutex()

    private fun now() = System.currentTimeMillis()

    // ---- Called from the UI -------------------------------------------------------------

    suspend fun save(note: Note): Long = mutex.withLock {
        val old = if (note.id != 0L) notes.get(note.id) else null
        val keepShowing = old != null && old.status == NoteStatus.SHOWING && old.triggerAt == note.triggerAt
        // A repeating note whose time has passed (edited after it went off, or switched back on later)
        // moves to its next occurrence instead of falling silent.
        val trigger = note.triggerAt?.let { t ->
            if (t <= now() && note.enabled && !keepShowing) nextOccurrence(t, note.repeat, now()) ?: t else t
        }
        // An edit that leaves the time alone keeps a snooze under way.
        val snooze = old?.snoozedUntil?.takeIf { it > now() && note.enabled && old.triggerAt == note.triggerAt }
        val status = when {
            !note.enabled -> NoteStatus.IDLE
            keepShowing -> NoteStatus.SHOWING
            trigger != null && trigger > now() -> NoteStatus.SCHEDULED
            else -> NoteStatus.IDLE
        }
        val toSave = note.copy(
            triggerAt = trigger,
            status = status,
            snoozedUntil = snooze,
            completedAt = if (status == NoteStatus.IDLE) note.completedAt else null,
        )
        val id = if (note.id == 0L) notes.insert(toSave) else note.id.also { notes.update(toSave) }
        sync(toSave.copy(id = id), alert = false)
        refreshGroups()
        id
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) {
        val note = notes.get(id) ?: return
        save(note.copy(enabled = enabled))
    }

    /** "Show now": puts the note in the shade immediately, whatever its schedule. */
    suspend fun force(id: Long) = mutex.withLock {
        val note = notes.get(id) ?: return@withLock
        show(note.copy(enabled = true), alert = true)
        refreshGroups()
    }

    suspend fun delete(id: Long) = mutex.withLock {
        val note = notes.get(id) ?: return@withLock
        scheduler.cancelAll(id)
        notifier.cancelNote(id)
        notes.delete(note)
        refreshGroups()
    }

    /** Puts deleted notes back exactly as they were (undo). */
    suspend fun restore(deleted: List<Note>) = mutex.withLock {
        for (note in deleted) {
            notes.insert(note)
            sync(note, alert = false)
        }
        refreshGroups()
    }

    suspend fun moveToFolder(id: Long, folderId: Long?) = mutex.withLock {
        val note = notes.get(id) ?: return@withLock
        notes.update(note.copy(folderId = folderId))
    }

    suspend fun addFolder(name: String) {
        folders.insert(Folder(name = name))
    }

    suspend fun deleteFolder(folder: Folder) {
        folders.delete(folder)
    }

    // ---- Called from notifications / alarms ---------------------------------------------

    suspend fun onAlarm(id: Long, kind: Int) = mutex.withLock {
        val note = notes.get(id) ?: return@withLock
        if (!note.enabled) return@withLock
        if (kind == 0) {
            if (note.status != NoteStatus.SCHEDULED) return@withLock
            show(note, alert = true)
            refreshGroups()
        } else {
            note.reminderOffsetsMin.getOrNull(kind - 1)?.let { notifier.postReminder(note, kind, it) }
        }
    }

    /** "Close"/"Done": hides the note, and re-arms it if it repeats. */
    suspend fun close(id: Long) = mutex.withLock {
        val note = notes.get(id) ?: return@withLock
        closeLocked(note)
    }

    suspend fun snooze(id: Long, minutes: Int) = mutex.withLock {
        val note = notes.get(id) ?: return@withLock
        val snoozed = note.copy(
            status = NoteStatus.SCHEDULED,
            snoozedUntil = now() + minutes * 60_000L,
            completedAt = null,
        )
        notes.update(snoozed)
        sync(snoozed, alert = false)
        refreshGroups()
    }

    /** The user swiped the notification away. Pinned notes come straight back. */
    suspend fun onDismissed(id: Long) = mutex.withLock {
        val note = notes.get(id) ?: return@withLock
        if (note.status != NoteStatus.SHOWING || !note.enabled) return@withLock
        if (note.dismissMode == DismissMode.SWIPE) {
            closeLocked(note)
        } else {
            notifier.postNote(note, alert = false)
            refreshGroups()
        }
    }

    /** A whole tag group was swiped: re-post the pinned members. */
    suspend fun onGroupDismissed() = mutex.withLock {
        notes.showing().filter { it.dismissMode != DismissMode.SWIPE }
            .forEach { notifier.postNote(it, alert = false) }
        refreshGroups()
    }

    /** Rebuild alarms and notifications after boot, update, clock change or app start. */
    suspend fun restoreAll(fromBoot: Boolean) = mutex.withLock {
        for (note in notes.all()) {
            if (!note.enabled) {
                scheduler.cancelAll(note.id)
                continue
            }
            when (note.status) {
                NoteStatus.SHOWING ->
                    // Swipeable notes are only re-posted after a reboot cleared the shade; otherwise
                    // they're either still visible or their delete intent will close them.
                    if (fromBoot || note.dismissMode != DismissMode.SWIPE) notifier.postNote(note, alert = false)
                NoteStatus.SCHEDULED -> {
                    val trigger = note.effectiveTrigger
                    if (trigger != null && trigger <= now()) show(note, alert = true) // missed while off
                    else sync(note, alert = false)
                }
                NoteStatus.IDLE -> Unit
            }
        }
        refreshGroups()
    }

    // ---- Internals (caller holds the mutex) ---------------------------------------------

    private suspend fun show(note: Note, alert: Boolean) {
        val showing = note.copy(status = NoteStatus.SHOWING, snoozedUntil = null, completedAt = null)
        notes.update(showing)
        scheduler.cancelAll(note.id)
        notifier.cancelReminders(note.id)
        notifier.postNote(showing, alert)
    }

    private suspend fun closeLocked(note: Note) {
        notifier.cancelNote(note.id)
        val next = nextOccurrence(note)
        val closed = if (next != null) {
            note.copy(triggerAt = next, status = NoteStatus.SCHEDULED, snoozedUntil = null, completedAt = null)
        } else {
            note.copy(status = NoteStatus.IDLE, snoozedUntil = null, completedAt = now())
        }
        notes.update(closed)
        sync(closed, alert = false)
        refreshGroups()
    }

    /** Makes alarms and the shade match the note's stored status. */
    private fun sync(note: Note, alert: Boolean) {
        scheduler.cancelAll(note.id)
        when (note.status) {
            NoteStatus.IDLE -> notifier.cancelNote(note.id)
            NoteStatus.SCHEDULED -> {
                notifier.cancelNote(note.id, includeReminders = false)
                scheduleAlarms(note)
            }
            NoteStatus.SHOWING -> notifier.postNote(note, alert)
        }
    }

    private fun scheduleAlarms(note: Note) {
        note.snoozedUntil?.let {
            scheduler.schedule(note.id, 0, it)
            return
        }
        val trigger = note.triggerAt ?: return
        scheduler.schedule(note.id, 0, trigger)
        note.reminderOffsetsMin.forEachIndexed { index, minutes ->
            val at = trigger - minutes * 60_000L
            if (at > now()) scheduler.schedule(note.id, index + 1, at)
        }
    }

    private suspend fun refreshGroups() {
        val groups = notes.showing()
            .filter { !it.tag.isNullOrBlank() }
            .groupBy { it.tag!! }
            .filterValues { it.size >= 2 }
        notifier.syncGroupSummaries(groups)
    }

    /** When a closed note should come back: its own time if it was shown early, else its next repeat. */
    private fun nextOccurrence(note: Note): Long? {
        val trigger = note.triggerAt ?: return null
        return if (trigger > now()) trigger else nextOccurrence(trigger, note.repeat, now())
    }
}
