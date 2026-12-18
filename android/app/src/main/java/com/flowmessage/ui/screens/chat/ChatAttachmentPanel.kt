package com.flowmessage.ui.screens.chat

import androidx.compose.ui.res.stringResource
import com.flowmessage.data.model.HapticAction
import com.flowmessage.ui.components.LocalInteractionFeedback

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.provider.Settings
import android.telephony.PhoneNumberUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.flowmessage.data.model.DeviceContact
import com.flowmessage.data.model.ProfileField
import com.flowmessage.data.model.ProfileMessageFormat
import com.flowmessage.data.model.UserProfile
import com.flowmessage.R
import androidx.compose.material.icons.outlined.Translate
import com.flowmessage.system.SharedContact
import com.flowmessage.system.SharedLocation
import com.flowmessage.system.approximateAddress
import com.flowmessage.system.currentSharedLocation
import com.flowmessage.system.hasLocationPermission
import com.flowmessage.system.isDeviceLocationEnabled
import com.flowmessage.ui.components.ContactAvatar
import com.flowmessage.ui.components.MaterialVariant
import com.flowmessage.ui.components.ThemedMaterial
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.icons.AppIcon as Icon
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.ModalMotion
import com.flowmessage.ui.theme.MotionScales
import com.flowmessage.ui.theme.MotionSprings
import com.flowmessage.ui.theme.contentSwap
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AttachmentPage { GRID, CONTACTS, LOCATION, PROFILE, PROFILE_FIELDS }

private data class AttachmentOption(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val subtitle: String? = null,
    val hugeIcon: Int = 0
)

