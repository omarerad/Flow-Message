package com.flowmessage.ui.screens.notes

import androidx.lifecycle.ViewModel
import com.flowmessage.ui.components.ItemSelection
import androidx.lifecycle.viewModelScope
import com.flowmessage.data.model.Note
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.repository.NotesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class NoteEditorUiState(
    val requestedId: String? = null,
    val noteId: String? = null,
    val title: String = "",
    val content: String = "",
    val createdAt: Long = 0L,
    val isSaving: Boolean = false,
    val isLoaded: Boolean = false
)

@HiltViewModel
class NotesViewModel @Inject constructor(
    private val notesRepository: NotesRepository,
    private val hapticController: HapticController,
    val reminders: com.flowmessage.system.MessageReminderManager
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val notes: StateFlow<List<Note>> = notesRepository.observeNotes()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val filteredNotes: StateFlow<List<Note>> = combine(notes, _searchQuery) { list, query ->
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            list
        } else {
            list.filter {
                it.title.lowercase().contains(q) || it.content.lowercase().contains(q)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val _editorState = MutableStateFlow(NoteEditorUiState())
    val editorState: StateFlow<NoteEditorUiState> = _editorState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var autoSaveJob: Job? = null
    private var saveAutomatically = true
    private var batchDeleteJob: Job? = null
    internal val noteSelection = ItemSelection()
    internal val reminderSelection = ItemSelection()

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun deleteNote(id: String) {
        hapticController.heavyClick()
        viewModelScope.launch {
            notesRepository.deleteNote(id)
            hapticController.success()
            _toastMessage.value = "Note deleted"
        }
    }

    internal fun deleteSelectedItems(ids: List<String>, areReminders: Boolean) {
        if (batchDeleteJob?.isActive == true) return
        batchDeleteJob = viewModelScope.launch {
            val selection = if (areReminders) reminderSelection else noteSelection
            _toastMessage.value = selection.delete(ids) { id ->
                if (areReminders) reminders.delete(id) else notesRepository.deleteNote(id)
                true
            }
        }
    }

    fun loadNoteForEditor(noteId: String, manualDraft: Note? = null) {
        if (_editorState.value.requestedId == noteId && _editorState.value.isLoaded) return
        autoSaveJob?.cancel()
        saveAutomatically = manualDraft == null
        if (manualDraft != null) {
            _editorState.value = NoteEditorUiState(
                requestedId = noteId,
                title = manualDraft.title,
                content = manualDraft.content,
                createdAt = manualDraft.createdAt,
                isLoaded = true
            )
            return
        }
        if (noteId == "new") {
            _editorState.value = NoteEditorUiState(
                requestedId = noteId,
                noteId = null,
                title = "",
                content = "",
                createdAt = System.currentTimeMillis(),
                isSaving = false,
                isLoaded = true
            )
            return
        }

        viewModelScope.launch {
            val existing = notesRepository.getNoteById(noteId)
            _editorState.value = NoteEditorUiState(
                requestedId = noteId,
                noteId = existing?.id ?: noteId,
                title = existing?.title.orEmpty(),
                content = existing?.content.orEmpty(),
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                isSaving = false,
                isLoaded = true
            )
        }
    }

    fun onEditorTitleChange(newTitle: String) {
        _editorState.update { it.copy(title = newTitle, isSaving = saveAutomatically) }
        if (saveAutomatically) scheduleDebouncedSave()
    }

    fun onEditorContentChange(newContent: String) {
        _editorState.update { it.copy(content = newContent, isSaving = saveAutomatically) }
        if (saveAutomatically) scheduleDebouncedSave()
    }

    private fun scheduleDebouncedSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(250L)
            persistCurrentEditorState()
        }
    }

    suspend fun flushEditorSave(): Note? {
        autoSaveJob?.cancel()
        autoSaveJob = null
        return persistCurrentEditorState()
    }

    private suspend fun persistCurrentEditorState(): Note? {
        val state = _editorState.value
        val hasText = state.title.isNotBlank() || state.content.isNotBlank()
        if (state.noteId == null && !hasText) {
            _editorState.update { it.copy(isSaving = false) }
            return null
        }

        val now = System.currentTimeMillis()
        val resolvedId = state.noteId ?: "note-${now}-${UUID.randomUUID().toString().take(6)}"
        val createdAt = if (state.createdAt > 0L) state.createdAt else now
        val note = Note(
            id = resolvedId,
            title = state.title,
            content = state.content,
            createdAt = createdAt,
            updatedAt = now
        )
        val saved = notesRepository.upsertNote(note)
        _editorState.update {
            it.copy(
                noteId = saved.id,
                createdAt = saved.createdAt,
                isSaving = false
            )
        }
        return saved
    }

    fun deleteCurrentEditorNote(onDeleted: () -> Unit) {
        autoSaveJob?.cancel()
        autoSaveJob = null
        val idToDelete = _editorState.value.noteId
        viewModelScope.launch {
            if (idToDelete != null) {
                notesRepository.deleteNote(idToDelete)
                hapticController.success()
                _toastMessage.value = "Note deleted"
            }
            onDeleted()
        }
    }

    fun triggerClickHaptic() {
        hapticController.click()
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun clearToast() {
        _toastMessage.value = null
    }
}
