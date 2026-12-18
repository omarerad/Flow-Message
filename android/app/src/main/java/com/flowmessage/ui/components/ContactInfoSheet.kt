package com.flowmessage.ui.components

import android.content.*
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.Alignment
import com.flowmessage.ui.theme.GlassTier
import com.flowmessage.ui.theme.LocalGlassTier
import com.flowmessage.ui.theme.LocalLiquidGlassStyle
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.flowmessage.R
import com.flowmessage.data.model.*
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.util.RecipientUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.NumberFormat
import java.util.Date
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext

internal data class ThreadSummary(val sent: Int, val received: Int, val first: Long?, val last: Long?)

@HiltViewModel
internal class ContactInfoViewModel @Inject constructor(private val repository: SmsRepository) : ViewModel() {
    fun summaries(id: String) = repository.observeConversationChanges()
        .conflate().map {
            val messages = repository.getMessagesForThread(id, forceRefresh = true)
                .filterNot { it.isScheduled || it.status == MessageStatus.SCHEDULED }
            val sent = messages.count { it.sender == MessageSender.ME }
            val times = messages.asSequence().map { it.dateTimestamp }.filter { it > 0 }
            ThreadSummary(sent, messages.size - sent, times.minOrNull(), times.maxOrNull())
        }.flowOn(Dispatchers.IO)
}

private data class SavedContact(val uri: Uri, val card: Uri, val name: String?, val photo: String?)

private fun Context.findSavedContact(number: String): SavedContact? {
    val lookup = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
    return try {
            contentResolver.query(lookup, arrayOf(ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.LOOKUP_KEY,
                ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_URI), null, null, null)
                ?.use { cursor ->
                    if (!cursor.moveToFirst()) return null
                    val key = cursor.getString(1) ?: return null
                    SavedContact(
                        ContactsContract.Contacts.getLookupUri(cursor.getLong(0), key),
                        Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, Uri.encode(key)),
                        cursor.getString(2), cursor.getString(3)
                    )
                }
    } catch (_: RuntimeException) { null }
}

private fun Context.whatsAppPhone(number: String): String? {
    val phone = getSystemService(TelephonyManager::class.java)
    val region = phone?.networkCountryIso.orEmpty().ifBlank { phone?.simCountryIso.orEmpty() }
        .ifBlank { resources.configuration.locales[0].country }
    return PhoneNumberUtils.formatNumberToE164(number, region.uppercase())?.removePrefix("+")
}

