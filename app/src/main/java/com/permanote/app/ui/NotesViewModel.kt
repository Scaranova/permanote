package com.permanote.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.permanote.app.PermaNoteApp
import com.permanote.app.data.Folder
import com.permanote.app.data.Note
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NotesViewModel(app: Application) : AndroidViewModel(app) {

    private val engine = (app as PermaNoteApp).engine

    val notes = engine.notes.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val folders = engine.folders.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val tags = engine.notes.observeTags()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(note: Note, showNow: Boolean = false) = viewModelScope.launch {
        val id = engine.save(note)
        if (showNow) engine.force(id)
    }
    fun delete(id: Long) = viewModelScope.launch { engine.delete(id) }
    fun deleteNotes(notes: List<Note>) = viewModelScope.launch { notes.forEach { engine.delete(it.id) } }
    fun restore(notes: List<Note>) = viewModelScope.launch { engine.restore(notes) }
    fun moveToFolder(noteId: Long, folderId: Long?) = viewModelScope.launch { engine.moveToFolder(noteId, folderId) }
    fun force(id: Long) = viewModelScope.launch { engine.force(id) }
    fun close(id: Long) = viewModelScope.launch { engine.close(id) }
    fun setEnabled(id: Long, enabled: Boolean) = viewModelScope.launch { engine.setEnabled(id, enabled) }
    fun addFolder(name: String) = viewModelScope.launch { engine.addFolder(name) }
    fun deleteFolder(folder: Folder) = viewModelScope.launch { engine.deleteFolder(folder) }
}
