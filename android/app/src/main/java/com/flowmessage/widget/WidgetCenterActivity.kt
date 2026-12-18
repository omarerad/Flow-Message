package com.flowmessage.widget

import android.content.res.Resources
import java.util.Calendar
import com.flowmessage.util.DateFormatter

import androidx.compose.ui.platform.LocalConfiguration
import com.flowmessage.system.AppLocales
import androidx.compose.ui.platform.LocalResources
import com.flowmessage.R
import androidx.compose.ui.res.stringResource
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.FrameLayout
import com.flowmessage.FlowMessageApp
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.Conversation
import com.flowmessage.ui.components.ReminderPrimaryButton
import com.flowmessage.ui.components.ScheduleModal
import com.flowmessage.ui.components.SettingsHeader
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.screens.settings.SegmentedTabPill
import com.flowmessage.ui.screens.settings.SegmentedTabRow
import com.flowmessage.ui.screens.settings.SettingsDimensions
import com.flowmessage.ui.screens.settings.SettingsPageLayout
import com.flowmessage.ui.screens.settings.SettingsGroupCard
import com.flowmessage.ui.theme.FlowMessagesTheme
import com.flowmessage.ui.theme.readableAccentText
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.ui.theme.LocalFlowTheme
import java.util.UUID
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CatalogWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as FlowMessageApp
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        val kind = app.catalogWidgets.kind(id)?.takeIf { it in WidgetKind.gallery }
        if (kind == null) {
            finish()
            return
        }

        val store = WidgetStore(this)
        val saved = store.get(id).takeIf { store.has(id) }
        val initial = saved?.fixedDesign(kind, this) ?: WidgetConfig(design = WidgetDesign.SOLID)
        setContent {
            val resources = LocalResources.current
            val settings by app.settingsRepository.settings.collectAsState(initial = AppSettings())
            FlowMessagesTheme(settings) {
                val theme = LocalFlowTheme.current
                SideEffect {
                    val insets = WindowCompat.getInsetsController(window, window.decorView)
                    insets.isAppearanceLightStatusBars = !theme.isDark
                    insets.isAppearanceLightNavigationBars = !theme.isDark
                }
                Column(Modifier.fillMaxSize().background(theme.surfaceSolid).navigationBarsPadding()) {
                    SettingsHeader(title = stringResource(R.string.widget_configure), onBack = ::finish)
                    WidgetConfiguration(kind, initial, app.catalogWidgets.data, fullScreen = true) { config ->
                        if (app.catalogWidgets.configure(kind, id, config)) {
                            setResult(RESULT_OK, result)
                            finish()
                            null
                        } else resources.getString(R.string.widget_update_failed)
                    }
                }
            }
        }
    }
}

