package com.flowmessage.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.os.PersistableBundle
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.Person
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.flowmessage.MainActivity
import com.flowmessage.R
import com.flowmessage.data.local.ProfilePhotos
import com.flowmessage.data.model.BlockedEntry
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.ExceptionEntry
import com.flowmessage.data.model.ShortcutSelection
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.ShortcutMessageActivity
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.ui.components.getAvatarColor
import com.flowmessage.ui.components.getContactInitials
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class AppShortcutManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sms: SmsRepository,
    private val settings: SettingsRepository,
    private val privacy: PrivacyController
) {
    private val refresh = MutableStateFlow(0L)

    fun refreshLauncher() {
        refresh.update { it + 1 }
    }

    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            val preferences = settings.settings.map {
                ShortcutPreferences(it.recentConversationShortcuts, it.shortcutSelection, it.shortcutContactPhotos,
                    it.blockedEntries, it.exceptionEntries)
            }.distinctUntilChanged()
            combine(
                sms.observeConversations(), preferences, privacy.state, sms.observeConversationChanges(), refresh
            ) { conversations, prefs, protection, _, _ -> Triple(conversations, prefs, protection) }
                .collectLatest { (conversations, prefs, protection) ->
                    try {
                        if (protection.ready) synchronize(conversations, prefs, protection)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        Log.w("AppShortcutManager", "Shortcut refresh failed", failure)
                    }
                }
        }
    }

    suspend fun canOpen(threadId: String): Boolean = withContext(Dispatchers.IO) {
        if (threadId.toLongOrNull()?.let { it > 0 } != true || !sms.isDefaultSmsAppSync()) return@withContext false
        try {
            val protection = privacy.state.first { it.ready }
            val prefs = settings.getSettings()
            val conversation = sms.loadConversations().firstOrNull { it.id == threadId } ?: return@withContext false
            isLauncherShortcutEligible(
                conversation, protection, prefs.blockedEntries, prefs.exceptionEntries, BlockAddress.region(context)
            ) &&
                threadId in sms.getShortcutMessageActivity(setOf(threadId), recentSince = null)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun synchronize(
        conversations: List<Conversation>,
        prefs: ShortcutPreferences,
        protection: PrivacyState
    ) {
        val flags = ShortcutManagerCompat.FLAG_MATCH_DYNAMIC or ShortcutManagerCompat.FLAG_MATCH_PINNED or
            ShortcutManagerCompat.FLAG_MATCH_CACHED
        val existing = ShortcutManagerCompat.getShortcuts(context, flags)
            .filter { threadFromShortcutId(it.id) != null }.associateBy { it.id }
        val eligible = if (sms.isDefaultSmsAppSync()) {
            val region = BlockAddress.region(context)
            conversations.filter { isLauncherShortcutEligible(it, protection, prefs.blocked, prefs.exceptions, region) }
                .associateBy { it.id }
        } else emptyMap()
        disableInaccessible(existing.values.filter { threadFromShortcutId(it.id) !in eligible })
        if (!prefs.enabled) {
            val dynamic = existing.values.filter { it.isDynamic && threadFromShortcutId(it.id) in eligible }.map { it.id }
            if (dynamic.isNotEmpty()) ShortcutManagerCompat.removeDynamicShortcuts(context, dynamic)
        }
        val pinned = existing.values.filter { it.isPinned }.mapNotNull { threadFromShortcutId(it.id) }.toSet()
        val requested = if (prefs.enabled) eligible.keys else eligible.keys.intersect(pinned)
        if (requested.isEmpty()) return

        // Privacy removals happen above, before coalescing provider and contact changes.
        delay(300)
        val launcher = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), 0
        ).firstOrNull()?.activityInfo?.let { ComponentName(it.packageName, it.name) } ?: return
        val limit = (ShortcutManagerCompat.getMaxShortcutCountPerActivity(context) - 1).coerceIn(0, 3)
        val cutoff = if (prefs.selection == ShortcutSelection.FREQUENT) {
            System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30)
        } else null
        val activity = sms.getShortcutMessageActivity(requested, cutoff)
        disableInaccessible(existing.values.filter {
            val thread = threadFromShortcutId(it.id)
            thread in requested && thread !in activity
        })
        val ranked = if (prefs.enabled) rankShortcutThreads(activity, prefs.selection).take(limit) else emptyList()
        val desired = ranked.mapIndexed { rank, id -> buildShortcut(eligible.getValue(id), launcher, prefs.photos, rank) }
        val desiredIds = desired.mapTo(HashSet()) { it.id }
        val obsolete = existing.values.filter { it.isDynamic && it.id !in desiredIds }.map { it.id }
        if (obsolete.isNotEmpty()) ShortcutManagerCompat.removeDynamicShortcuts(context, obsolete)

        val pinnedUpdates = (pinned - ranked.toSet()).filter { it in activity }.map {
            buildShortcut(eligible.getValue(it), launcher, prefs.photos, 0)
        }
        // Contact image loading suspends. Don't publish an earlier privacy snapshot after a lock change.
        if (privacy.state.value.epoch != protection.epoch || privacy.state.value.unavailable) return
        val changed = pinnedUpdates.filter { !sameShortcut(existing[it.id], it) }
        val toEnable = (desired + pinnedUpdates).map { it.id }.filter { existing[it]?.isEnabled == false }
        if (toEnable.isNotEmpty()) ShortcutManagerCompat.enableShortcuts(context,
            (desired + pinnedUpdates).filter { it.id in toEnable })
        val updateFailed = changed.isNotEmpty() && !ShortcutManagerCompat.updateShortcuts(context, changed)
        val publicationFailed = desired.any { !sameShortcut(existing[it.id], it) || existing[it.id]?.isDynamic != true } &&
            !ShortcutManagerCompat.addDynamicShortcuts(context, desired)
        if (updateFailed || publicationFailed) retryLater()
    }

    private suspend fun retryLater() {
        delay(TimeUnit.MINUTES.toMillis(1))
        refreshLauncher()
    }

    private fun disableInaccessible(shortcuts: List<ShortcutInfoCompat>) {
        val active = shortcuts.filter { it.isEnabled }
        if (active.isEmpty()) return
        val label = context.notificationResources().getString(R.string.shortcut_conversation_unavailable)
        val ids = active.map { it.id }
        val pinned = active.filter { it.isPinned }.map { old ->
            ShortcutInfoCompat.Builder(context, old.id)
                .setShortLabel(label)
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_notification))
                .setIntent(Intent(context, MainActivity::class.java).setAction(OPEN_CONVERSATION_SHORTCUT_ACTION))
                .setExtras(PersistableBundle())
                .build()
        }
        if (pinned.isNotEmpty()) runCatching { ShortcutManagerCompat.updateShortcuts(context, pinned) }
        ShortcutManagerCompat.disableShortcuts(context, ids, label)
        // Retire SystemUI's cached contact identity along with the launcher entry.
        ShortcutManagerCompat.removeLongLivedShortcuts(context, ids)
    }

    private suspend fun buildShortcut(
        conversation: Conversation,
        launcher: ComponentName,
        usePhotos: Boolean,
        rank: Int
    ): ShortcutInfoCompat {
        val label = conversation.launcherLabel()
        val photoUri = conversation.photoUri?.let(Uri::parse)?.takeIf { it.scheme == "content" && usePhotos }
        val photo = if (photoUri == null) null else try {
            ProfilePhotos.decode(context, photoUri, useCache = false)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        val bitmap = shortcutIcon(conversation, label, photo)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val icon = IconCompat.createWithAdaptiveBitmap(bitmap)
        val open = Intent(context, MainActivity::class.java).setAction(OPEN_CONVERSATION_SHORTCUT_ACTION)
            .setData(Uri.Builder().scheme("flowmessage").authority("shortcut").appendPath(conversation.id).build())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (!conversation.isGroup) open.putExtra("shareRecipient", conversation.phoneNumber)
        return ShortcutInfoCompat.Builder(context, "chat_${conversation.id}")
            .setActivity(launcher).setIntent(open).setShortLabel(label).setRank(rank).setIcon(icon)
            .setPerson(Person.Builder().setName(label).setKey(conversation.phoneNumber ?: conversation.id).setIcon(icon).build())
            .setLongLived(true)
            .apply { if (!conversation.isGroup && !conversation.phoneNumber.isNullOrBlank()) {
                setCategories(setOf("com.axeon.flowmessage.SHARE_TEXT"))
            } }
            .setExtras(PersistableBundle().apply { putInt("icon_pixels", pixels.contentHashCode()) })
            .build()
    }

    private fun sameShortcut(old: ShortcutInfoCompat?, expected: ShortcutInfoCompat): Boolean =
        old != null && old.isEnabled && old.activity == expected.activity && old.rank == expected.rank &&
            old.shortLabel.toString() == expected.shortLabel.toString() && old.intent.filterEquals(expected.intent) &&
            old.intent.getStringExtra("shareRecipient") == expected.intent.getStringExtra("shareRecipient") &&
            old.extras?.getInt("icon_pixels") == expected.extras?.getInt("icon_pixels")

    private fun shortcutIcon(conversation: Conversation, label: String, photo: Bitmap?): Bitmap {
        val size = 128
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (photo != null) {
            val side = minOf(photo.width, photo.height)
            val x = (photo.width - side) / 2
            val y = (photo.height - side) / 2
            canvas.drawBitmap(photo, Rect(x, y, x + side, y + side), Rect(0, 0, size, size), paint)
        } else {
            canvas.drawColor(getAvatarColor(conversation.id).toArgb())
            val initials = getContactInitials(label) ?: label.filter(Char::isDigit).takeLast(2).ifBlank { "?" }
            paint.color = Color.BLACK
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            paint.textSize = 36f
            canvas.drawText(initials, size / 2f, (size - paint.ascent() - paint.descent()) / 2f, paint)
        }
        return bitmap
    }
}

