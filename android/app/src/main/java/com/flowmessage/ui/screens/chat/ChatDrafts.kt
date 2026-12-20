package com.flowmessage.ui.screens.chat

import android.util.LruCache
import androidx.compose.ui.text.input.TextFieldValue
import com.flowmessage.data.model.PendingAttachment
import dagger.hilt.android.scopes.ActivityRetainedScoped
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow

internal class ChatDraft(editorValue: TextFieldValue) {
    val editor = MutableStateFlow(editorValue)
    val attachments = MutableStateFlow<List<PendingAttachment>>(emptyList())
    val subject = MutableStateFlow("")
    val subjectExpanded = MutableStateFlow<Boolean?>(null)
}

@ActivityRetainedScoped
class ChatDrafts @Inject constructor() {
    private val recent = LruCache<String, ChatDraft>(32)

    internal fun activeThreads() = recent.snapshot().filterValues {
        it.editor.value.text.isNotBlank() || it.attachments.value.isNotEmpty() || it.subject.value.isNotBlank()
    }.keys

    internal fun forThread(threadId: String, restoredEditor: TextFieldValue): ChatDraft =
        recent.get(threadId) ?: ChatDraft(restoredEditor).also { recent.put(threadId, it) }
}