@Composable
internal fun ContactInfoSheet(
    conversation: Conversation,
    onShowToast: (String, ToastType) -> Unit,
    onHidden: () -> Unit,
    onMessage: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val theme = LocalFlowTheme.current
    val feedback = LocalInteractionFeedback.current
    val vm: ContactInfoViewModel = hiltViewModel()
    val id = conversation.id
    val recipient = remember(conversation) { RecipientUtils.resolveRecipientDetails(conversation) }
    val number = recipient.rawAddress
    val dialable = recipient.dialableNumber
    var visible by remember(id) { mutableStateOf(true) }
    var revision by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(id) {
        revision++
        onPauseOrDispose {}
    }
    var saved by remember(number) { mutableStateOf<SavedContact?>(null) }
    var loaded by remember(number) { mutableStateOf(false) }
    var whatsApp by remember(number) { mutableStateOf<String?>(null) }
    var contactVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(context, number) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { contactVersion++ }
        }
        val resolver = context.contentResolver
        val registered = try {
            resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
            true
        } catch (_: SecurityException) { false }
        onDispose { if (registered) resolver.unregisterContentObserver(observer) }
    }
    LaunchedEffect(number, revision, contactVersion, conversation.photoUri) {
        if (dialable != null) {
            saved = withContext(Dispatchers.IO) { context.findSavedContact(number) }
            whatsApp = withContext(Dispatchers.IO) { context.whatsAppPhone(number) }
        }
        loaded = true
    }
    val summary by remember(id, revision) { vm.summaries(id) }.collectAsState(initial = null)
    val contact = saved
    val name = contact?.name ?: conversation.title.takeIf { !loaded || dialable == null }
    val showName = !name.isNullOrBlank() && name != number &&
        (name.any(Char::isLetter) || !PhoneNumberUtils.compare(name, number))
    val dismiss = {
        feedback?.feedback(HapticAction.MODAL_CLOSE)
        visible = false
    }
    LaunchedEffect(id) { feedback?.feedback(HapticAction.MODAL_OPEN) }
    BackHandler(visible, dismiss)
    val resources = LocalResources.current
    fun unavailable() = onShowToast(resources.getString(R.string.about_link_unavailable), ToastType.ERROR)
    fun launch(intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) { false }
      catch (_: SecurityException) { false }
    fun open(intent: Intent) { if (!launch(intent)) unavailable() }

    var drag by remember { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { 64.dp.toPx() }
    val scroll = rememberScrollState()
    fun endDrag(velocity: Float) {
        if (drag > threshold || (drag > 0 && velocity > threshold * 10)) dismiss() else drag = 0f
    }
    val nestedDrag = remember(threshold) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (drag == 0f || available.y >= 0) return Offset.Zero
                val change = available.y.coerceAtLeast(-drag)
                drag += change
                return Offset(0f, change)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0) return Offset.Zero
                drag += available.y
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drag == 0f) return Velocity.Zero
                endDrag(available.y)
                return Velocity(0f, available.y)
            }
        }
    }
    val sheet = Modifier
        .layout { measurable, constraints ->
            // Limit the whole sheet, including its fixed handle and navigation inset.
            val limit = (constraints.maxHeight * .8f).toInt().coerceAtLeast(constraints.minHeight)
            val child = measurable.measure(constraints.copy(maxHeight = limit))
            layout(child.width, child.height) { child.placeRelative(0, 0) }
        }
        .nestedScroll(nestedDrag)
        .graphicsLayer { translationY = drag }
        .draggable(rememberDraggableState { drag = (drag + it).coerceAtLeast(0f) },
            Orientation.Vertical, onDragStopped = { endDrag(it) })
    ScheduleModal(visible, dismiss, onHidden, sheet, bottomPadding = 16.dp) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(scroll)
                .padding(horizontal = 20.dp).padding(top = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ContactAvatar(name = name ?: number, address = number,
                photoUri = if (loaded && dialable != null) contact?.photo else conversation.photoUri,
                avatarBg = conversation.avatarBg, size = 80.dp)
            Spacer(Modifier.height(12.dp))
            if (showName) Text(name.orEmpty(), color = theme.textPrimary, fontSize = scaledSp(22f),
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Box(
                modifier = Modifier
                    .clickable(onClickLabel = stringResource(R.string.copy)) {
                        context.getSystemService(android.content.ClipboardManager::class.java)!!
                            .setPrimaryClip(ClipData.newPlainText(null, number))
                        feedback?.feedback(HapticAction.MESSAGE_COPIED)
                        onShowToast(resources.getString(R.string.notification_copied), ToastType.COPY)
                    }
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    number, textAlign = TextAlign.Center,
                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                    color = if (showName) theme.textSecondary else theme.textPrimary,
                    fontSize = scaledSp(if (showName) 15f else 22f),
                    fontWeight = if (showName) FontWeight.Normal else FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth()) {
                Action(Icons.Outlined.ChatBubbleOutline, R.string.info_message) {
                    dismiss()
                    onMessage?.invoke()
                }
                Action(Icons.Outlined.Call, R.string.info_call, dialable != null) {
                    dialable?.let { open(RecipientUtils.buildDialIntent(it)) }
                }
                Action(Icons.Outlined.Chat, R.string.info_whatsapp, whatsApp != null, R.drawable.hi_whatsapp) {
                    val intent = RecipientUtils.buildWhatsAppIntent(whatsApp ?: return@Action)
                    if (!launch(intent.setPackage("com.whatsapp")) &&
                        !launch(intent.setPackage("com.whatsapp.w4b"))) unavailable()
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                Action(Icons.Outlined.Contacts, R.string.contacts, contact != null) {
                    contact?.let { open(Intent(Intent.ACTION_VIEW, it.uri)) }
                }
                Action(if (contact != null) Icons.Outlined.Edit else Icons.Outlined.PersonAdd,
                    if (contact != null) R.string.info_edit else R.string.info_add, loaded && dialable != null) {
                    open(if (contact != null) Intent(Intent.ACTION_EDIT, contact.uri)
                        else Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
                            .putExtra(ContactsContract.Intents.Insert.PHONE, number))
                }
                Action(Icons.Outlined.Share, R.string.share) {
                    val share = Intent(Intent.ACTION_SEND)
                    if (contact != null) {
                        share.type = ContactsContract.Contacts.CONTENT_VCARD_TYPE
                        share.putExtra(Intent.EXTRA_STREAM, contact.card)
                        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } else {
                        share.type = "text/plain"
                        share.putExtra(Intent.EXTRA_TEXT, number)
                    }
                    open(Intent.createChooser(share, null))
                }
            }
            Spacer(Modifier.height(18.dp))
            ConversationActivity(summary)
        }
    }
}

