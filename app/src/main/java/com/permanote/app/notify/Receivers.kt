package com.permanote.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.permanote.app.PermaNoteApp
import com.permanote.app.core.NoteEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private fun BroadcastReceiver.launchAsync(context: Context, block: suspend NoteEngine.() -> Unit) {
    val pending = goAsync()
    val engine = (context.applicationContext as PermaNoteApp).engine
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            engine.block()
        } finally {
            pending.finish()
        }
    }
}

/** Fired by AlarmManager when a note or one of its reminders is due. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val noteId = intent.getLongExtra(Notifier.EXTRA_NOTE_ID, -1)
        val kind = intent.getIntExtra(AlarmScheduler.EXTRA_KIND, 0)
        launchAsync(context) { onAlarm(noteId, kind) }
    }
}

/** Notification buttons, swipes (delete intents) and group-summary swipes. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val noteId = intent.getLongExtra(Notifier.EXTRA_NOTE_ID, -1)
        when (intent.action) {
            Notifier.ACTION_CLOSE -> launchAsync(context) { close(noteId) }
            Notifier.ACTION_SNOOZE -> {
                val minutes = intent.getIntExtra(Notifier.EXTRA_MINUTES, 10)
                launchAsync(context) { snooze(noteId, minutes) }
            }
            Notifier.ACTION_DISMISSED -> launchAsync(context) { onDismissed(noteId) }
            Notifier.ACTION_GROUP_DISMISSED -> launchAsync(context) { onGroupDismissed() }
        }
    }
}

/** Alarms do not survive reboots and clock changes: rebuild everything from the database. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val fromBoot = intent.action == Intent.ACTION_BOOT_COMPLETED
        launchAsync(context) { restoreAll(fromBoot) }
    }
}
