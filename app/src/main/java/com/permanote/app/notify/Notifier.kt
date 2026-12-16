package com.permanote.app.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.content.ContextCompat
import com.permanote.app.R
import com.permanote.app.data.DismissMode
import com.permanote.app.data.Note
import com.permanote.app.data.isPinned
import com.permanote.app.ui.MainActivity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Builds and posts every notification the app shows. Holds no state of its own. */
class Notifier(private val context: Context) {

    private val compat = NotificationManagerCompat.from(context)
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun canPost(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Posts (or updates) a note's notification.
     *
     * Pinned notes are `ongoing`: before Android 14 they cannot be swiped at all. Starting with
     * Android 14 users can swipe ongoing notifications away anyway, so every note also carries a
     * delete intent: [NoteEngine.onDismissed] re-posts pinned notes as soon as they are swiped.
     */
    @SuppressLint("MissingPermission")
    fun postNote(note: Note, alert: Boolean) {
        if (!canPost()) return
        val builder = NotificationCompat.Builder(context, CHANNEL_NOTES)
            .setSmallIcon(R.drawable.ic_stat_note)
            .setContentTitle(note.title.ifBlank { "(untitled)" })
            .setContentIntent(openAppIntent(note.id))
            .setDeleteIntent(actionIntent(ACTION_DISMISSED, note.id))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setColor(HOT_COLOR)
            .setOngoing(note.isPinned)
            .setAutoCancel(false)
            .setSilent(!alert)
            .setWhen(note.triggerAt ?: System.currentTimeMillis())
            .setShowWhen(note.triggerAt != null)
        if (note.body.isNotBlank()) builder.setContentText(note.body)
        asConversation(builder, note, note.body.ifBlank { note.title.ifBlank { "(untitled)" } })
        note.tag?.takeIf { it.isNotBlank() }?.let {
            builder.setGroup(groupKey(it)).setSubText("#$it")
        }
        // Actions only show once the notification is expanded, which gives the
        // "expand it, then tap Close" behaviour for CLOSE_BUTTON notes for free.
        when (note.dismissMode) {
            DismissMode.SWIPE -> builder.addAction(0, "Done", actionIntent(ACTION_CLOSE, note.id))
            DismissMode.CLOSE_BUTTON -> builder.addAction(0, "Close", actionIntent(ACTION_CLOSE, note.id))
            DismissMode.APP_ONLY -> Unit
        }
        if (note.dismissMode != DismissMode.APP_ONLY) {
            builder.addAction(0, "Snooze 10 min", actionIntent(ACTION_SNOOZE, note.id, 10))
            builder.addAction(0, "Snooze 1 h", actionIntent(ACTION_SNOOZE, note.id, 60))
        }
        compat.notify(noteNotificationId(note.id), builder.build())
    }

    @SuppressLint("MissingPermission")
    fun postReminder(note: Note, kind: Int, offsetMin: Int) {
        if (!canPost()) return
        val due = note.triggerAt?.let { TIME_FORMAT.format(Instant.ofEpochMilli(it)) } ?: ""
        val builder = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_note)
            .setContentTitle("In ${formatOffset(offsetMin)}: ${note.title}")
            .setContentText("Due $due")
            .setContentIntent(openAppIntent(note.id))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
        asConversation(builder, note, "In ${formatOffset(offsetMin)} · due $due")
        compat.notify(noteNotificationId(note.id) + kind, builder.build())
    }

