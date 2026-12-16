package com.permanote.app.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.permanote.app.data.Note
import com.permanote.app.notify.Notifier
import com.permanote.app.ui.theme.PermaNoteTheme

class MainActivity : ComponentActivity() {

    /** Note to open, set when the activity is launched from a notification. */
    private val openRequest = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent {
            PermaNoteTheme {
                // Opaque themed background behind every screen, so nothing light shows through.
                Surface(Modifier.fillMaxSize()) {
                    PermaNoteRoot(
                        openRequest = openRequest.value,
                        onOpenConsumed = { openRequest.value = null },
                    )
                }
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

@OptIn(ExperimentalSharedTransitionApi::class)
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
    /** Folder a new note starts in: the one on screen when "New note" was tapped. */
    var newNoteFolder by rememberSaveable { mutableStateOf<Long?>(null) }

    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) (context.applicationContext as com.permanote.app.PermaNoteApp).repostAll()
    }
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

    BackHandler(enabled = editing != null) { editing = null }

    SharedTransitionLayout {
        AnimatedContent(
            targetState = editing,
            transitionSpec = { fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(160)) },
            label = "screen",
        ) { target ->
            val transition = NoteTransition(this@SharedTransitionLayout, this@AnimatedContent)
            if (target == null) {
                TimelineScreen(
                    notes = notes,
                    folders = folders,
                    transition = transition,
                    onOpen = { editing = it },
                    onNew = { folderId ->
                        newNoteFolder = folderId
                        editing = NEW_NOTE
                    },
                    onToggleEnabled = { note, enabled -> vm.setEnabled(note.id, enabled) },
                    onForce = { vm.force(it.id) },
                    onClose = { vm.close(it.id) },
                    onDeleteNotes = vm::deleteNotes,
                    onRestoreNotes = vm::restore,
                    onMoveNote = vm::moveToFolder,
                    onAddFolder = vm::addFolder,
                    onDeleteFolder = vm::deleteFolder,
                )
            } else {
                // Taken from the in-memory list (not loaded) so the card can morph into the editor
                // on the very first frame.
                val newNote = remember { Note(title = "", folderId = newNoteFolder) }
                val note = if (target == NEW_NOTE) newNote else notes.firstOrNull { it.id == target }
                if (note != null) {
                    EditNoteScreen(
                        initial = note,
                        folders = folders,
                        tags = tags,
                        transition = transition,
                        sharedKey = if (target == NEW_NOTE) "note-new" else "note-$target",
                        onSave = { edited, showNow ->
                            vm.save(edited, showNow)
                            editing = null
                        },
                        onDelete = {
                            vm.delete(note.id)
                            editing = null
                        },
                        onBack = { editing = null },
                    )
                }
            }
        }
    }
}
