package com.permanote.app.core

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.service.notification.StatusBarNotification
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.permanote.app.data.AppDatabase
import com.permanote.app.data.DismissMode
import com.permanote.app.data.Note
import com.permanote.app.data.NoteStatus
import com.permanote.app.data.RepeatRule
import com.permanote.app.data.isDone
import com.permanote.app.notify.Notifier
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Runs the engine against a real (in-memory) database and Robolectric's Android 14 framework. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NoteEngineTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var engine: NoteEngine
    private lateinit var notificationManager: NotificationManager
    private lateinit var alarmManager: AlarmManager

    private val inTwoHours get() = System.currentTimeMillis() + 2 * 3_600_000L

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Notifier.createChannels(app)
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        engine = NoteEngine(app, db)
        notificationManager = app.getSystemService(NotificationManager::class.java)
        alarmManager = app.getSystemService(AlarmManager::class.java)
    }

    @After
    fun tearDown() = db.close()

    private fun active(): List<StatusBarNotification> = notificationManager.activeNotifications.toList()
    private fun noteNotification(id: Long) = active().firstOrNull { it.id == Notifier.noteNotificationId(id) && it.tag == null }
    private fun summaries() = active().filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 }
    private fun alarms() = shadowOf(alarmManager).scheduledAlarms
    private fun status(id: Long) = runBlocking { db.noteDao().get(id)!!.status }

    /** What the system does when the user swipes a notification away. */
    private fun swipe(id: Long) = runBlocking {
        notificationManager.cancel(Notifier.noteNotificationId(id))
        engine.onDismissed(id)
    }

    private fun showNote(note: Note): Long = runBlocking {
        val id = engine.save(note)
        engine.force(id)
        id
    }

    @Test
    fun `saving a future note schedules the note and its reminders`() = runBlocking {
        val id = engine.save(Note(title = "Appointment at 4", triggerAt = inTwoHours, reminderOffsetsMin = listOf(15, 60)))

        assertEquals(NoteStatus.SCHEDULED, status(id))
        assertEquals(3, alarms().size)
        assertNull(noteNotification(id))
    }

    @Test
    fun `reminders already in the past are not scheduled`() = runBlocking {
        engine.save(Note(title = "Soon", triggerAt = inTwoHours, reminderOffsetsMin = listOf(60, 1440)))

        assertEquals(2, alarms().size) // the note + the 1 h reminder; "1 day before" has passed
    }

    @Test
    fun `alarm firing shows the note`() = runBlocking {
        val id = engine.save(Note(title = "Appointment", triggerAt = inTwoHours))
        engine.onAlarm(id, kind = 0)

        assertEquals(NoteStatus.SHOWING, status(id))
        assertNotNull(noteNotification(id))
        assertTrue(alarms().isEmpty())
    }

    @Test
    fun `reminder alarm posts a reminder without showing the note`() = runBlocking {
        val id = engine.save(Note(title = "Appointment", triggerAt = inTwoHours, reminderOffsetsMin = listOf(60)))
        engine.onAlarm(id, kind = 1)

        assertEquals(NoteStatus.SCHEDULED, status(id))
        assertNull(noteNotification(id))
        assertTrue(active().any { it.id == Notifier.noteNotificationId(id) + 1 })
    }

    @Test
    fun `pinned note is ongoing, has a Close action and comes back after a swipe`() {
        val id = showNote(Note(title = "Pinned", dismissMode = DismissMode.CLOSE_BUTTON))
        val posted = noteNotification(id)!!.notification
        assertTrue(posted.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue(posted.actions.any { it.title == "Close" })

        swipe(id)

        assertEquals(NoteStatus.SHOWING, status(id))
        assertNotNull("pinned note should be re-posted", noteNotification(id))
    }

    @Test
    fun `app-only note has no close or snooze actions`() {
        val id = showNote(Note(title = "Locked", dismissMode = DismissMode.APP_ONLY))
        val actions = noteNotification(id)!!.notification.actions

        assertTrue(actions.isNullOrEmpty())
    }

    @Test
    fun `swipeable note goes idle when swiped`() {
        val id = showNote(Note(title = "Free", dismissMode = DismissMode.SWIPE))

        swipe(id)

        assertEquals(NoteStatus.IDLE, status(id))
        assertNull(noteNotification(id))
    }

    @Test
    fun `close hides a pinned note`() = runBlocking {
        val id = showNote(Note(title = "Pinned"))
        engine.close(id)

        assertEquals(NoteStatus.IDLE, status(id))
        assertNull(noteNotification(id))
    }

    @Test
    fun `closing a daily note schedules tomorrow`() = runBlocking {
        val oneHourAgo = System.currentTimeMillis() - 3_600_000L
        val id = showNote(Note(title = "Pills", triggerAt = oneHourAgo, repeat = RepeatRule.DAILY))
        engine.close(id)

        val note = db.noteDao().get(id)!!
        assertEquals(NoteStatus.SCHEDULED, note.status)
        assertEquals(oneHourAgo + 24 * 3_600_000L, note.triggerAt)
        assertEquals(1, alarms().size)
    }

    @Test
    fun `closing a note shown early keeps its scheduled time`() = runBlocking {
        val at = inTwoHours
        val id = engine.save(Note(title = "Appointment at 4", triggerAt = at, reminderOffsetsMin = listOf(60)))
        engine.force(id)
        assertTrue("showing early cancels the pending alarms", alarms().isEmpty())

        engine.close(id)

        val note = db.noteDao().get(id)!!
        assertEquals(NoteStatus.SCHEDULED, note.status)
        assertEquals(at, note.triggerAt)
        assertEquals(2, alarms().size) // the note + its 1 h reminder
    }

    @Test
    fun `closing a one-off note marks it done, a repeating one is not`() = runBlocking {
        val once = showNote(Note(title = "Once"))
        val daily = showNote(Note(title = "Daily", triggerAt = System.currentTimeMillis() - 60_000, repeat = RepeatRule.DAILY))
        engine.close(once)
        engine.close(daily)

        assertTrue(db.noteDao().get(once)!!.isDone)
        assertFalse(db.noteDao().get(daily)!!.isDone)
    }

    @Test
    fun `showing a done note again clears done`() = runBlocking {
        val id = showNote(Note(title = "Again"))
        engine.close(id)
        engine.force(id)

        assertNull(db.noteDao().get(id)!!.completedAt)
    }

    @Test
    fun `undo puts deleted notes back with their alarms`() = runBlocking {
        val id = engine.save(Note(title = "Undo me", triggerAt = inTwoHours))
        val before = db.noteDao().get(id)!!
        engine.delete(id)
        assertTrue(alarms().isEmpty())

        engine.restore(listOf(before))

        assertEquals(before, db.noteDao().get(id))
        assertEquals(1, alarms().size)
    }

    @Test
    fun `moving a note to a folder keeps everything else`() = runBlocking {
        val folder = db.folderDao().insert(com.permanote.app.data.Folder(name = "Work"))
        val id = engine.save(Note(title = "Move me", triggerAt = inTwoHours))
        val before = db.noteDao().get(id)!!

        engine.moveToFolder(id, folder)
        assertEquals(before.copy(folderId = folder), db.noteDao().get(id))
        assertEquals(1, alarms().size)

        engine.moveToFolder(id, null)
        assertNull(db.noteDao().get(id)!!.folderId)
    }

    @Test
    fun `blocking a showing note removes it and swipes no longer matter`() = runBlocking {
        val id = showNote(Note(title = "Blocked", triggerAt = inTwoHours))
        engine.setEnabled(id, false)

        assertEquals(NoteStatus.IDLE, status(id))
        assertNull(noteNotification(id))
        assertTrue(alarms().isEmpty())

        engine.onDismissed(id) // stray delete intent
        assertNull(noteNotification(id))
    }

    @Test
    fun `re-enabling a future note schedules it again`() = runBlocking {
        val id = engine.save(Note(title = "Later", triggerAt = inTwoHours, enabled = false))
        assertTrue(alarms().isEmpty())

        engine.setEnabled(id, true)

        assertEquals(NoteStatus.SCHEDULED, status(id))
        assertEquals(1, alarms().size)
    }

    @Test
    fun `snooze hides the note and schedules it again`() = runBlocking {
        val id = showNote(Note(title = "Snooze me"))
        engine.snooze(id, 10)

        val note = db.noteDao().get(id)!!
        assertEquals(NoteStatus.SCHEDULED, note.status)
        assertNotNull(note.snoozedUntil)
        assertNull(noteNotification(id))
        assertEquals(1, alarms().size)

        engine.onAlarm(id, kind = 0)
        assertNotNull(noteNotification(id))
    }

    @Test
    fun `notes with the same tag get one group summary`() = runBlocking {
        val a = showNote(Note(title = "Standup", tag = "work"))
        assertTrue("one note alone needs no summary", summaries().isEmpty())

        showNote(Note(title = "Review", tag = "work"))
        showNote(Note(title = "Groceries", tag = "home"))

        val summary = summaries().single()
        assertEquals("tag:work", summary.notification.group)
        assertTrue("summary of pinned notes is pinned too", summary.notification.flags and Notification.FLAG_ONGOING_EVENT != 0)

        engine.close(a)
        assertTrue("summary goes away when only one note is left", summaries().isEmpty())
    }

    @Test
    fun `restore after reboot re-posts showing notes and fires missed ones`() = runBlocking {
        val showing = showNote(Note(title = "Was showing", dismissMode = DismissMode.SWIPE))
        val missed = engine.save(Note(title = "Missed", triggerAt = inTwoHours))
        // Pretend the phone was off while the trigger time passed.
        db.noteDao().update(db.noteDao().get(missed)!!.copy(triggerAt = System.currentTimeMillis() - 60_000))
        notificationManager.cancelAll()

        engine.restoreAll(fromBoot = true)

        assertNotNull(noteNotification(showing))
        assertNotNull(noteNotification(missed))
        assertEquals(NoteStatus.SHOWING, status(missed))
    }

    @Test
    fun `deleting a note removes its notification and alarms`() = runBlocking {
        val id = engine.save(Note(title = "Gone", triggerAt = inTwoHours, reminderOffsetsMin = listOf(15)))
        engine.force(id)
        engine.delete(id)

        assertNull(db.noteDao().get(id))
        assertNull(noteNotification(id))
        assertTrue(alarms().isEmpty())
    }
}
