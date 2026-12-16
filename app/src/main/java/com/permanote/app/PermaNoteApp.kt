package com.permanote.app

import android.app.Application
import com.permanote.app.core.NoteEngine
import com.permanote.app.data.AppDatabase
import com.permanote.app.notify.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PermaNoteApp : Application() {

    lateinit var engine: NoteEngine
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        engine = NoteEngine(this, AppDatabase.build(this))
        // Re-arm alarms in case the app was force-stopped (which clears them).
        appScope.launch { engine.restoreAll(fromBoot = false) }
    }

    /** Notifications were just allowed: post what should already be in the shade. */
    fun repostAll() {
        appScope.launch { engine.restoreAll(fromBoot = true) }
    }
}
