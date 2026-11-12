package com.permanote.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.permanote.app.data.DismissMode
import com.permanote.app.data.Folder
import com.permanote.app.data.Note
import com.permanote.app.data.NoteStatus
import com.permanote.app.data.effectiveTrigger
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DATE_FORMAT = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm").withZone(ZoneId.systemDefault())

fun formatTime(epochMs: Long): String = DATE_FORMAT.format(Instant.ofEpochMilli(epochMs))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    notes: List<Note>,
    folders: List<Folder>,
    onOpen: (Long) -> Unit,
    onNew: () -> Unit,
    onToggleEnabled: (Note, Boolean) -> Unit,
    onForce: (Note) -> Unit,
    onClose: (Note) -> Unit,
    onAddFolder: (String) -> Unit,
    onDeleteFolder: (Folder) -> Unit,
) {
    var folderFilter by rememberSaveable { mutableStateOf<Long?>(null) }
    var showFolderDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("PermaNote") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onNew) { Icon(Icons.Default.Add, contentDescription = "New note") }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = folderFilter == null,
                        onClick = { folderFilter = null },
                        label = { Text("All") },
                    )
                }
                items(folders, key = { it.id }) { folder ->
                    val selected = folderFilter == folder.id
                    FilterChip(
                        selected = selected,
                        onClick = { folderFilter = folder.id },
                        label = { Text(folder.name) },
                        trailingIcon = if (selected) {
                            {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Delete folder",
                                    modifier = Modifier.size(18.dp).clickable {
                                        folderFilter = null
                                        onDeleteFolder(folder)
                                    },
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
                item {
                    AssistChip(onClick = { showFolderDialog = true }, label = { Text("+ Folder") })
                }
            }

            val visible = notes.filter { folderFilter == null || it.folderId == folderFilter }
            if (visible.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No notes yet. Tap + to create one.", style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(visible, key = { it.id }) { note ->
                        NoteCard(
                            note = note,
                            onClick = { onOpen(note.id) },
                            onToggleEnabled = { onToggleEnabled(note, it) },
                            onForce = { onForce(note) },
                            onClose = { onClose(note) },
                        )
                    }
                }
            }
        }
    }

    if (showFolderDialog) {
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text("New folder") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onAddFolder(name.trim())
                        showFolderDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showFolderDialog = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteCard(
    note: Note,
    onClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onForce: () -> Unit,
    onClose: () -> Unit,
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(note.title.ifBlank { "(untitled)" }, style = MaterialTheme.typography.titleMedium)
                Text(statusLine(note), style = MaterialTheme.typography.bodySmall)
                val extras = listOfNotNull(
                    note.tag?.takeIf { it.isNotBlank() }?.let { "#$it" },
                    when (note.dismissMode) {
                        DismissMode.SWIPE -> null
                        DismissMode.CLOSE_BUTTON -> "pinned"
                        DismissMode.APP_ONLY -> "app-only"
                    },
                    note.reminderOffsetsMin.takeIf { it.isNotEmpty() }?.let { "${it.size} reminder(s)" },
                )
                if (extras.isNotEmpty()) {
                    Text(
                        extras.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (note.status == NoteStatus.SHOWING) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close notification") }
            } else {
                IconButton(onClick = onForce) { Icon(Icons.Default.Notifications, contentDescription = "Show now") }
            }
            Switch(checked = note.enabled, onCheckedChange = onToggleEnabled)
        }
    }
}

private fun statusLine(note: Note): String = when {
    !note.enabled -> "Blocked"
    note.status == NoteStatus.SHOWING -> "In your notifications now"
    note.status == NoteStatus.SCHEDULED ->
        (if (note.snoozedUntil != null) "Snoozed until " else "Appears ") + formatTime(note.effectiveTrigger!!)
    note.triggerAt != null -> "Was due ${formatTime(note.triggerAt)}"
    else -> "No schedule"
}
