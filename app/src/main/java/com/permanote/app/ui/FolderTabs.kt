package com.permanote.app.ui

import android.content.ClipData
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.permanote.app.data.Folder
import com.permanote.app.data.Note
import com.permanote.app.data.isDone
import com.permanote.app.ui.theme.Motion

val FolderIcon: ImageVector by lazy {
    ImageVector.Builder("Folder", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M10,4H4c-1.1,0 -1.99,0.9 -1.99,2L2,18c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V8c0,-1.1 -0.9,-2 -2,-2h-8l-2,-2z",
            ),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

/** ClipData label that marks a drag as "a PermaNote note", carrying the note id as text. */
private const val NOTE_DRAG_LABEL = "permanote/note"

/**
 * Tap opens the note; long-press lifts it into a system drag (with a shadow) that folder tabs accept.
 * Taps are handled here too, so the two gestures never fight over the same touch.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.noteDragSource(noteId: Long, interaction: MutableInteractionSource, onTap: () -> Unit): Modifier =
    dragAndDropSource {
        detectTapGestures(
            onPress = { offset ->
                val press = PressInteraction.Press(offset)
                interaction.emit(press)
                val released = tryAwaitRelease()
                interaction.emit(if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press))
            },
            onTap = { onTap() },
            onLongPress = {
                startTransfer(DragAndDropTransferData(ClipData.newPlainText(NOTE_DRAG_LABEL, noteId.toString())))
            },
        )
    }

private fun DragAndDropEvent.isNoteDrag(): Boolean =
    toAndroidDragEvent().clipDescription?.label == NOTE_DRAG_LABEL

private fun DragAndDropEvent.noteId(): Long? =
    toAndroidDragEvent().clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.toLongOrNull()

/**
 * Big folder tabs: tap to switch (the pager follows), long-press a folder to delete it, and drop a
 * dragged note on a tab to move it there ("All" takes it out of its folder).
 */
@Composable
fun FolderTabs(
    folders: List<Folder>,
    notes: List<Note>,
    selectedPage: Int,
    state: LazyListState,
    onSelect: (page: Int) -> Unit,
    onAddFolder: () -> Unit,
    onLongPressFolder: (Folder) -> Unit,
    onDropNote: (noteId: Long, folderId: Long?) -> Unit,
) {
    val tabs = listOf<Folder?>(null) + folders
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(tabs, key = { _, folder -> folder?.id ?: "all" }) { page, folder ->
            FolderTab(
                name = folder?.name ?: "All",
                count = notes.count { !it.isDone && (folder == null || it.folderId == folder.id) },
                selected = page == selectedPage,
                onClick = { onSelect(page) },
                onLongClick = folder?.let { { onLongPressFolder(it) } },
                onDrop = { noteId -> onDropNote(noteId, folder?.id) },
            )
        }
        item("add") {
            Surface(
                onClick = onAddFolder,
                shape = RoundedCornerShape(20.dp),
                color = Color.Transparent,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.heightIn(min = 72.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 18.dp, vertical = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Folder", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderTab(
    name: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onDrop: (noteId: Long) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) } // a note drag is in progress somewhere
    var hovering by remember { mutableStateOf(false) } // ...and it's over this tab
    val currentOnDrop by rememberUpdatedState(onDrop)
    val target = remember {
        object : DragAndDropTarget {
            override fun onStarted(event: DragAndDropEvent) {
                dragging = true
            }

            override fun onEntered(event: DragAndDropEvent) {
                hovering = true
            }

            override fun onExited(event: DragAndDropEvent) {
                hovering = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                dragging = false
                hovering = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                val id = event.noteId() ?: return false
                currentOnDrop(id)
                return true
            }
        }
    }

    val colors = MaterialTheme.colorScheme
    val scale by animateFloatAsState(
        when {
            hovering -> 1.12f
            dragging -> 1.04f
            else -> 1f
        },
        Motion.bouncy(),
        label = "tab-scale",
    )
    val container by animateColorAsState(
        when {
            hovering -> colors.primary
            selected -> colors.primaryContainer
            else -> colors.surfaceContainerHigh
        },
        Motion.smooth(),
        label = "tab-color",
    )
    val content = when {
        hovering -> colors.onPrimary
        selected -> colors.onPrimaryContainer
        else -> colors.onSurface
    }
    val corner by animateDpAsState(if (selected || hovering) 26.dp else 18.dp, Motion.bouncy(), label = "tab-corner")
    val shape = RoundedCornerShape(corner)

    Surface(
        shape = shape,
        color = container,
        contentColor = content,
        border = when {
            hovering -> null
            dragging -> BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.7f))
            selected -> BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.5f))
            else -> null
        },
        modifier = Modifier
            .scale(scale)
            .heatGlow(colors.primary, if (hovering) 1f else 0f, corner)
            .heightIn(min = 72.dp)
            .widthIn(min = 104.dp)
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .dragAndDropTarget(shouldStartDragAndDrop = { it.isNoteDrag() }, target = target),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(FolderIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.size(4.dp))
            Text(
                if (count == 1) "1 note" else "$count notes",
                style = MaterialTheme.typography.labelMedium,
                color = content.copy(alpha = 0.7f),
            )
        }
    }
}
