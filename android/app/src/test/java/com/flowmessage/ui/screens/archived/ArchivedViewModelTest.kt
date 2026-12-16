package com.flowmessage.ui.screens.archived

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.ImportedFont
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsEventBus
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.system.SystemNavigator
import com.flowmessage.ui.screens.home.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class ArchivedViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleConversations(): List<Conversation> = listOf(
        Conversation(
            id = "t1",
            title = "Alice",
            phoneNumber = "+15550001",
            lastMessage = "Hey there",
            lastMessageTimestamp = 3000L,
            unreadCount = 1,
            isArchived = false
        ),
        Conversation(
            id = "t2",
            title = "Bob",
            phoneNumber = "+15550002",
            lastMessage = "Archived msg",
            lastMessageTimestamp = 2000L,
            unreadCount = 0,
            isArchived = true
        ),
        Conversation(
            id = "t3",
            title = "Carol",
            phoneNumber = "+15550003",
            lastMessage = "See you tomorrow",
            lastMessageTimestamp = 1000L,
            unreadCount = 2,
            isArchived = false
        )
    )

    @Test
    fun `archive and unarchive single and batch conversations update inbox and archived lists`() = runTest {
        val smsRepoState = FakeSmsRepoState(sampleConversations())
        val smsRepo = smsRepoState.asProxy()
        val settingsRepo = FakeSettingsRepository()
        val haptics = NoOpHapticController()
        val eventBus = SmsEventBus()
        val navigator = noOpSystemNavigator()

        val homeVm = HomeViewModel(smsRepo, settingsRepo, eventBus, haptics, navigator, SavedStateHandle())
        val archivedVm = ArchivedViewModel(smsRepo, settingsRepo, haptics)

        val job1 = launch { homeVm.uiState.collect() }
        val job2 = launch { archivedVm.uiState.collect() }

        awaitIds(homeVm.uiState, listOf("t1", "t3")) { it.conversations.map { c -> c.id } }
        awaitIds(archivedVm.uiState, listOf("t2")) { it.conversations.map { c -> c.id } }

        homeVm.archiveConversation(homeVm.uiState.value.conversations.first { it.id == "t1" })
        advanceUntilIdle()
        awaitIds(homeVm.uiState, listOf("t3")) { it.conversations.map { c -> c.id } }
        awaitIds(archivedVm.uiState, listOf("t1", "t2")) { it.conversations.map { c -> c.id } }

        archivedVm.unarchiveConversation(archivedVm.uiState.value.conversations.first { it.id == "t2" })
        advanceUntilIdle()
        awaitIds(homeVm.uiState, listOf("t2", "t3")) { it.conversations.map { c -> c.id } }
        awaitIds(archivedVm.uiState, listOf("t1")) { it.conversations.map { c -> c.id } }

        homeVm.startSelection("t2")
        homeVm.toggleSelect("t3")
        homeVm.archiveSelected()
        advanceUntilIdle()
        awaitIds(homeVm.uiState, emptyList()) { it.conversations.map { c -> c.id } }
        awaitIds(archivedVm.uiState, listOf("t1", "t2", "t3")) { it.conversations.map { c -> c.id } }

        archivedVm.startSelection("t1")
        archivedVm.toggleSelect("t3")
        archivedVm.unarchiveSelected()
        advanceUntilIdle()
        awaitIds(homeVm.uiState, listOf("t1", "t3")) { it.conversations.map { c -> c.id } }
        awaitIds(archivedVm.uiState, listOf("t2")) { it.conversations.map { c -> c.id } }

        job1.cancel()
        job2.cancel()
    }

    @Test
    fun `search filters archived conversations and incoming message restores archived thread`() = runTest {
        val smsRepoState = FakeSmsRepoState(sampleConversations())
        val smsRepo = smsRepoState.asProxy()
        val settingsRepo = FakeSettingsRepository()
        val haptics = NoOpHapticController()
        val eventBus = SmsEventBus()
        val navigator = noOpSystemNavigator()

        val homeVm = HomeViewModel(smsRepo, settingsRepo, eventBus, haptics, navigator, SavedStateHandle())
        val archivedVm = ArchivedViewModel(smsRepo, settingsRepo, haptics)

        val job1 = launch { homeVm.uiState.collect() }
        val job2 = launch { archivedVm.uiState.collect() }
        awaitIds(archivedVm.uiState, listOf("t2")) { it.conversations.map { c -> c.id } }

        archivedVm.setSearchQuery("Bob")
        awaitIds(archivedVm.uiState, listOf("t2")) { it.conversations.map { c -> c.id } }

        archivedVm.setSearchQuery("Zebra")
        awaitIds(archivedVm.uiState, emptyList()) { it.conversations.map { c -> c.id } }
        archivedVm.setSearchQuery("")
        awaitIds(archivedVm.uiState, listOf("t2")) { it.conversations.map { c -> c.id } }

        smsRepoState.simulateIncomingSms(threadId = "t2", body = "New incoming SMS", timestamp = 9000L)
        awaitIds(homeVm.uiState, listOf("t2", "t1", "t3")) { it.conversations.map { c -> c.id } }
        awaitIds(archivedVm.uiState, emptyList()) { it.conversations.map { c -> c.id } }
        assertFalse(homeVm.uiState.value.conversations.first { it.id == "t2" }.isArchived)

        job1.cancel()
        job2.cancel()
    }

    private suspend fun <T> awaitIds(
        flow: StateFlow<T>,
        expected: List<String>,
        selector: (T) -> List<String>
    ) {
        withContext(Dispatchers.Default) {
            withTimeout(2_000) {
                flow.first { selector(it) == expected }
            }
        }
    }

    private class FakeSmsRepoState(initial: List<Conversation>) {
        val flow = MutableStateFlow(initial)

        fun simulateIncomingSms(threadId: String, body: String, timestamp: Long) {
            flow.value = flow.value.map { conv ->
                if (conv.id == threadId) {
                    conv.copy(
                        isArchived = false,
                        lastMessage = body,
                        lastMessageTimestamp = timestamp,
                        unreadCount = conv.unreadCount + 1
                    )
                } else {
                    conv
                }
            }
        }

        fun asProxy(): SmsRepository {
            return Proxy.newProxyInstance(
                SmsRepository::class.java.classLoader,
                arrayOf(SmsRepository::class.java)
            ) { _, method, args ->
                when (method.name) {
                    "observeConversations" -> flow
                    "loadConversations" -> flow.value
                    "getCachedConversations" -> flow.value
                    "setArchived" -> {
                        val threadId = args[0] as String
                        val archived = args[1] as Boolean
                        flow.value = flow.value.map {
                            if (it.id == threadId) it.copy(isArchived = archived) else it
                        }
                        Unit
                    }
                    "setArchivedBatch" -> {
                        @Suppress("UNCHECKED_CAST")
                        val idSet = (args[0] as List<String>).toSet()
                        val archived = args[1] as Boolean
                        flow.value = flow.value.map {
                            if (it.id in idSet) it.copy(isArchived = archived) else it
                        }
                        Unit
                    }
                    "isDefaultSmsApp", "isDefaultSmsAppSync", "refreshDefaultSmsStatus",
                    "markConversationRead", "markConversationUnread",
                    "deleteConversation", "deleteConversations" -> true
                    else -> null
                }
            } as SmsRepository
        }
    }

    private fun noOpSystemNavigator(): SystemNavigator {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val field = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = field.get(null)
        val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)
        return allocate.invoke(unsafe, SystemNavigator::class.java) as SystemNavigator
    }

    private class FakeSettingsRepository : SettingsRepository {
        private val state = MutableStateFlow(AppSettings())
        override val settings: Flow<AppSettings> = state
        override suspend fun getSettings(): AppSettings = state.value
        override suspend fun updateSettings(transform: (AppSettings) -> AppSettings): AppSettings {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
        override suspend fun saveSettings(settings: AppSettings) {
            state.value = settings
        }
        override suspend fun resetSettings(): AppSettings {
            state.value = AppSettings()
            return state.value
        }
        override suspend fun importCustomFont(sourceUri: Uri, rawFileName: String): Result<ImportedFont> =
            Result.failure(UnsupportedOperationException())
    }

    private class NoOpHapticController : HapticController {
        override fun setEnabled(enabled: Boolean) {}
        override fun tick() {}
        override fun click() {}
        override fun heavyClick() {}
        override fun success() {}
        override fun error() {}
    }
}
