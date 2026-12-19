package com.flowmessage.ui.screens.settings

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import com.flowmessage.R
import com.flowmessage.ui.components.FlowSearchBar
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.voice.VoicePack
import kotlinx.coroutines.launch

@Composable
internal fun VoiceSheet(vm: SoundSettingsViewModel, dismiss: () -> Unit) {
    val packs = vm.voices
    val catalog by packs.catalog.collectAsState()
    val installed by packs.installed.collectAsState()
    val settings by vm.settings.collectAsState()
    val active = settings.offlineVoice
    val theme = LocalFlowTheme.current
    var query by rememberSaveable { mutableStateOf("") }
    val jobs by remember { packs.work.getWorkInfosByTagFlow("voices") }.collectAsState(emptyList())
    val status by packs.error.collectAsState()
    val speaking by vm.isSpeaking.collectAsState()
    val preparing by packs.engine.preparingPreview.collectAsState()
    var preview by rememberSaveable { mutableStateOf<String?>(null) }
    val stackActions = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 270
    val rows = catalog.filter { it.matches(query) }
    val downloaded = rows.flatMap { p ->
        p.speakers.indices.filter { p.preset(it) in installed && p.matches(query,it) }.map { p to it }
    }.sortedWith(compareBy({ it.first.preset(it.second) != active }, { it.first.locale(it.second).displayName }, { it.first.speakers[it.second] }))
    val remaining = rows.filter { p -> packs.latest(p) == p && installed.none { p.index(it) >= 0 } }
    fun job(p: VoicePack) = jobs.firstOrNull { p.key in it.tags && !it.state.isFinished }
        ?: jobs.firstOrNull { p.key in it.tags && it.state == WorkInfo.State.FAILED }
    val paused by packs.paused.collectAsState()
    val (pending, available) = remaining.partition { job(it) != null || it.key in paused }
    DisposableEffect(Unit) { onDispose { vm.dismissPreview() } }
    SettingsSelectionModal(true, str(R.string.voice_packs), "",
        onDismiss = dismiss, fixedHeight = true, readableSurface = true, avoidKeyboard = true,
        dismissOnHandleDrag = true, respectStatusBar = true, topContent = {
            FlowSearchBar(query, { query = it }, Modifier.fillMaxWidth(), str(R.string.voice_search),
                minimumHeight = 48.dp, wrapHint = true)
        }) {
        LazyColumn(contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenCardsSpacing)) {
            item("network") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(settings.voiceWifiOnly, vm::wifiOnly)
                    Text(str(R.string.voice_wifi), color = theme.textSecondary)
                }
                status?.let { Text(str(it), color = theme.textSecondary) }
            }
            if (remaining.isEmpty() && downloaded.isEmpty()) item { Text(str(R.string.blocking_no_matches), color = theme.textSecondary) }
            if (downloaded.isNotEmpty()) item { SectionLabel(R.string.voice_installed, downloaded.size) }
            downloaded.forEach { (p,i) ->
                item(p.preset(i)) {
                    val preset = p.preset(i)
                    val storage = if (p.speakers.size > 1) str(R.string.voice_shared) else Formatter.formatShortFileSize(packs.context,p.unpacked)
                    val playing = speaking && preview == preset
                    val playButton: @Composable () -> Unit = {
                        IconButton(onClick = {
                            vm.stopSpeech()
                            preview = if (playing) null else preset
                            if (!playing) vm.toggleVoicePreview("", preset)
                        }) {
                            val label = str(if (playing) R.string.voice_stop else R.string.voice_preview)
                            Icon(if (playing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                "$label · ${p.speakers[i]} · ${p.family} ${p.name}",
                                tint = if (playing) theme.dangerColor else theme.accent)
                        }
                    }
                    val details = "${p.locale(i).displayName} · $storage\n${p.family} ${p.name}"
                    val hint = if (playing && preparing == preset) "\n" + str(R.string.voice_preparing_preview) else ""
                    SettingsSelectionCard(p.speakers[i], details + hint,
                        active == preset, { vm.selectVoice(preset) },
                        titleMaxLines = Int.MAX_VALUE, descriptionMaxLines = Int.MAX_VALUE,
                        leadingContent = { if (!stackActions) playButton() },
                        trailingContent = {
                            Column {
                                if (stackActions) playButton()
                                VoiceMenu(vm, p, i)
                            }
                        }, showSelectedBorder = true)
                }
            }
            for ((label,list) in listOf(R.string.voice_downloading to pending, R.string.voice_available to available)) {
                if (list.isNotEmpty()) item { SectionLabel(label, list.size) }
                list.forEach { p -> item(p.key) { PackageRow(vm, p, job(p), settings.voiceWifiOnly) } }
            }
        }
    }
}

@Composable
private fun SectionLabel(label: Int, count: Int) {
    Text("${str(label)} · $count", color = LocalFlowTheme.current.textSecondary,
        modifier = Modifier.padding(vertical = 6.dp))
}

