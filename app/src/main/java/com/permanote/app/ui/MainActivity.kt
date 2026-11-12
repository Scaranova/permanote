package com.permanote.app.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.permanote.app.data.Note
import com.permanote.app.notify.Notifier
import com.permanote.app.ui.theme.PermaNoteTheme

class MainActivity : ComponentActivity() {

    /** Note to open, set when the activity is launched from a notification. */
    private val openRequest = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent {
            PermaNoteTheme {
                PermaNoteRoot(
                    openRequest = openRequest.value,
                    onOpenConsumed = { openRequest.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val id = intent?.getLongExtra(Notifier.EXTRA_NOTE_ID, -1L) ?: -1L
        if (id > 0) openRequest.value = id
    }
}

private const val NEW_NOTE = 0L

@Composable
private fun PermaNoteRoot(
    openRequest: Long?,
    onOpenConsumed: () -> Unit,
    vm: NotesViewModel = viewModel(),
) {
    val notes by vm.notes.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()

    /** null = list screen, [NEW_NOTE] = new note, otherwise the id of the note being edited. */
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(openRequest) {
        if (openRequest != null) {
            editing = openRequest
            onOpenConsumed()
        }
    }

    val current = editing
    if (current == null) {
        NotesScreen(
            notes = notes,
            folders = folders,
            onOpen = { editing = it },
            onNew = { editing = NEW_NOTE },
            onToggleEnabled = { note, enabled -> vm.setEnabled(note.id, enabled) },
            onForce = { vm.force(it.id) },
            onClose = { vm.close(it.id) },
            onAddFolder = vm::addFolder,
            onDeleteFolder = vm::deleteFolder,
        )
    } else {
        BackHandler { editing = null }
        val note by produceState<Note?>(null, current) {
            value = if (current == NEW_NOTE) Note(title = "") else vm.load(current) ?: Note(title = "")
        }
        note?.let { loaded ->
            key(current) {
                EditNoteScreen(
                    initial = loaded,
                    folders = folders,
                    tags = tags,
                    onSave = {
                        vm.save(it)
                        editing = null
                    },
                    onDelete = {
                        vm.delete(loaded.id)
                        editing = null
                    },
                    onBack = { editing = null },
                )
            }
        }
    }
}
