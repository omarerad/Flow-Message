package com.flowmessage.ui.screens.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.TrashedItem
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.ui.components.ItemSelection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TrashUiState(
    val items: List<TrashedItem> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val settings: AppSettings = AppSettings()
) {
    val isSelectionMode: Boolean get() = selectedIds.isNotEmpty()
}

@HiltViewModel
class TrashViewModel @Inject constructor(
    private val smsRepository: SmsRepository,
    settingsRepository: SettingsRepository
) : ViewModel() {

    private val selection = ItemSelection()
    private var trashAction: Job? = null
    private val itemsWhileDeleting = MutableStateFlow<List<TrashedItem>?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val visibleItems = itemsWhileDeleting.flatMapLatest { snapshot ->
        snapshot?.let { flowOf(it) } ?: smsRepository.observeTrashedItems()
    }

    val uiState: StateFlow<TrashUiState> = combine(
        visibleItems,
        selection.ids,
        settingsRepository.settings
    ) { items, selected, settings ->
        TrashUiState(
            items = items,
            selectedIds = if (selected.isEmpty()) emptySet()
            else items.mapNotNullTo(HashSet()) { it.id.takeIf(selected::contains) },
            settings = settings
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TrashUiState(settings = settingsRepository.getInitialSettings())
    )

    fun toggleSelection(id: String) {
        selection.toggle(id)
    }

    fun selectAll() {
        selection.selectAll(uiState.value.items.map { it.id })
    }

    fun clearSelection() {
        selection.clear()
    }

    fun restore(ids: List<String>, onResult: (Int) -> Unit) {
        runTrashAction(onResult) { smsRepository.restoreTrashedItems(ids) }
    }

    fun deletePermanently(ids: List<String>, onResult: (Int) -> Unit) {
        runTrashAction(onResult, hiding = ids.toSet()) { smsRepository.permanentlyDeleteTrashedItems(ids) }
    }

    fun emptyTrash(onResult: (Int) -> Unit) {
        val ids = uiState.value.items.mapTo(HashSet()) { it.id }
        runTrashAction(onResult, hiding = ids) { smsRepository.emptyTrash() }
    }

    private fun runTrashAction(
        onResult: (Int) -> Unit,
        hiding: Set<String> = emptySet(),
        action: suspend () -> Int
    ) {
        if (trashAction?.isActive == true) return
        if (hiding.isNotEmpty()) {
            itemsWhileDeleting.value = uiState.value.items.filterNot { it.id in hiding }
            clearSelection()
        }
        trashAction = viewModelScope.launch {
            val count = try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                0
            } finally {
                itemsWhileDeleting.value = null
            }
            if (hiding.isEmpty() && count > 0) clearSelection()
            onResult(count)
        }
    }
}
