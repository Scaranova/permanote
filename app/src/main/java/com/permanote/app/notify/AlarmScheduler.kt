package com.permanote.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

/**
 * One alarm per (note, kind): kind 0 shows the note itself, kind k > 0 is its k-th early reminder.
 */
class AlarmScheduler(private val context: Context) {

    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun schedule(noteId: Long, kind: Int, at: Long) {
        val pi = pendingIntent(noteId, kind, PendingIntent.FLAG_UPDATE_CURRENT)!!
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun cancelAll(noteId: Long) {
        for (kind in 0 until Notifier.IDS_PER_NOTE) {
            pendingIntent(noteId, kind, PendingIntent.FLAG_NO_CREATE)?.let {
                alarms.cancel(it)
                it.cancel()
            }
        }
    }

    private fun pendingIntent(noteId: Long, kind: Int, flag: Int): PendingIntent? {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setData(Uri.parse("permanote://alarm/$noteId/$kind"))
            .putExtra(Notifier.EXTRA_NOTE_ID, noteId)
            .putExtra(EXTRA_KIND, kind)
        return PendingIntent.getBroadcast(context, 0, intent, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val EXTRA_KIND = "kind"
    }
}