@Composable
private fun RowScope.Action(icon: ImageVector, label: Int, enabled: Boolean = true, asset: Int = 0, click: () -> Unit) {
    val theme = LocalFlowTheme.current
    val feedback = LocalInteractionFeedback.current
    Column(Modifier.weight(1f).heightIn(min = 64.dp).clickable(enabled = enabled) {
        feedback?.feedback(HapticAction.BUTTON_TAP)
        click()
    }.padding(horizontal = 3.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AppIcon(icon, null, Modifier.size(24.dp), if (enabled) theme.accent else theme.textMuted, asset)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(label), fontSize = scaledSp(14f), textAlign = TextAlign.Center,
            color = if (enabled) theme.textPrimary else theme.textMuted)
    }
}

@Composable
private fun ConversationActivity(summary: ThreadSummary?) {
    val theme = LocalFlowTheme.current
    val locale = LocalConfiguration.current.locales[0]
    val numbers = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val divider = theme.textMuted.copy(alpha = .22f)
    // The parent already samples the backdrop. Only tint the card face here.
    val glass = LocalGlassTier.current != GlassTier.OFF
    val background = when {
        glass && LocalLiquidGlassStyle.current == LiquidGlassStyle.ACCENTED ->
            theme.accent.copy(alpha = if (theme.isDark) .18f else .10f)
        glass || theme.style == SurfaceStyle.FROSTED_BLUR ->
            theme.accent.copy(alpha = if (theme.isDark) .14f else .08f)
        theme.style == SurfaceStyle.BLUR || theme.style == SurfaceStyle.MICA ->
            theme.accent.copy(alpha = if (theme.isDark) .12f else .06f)
        else -> theme.searchBg
    }
    Text(
        stringResource(R.string.info_activity),
        Modifier.fillMaxWidth().padding(bottom = 10.dp),
        color = theme.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = scaledSp(16f)
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = background)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                listOf(
                    R.string.info_total to summary?.let { it.sent + it.received },
                    R.string.info_sent to summary?.sent,
                    R.string.info_received to summary?.received
                ).forEachIndexed { index, (label, count) ->
                    if (index > 0) VerticalDivider(Modifier.height(34.dp), color = divider)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            count?.let { numbers.format(it) } ?: "—", color = theme.textPrimary,
                            fontSize = scaledSp(22f), fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(label), color = theme.textSecondary,
                            fontSize = scaledSp(13f), textAlign = TextAlign.Center
                        )
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 14.dp), color = divider)
            ActivityTime(R.string.info_first, summary?.first)
            Spacer(Modifier.height(10.dp))
            ActivityTime(R.string.info_last, summary?.last)
        }
    }
}

@Composable
private fun ActivityTime(label: Int, timestamp: Long?) {
    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val value = timestamp?.let {
        val date = Date(it)
        val formatted = remember(locale, timestamp) {
            java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, locale).format(date)
        }
        if (label == R.string.info_first) formatted else {
            val day = if (DateUtils.isToday(it)) stringResource(R.string.home_today) else formatted
            "$day  ${DateFormat.getTimeFormat(context).format(date)}"
        }
    } ?: "—"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(label), Modifier.weight(1f), color = theme.textSecondary, fontSize = scaledSp(13.5f))
        Text(value, Modifier.weight(1.4f), color = theme.textPrimary,
            textAlign = TextAlign.End, fontSize = scaledSp(13.5f))
    }
}
