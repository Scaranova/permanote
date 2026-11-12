package com.permanote.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.permanote.app.data.DismissMode
import com.permanote.app.data.Folder
import com.permanote.app.data.Note
import com.permanote.app.data.RepeatRule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private val REMINDER_PRESETS = listOf(
    5 to "5 min", 15 to "15 min", 30 to "30 min", 60 to "1 h", 180 to "3 h",
    1440 to "1 day", 2880 to "2 days", 10080 to "1 week",
)

private val DISMISS_LABELS = mapOf(
    DismissMode.SWIPE to ("Swipeable" to "A regular notification you can swipe away."),
    DismissMode.CLOSE_BUTTON to ("Pinned" to "Can't be swiped (comes back if you try). Expand it and tap Close."),
    DismissMode.APP_ONLY to ("Locked" to "No close button: it only goes away from inside PermaNote."),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditNoteScreen(
    initial: Note,
    folders: List<Folder>,
    tags: List<String>,
    onSave: (Note) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var body by rememberSaveable { mutableStateOf(initial.body) }
    var tag by rememberSaveable { mutableStateOf(initial.tag.orEmpty()) }
    var folderId by remember { mutableStateOf(initial.folderId) }
    var triggerAt by remember { mutableStateOf(initial.triggerAt) }
    var reminders by remember { mutableStateOf(initial.reminderOffsetsMin.toSet()) }
    var repeat by remember { mutableStateOf(initial.repeat) }
    var dismissMode by remember { mutableStateOf(initial.dismissMode) }
    var enabled by remember { mutableStateOf(initial.enabled) }

    var showDatePicker by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (initial.id == 0L) "New note" else "Edit note") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (initial.id != 0L) {
                        IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
                    }
                    TextButton(
                        enabled = title.isNotBlank(),
                        onClick = {
                            onSave(
                                initial.copy(
                                    title = title.trim(),
                                    body = body.trim(),
                                    folderId = folderId,
                                    tag = tag.trim().removePrefix("#").ifBlank { null },
                                    triggerAt = triggerAt,
                                    reminderOffsetsMin = reminders.sorted(),
                                    repeat = repeat,
                                    dismissMode = dismissMode,
                                    enabled = enabled,
                                ),
                            )
                        },
                    ) { Text("Save") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                label = { Text("Title (shown in the notification)") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = body, onValueChange = { body = it },
                label = { Text("Details") }, minLines = 3, modifier = Modifier.fillMaxWidth(),
            )

            Section("Appears in notifications at")
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { showDatePicker = true }) {
                    Text(triggerAt?.let(::formatTime) ?: "Pick date & time")
                }
                if (triggerAt != null) TextButton(onClick = { triggerAt = null }) { Text("Clear") }
            }

            Section("Early reminders")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                REMINDER_PRESETS.forEach { (minutes, label) ->
                    FilterChip(
                        selected = minutes in reminders,
                        enabled = triggerAt != null,
                        onClick = { reminders = if (minutes in reminders) reminders - minutes else reminders + minutes },
                        label = { Text("$label before") },
                    )
                }
            }

            Section("Repeat")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RepeatRule.entries.forEach { rule ->
                    FilterChip(
                        selected = repeat == rule,
                        enabled = triggerAt != null,
                        onClick = { repeat = rule },
                        label = { Text(rule.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            Section("How it can be dismissed")
            DismissMode.entries.forEach { mode ->
                val (label, description) = DISMISS_LABELS.getValue(mode)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = dismissMode == mode, onClick = { dismissMode = mode }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = dismissMode == mode, onClick = null)
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                        Text(description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Section("Tag (notes with the same tag are grouped)")
            OutlinedTextField(
                value = tag, onValueChange = { tag = it },
                placeholder = { Text("e.g. work") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            if (tags.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.forEach { existing ->
                        SuggestionChip(onClick = { tag = existing }, label = { Text("#$existing") })
                    }
                }
            }

            Section("Folder")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = folderId == null, onClick = { folderId = null }, label = { Text("None") })
                folders.forEach { folder ->
                    FilterChip(
                        selected = folderId == folder.id,
                        onClick = { folderId = folder.id },
                        label = { Text(folder.name) },
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Enabled", style = MaterialTheme.typography.bodyLarge)
                    Text("Turn off to block this note's notifications", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
        }
    }

    if (showDatePicker) {
        val zone = ZoneId.systemDefault()
        val initialDate = triggerAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: LocalDate.now()
        // DatePicker works in UTC midnights.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickedDate = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    showDatePicker = false
                }) { Text("Next") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }

    pickedDate?.let { date ->
        val zone = ZoneId.systemDefault()
        val initialTime = triggerAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime() }
            ?: LocalTime.now().plusHours(1).withMinute(0)
        val state = rememberTimePickerState(initialTime.hour, initialTime.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickedDate = null },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    triggerAt = LocalDateTime.of(date, LocalTime.of(state.hour, state.minute))
                        .atZone(zone).toInstant().toEpochMilli()
                    pickedDate = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickedDate = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Section(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}
