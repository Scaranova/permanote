package com.permanote.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.permanote.app.data.DismissMode
import com.permanote.app.data.Folder
import com.permanote.app.data.Note
import com.permanote.app.data.NoteStatus
import com.permanote.app.data.RepeatRule
import com.permanote.app.ui.theme.Motion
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditNoteScreen(
    initial: Note,
    folders: List<Folder>,
    tags: List<String>,
    transition: NoteTransition?,
    sharedKey: String,
    /** Second argument: post the notification right away instead of waiting for its time. */
    onSave: (Note, Boolean) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var body by rememberSaveable { mutableStateOf(initial.body) }
    var tag by rememberSaveable { mutableStateOf(initial.tag.orEmpty()) }
    var folderId by rememberSaveable { mutableStateOf(initial.folderId) }
    var triggerAt by rememberSaveable { mutableStateOf(initial.triggerAt) }
    var reminders by rememberSaveable { mutableStateOf(initial.reminderOffsetsMin.toSet()) }
    var repeat by rememberSaveable { mutableStateOf(initial.repeat) }
    var dismissMode by rememberSaveable { mutableStateOf(initial.dismissMode) }
    var enabled by rememberSaveable { mutableStateOf(initial.enabled) }
    var showNow by rememberSaveable { mutableStateOf(false) }

    var showDatePicker by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }

    // The whole editor takes the colour the note will have on the timeline.
    val now = rememberNow()
    val trigger = triggerAt
    val draftHeat = when {
        trigger == null -> null // undated notes never heat up
        showNow -> 1f
        !enabled -> null
        initial.status == NoteStatus.SHOWING && trigger == initial.triggerAt -> 1f
        trigger != null && trigger > now -> Heat.forTrigger(trigger, now)
        else -> null
    }
    val accent by animateColorAsState(Heat.color(draftHeat), Motion.smooth(), label = "accent")

    Scaffold(
        modifier = Modifier.sharedNote(sharedKey, transition),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {},
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    FolderButton(folders = folders, selected = folderId, onSelect = { folderId = it })
                    if (initial.id != 0L) {
                        IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
                    }
                    Button(
                        enabled = title.isNotBlank(),
                        onClick = {
                            onSave(
                                initial.copy(
                                    title = title.trim(),
                                    body = body.trim(),
                                    folderId = folderId,
                                    tag = tag.trim().removePrefix("#").ifBlank { null },
                                    triggerAt = triggerAt,
                                    // Reminders and repeat only mean something relative to a date.
                                    reminderOffsetsMin = if (triggerAt == null) emptyList() else reminders.sorted(),
                                    repeat = if (triggerAt == null) RepeatRule.NONE else repeat,
                                    dismissMode = dismissMode,
                                    enabled = enabled || showNow,
                                ),
                                showNow,
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(if (showNow) "Save & show" else "Save") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            NotificationPreview(
                title = title,
                body = body,
                tag = tag.trim().removePrefix("#"),
                mode = dismissMode,
                accent = accent,
                glow = draftHeat ?: 0f,
                whenText = when {
                    showNow || trigger == null -> "now"
                    else -> formatClock(trigger)
                },
            )

            val bare = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = accent,
            )
            Column {
                TextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("What should stick?", style = MaterialTheme.typography.headlineMedium) },
                    textStyle = MaterialTheme.typography.headlineMedium,
                    colors = bare,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextField(
                    value = body,
                    onValueChange = { body = it },
                    placeholder = { Text("Details (optional)") },
                    colors = bare,
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            SectionCard("When") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = { showDatePicker = true }) {
                        Text(trigger?.let(::formatTime) ?: "Pick date & time")
                    }
                    FilterChip(
                        selected = showNow,
                        onClick = { showNow = !showNow },
                        leadingIcon = { Icon(Icons.Default.Notifications, contentDescription = null) },
                        label = { Text("Show now") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent,
                            selectedLabelColor = Color.Black,
                            selectedLeadingIconColor = Color.Black,
                        ),
                        modifier = Modifier.height(40.dp),
                    )
                    if (trigger != null) TextButton(onClick = { triggerAt = null }) { Text("Clear") }
                }
                AnimatedVisibility(showNow, enter = expandVertically(Motion.bouncy()) + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Text(
                        if (trigger == null) "Appears as soon as you save."
                        else "Appears as soon as you save, and again at the scheduled time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = accent,
                    )
                }
                AnimatedVisibility(trigger != null, enter = expandVertically(Motion.bouncy()) + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FieldLabel("Remind me before")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            REMINDER_PRESETS.forEach { (minutes, label) ->
                                FilterChip(
                                    selected = minutes in reminders,
                                    onClick = { reminders = if (minutes in reminders) reminders - minutes else reminders + minutes },
                                    label = { Text(label) },
                                )
                            }
                        }
                        FieldLabel("Repeat")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RepeatRule.entries.forEach { rule ->
                                FilterChip(
                                    selected = repeat == rule,
                                    onClick = { repeat = rule },
                                    label = { Text(if (rule == RepeatRule.NONE) "Once" else rule.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                )
                            }
                        }
                    }
                }
            }

            SectionCard("Stickiness") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DismissMode.entries.forEach { mode ->
                        ModeTile(
                            mode = mode,
                            selected = dismissMode == mode,
                            accent = accent,
                            onClick = { dismissMode = mode },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                AnimatedContent(
                    targetState = dismissMode,
                    transitionSpec = { fadeIn(Motion.smooth()) togetherWith fadeOut(Motion.smooth()) },
                    label = "mode-description",
                ) { mode ->
                    Text(mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            SectionCard("Tag") {
                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text("Tag") },
                    supportingText = { Text("Notes with the same tag are grouped in your notifications") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (tags.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tags.forEach { existing ->
                            SuggestionChip(onClick = { tag = existing }, label = { Text("#$existing") })
                        }
                    }
                }
            }

            SectionCard(null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Enabled", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Turn off to block this note's notifications",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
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

/** A mock of the real notification, updated live as the note is edited. */
@Composable
private fun NotificationPreview(
    title: String,
    body: String,
    tag: String,
    mode: DismissMode,
    accent: Color,
    glow: Float,
    whenText: String,
) {
    Column {
        FieldLabel("Preview")
        Spacer(Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.3f + 0.5f * glow)),
            modifier = Modifier
                .fillMaxWidth()
                .heatGlow(accent, glow, 26.dp)
                .animateContentSize(Motion.bouncy()),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(22.dp).background(accent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        listOfNotNull("PermaNote", tag.takeIf { it.isNotBlank() }?.let { "#$it" }, whenText).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (mode != DismissMode.SWIPE) {
                        Icon(mode.icon, contentDescription = mode.label, tint = accent, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    title.ifBlank { "Your note title" },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (title.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                if (body.isNotBlank()) {
                    Text(body, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                val actions = when (mode) {
                    DismissMode.SWIPE -> listOf("Done", "Snooze 10 min", "Snooze 1 h")
                    DismissMode.CLOSE_BUTTON -> listOf("Close", "Snooze 10 min", "Snooze 1 h")
                    DismissMode.APP_ONLY -> emptyList()
                }
                if (actions.isNotEmpty()) {
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        actions.forEach { Text(it, style = MaterialTheme.typography.labelLarge, color = accent) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeTile(mode: DismissMode, selected: Boolean, accent: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val container by animateColorAsState(
        if (selected) accent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        Motion.smooth(),
        label = "tile",
    )
    val corner by animateDpAsState(if (selected) 28.dp else 16.dp, Motion.bouncy(), label = "tile-corner")
    val iconScale by animateFloatAsState(if (selected) 1.2f else 1f, Motion.bouncy(), label = "tile-icon")
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(corner),
        color = container,
        border = if (selected) BorderStroke(1.5.dp, accent) else null,
        modifier = modifier,
    ) {
        Column(Modifier.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                mode.icon,
                contentDescription = null,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp).scale(iconScale),
            )
            Spacer(Modifier.height(6.dp))
            Text(mode.label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Shows the note's folder; tap to move it to another one. */
@Composable
private fun FolderButton(folders: List<Folder>, selected: Long?, onSelect: (Long?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val name = folders.firstOrNull { it.id == selected }?.name ?: "No folder"
    Box {
        Surface(
            onClick = { open = true },
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.padding(end = 4.dp),
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(FolderIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Default.ArrowDropDown, contentDescription = "Change folder")
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (listOf<Folder?>(null) + folders).forEach { folder ->
                DropdownMenuItem(
                    text = { Text(folder?.name ?: "No folder") },
                    leadingIcon = { Icon(FolderIcon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = if (folder?.id == selected) {
                        { Icon(Icons.Default.Check, contentDescription = "Current folder") }
                    } else {
                        null
                    },
                    onClick = {
                        onSelect(folder?.id)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun SectionCard(title: String?, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp).animateContentSize(Motion.smooth()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
