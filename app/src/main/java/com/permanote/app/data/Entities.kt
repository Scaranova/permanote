package com.permanote.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

/** How the user is allowed to get rid of a note's notification. */
enum class DismissMode {
    /** Regular notification: swipe it away. */
    SWIPE,

    /** Not swipeable (re-posted if swiped on Android 14+); expand it and tap "Close". */
    CLOSE_BUTTON,

    /** Not swipeable and no close action: it only goes away from inside the app. */
    APP_ONLY,
}

enum class RepeatRule { NONE, DAILY, WEEKLY, MONTHLY }

enum class NoteStatus {
    /** Nothing scheduled, nothing showing. */
    IDLE,

    /** An alarm is set; the notification appears at [Note.effectiveTrigger]. */
    SCHEDULED,

    /** The notification is currently in the shade. */
    SHOWING,
}

@Entity(tableName = "folders")
data class Folder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(
    tableName = "notes",
    foreignKeys = [
        ForeignKey(
            entity = Folder::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("folderId"), Index("tag")],
)
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String = "",
    val folderId: Long? = null,
    /** Notes sharing a tag are grouped together in the notification shade. */
    val tag: String? = null,
    /** When the notification appears (epoch ms). Null = plain note, shown only on demand. */
    val triggerAt: Long? = null,
    /** Early reminders, in minutes before [triggerAt]. */
    val reminderOffsetsMin: List<Int> = emptyList(),
    val repeat: RepeatRule = RepeatRule.NONE,
    val dismissMode: DismissMode = DismissMode.CLOSE_BUTTON,
    /** False = blocked: never notifies until re-enabled. */
    val enabled: Boolean = true,
    val status: NoteStatus = NoteStatus.IDLE,
    val snoozedUntil: Long? = null,
    /** Set when the note is closed for good (no repeat left). */
    val completedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

val Note.effectiveTrigger: Long? get() = snoozedUntil ?: triggerAt

val Note.isPinned: Boolean get() = dismissMode != DismissMode.SWIPE

val Note.isDone: Boolean get() = status == NoteStatus.IDLE && completedAt != null

class Converters {
    @TypeConverter
    fun fromInts(value: List<Int>): String = value.joinToString(",")

    @TypeConverter
    fun toInts(value: String): List<Int> =
        if (value.isBlank()) emptyList() else value.split(",").map { it.toInt() }
}