    fun cancelNote(noteId: Long, includeReminders: Boolean = true) {
        val base = noteNotificationId(noteId)
        compat.cancel(base)
        if (includeReminders) {
            cancelReminders(noteId)
            // Nothing of this note is showing any more: drop its shortcut from the launcher menu.
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(shortcutId(noteId)))
        }
    }

    /**
     * Makes the notification a conversation of its own, one per note.
     *
     * Android 16 force-groups every notification of an app under one "aggregate" bundle, even
     * notifications given distinct groups or summaries (`notification_force_grouping`,
     * `notification_force_group_singletons`). Conversations are exempt, so each note gets a
     * long-lived shortcut and a MessagingStyle and shows as its own entry. Measured on Android 16:
     * without the shortcut the notification is grouped again; pinned (ongoing) notes and 20 notes
     * at once stay separate.
     */
    private fun asConversation(builder: NotificationCompat.Builder, note: Note, text: String) {
        val title = note.title.ifBlank { "(untitled)" }
        val icon = IconCompat.createWithResource(context, R.drawable.ic_stat_note)
        val who = Person.Builder().setName(title).setKey(shortcutId(note.id)).setIcon(icon).build()
        val open = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse("permanote://open/${note.id}"))
            .putExtra(EXTRA_NOTE_ID, note.id)
        val shortcut = ShortcutInfoCompat.Builder(context, shortcutId(note.id))
            .setShortLabel(title.take(25))
            .setLongLabel(title)
            .setIcon(icon)
            .setPerson(who)
            .setLongLived(true)
            .setIntent(open)
            .build()
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        builder.setShortcutId(shortcut.id)
            .setStyle(
                NotificationCompat.MessagingStyle(ME)
                    .addMessage(text, note.triggerAt ?: System.currentTimeMillis(), who),
            )
    }

    fun cancelReminders(noteId: Long) {
        val base = noteNotificationId(noteId)
        for (kind in 1 until IDS_PER_NOTE) compat.cancel(base + kind)
    }

    /**
     * Posts one summary per tag that has 2+ showing notes, and removes stale summaries.
     * Android only bundles grouped notifications together once a summary exists.
     */
    @SuppressLint("MissingPermission")
    fun syncGroupSummaries(groups: Map<String, List<Note>>) {
        val wanted = groups.keys.map(::summaryId).toSet()
        manager.activeNotifications
            .filter { it.tag == SUMMARY_TAG && it.id !in wanted }
            .forEach { compat.cancel(SUMMARY_TAG, it.id) }
        if (!canPost()) return
        groups.forEach { (tag, notes) ->
            val style = NotificationCompat.InboxStyle().setBigContentTitle("#$tag · ${notes.size} notes")
            notes.take(6).forEach { style.addLine(it.title) }
            val summary = NotificationCompat.Builder(context, CHANNEL_NOTES)
                .setSmallIcon(R.drawable.ic_stat_note)
                .setContentTitle("#$tag")
                .setContentText("${notes.size} notes")
                .setStyle(style)
                .setGroup(groupKey(tag))
                .setGroupSummary(true)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setSilent(true)
                .setOngoing(notes.any { it.isPinned })
                .setContentIntent(openAppIntent(null))
                .setDeleteIntent(actionIntent(ACTION_GROUP_DISMISSED, 0))
                .build()
            compat.notify(SUMMARY_TAG, summaryId(tag), summary)
        }
    }

    private fun actionIntent(action: String, noteId: Long, minutes: Int = 0): PendingIntent {
        val intent = Intent(context, ActionReceiver::class.java)
            .setAction(action)
            // A distinct data URI per (note, action) keeps the PendingIntents from overwriting each other.
            .setData(Uri.parse("permanote://note/$noteId/$action/$minutes"))
            .putExtra(EXTRA_NOTE_ID, noteId)
            .putExtra(EXTRA_MINUTES, minutes)
        return PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun openAppIntent(noteId: Long?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setData(Uri.parse("permanote://open/${noteId ?: ""}"))
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        noteId?.let { intent.putExtra(EXTRA_NOTE_ID, it) }
        return PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    companion object {
        const val CHANNEL_NOTES = "notes"
        const val CHANNEL_REMINDERS = "reminders"

        const val ACTION_CLOSE = "com.permanote.app.CLOSE"
        const val ACTION_SNOOZE = "com.permanote.app.SNOOZE"
        const val ACTION_DISMISSED = "com.permanote.app.DISMISSED"
        const val ACTION_GROUP_DISMISSED = "com.permanote.app.GROUP_DISMISSED"
        const val EXTRA_NOTE_ID = "noteId"
        const val EXTRA_MINUTES = "minutes"

        /** Notification ids per note: base = the note, base + k = its k-th reminder. */
        const val IDS_PER_NOTE = 16
        /** Matches the "showing" end of the urgency heat scale in the UI. */
        private const val HOT_COLOR = 0xFFFF5A2A.toInt()
        private const val SUMMARY_TAG = "group-summary"

        private val TIME_FORMAT =
            DateTimeFormatter.ofPattern("EEE d MMM, HH:mm").withZone(ZoneId.systemDefault())

        fun noteNotificationId(noteId: Long): Int = (noteId * IDS_PER_NOTE).toInt()
        private fun shortcutId(noteId: Long) = "note-$noteId"
        private val ME = Person.Builder().setName("PermaNote").build()
        private fun summaryId(tag: String): Int = tag.hashCode()
        private fun groupKey(tag: String) = "tag:$tag"

        fun formatOffset(minutes: Int): String = when {
            minutes % 10080 == 0 -> "${minutes / 10080} week(s)"
            minutes % 1440 == 0 -> "${minutes / 1440} day(s)"
            minutes % 60 == 0 -> "${minutes / 60} h"
            else -> "$minutes min"
        }

        fun createChannels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannels(
                listOf(
                    NotificationChannel(
                        CHANNEL_NOTES, context.getString(R.string.channel_notes),
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply { description = context.getString(R.string.channel_notes_desc) },
                    NotificationChannel(
                        CHANNEL_REMINDERS, context.getString(R.string.channel_reminders),
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply { description = context.getString(R.string.channel_reminders_desc) },
                ),
            )
        }
    }
}