@Composable
internal fun WidgetGalleryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val theme = LocalFlowTheme.current
    val app = context.applicationContext as FlowMessageApp
    var selection by rememberSaveable { mutableStateOf<WidgetKind?>(null) }
    var sheetVisible by rememberSaveable { mutableStateOf(false) }

    fun dismiss() { sheetVisible = false }
    BackHandler(enabled = sheetVisible, onBack = ::dismiss)
    Box(Modifier.fillMaxSize()) {
        SettingsPageLayout(stringResource(R.string.widgets), onBack) { headerPadding ->
            Column(
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = headerPadding)
                    .navigationBarsPadding()
            ) {
                Text(
                    stringResource(R.string.widget_gallery_desc),
                    color = theme.textSecondary,
                    fontSize = scaledSp(14f),
                    lineHeight = scaledSp(20f),
                    modifier = Modifier.padding(
                        horizontal = SettingsDimensions.ScreenHorizontalPadding,
                        vertical = SettingsDimensions.BetweenCardsSpacing
                    )
                )
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val columns = if (maxWidth >= 620.dp &&
                        androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.3f) 2 else 1
                    val renderKind: @Composable (WidgetKind, Boolean) -> Unit = { kind, divider ->
                        SettingsRow(
                            title = stringResource(kind.titleRes),
                            subtitle = stringResource(kind.descriptionRes),
                            icon = Icons.Outlined.Widgets,
                            hugeIcon = kind.artwork,
                            type = SettingsRowType.VALUE,
                            value = "${kind.width} × ${kind.height}",
                            showDivider = divider,
                            onClick = {
                                selection = kind
                                sheetVisible = true
                            }
                        )
                    }
                    if (columns == 1) {
                        SettingsGroupCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                            WidgetKind.gallery.forEachIndexed { index, kind ->
                                renderKind(kind, index < WidgetKind.gallery.lastIndex)
                            }
                        }
                    } else {
                        Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            WidgetKind.gallery.chunked(columns).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    row.forEach { kind ->
                                        Box(Modifier.weight(1f)) {
                                            SettingsGroupCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                                                renderKind(kind, false)
                                            }
                                        }
                                    }
                                    if (row.size < columns) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(SettingsDimensions.BetweenSectionsSpacing))
            }
        }
        ScheduleModal(visible = sheetVisible, onDismiss = ::dismiss, onHidden = {
            if (!sheetVisible) selection = null
        }) {
            selection?.let { kind ->
                key(kind) {
                    WidgetConfiguration(kind, WidgetConfig(design = WidgetDesign.SOLID), app.catalogWidgets.data) { config ->
                        val error = requestWidgetPin(context, kind, config)
                        if (error == null) dismiss()
                        error
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetConfiguration(
    kind: WidgetKind,
    initial: WidgetConfig,
    data: WidgetData,
    fullScreen: Boolean = false,
    save: suspend (WidgetConfig) -> String?
) {
    val theme = LocalFlowTheme.current
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val styles = WidgetDesign.entries
    val pager = rememberPagerState(initialPage = (initial.design ?: WidgetDesign.SOLID).ordinal) { styles.size }
    var dark by rememberSaveable { mutableStateOf(initial.dark) }
    var selected by rememberSaveable { mutableStateOf(ArrayList(initial.ids)) }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val choicesRequired = kind == WidgetKind.CONVERSATION || kind == WidgetKind.FAVORITES
    var choices by remember { mutableStateOf<List<Conversation>?>(null) }
    var actualPreview by remember { mutableStateOf<WidgetContent?>(null) }
    LaunchedEffect(kind) {
        if (choicesRequired) choices = loadWidgetData { data.conversations() }.orEmpty()
    }
    LaunchedEffect(kind, selected, resources.configuration.locales) {
        actualPreview = when {
            kind == WidgetKind.PROFILE -> loadWidgetData {
                val profile = data.snapshot(kind, preset(kind, styles[0], false, emptyList()))
                widgetExample(kind, resources).copy(profileAvatar = profile.profileAvatar)
            }
            choicesRequired && selected.isNotEmpty() -> {
                loadWidgetData { data.snapshot(kind, preset(kind, styles[0], false, selected)) }
                    ?.takeIf { it.rows.isNotEmpty() }
            }
            else -> null
        }
    }
    val example = remember(kind, resources.configuration.locales) { widgetExample(kind, resources) }
    val preview = if (kind == WidgetKind.PROFILE) {
        (actualPreview ?: example).copy(heading = stringResource(R.string.greeting_afternoon))
    } else actualPreview ?: example

    Column(
        if (fullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            Modifier.weight(1f, fill = fullScreen).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 20.dp)) {
                Text(stringResource(kind.titleRes), color = theme.textPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                Text(stringResource(kind.descriptionRes), color = theme.textSecondary, fontSize = 14.sp, lineHeight = 20.sp)
            }
            Spacer(Modifier.height(20.dp))
            BoxWithConstraints(Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
                val itemWidth = if (kind == WidgetKind.COUNTER) minOf(maxWidth * .54f, 184.dp) else maxWidth * .75f
                val itemHeight = itemWidth * (kind.designHeight.toFloat() / kind.designWidth)
                HorizontalPager(
                    state = pager,
                    pageSize = PageSize.Fixed(itemWidth),
                    contentPadding = PaddingValues(horizontal = (maxWidth - itemWidth) / 2),
                    pageSpacing = 6.dp,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxWidth().height(itemHeight),
                    key = { styles[it].name }
                ) { index ->
                    val label = stringResource(styles[index].labelRes)
                    val selectLabel = stringResource(R.string.widget_choose_style, label)
                    val active = pager.currentPage == index
                    val previewConfig = preset(kind, styles[index], dark, selected)
                    Box(
                        Modifier.fillMaxSize()
                            .graphicsLayer {
                                val offset = pager.currentPage - index + pager.currentPageOffsetFraction
                                val distance = offset.absoluteValue.coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(if (offset > 0) 1f else 0f, .5f)
                                val scale = 1f - distance * .18f
                                scaleX = scale
                                scaleY = scale
                                alpha = 1f - distance * .25f
                            }
                            .semantics { this.selected = active }
                            .clickable(role = Role.Button, onClickLabel = selectLabel) {
                                scope.launch { pager.animateScrollToPage(index) }
                            }
                    ) {
                        WidgetPreview(kind, previewConfig, preview, WidgetExtent(itemWidth.value.roundToInt(), itemHeight.value.roundToInt()))
                        Box(Modifier.matchParentSize().clearAndSetSemantics { contentDescription = label })
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            val position = stringResource(R.string.widget_style_position, pager.currentPage + 1, styles.size)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics { contentDescription = position }) {
                repeat(styles.size) { index ->
                    val active = index == pager.currentPage
                    Box(Modifier.size(width = if (active) 16.dp else 6.dp, height = 6.dp).background(
                        if (active) theme.accent else theme.textMuted.copy(alpha = .4f), CircleShape))
                }
            }
            Text(stringResource(styles[pager.currentPage].labelRes), Modifier.padding(top = 7.dp, bottom = 17.dp),
                color = theme.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 20.dp)) {
                SegmentedTabRow {
                    SegmentedTabPill(stringResource(R.string.theme_light), !dark, { dark = false }, Modifier.weight(1f))
                    SegmentedTabPill(stringResource(R.string.theme_dark), dark, { dark = true }, Modifier.weight(1f))
                }
                if (choicesRequired) {
                    Spacer(Modifier.height(16.dp))
                    ContentChoices(kind, choices, selected) { selected = ArrayList(it) }
                }
            }
        }
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            error?.let {
                Text(it, Modifier.padding(top = 10.dp), color = theme.textPrimary, fontSize = 13.sp)
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) {
                ReminderPrimaryButton(stringResource(R.string.widget_add_home),
                    enabled = !busy && (kind != WidgetKind.CONVERSATION || selected.isNotEmpty())) {
                    scope.launch {
                        busy = true
                        error = null
                        error = try {
                            save(preset(kind, styles[pager.currentPage], dark, selected))
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            resources.getString(R.string.widget_update_failed)
                        } finally {
                            busy = false
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContentChoices(kind: WidgetKind, choices: List<Conversation>?, selected: List<String>, onChange: (List<String>) -> Unit) {
    val theme = LocalFlowTheme.current
    val single = kind == WidgetKind.CONVERSATION
    Text(if (single) stringResource(R.string.catalog_widget_conversation) else stringResource(R.string.widget_contacts_limit), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = theme.textPrimary)
    if (choices.isNullOrEmpty()) {
        Text(if (choices == null) stringResource(R.string.privacy_loading_chats) else stringResource(R.string.home_empty_conversations),
            Modifier.padding(top = 5.dp), color = theme.textSecondary, fontSize = 13.sp)
    } else {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 136.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(choices, key = { it.id }) { item ->
                val chosen = item.id in selected
                FilterChip(
                    selected = chosen,
                    onClick = {
                        onChange(when {
                            single -> listOf(item.id)
                            chosen -> selected - item.id
                            else -> selected + item.id
                        })
                    },
                    enabled = single || chosen || selected.size < 4,
                    label = { Text(item.title.ifBlank { item.phoneNumber.orEmpty() }, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        labelColor = theme.textPrimary,
                        selectedLabelColor = theme.readableAccentText,
                        selectedContainerColor = theme.accent
                    )
                )
            }
        }
    }
    if (!single && selected.isEmpty()) Text(stringResource(R.string.widget_default_favorites),
        color = theme.textSecondary, fontSize = 12.sp)
}

@Composable
internal fun WidgetPreview(kind: WidgetKind, config: WidgetConfig, content: WidgetContent, extent: WidgetExtent) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val localizedContext = remember(context, configuration) { AppLocales.localizedContext(context) }
    val design = remember(kind, config, content, extent, localizedContext) {
        DesignedWidgetViews(localizedContext, kind, config, content, extent).render()
    }
    AndroidView(
        modifier = Modifier.fillMaxSize().clearAndSetSemantics {},
        factory = { FrameLayout(it) },
        update = { host ->
            if (host.tag !== design) {
                host.removeAllViews()
                host.addView(design.apply(host.context, host), FrameLayout.LayoutParams(-1, -1))
                host.tag = design
            }
        }
    )
}

private fun preset(kind: WidgetKind, style: WidgetDesign, dark: Boolean, ids: List<String>) =
    WidgetConfig(design = style, dark = dark, ids = ids, max = when (kind) {
        WidgetKind.FAVORITES -> 4
        WidgetKind.CONVERSATION -> 2
        WidgetKind.INBOX -> 3
        else -> 8
    })

private suspend fun <T> loadWidgetData(block: suspend () -> T): T? = try {
    withContext(Dispatchers.IO) { block() }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

private fun requestWidgetPin(context: Context, kind: WidgetKind, config: WidgetConfig): String? {
    val manager = AppWidgetManager.getInstance(context)
    val resources = AppLocales.localizedContext(context).resources
    val manual = resources.getString(R.string.widget_manual_add, resources.getString(kind.titleRes))
    if (!manager.isRequestPinAppWidgetSupported) return manual
    val callback = Intent(context, WidgetPinResultReceiver::class.java)
        .setData(Uri.fromParts("widget-pin", UUID.randomUUID().toString(), null))
        .putExtra("kind", kind.name)
        .putExtra("configuration", WidgetStore(context).encode(config))
    // The launcher fills in the new widget ID only when it accepts the request.
    // A declined or abandoned request does not create an instance configuration.
    val pending = PendingIntent.getBroadcast(context, 0, callback, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT)
    val requested = runCatching { manager.requestPinAppWidget(kind.component(context), null, pending) }.getOrDefault(false)
    if (!requested) pending.cancel()
    return if (requested) null else manual
}

internal fun widgetExample(kind: WidgetKind, resources: Resources): WidgetContent {
    val locale = resources.configuration.locales[0]
    fun time(hour: Int, minute: Int): String {
        val sample = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
        }
        return DateFormatter.formatTime(sample.timeInMillis, use24Hour = false, locale = locale)
    }
    val people = listOf(
        WidgetEntry("ayon", "Ayon Rahman", resources.getString(R.string.widget_sample_files), count = 3, route = time(10, 24)),
        WidgetEntry("mirza", "Mirza Khan", resources.getString(R.string.widget_sample_review), count = 1, route = time(9, 47)),
        WidgetEntry("nabil", "Nabil Ahsan", resources.getString(R.string.widget_sample_meeting), count = 2, route = time(8, 21)),
        WidgetEntry("sarah", "Sarah Chen", resources.getString(R.string.widget_sample_coffee), route = time(10, 24))
    )
    return when (kind) {
        WidgetKind.PROFILE -> WidgetContent(listOf(WidgetEntry("profile", "Alex Morgan",
            "+1 (415) 732-8901\nalex@flowmail.com\nSan Francisco, CA")), heading = resources.getString(R.string.greeting_afternoon), shareText = "Alex Morgan")
        WidgetKind.SLIDING -> WidgetContent(listOf(people[3], people[0], people[1]))
        WidgetKind.INBOX -> WidgetContent(people.take(3), total = 23)
        WidgetKind.FAVORITES -> WidgetContent(people)
        WidgetKind.CONVERSATION -> WidgetContent(
            listOf(people[0].copy(body = resources.getString(R.string.widget_sample_see_you), route = time(10, 25), outgoing = true), people[0].copy(body = resources.getString(R.string.widget_sample_on_my_way))),
            heading = "Ayon Rahman"
        )
        WidgetKind.REMINDERS -> WidgetContent(listOf(WidgetEntry(title = resources.getString(R.string.widget_reminder_upcoming), body = resources.getString(R.string.widget_sample_reminder))))
        WidgetKind.COUNTER -> WidgetContent(total = 7)
        else -> WidgetContent()
    }
}
