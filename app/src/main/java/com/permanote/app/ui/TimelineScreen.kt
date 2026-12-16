package com.permanote.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.permanote.app.data.Folder
import com.permanote.app.data.Note
import com.permanote.app.data.NoteStatus
import com.permanote.app.data.RepeatRule
import com.permanote.app.data.effectiveTrigger
import com.permanote.app.data.isDone
import com.permanote.app.data.isPinned
import com.permanote.app.ui.theme.Motion
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val HEADER_DATE = DateTimeFormatter.ofPattern("EEEE d MMMM")
private val RAIL_WIDTH = 40.dp

/**
 * Home screen. Notes currently in the shade sit above the "now" line; upcoming ones hang below
 * it on a timeline and drift up towards it, heating up from blue to red as their time approaches.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TimelineScreen(
    notes: List<Note>,
    folders: List<Folder>,
    transition: NoteTransition?,
    onOpen: (Long) -> Unit,
    /** Opens a new note, pre-filed in the folder currently on screen. */
    onNew: (folderId: Long?) -> Unit,
    onToggleEnabled: (Note, Boolean) -> Unit,
    onForce: (Note) -> Unit,
    onClose: (Note) -> Unit,
    onDeleteNotes: (List<Note>) -> Unit,
    onRestoreNotes: (List<Note>) -> Unit,
    onMoveNote: (noteId: Long, folderId: Long?) -> Unit,
    onAddFolder: (String) -> Unit,
    onDeleteFolder: (Folder) -> Unit,
) {
    val now = rememberNow()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showFolderDialog by rememberSaveable { mutableStateOf(false) }
    var folderToDelete by remember { mutableStateOf<Folder?>(null) }

    // Page 0 is "All", page n is folders[n - 1]. Swiping sideways moves between folders.
    val pageCount by rememberUpdatedState(folders.size + 1)
    val pager = rememberPagerState { pageCount }
    val currentFolder = folders.getOrNull(pager.currentPage - 1)
    val tabsState = rememberLazyListState()
    LaunchedEffect(pager.currentPage) { tabsState.animateScrollToItem(pager.currentPage) }

    fun undoable(message: String, undo: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) undo()
        }
    }

    /** Deletes right away, with a few seconds to undo. */
    val deleteWithUndo: (List<Note>) -> Unit = { deleted ->
        onDeleteNotes(deleted)
        undoable(
            if (deleted.size == 1) "Deleted \"${deleted.first().title}\"" else "Deleted ${deleted.size} notes",
        ) { onRestoreNotes(deleted) }
    }

    val moveWithUndo: (Long, Long?) -> Unit = { noteId, folderId ->
        val note = notes.firstOrNull { it.id == noteId }
        if (note != null && note.folderId != folderId) {
            onMoveNote(noteId, folderId)
            val where = folders.firstOrNull { it.id == folderId }?.name
            undoable(if (where != null) "Moved \"${note.title}\" to $where" else "Removed \"${note.title}\" from its folder") {
                onMoveNote(noteId, note.folderId)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onNew(currentFolder?.id) },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New note") },
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.sharedNote("note-new", transition),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            Header(localDate(now))
            FolderTabs(
                folders = folders,
                notes = notes,
                selectedPage = pager.currentPage,
                state = tabsState,
                onSelect = { page -> scope.launch { pager.animateScrollToPage(page, animationSpec = Motion.smooth()) } },
                onAddFolder = { showFolderDialog = true },
                onLongPressFolder = { folderToDelete = it },
                onDropNote = moveWithUndo,
            )
            HorizontalPager(
                state = pager,
                key = { page -> if (page == 0) "all" else "folder-${folders.getOrNull(page - 1)?.id ?: page}" },
                modifier = Modifier.weight(1f),
            ) { page ->
                val folder = folders.getOrNull(page - 1)
                TimelineList(
                    notes = if (page == 0) notes else notes.filter { it.folderId == folder?.id },
                    folders = if (page == 0) folders else emptyList(),
                    folderName = folder?.name,
                    now = now,
                    transition = transition,
                    bottomPadding = padding.calculateBottomPadding(),
                    onOpen = onOpen,
                    onToggleEnabled = onToggleEnabled,
                    onForce = onForce,
                    onClose = onClose,
                    onDelete = deleteWithUndo,
                )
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

    folderToDelete?.let { folder ->
        AlertDialog(
            onDismissRequest = { folderToDelete = null },
            title = { Text("Delete \"${folder.name}\"?") },
            text = { Text("Its notes are kept and stay under All.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteFolder(folder)
                    folderToDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { folderToDelete = null }) { Text("Cancel") } },
        )
    }
}

/** One page of the pager: the timeline for one folder (or all notes). */
@Composable
private fun TimelineList(
    notes: List<Note>,
    /** Non-empty only on the "All" page, where cards show which folder they belong to. */
    folders: List<Folder>,
    folderName: String?,
    now: Long,
    transition: NoteTransition?,
    bottomPadding: Dp,
    onOpen: (Long) -> Unit,
    onToggleEnabled: (Note, Boolean) -> Unit,
    onForce: (Note) -> Unit,
    onClose: (Note) -> Unit,
    onDelete: (List<Note>) -> Unit,
) {
    val shade = notes.filter { it.enabled && it.status == NoteStatus.SHOWING }
    val upcoming = notes
        .filter { it.enabled && it.status == NoteStatus.SCHEDULED && it.effectiveTrigger != null }
        .sortedBy { it.effectiveTrigger }
    val done = notes.filter { it.isDone }.sortedByDescending { it.completedAt }
    val rest = notes.filter { it !in shade && it !in upcoming && it !in done }
    val today = localDate(now)

    val card: @Composable (Note) -> Unit = { note ->
        NoteCard(
            note = note,
            now = now,
            folderName = folders.firstOrNull { it.id == note.folderId }?.name,
            transition = transition,
            onOpen = { onOpen(note.id) },
            onShow = { onForce(note) },
            onClose = { onClose(note) },
            onToggleEnabled = { onToggleEnabled(note, it) },
            onDelete = { onDelete(listOf(note)) },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding + 112.dp),
    ) {
        if (shade.isNotEmpty()) {
            item("shade-label") { SectionLabel("In your notifications", shade.size, Heat.color(1f)) }
            items(shade, key = { "note-${it.id}" }) { note ->
                Box(springItem().padding(horizontal = 16.dp, vertical = 6.dp)) { card(note) }
            }
        }

        item("now") { NowLine(now) }

        if (upcoming.isEmpty() && notes.isNotEmpty()) {
            item("upcoming-empty") {
                Text(
                    "Nothing scheduled. Notes you give a time to will line up here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp + RAIL_WIDTH, end = 24.dp, top = 4.dp, bottom = 16.dp),
                )
            }
        }
        upcoming.groupBy { localDate(it.effectiveTrigger!!) }.forEach { (date, dayNotes) ->
            item("day-$date") { DayHeader(dayLabel(date, today)) }
            items(dayNotes, key = { "note-${it.id}" }) { note ->
                val color by animateColorAsState(Heat.color(Heat.of(note, now)), Motion.smooth(), label = "rail")
                Row(springItem().height(IntrinsicSize.Min).padding(horizontal = 16.dp)) {
                    Rail(color)
                    Box(Modifier.weight(1f).padding(vertical = 6.dp)) { card(note) }
                }
            }
        }

        if (rest.isNotEmpty()) {
            item("rest-label") { SectionLabel("No schedule", rest.size, Heat.Neutral) }
            items(rest, key = { "note-${it.id}" }) { note ->
                Box(springItem().padding(horizontal = 16.dp, vertical = 6.dp)) { card(note) }
            }
        }

        if (done.isNotEmpty()) {
            item("done-label") {
                SectionLabel("Done", done.size, Heat.Neutral) {
                    TextButton(onClick = { onDelete(done) }) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear all")
                    }
                }
            }
            items(done, key = { "note-${it.id}" }) { note ->
                Box(springItem().padding(horizontal = 16.dp, vertical = 6.dp)) { card(note) }
            }
        }

        if (notes.isEmpty()) {
            item("empty") {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (folderName == null) "Nothing is nagging you." else "$folderName is empty.",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (folderName == null) "Create a note and decide how hard it sticks to your notifications."
                        else "Long-press a note and drag it onto this folder, or create one here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Items slide to their new place on a spring, e.g. when a note rises into the shade. */
private fun LazyItemScope.springItem(): Modifier = Modifier.animateItem(
    fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
    placementSpec = spring(
        dampingRatio = 0.7f,
        stiffness = Spring.StiffnessMediumLow,
        visibilityThreshold = IntOffset.VisibilityThreshold,
    ),
    fadeOutSpec = spring(stiffness = Spring.StiffnessMediumLow),
)

@Composable
private fun Header(today: LocalDate) {
    Column(Modifier.padding(top = 16.dp, bottom = 12.dp)) {
        Text(
            "PermaNote",
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Text(
            HEADER_DATE.format(today).replaceFirstChar { it.titlecase() },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    }
}


@Composable
private fun SectionLabel(text: String, count: Int, color: Color, action: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 6.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, color = color)
        Spacer(Modifier.width(6.dp))
        Text("$count", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) {
            Spacer(Modifier.weight(1f))
            action()
        }
    }
}

/** The boundary between the shade (above) and the future (below). */
@Composable
private fun NowLine(now: Long) {
    val hot = Heat.color(0.9f)
    val pulse = rememberPulse(true)
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = hot,
            modifier = Modifier.heatGlow(hot, pulse, 50.dp, spread = 8.dp),
        ) {
            Text(
                "NOW  ${formatClock(now)}",
                style = MaterialTheme.typography.labelLarge,
                color = Color.Black,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        Box(
            Modifier
                .weight(1f)
                .height(2.dp)
                .background(Brush.horizontalGradient(listOf(hot, hot.copy(alpha = 0f)))),
        )
    }
}

@Composable
private fun DayHeader(label: String) {
    Text(
        label,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp + RAIL_WIDTH, top = 14.dp, bottom = 2.dp),
    )
}

/** Vertical timeline rail with a glowing node in the note's heat colour. */
@Composable
private fun Rail(color: Color) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier
            .width(RAIL_WIDTH)
            .fillMaxHeight()
            .drawBehind {
                val x = size.width / 2 - 12.dp.toPx()
                drawLine(line, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                val center = Offset(x, 34.dp.toPx())
                drawCircle(color.copy(alpha = 0.18f), radius = 11.dp.toPx(), center = center)
                drawCircle(color.copy(alpha = 0.35f), radius = 7.dp.toPx(), center = center)
                drawCircle(color, radius = 4.5.dp.toPx(), center = center)
            },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteCard(
    note: Note,
    now: Long,
    folderName: String?,
    transition: NoteTransition?,
    onOpen: () -> Unit,
    onShow: () -> Unit,
    onClose: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val done = note.isDone
    // Paused and done notes fade their text, but their controls stay bright and usable.
    val contentAlpha = if (done || !note.enabled) 0.5f else 1f
    val heat = Heat.of(note, now)
    val color by animateColorAsState(Heat.color(heat), Motion.smooth(), label = "heat")
    val showing = note.enabled && note.status == NoteStatus.SHOWING
    val pulse = rememberPulse(showing && note.isPinned)
    val glow by animateFloatAsState((heat ?: 0f) * pulse, Motion.smooth(), label = "glow")
    val corner by animateDpAsState(if (showing) 30.dp else 22.dp, Motion.bouncy(), label = "corner")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, Motion.bouncy(), label = "press")
    val shape = RoundedCornerShape(corner)

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(listOf(color.copy(alpha = 0.25f + 0.6f * glow), color.copy(alpha = 0.06f))),
        ),
        modifier = modifier
            .fillMaxWidth()
            .sharedNote("note-${note.id}", transition)
            .noteDragSource(note.id, interaction, onOpen)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .heatGlow(color, glow, corner),
    ) {
        Row(
            Modifier
                .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.16f * glow), Color.Transparent)))
                .padding(start = 16.dp, end = 10.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).alpha(contentAlpha)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(timeLabel(note, now), style = MaterialTheme.typography.titleMedium, color = color)
                    relativeLabel(note, now)?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    note.title.ifBlank { "(untitled)" },
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (note.body.isNotBlank()) {
                    Text(
                        note.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Pill(note.dismissMode.label, color, note.dismissMode.icon)
                    folderName?.let { Pill(it, MaterialTheme.colorScheme.onSurfaceVariant, FolderIcon) }
                    note.tag?.takeIf { it.isNotBlank() }?.let { Pill("#$it", MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (note.triggerAt != null && note.reminderOffsetsMin.isNotEmpty()) {
                        Pill("${note.reminderOffsetsMin.size}", MaterialTheme.colorScheme.onSurfaceVariant, Icons.Default.Notifications)
                    }
                    if (note.repeat != RepeatRule.NONE) {
                        Pill(note.repeat.name.lowercase(), MaterialTheme.colorScheme.onSurfaceVariant, Icons.Default.Refresh)
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ShowCloseButton(showing = showing, heat = color, onShow = onShow, onClose = onClose)
                if (done) {
                    Spacer(Modifier.height(8.dp))
                    DeleteButton(onDelete)
                } else {
                    Switch(
                        checked = note.enabled,
                        onCheckedChange = onToggleEnabled,
                        colors = SwitchDefaults.colors(
                            // Off still has to read as "tap me", not as disabled.
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                            uncheckedBorderColor = MaterialTheme.colorScheme.onSurface,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                        modifier = Modifier.scale(0.75f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DeleteButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 12.dp else 22.dp, Motion.bouncy(), label = "delete-corner")
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(corner),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.Delete,
                contentDescription = "Delete",
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

private fun timeLabel(note: Note, now: Long): String = when {
    note.isDone -> "Done"
    !note.enabled -> "Paused"
    note.status == NoteStatus.SHOWING -> "Showing"
    note.status == NoteStatus.SCHEDULED -> formatClock(note.effectiveTrigger!!)
    note.triggerAt != null -> "Done"
    else -> "Anytime"
}

private fun relativeLabel(note: Note, now: Long): String? {
    note.completedAt?.let { if (note.isDone) return relativeTime(it, now) }
    val trigger = note.effectiveTrigger ?: return null
    return when {
        note.status == NoteStatus.SCHEDULED && note.snoozedUntil != null -> "snoozed · ${relativeTime(trigger, now)}"
        note.status == NoteStatus.SCHEDULED -> relativeTime(trigger, now)
        note.status == NoteStatus.IDLE -> formatTime(trigger)
        else -> null
    }
}