@Composable
internal fun ChatAttachmentPanel(
    translateCoachTarget: Modifier = Modifier,
    onTranslate: (() -> Unit)? = null,
    visible: Boolean,
    recipient: String?,
    canAttachVCard: Boolean,
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onFiles: () -> Unit,
    onMedia: () -> Unit,
    onAudio: () -> Unit,
    onSchedule: () -> Unit,
    onKeep: () -> Unit,
    onSubject: (() -> Unit)?,
    subjectExpanded: Boolean,
    loadContacts: suspend () -> List<DeviceContact>,
    profile: UserProfile,
    messageFormat: ProfileMessageFormat,
    onSaveMessageFormat: suspend (ProfileMessageFormat) -> Unit,
    onInsertProfileInfo: suspend (Set<ProfileField>, Boolean) -> String?,
    onShowToast: (String, ToastType) -> Unit,
    onContact: (SharedContact, Boolean) -> Unit,
    onLocation: (SharedLocation) -> Unit
) {
    AnimatedVisibility(visible, enter = ModalMotion.sheetEnter(fullTravel = false), exit = ModalMotion.sheetExit(fullTravel = false)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val pageHeight = maxHeight.coerceAtMost(420.dp)
            var page by remember { mutableStateOf(AttachmentPage.GRID) }
            var expanded by remember { mutableStateOf(true) }
            val back: () -> Unit = {
                when (page) {
                    AttachmentPage.GRID -> onDismiss()
                    AttachmentPage.PROFILE_FIELDS -> page = AttachmentPage.PROFILE
                    else -> page = AttachmentPage.GRID
                }
            }
            BackHandler(visible, onBack = back)
            ThemedMaterial(
                variant = MaterialVariant.SURFACE,
                allowLiquidGlass = true,
                glassSheet = true,
                glassModal = true,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val motion = LocalMotionConfig.current
                AnimatedContent(
                    targetState = page,
                    modifier = Modifier.fillMaxWidth(),
                    transitionSpec = { motion.contentSwap(animateSize = false) },
                    label = "Attachment page"
                ) { shown ->
                    when (shown) {
                        AttachmentPage.GRID -> Column(Modifier.fillMaxWidth()) {
                            AttachmentGrid(
                                translateCoachTarget = translateCoachTarget,
                                onTranslate = onTranslate,
                                expanded = expanded,
                                onExpanded = { expanded = it },
                                onCamera = onCamera,
                                onFiles = onFiles,
                                onMedia = onMedia,
                                onAudio = onAudio,
                                onShareMyInfo = { page = AttachmentPage.PROFILE },
                                onContacts = { page = AttachmentPage.CONTACTS },
                                onSchedule = onSchedule,
                                onLocation = { page = AttachmentPage.LOCATION },
                                onKeep = onKeep
                            )
                            if (expanded && canAttachVCard && onSubject != null) {
                                TextButton(onClick = onSubject, modifier = Modifier.align(Alignment.End).padding(end = 16.dp)) {
                                    Text(if (subjectExpanded) "Hide subject" else "Add subject")
                                }
                            }
                        }
                        AttachmentPage.CONTACTS -> ContactSharePage(
                            pageHeight, canAttachVCard, loadContacts, back
                        ) { contact, asVCard ->
                            onContact(contact, asVCard)
                        }
                        AttachmentPage.LOCATION -> LocationSharePage(pageHeight, recipient, back, onLocation)
                        AttachmentPage.PROFILE, AttachmentPage.PROFILE_FIELDS -> {
                            val choosingFields = shown == AttachmentPage.PROFILE_FIELDS
                            ProfileSharePage(
                                pageHeight = pageHeight,
                                choosingFields = choosingFields,
                                profile = profile,
                                format = messageFormat,
                                onBack = back,
                                onChooseFields = { page = AttachmentPage.PROFILE_FIELDS },
                                onSaveFormat = onSaveMessageFormat,
                                onInsert = onInsertProfileInfo,
                                onInserted = onDismiss,
                                onToast = onShowToast
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentGrid(
    translateCoachTarget: Modifier,
    onTranslate: (() -> Unit)?,
    expanded: Boolean,
    onExpanded: (Boolean) -> Unit,
    onCamera: () -> Unit,
    onFiles: () -> Unit,
    onMedia: () -> Unit,
    onAudio: () -> Unit,
    onShareMyInfo: () -> Unit,
    onContacts: () -> Unit,
    onSchedule: () -> Unit,
    onLocation: () -> Unit,
    onKeep: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val motion = LocalMotionConfig.current
    val density = LocalDensity.current
    val rowHeight = 94.dp
    val rows = if (onTranslate == null) 3 else 4
    val travelPx = with(density) { (rowHeight * (rows - 1)).toPx() }
    var revealPx by remember(travelPx) { mutableFloatStateOf(if (expanded) travelPx else 0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val settle = { open: Boolean, velocity: Float ->
        settleJob?.cancel()
        onExpanded(open)
        val target = if (open) travelPx else 0f
        if (motion.allowsMovement) {
            settleJob = scope.launch {
                Animatable(revealPx).animateTo(
                    targetValue = target,
                    animationSpec = MotionSprings.settle(),
                    initialVelocity = velocity
                ) { revealPx = value.coerceIn(0f, travelPx) }
            }
        } else revealPx = target
    }
    val drag = rememberDraggableState { delta -> revealPx = (revealPx - delta).coerceIn(0f, travelPx) }
    val handleLabel = if (expanded) "Collapse attachments" else "Expand attachments"
    Box(
        modifier = Modifier.fillMaxWidth().height(48.dp)
            .draggable(
                state = drag,
                orientation = Orientation.Vertical,
                startDragImmediately = settleJob?.isActive == true,
                onDragStarted = { settleJob?.cancel() },
                onDragStopped = { velocity ->
                    val threshold = with(density) { 400.dp.toPx() }
                    settle(if (kotlin.math.abs(velocity) > threshold) velocity < 0 else revealPx > travelPx / 2, -velocity)
                }
            )
            .semantics { contentDescription = handleLabel }
            .clickable(
                role = Role.Button,
                onClickLabel = handleLabel
            ) { settle(!expanded, 0f) },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(36.dp, 4.dp).clip(CircleShape).background(theme.textMuted.copy(alpha = 0.5f)))
    }
    val options = listOfNotNull(
        AttachmentOption(Icons.Outlined.PhotoCamera, "Camera", onCamera),
        AttachmentOption(Icons.Outlined.AttachFile, "Files", onFiles),
        AttachmentOption(Icons.Outlined.Collections, "Media", onMedia),
        AttachmentOption(Icons.Outlined.AudioFile, "Audio", onAudio),
        AttachmentOption(Icons.Outlined.Contacts, stringResource(R.string.contacts), onContacts),
        AttachmentOption(Icons.Outlined.Schedule, "Schedule Send", onSchedule),
        AttachmentOption(Icons.Outlined.LocationOn, "One-time Location", onLocation),
        AttachmentOption(
            Icons.Outlined.Contacts, stringResource(R.string.share_my_info), onShareMyInfo,
            subtitle = stringResource(R.string.share_my_info_description),
            hugeIcon = R.drawable.hi_user_square
        ),
        AttachmentOption(Icons.Outlined.Lightbulb, "Keep Notes", onKeep),
        onTranslate?.let { AttachmentOption(Icons.Outlined.Translate, stringResource(R.string.tr_title), it,
            hugeIcon = R.drawable.hi_language_circle) }
    )
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .height(rowHeight + with(density) { revealPx.toDp() })
            .clipToBounds()
    ) {
        Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true)) {
            val visibleRows = if (expanded || revealPx > 0f) rows else 1
            options.chunked(3).take(visibleRows).forEach { row ->
                Row(Modifier.fillMaxWidth().height(rowHeight)) {
                    row.forEach { option ->
                        val target = if (option.hugeIcon == R.drawable.hi_language_circle) translateCoachTarget else Modifier
                        AttachmentTile(option, Modifier.weight(1f).then(target))
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun AttachmentTile(option: AttachmentOption, modifier: Modifier) {
    val (icon, label, action, subtitle, hugeIcon) = option
    val theme = LocalFlowTheme.current
    val motion = LocalMotionConfig.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) motion.pressScale(MotionScales.BUTTON_PRESS) else 1f,
        motion.spatial(MotionSprings.interactive()),
        label = "attachmentTile"
    )
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(16.dp))
            .clickable(interaction, indication = null, role = Role.Button, onClick = action)
            .padding(horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(if (subtitle == null) 47.dp else 40.dp).graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(CircleShape).background(theme.accent.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = theme.accent, modifier = Modifier.size(23.dp), hugeIcon = hugeIcon)
        }
        Text(
            label, color = theme.textPrimary, fontSize = scaledSp(12f), lineHeight = scaledSp(14f),
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp)
        )
        if (subtitle != null) {
            Text(
                subtitle, color = theme.textSecondary, fontSize = scaledSp(10f), lineHeight = scaledSp(11f),
                textAlign = TextAlign.Center, maxLines = 3
            )
        }
    }
}

@Composable
internal fun PanelHeader(title: String, backLabel: String = "Back to attachments", onBack: () -> Unit) {
    val theme = LocalFlowTheme.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Outlined.NavigateBefore, backLabel, tint = theme.textPrimary)
        }
        Text(title, color = theme.textPrimary, fontSize = scaledSp(19f), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ContactSharePage(
    pageHeight: androidx.compose.ui.unit.Dp,
    canAttachVCard: Boolean,
    loadContacts: suspend () -> List<DeviceContact>,
    onBack: () -> Unit,
    onConfirm: (SharedContact, Boolean) -> Unit
) {
    val context = LocalContext.current
    val theme = LocalFlowTheme.current
    var permitted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED)
    }
    val feedback = LocalInteractionFeedback.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitted = it
        if (!it) feedback?.feedback(HapticAction.PERMISSION_DENIED)
    }
    var groups by remember { mutableStateOf<List<List<DeviceContact>>?>(null) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<List<DeviceContact>?>(null) }
    var numbers by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(permitted) {
        if (permitted) {
            val contacts = loadContacts()
            groups = withContext(Dispatchers.Default) {
                contacts.filter { !it.phoneNumber.isNullOrBlank() }.groupBy { it.id }.values.toList()
            }
        }
    }
    val filtered = remember(groups, query) {
        val text = query.trim()
        val digits = if (text.all { it.isDigit() || it in "+-(). " }) text.filter(Char::isDigit) else ""
        groups.orEmpty().filter { group ->
            text.isEmpty() || group.first().name.contains(text, ignoreCase = true) ||
                (digits.isNotEmpty() && group.any { PhoneNumberUtils.normalizeNumber(it.phoneNumber.orEmpty()).contains(digits) })
        }
    }
    val detail = selected
    BackHandler(detail != null) { selected = null }
    Column(Modifier.fillMaxWidth().height(pageHeight)) {
        PanelHeader("Share Contact") { if (detail != null) selected = null else onBack() }
        when {
            !permitted -> {
                Text(stringResource(R.string.allow_contacts_to_choose), color = theme.textSecondary, modifier = Modifier.padding(horizontal = 24.dp))
                TextButton(onClick = { permission.launch(Manifest.permission.READ_CONTACTS) }, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Text(stringResource(R.string.allow_contacts_access))
                }
            }
            detail != null -> {
                val person = detail.first()
                val availableNumbers = remember(detail) { detail.mapNotNull { it.phoneNumber }.distinct() }
                Text(person.name, color = theme.textPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 24.dp))
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 22.dp, vertical = 6.dp)) {
                    items(availableNumbers, key = { it }) { number ->
                        val isSelected = number in numbers
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 46.dp)
                                .then(
                                    if (availableNumbers.size > 1) {
                                        Modifier.toggleable(isSelected, role = Role.Checkbox) { checked ->
                                            feedback?.feedback(HapticAction.CHECKBOX_SELECTION)
                                            numbers = if (checked) numbers + number else numbers - number
                                        }
                                    } else Modifier
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (availableNumbers.size > 1) {
                                Checkbox(isSelected, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                            }
                            Text(number, color = theme.textPrimary)
                        }
                    }
                }
                val share = SharedContact(person.name, availableNumbers.filter { it in numbers })
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(enabled = numbers.isNotEmpty(), onClick = { onConfirm(share, false) }) { Text(stringResource(R.string.add_as_text)) }
                    if (canAttachVCard) {
                        Button(enabled = numbers.isNotEmpty(), onClick = { onConfirm(share, true) }) { Text(stringResource(R.string.share_contact)) }
                    }
                }
            }
            else -> {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, label = { Text(stringResource(R.string.search_contacts)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                )
                if (groups == null) {
                    CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(top = 24.dp).size(24.dp))
                } else if (filtered.isEmpty()) {
                    Text(if (query.isBlank()) "No contacts with phone numbers" else "No matching contacts",
                        color = theme.textSecondary, modifier = Modifier.padding(24.dp))
                } else {
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                        items(filtered, key = { it.first().id }) { group ->
                            val person = group.first()
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    selected = group
                                    numbers = group.mapNotNull { it.phoneNumber }.toSet()
                                }.padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ContactAvatar(name = person.name, photoUri = person.photoUri, size = 40.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(person.name, color = theme.textPrimary, fontWeight = FontWeight.Medium)
                                    group.take(2).forEach { Text(it.phoneNumber.orEmpty(), color = theme.textSecondary, fontSize = scaledSp(12f)) }
                                }
                            }
                            HorizontalDivider(color = theme.border)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocationSharePage(
    pageHeight: androidx.compose.ui.unit.Dp,
    recipient: String?,
    onBack: () -> Unit,
    onConfirm: (SharedLocation) -> Unit
) {
    val context = LocalContext.current
    val theme = LocalFlowTheme.current
    var request by remember { mutableIntStateOf(if (hasLocationPermission(context)) 1 else 0) }
    var deviceLocationEnabled by remember { mutableStateOf(isDeviceLocationEnabled(context)) }
    var loading by remember { mutableStateOf(request > 0) }
    var location by remember { mutableStateOf<SharedLocation?>(null) }
    var address by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasLocationPermission(context)) request++ else error = "Location permission was denied."
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val enabled = isDeviceLocationEnabled(context)
                if (enabled != deviceLocationEnabled && hasLocationPermission(context)) request++
                deviceLocationEnabled = enabled
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(LocationManager.MODE_CHANGED_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    LaunchedEffect(request) {
        if (request == 0) return@LaunchedEffect
        loading = true
        location = null
        address = null
        error = null
        try {
            location = currentSharedLocation(context)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure.message ?: "Couldn't get your current location."
        } finally {
            loading = false
        }
    }
    LaunchedEffect(location) {
        location?.let { address = approximateAddress(context, it) }
    }
    Column(Modifier.fillMaxWidth().heightIn(min = (pageHeight * 0.43f)).padding(bottom = 12.dp)) {
        PanelHeader("One-time Location", onBack = onBack)
        val preview = location
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(16.dp)).background(theme.accent.copy(alpha = 0.11f)).padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.LocationOn, null, tint = theme.accent, modifier = Modifier.size(26.dp))
            Column(Modifier.weight(1f)) {
                Text(address ?: "Current location", color = theme.textPrimary, fontWeight = FontWeight.SemiBold)
                Text(preview?.coordinates ?: error ?: if (loading) "Getting location…" else "Location access is needed to preview your position.",
                    color = theme.textSecondary, fontSize = scaledSp(13f))
            }
            if (loading) CircularProgressIndicator(Modifier.size(21.dp), strokeWidth = 2.dp)
        }
        Text(
            text = if (recipient == null) stringResource(R.string.compose_share_location_description)
                else "Share a single location with $recipient",
            color = theme.textSecondary,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.End) {
            if (preview != null) {
                Button(onClick = { onConfirm(preview) }) { Text(stringResource(R.string.send_location)) }
            } else if (!loading) {
                TextButton(onClick = {
                    when {
                        !hasLocationPermission(context) -> permission.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                        !deviceLocationEnabled -> runCatching {
                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        }.onFailure { error = "Open device settings to turn on location." }
                        else -> request++
                    }
                }) {
                    Text(when {
                        !hasLocationPermission(context) -> "Allow location access"
                        !deviceLocationEnabled -> "Open location settings"
                        else -> "Try again"
                    })
                }
            }
        }
    }
}