private data class ShortcutPreferences(
    val enabled: Boolean,
    val selection: ShortcutSelection,
    val photos: Boolean,
    val blocked: List<BlockedEntry>,
    val exceptions: List<ExceptionEntry>
)

internal fun rankShortcutThreads(
    activity: Map<String, ShortcutMessageActivity>,
    selection: ShortcutSelection
): List<String> = activity.entries.sortedWith(
    compareByDescending<Map.Entry<String, ShortcutMessageActivity>> {
        if (selection == ShortcutSelection.FREQUENT) it.value.recentCount else 0
    }.thenByDescending { it.value.latest }.thenBy { it.key }
).map { it.key }

private fun threadFromShortcutId(id: String): String? =
    id.takeIf { it.startsWith("chat_") }?.removePrefix("chat_")?.takeIf { it.toLongOrNull()?.let { n -> n > 0 } == true }

private fun Conversation.launcherLabel(): String = title.takeIf {
    it.isNotBlank() && (hasSavedContact || !it.equals("Unknown", ignoreCase = true))
} ?: phoneNumber.orEmpty().takeUnless { it.equals("Unknown", ignoreCase = true) }.orEmpty()

internal fun isLauncherShortcutEligible(
    conversation: Conversation,
    privacy: PrivacyState,
    blocked: List<BlockedEntry>,
    exceptions: List<ExceptionEntry>,
    region: String? = null
): Boolean =
    privacy.ready && !privacy.unavailable && conversation.id.toLongOrNull()?.let { it > 0 } == true &&
        !conversation.isArchived && !conversation.isBlocked &&
        !privacy.notificationTargetsLockedChat(conversation.id, conversation.phoneNumber) &&
        conversation.launcherLabel().isNotBlank() &&
        (conversation.participantAddresses + listOfNotNull(conversation.phoneNumber)).none { address ->
            BlocklistEvaluator.evaluateSmsBlockStatus(address, blocked, exceptions, region).isBlocked
        }