@Composable
private fun PackageRow(vm: SoundSettingsViewModel, p: VoicePack, task: WorkInfo?, wifi: Boolean) {
    val packs = vm.voices
    val theme = LocalFlowTheme.current
    val pausedKeys by packs.paused.collectAsState()
    val paused = p.key in pausedKeys
    val active = !paused && task != null && !task.state.isFinished
    val savedBytes by produceState(0L, p.key, paused) {
        value = if (paused) withContext(Dispatchers.IO) {
            packs.partial(p).resolve("archive").length()
        } else 0L
    }
    val bytes = (if (paused) savedBytes else task?.progress?.getLong("bytes", 0) ?: 0L)
        .coerceIn(0L, p.size)
    fun size(n: Long) = Formatter.formatShortFileSize(packs.context, n)
    val phase = when {
        !packs.compatible() -> R.string.voice_device
        paused -> R.string.voice_paused
        task == null -> R.string.voice_available
        task.state == WorkInfo.State.FAILED -> task.outputData.getInt("error", R.string.voice_download_failed)
        task.state == WorkInfo.State.ENQUEUED && wifi -> R.string.voice_waiting
        else -> task.progress.getInt("phase", R.string.voice_queued)
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SettingsDimensions.ModalOptionCardRadius))
        .background(modalOptionBackground()).clickable { expanded = !expanded }
        .padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${p.family} ${p.name}", color = theme.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text("${p.languages()} · ${size(p.size)}", color = theme.textSecondary, fontSize = 13.sp)
        if (expanded || phase == R.string.voice_available) {
            Text(p.speakers.joinToString(), color = theme.textSecondary, fontSize = 13.sp)
        }
        if (expanded) Text("${p.license}\n${p.url}", color = theme.textSecondary, fontSize = 13.sp)
        if (phase != R.string.voice_available) Text(str(phase), color = theme.textSecondary, fontSize = 13.sp)
        if (active || paused) {
            val bar = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(6.dp)
            val track = theme.accent.copy(alpha = .18f)
            if (paused || phase == R.string.voice_downloading) {
                LinearProgressIndicator(progress = { bytes.toFloat() / p.size }, modifier = bar,
                    color = theme.accent, trackColor = track)
                Text("${bytes * 100 / p.size}% · ${size(bytes)} / ${size(p.size)}",
                    color = theme.textSecondary, fontSize = 13.sp)
            } else LinearProgressIndicator(modifier = bar, color = theme.accent, trackColor = track)
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (active || paused) {
                TextButton(onClick = { packs.pause(p, true) }) { Text(str(R.string.voice_cancel), color = theme.dangerColor) }
            }
            if (packs.compatible()) TextButton(onClick = {
                if (active) packs.pause(p, false) else packs.start(p, wifi)
            }) { Text(str(when {
                paused -> R.string.voice_resume
                active -> R.string.voice_pause
                task != null -> R.string.voice_retry
                else -> R.string.voice_download
            }), color = theme.accent) }
        }
    }
}

@Composable
private fun VoiceMenu(vm: SoundSettingsViewModel, p: VoicePack, i: Int) {
    val packs = vm.voices
    val installed by packs.installed.collectAsState()
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableIntStateOf(0) }
    val name = p.speakers[i]
    val theme = LocalFlowTheme.current
    Box {
        IconButton(onClick = { menu = true }) {
            Icon(Icons.Default.MoreVert, str(R.string.voice_more), tint = theme.textSecondary)
        }
        DropdownMenu(menu, { menu = false }) {
            if (p.speakers.indices.any { p.preset(it) !in installed }) {
                DropdownMenuItem({ Text(str(R.string.voice_restore)) }, { menu = false; packs.restore(p) })
            }
            for (option in listOf(R.string.voice_info, R.string.voice_updates, R.string.voice_delete)) {
                DropdownMenuItem({ Text(str(option)) }, { menu = false; dialog = option })
            }
        }
    }
    if (dialog != 0) {
        val deleting = dialog == R.string.voice_delete
        AlertDialog(onDismissRequest = { dialog = 0 }, title = { Text(name) },
            text = { Text(when (dialog) {
                R.string.voice_delete -> str(R.string.voice_confirm, name)
                R.string.voice_updates -> if (packs.latest(p) == p) str(R.string.voice_latest)
                    else "${p.version} → ${packs.latest(p).version} · ${Formatter.formatFileSize(packs.context,packs.latest(p).size)}"
                else -> "${p.family} ${p.name} · ${p.version}\n${p.locale(i).displayName} · ${Formatter.formatFileSize(packs.context,p.unpacked)}\n${p.license}\n${p.url}"
            }, modifier = Modifier.verticalScroll(rememberScrollState())) }, confirmButton = {
                TextButton(onClick = {
                    if (dialog == R.string.voice_updates && packs.latest(p) != p) {
                        packs.start(packs.latest(p), vm.settings.value.voiceWifiOnly)
                    } else if (deleting) {
                        vm.stopSpeech()
                        packs.scope.launch { packs.remove(p,i) }
                    }
                    dialog = 0
                }) { Text(str(when {
                    deleting -> R.string.voice_delete
                    dialog == R.string.voice_updates && packs.latest(p) != p -> R.string.voice_download
                    else -> R.string.voice_ok
                })) }
            }, dismissButton = {
                if (deleting) TextButton(onClick = { dialog = 0 }) { Text(str(R.string.voice_cancel)) }
            })
    }
}
