package com.flowmessage.ui.screens.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.BuildConfig
import com.flowmessage.R
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.theme.FontRegistry
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.update.FlowProject
import com.flowmessage.update.InstalledApp
import com.flowmessage.update.Transfer
import com.flowmessage.update.TransferError
import com.flowmessage.update.UpdateManager
import com.flowmessage.update.UpdateRelease
import com.flowmessage.update.UpdateResult
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AboutPage(val title: Int) {
    Home(R.string.about_title), Changes(R.string.about_whats_new), Updates(R.string.about_updates),
    Privacy(R.string.about_privacy), Licenses(R.string.about_licenses), Credits(R.string.about_credits)
}

@Composable
internal fun AboutScreen(onBack: () -> Unit, updates: UpdateManager, openUpdates: Boolean = false) {
    val context = LocalContext.current
    val theme = LocalFlowTheme.current
    val state by updates.state.collectAsStateWithLifecycle()
    val installed = updates.installed
    val shareMessage = stringResource(R.string.about_share_message, FlowProject.repoUrl)
    val lexend = remember(context) { FontRegistry.resolveFontFamily(context, "Lexend") }
    val initialPage = if (openUpdates) AboutPage.Updates else AboutPage.Home
    var page by rememberSaveable { mutableStateOf(initialPage) }
    var showUpdateDetails by rememberSaveable { mutableStateOf(openUpdates) }
    var selectedNotice by rememberSaveable { mutableStateOf<String?>(null) }
    fun back() {
        if (selectedNotice != null) selectedNotice = null
        else if (page != initialPage) page = initialPage
        else onBack()
    }
    BackHandler(page != initialPage) { back() }
    val background = if ((!theme.isWallpaperActive && theme.style == SurfaceStyle.SOLID) ||
        theme.style == SurfaceStyle.RETRO) theme.bg else androidx.compose.ui.graphics.Color.Transparent
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = lexend)) {
        Box(Modifier.fillMaxSize().background(background)) {
            SettingsPageLayout(
                title = selectedNotice?.let(::noticeTitle) ?: stringResource(page.title),
                onBack = ::back,
                titleMaxLines = 2
            ) { headerPadding ->
                key(page, selectedNotice) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = headerPadding)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .navigationBarsPadding().padding(top = 8.dp, bottom = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenSectionsSpacing)) {
                            when (page) {
                                AboutPage.Home -> {
                                    AboutIdentity(installed)
                                    DeveloperProfileBanner()
                                    AboutSection(R.string.about_application) {
                                        AboutRow(R.string.about_whats_new, Icons.Outlined.History) { page = AboutPage.Changes }
                                        AboutRow(R.string.about_updates, Icons.Outlined.CloudDownload,
                                            subtitle = state.release?.let { stringResource(R.string.about_version_available, it.metadata.versionName) }) {
                                            page = AboutPage.Updates
                                            if (state.release == null && state.transfer == Transfer.Idle) updates.check()
                                        }
                                        AboutRow(R.string.about_share, Icons.Outlined.Share, last = true) {
                                            openIntent(context, Intent.createChooser(Intent(Intent.ACTION_SEND)
                                                .setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareMessage), null))
                                        }
                                    }
                                    AboutSection(R.string.about_community) {
                                        AboutRow(R.string.about_repository, Icons.Outlined.OpenInNew, external = true) { openUrl(context, FlowProject.repoUrl) }
                                        AboutRow(R.string.about_report_issue, Icons.Outlined.BugReport, external = true) { openUrl(context, FlowProject.bugUrl) }
                                        AboutRow(R.string.about_suggest_feature, Icons.Outlined.Lightbulb, external = true, last = true) { openUrl(context, FlowProject.featureUrl) }
                                    }
                                    AboutSection(R.string.about_legal) {
                                        AboutRow(R.string.about_privacy, Icons.Outlined.Policy) { page = AboutPage.Privacy }
                                        AboutRow(R.string.about_licenses, Icons.Outlined.Description, last = true) { page = AboutPage.Licenses }
                                    }
                                    AboutSection(R.string.about_acknowledgments) {
                                        AboutRow(R.string.about_credits, Icons.Outlined.PersonOutline, last = true) { page = AboutPage.Credits }
                                    }
                                }
                                AboutPage.Changes -> {
                                    DocumentCard(stringResource(R.string.about_version, installed.name, installed.code))
                                    OfflineDocument("about/CHANGELOG.md")
                                }
                                AboutPage.Updates -> UpdatesPanel(updates) { showUpdateDetails = true }
                                AboutPage.Privacy -> {
                                    OfflineDocument("about/PRIVACY.md")
                                    AboutSection(R.string.about_privacy) {
                                        AboutRow(R.string.about_privacy, Icons.Outlined.OpenInNew, external = true, last = true) {
                                            openUrl(context, FlowProject.privacyUrl)
                                        }
                                    }
                                }
                                AboutPage.Licenses -> {
                                    val notice = selectedNotice
                                    if (notice == null) {
                                        DocumentCard(stringResource(R.string.about_project_license))
                                        OfflineDocument("about/THIRD_PARTY_NOTICES.md")
                                        LicenseRows { selectedNotice = it }
                                    } else OfflineDocument(notice, markdown = false)
                                }
                                AboutPage.Credits -> {
                                    DeveloperProfileBanner()
                                    OfflineDocument("about/THIRD_PARTY_NOTICES.md")
                                }
                            }
                        }
                    }
                }
            }
            if (page == AboutPage.Updates) {
                val canDownload = state.transfer in setOf(Transfer.Idle, Transfer.Paused, Transfer.Failed)
                state.release?.let { release ->
                    UpdateDetailsModal(
                        visible = showUpdateDetails && canDownload && state.result != UpdateResult.Checking,
                        release = release,
                        installed = installed,
                        resume = state.transfer == Transfer.Paused,
                        onDismiss = { showUpdateDetails = false },
                        onDownload = updates::download,
                        isMetered = updates::isMetered
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutIdentity(installed: InstalledApp) {
    val context = LocalContext.current
    val theme = LocalFlowTheme.current
    val icon = remember(context) { context.packageManager.getApplicationIcon(context.applicationInfo).toBitmap(192, 192).asImageBitmap() }
    val copyLabel = stringResource(R.string.about_copy_diagnostics)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(icon, null, Modifier.size(72.dp))
        Text(stringResource(R.string.about_app_name), color = theme.textPrimary,
            fontSize = scaledSp(24f), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(stringResource(R.string.about_tagline), color = theme.textSecondary, textAlign = TextAlign.Center)
        Text(stringResource(R.string.about_version, installed.name, installed.code), color = theme.textSecondary,
            textAlign = TextAlign.Center, modifier = Modifier.combinedClickable(
                onClick = {},
                onLongClickLabel = copyLabel,
                onLongClick = {
                    val diagnostics = listOf(
                        "Flow Message ${installed.name} (${installed.code})",
                        "Distribution: ${BuildConfig.DISTRIBUTION}",
                        "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                        "Device: ${Build.MANUFACTURER} ${Build.MODEL}"
                    ) + listOfNotNull(BuildConfig.BUILD_COMMIT.takeIf(String::isNotBlank)?.let { "Build: $it" })
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText("Flow Message diagnostics", diagnostics.joinToString("\n")))
                    Toast.makeText(context, R.string.about_diagnostics_copied, Toast.LENGTH_SHORT).show()
                }
            ).padding(9.dp))
    }
}

@Composable
private fun DeveloperProfileBanner() {
    val context = LocalContext.current
    val theme = LocalFlowTheme.current
    val url = "https://github.com/${FlowProject.owner}"
    val shape = RoundedCornerShape(SettingsDimensions.SectionCardRadius)
    val linkLabel = stringResource(R.string.about_github_profile)
    Row(
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(shape)
            .background(theme.collectionColors?.card ?: theme.surfaceSolid)
            .border(1.dp, theme.border, shape)
            .clickable(role = Role.Button, onClickLabel = linkLabel) { openUrl(context, url) }
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.about_axeon_github_avatar),
            contentDescription = null,
            modifier = Modifier.size(54.dp).clip(CircleShape),
            contentScale = ContentScale.Crop
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(R.string.about_credit_label), color = theme.textSecondary, fontSize = scaledSp(12f))
            Text(FlowProject.developer, color = theme.textPrimary, fontSize = scaledSp(22f), fontWeight = FontWeight.Bold)
            Text("@${FlowProject.owner}", color = theme.textSecondary, fontSize = scaledSp(14f))
            Text(stringResource(R.string.about_copyright, FlowProject.copyrightYear),
                color = theme.textSecondary, fontSize = scaledSp(12f))
        }
        AppIcon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = theme.textSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun AboutSection(title: Int, content: @Composable () -> Unit) {
    SettingsSectionCard(title = stringResource(title), contentPadding = PaddingValues(vertical = 4.dp)) { content() }
}

@Composable
private fun AboutRow(title: Int, icon: ImageVector, subtitle: String? = null, external: Boolean = false,
                     last: Boolean = false, action: () -> Unit) {
    val theme = LocalFlowTheme.current
    SettingsRow(stringResource(title), subtitle = subtitle, icon = icon, showDivider = !last,
        onClick = action, trailingContent = if (external) {
            { AppIcon(Icons.Outlined.OpenInNew, null, tint = theme.textSecondary, modifier = Modifier.size(18.dp)) }
        } else null)
}

@Composable
internal fun AboutUpdateIndicator() {
    val theme = LocalFlowTheme.current
    val label = stringResource(R.string.about_update_available)
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(theme.accent, CircleShape).semantics { contentDescription = label })
        AppIcon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = theme.textSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun UpdatesPanel(updates: UpdateManager, onShowDetails: () -> Unit) {
    val context = LocalContext.current
    val theme = LocalFlowTheme.current
    val state by updates.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val release = state.release
    val installer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        updates.installationReturned(it.resultCode)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { updates.permissionReturned() }
    AboutSection(R.string.about_updates) {
        SettingsRow(
            title = stringResource(R.string.about_updates),
            subtitle = state.release?.takeIf { state.result == UpdateResult.Available }?.let {
                stringResource(R.string.about_version_available, it.metadata.versionName)
            } ?: stringResource(state.result.label()),
            icon = Icons.Outlined.Update,
            onClick = {
                updates.check()
                onShowDetails()
            },
            trailingContent = if (state.result == UpdateResult.Checking) {
                { CircularProgressIndicator(Modifier.size(18.dp), color = theme.accent, strokeWidth = 2.dp) }
            } else null,
            enabled = state.result != UpdateResult.Checking && state.transfer !in setOf(
                Transfer.Downloading, Transfer.Verifying, Transfer.VerifyingInstall, Transfer.Installing),
            showDivider = FlowProject.githubUpdates
        )
        if (FlowProject.githubUpdates) {
            SettingsRow(stringResource(R.string.about_auto_update),
                subtitle = stringResource(R.string.about_auto_update_summary),
                type = SettingsRowType.TOGGLE, isEnabled = state.automatic,
                onToggle = updates::setAutomatic, showDivider = false)
        }
    }
    if (release != null || state.transfer != Transfer.Idle) {
        AboutSection(R.string.about_update_details) {
            when (state.transfer) {
                Transfer.Downloading, Transfer.Verifying -> {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text(stringResource(if (state.transfer == Transfer.Verifying) R.string.about_update_verifying else R.string.about_update_downloading),
                            color = theme.textPrimary)
                        val total = state.total
                        if (total == null) LinearProgressIndicator(Modifier.fillMaxWidth(), color = theme.accent)
                        else LinearProgressIndicator({ (state.downloaded.toFloat() / total).coerceIn(0f, 1f) },
                            Modifier.fillMaxWidth(), color = theme.accent)
                        if (total != null) Text(stringResource(R.string.about_update_progress,
                            Formatter.formatFileSize(context, state.downloaded), Formatter.formatFileSize(context, total)), color = theme.textSecondary)
                        else Text(Formatter.formatFileSize(context, state.downloaded), color = theme.textSecondary)
                    }
                    AboutRow(R.string.about_cancel_download, Icons.Outlined.CloudDownload, last = true) { updates.cancelDownload() }
                }
                Transfer.Ready -> AboutRow(R.string.about_install_update, Icons.Outlined.Update,
                    subtitle = stringResource(state.error?.label() ?: R.string.about_update_ready), last = true) {
                    scope.launch {
                        try {
                            val intent = updates.installationIntent() ?: return@launch
                            if (intent.action == Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) context.startActivity(intent)
                            else installer.launch(intent)
                        } catch (_: ActivityNotFoundException) { updates.cannotLaunchInstaller() }
                        catch (_: SecurityException) { updates.cannotLaunchInstaller() }
                        catch (_: IllegalArgumentException) { updates.cannotLaunchInstaller() }
                    }
                }
                Transfer.VerifyingInstall -> SettingsRow(stringResource(R.string.about_update_verifying),
                    type = SettingsRowType.VALUE, showDivider = false)
                Transfer.AwaitingPermission -> SettingsRow(stringResource(R.string.about_update_allow_installs),
                    type = SettingsRowType.VALUE, showDivider = false)
                Transfer.Installing -> SettingsRow(stringResource(R.string.about_installing),
                    type = SettingsRowType.VALUE, showDivider = false)
                Transfer.Paused, Transfer.Failed -> if (release != null) {
                    AboutRow(if (state.transfer == Transfer.Paused) R.string.about_update_resume else R.string.about_update_download,
                        Icons.Outlined.CloudDownload, subtitle = state.error?.let { stringResource(it.label()) },
                        last = true, action = onShowDetails)
                }
                Transfer.Idle -> if (release != null) {
                    AboutRow(R.string.about_update_details, Icons.Outlined.CloudDownload, last = true, action = onShowDetails)
                }
            }
        }
    }
    AboutSection(R.string.about_github_releases) {
        AboutRow(R.string.about_update_view_release, Icons.Outlined.OpenInNew, external = true, last = true) {
            openUrl(context, release?.pageUrl ?: FlowProject.releasesUrl)
        }
    }
}

@Composable
private fun UpdateDetailsModal(
    visible: Boolean,
    release: UpdateRelease,
    installed: InstalledApp,
    resume: Boolean,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    isMetered: () -> Boolean
) {
    val context = LocalContext.current
    val theme = LocalFlowTheme.current
    val size = Formatter.formatFileSize(context, release.metadata.apkSize)
    val notesScroll = rememberScrollState()
    var confirmMetered by rememberSaveable(release.metadata.sha256) { mutableStateOf(false) }
    SettingsSelectionModal(
        visible = visible,
        title = stringResource(R.string.about_update_available),
        subtitle = "${installed.name} → ${release.metadata.versionName}",
        icon = Icons.Outlined.Update,
        maxSheetHeight = 600.dp,
        onDismiss = {
            confirmMetered = false
            onDismiss()
        },
        bottomContent = {
            Column(
                Modifier.padding(horizontal = SettingsDimensions.ModalHorizontalPadding).padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsModalActionCard(
                    stringResource(if (resume) R.string.about_update_resume else R.string.about_update_download),
                    description = if (confirmMetered) stringResource(R.string.about_update_metered, size) else null
                ) {
                    if (isMetered() && !confirmMetered) {
                        confirmMetered = true
                    } else {
                        confirmMetered = false
                        onDismiss()
                        onDownload()
                    }
                }
                SettingsModalActionCard(stringResource(R.string.cancel)) {
                    confirmMetered = false
                    onDismiss()
                }
            }
        }
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(notesScroll)
                .padding(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                listOf(stringResource(R.string.about_update_stable), size).joinToString(" · "),
                color = theme.textSecondary
            )
            MarkdownContent(release.notes)
        }
    }
}

@Composable
internal fun UpgradeNotice(updates: UpdateManager) {
    val context = LocalContext.current
    val version = updates.installed
    val changes by produceState("", version.name) {
        value = withContext(Dispatchers.IO) {
            runCatching { readAboutDocument(context, "about/CHANGELOG.md") }.getOrDefault("")
        }
    }
    val installedNotes = remember(changes, version.name) {
        changes.lineSequence().dropWhile {
            !it.removePrefix("## ").removePrefix("[").startsWith(version.name) || !it.startsWith("## ")
        }.drop(1).takeWhile { !it.startsWith("## ") }.joinToString("\n").trim()
    }
    SettingsSelectionModal(true, stringResource(R.string.about_upgraded),
        stringResource(R.string.about_version, version.name, version.code), onDismiss = updates::dismissUpgrade,
        maxSheetHeight = 600.dp,
        bottomContent = {
            SettingsModalActionCard(
                stringResource(R.string.about_continue),
                modifier = Modifier.padding(horizontal = SettingsDimensions.ModalHorizontalPadding).padding(top = 8.dp),
                onClick = updates::dismissUpgrade
            )
        }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = SettingsDimensions.ModalHorizontalPadding)
        ) {
            if (installedNotes.isBlank()) Text(stringResource(R.string.about_upgraded_more), color = LocalFlowTheme.current.textSecondary)
            else MarkdownContent(installedNotes)
        }
    }
}

@Composable
private fun OfflineDocument(path: String, markdown: Boolean = true) {
    val context = LocalContext.current
    val unavailable = stringResource(R.string.about_document_unavailable)
    val document by produceState<String?>(null, path, unavailable) {
        value = withContext(Dispatchers.IO) {
            runCatching { readAboutDocument(context, path) }.getOrDefault(unavailable)
        }
    }
    document?.let { text ->
        SettingsGroupCard {
            if (markdown) MarkdownContent(text)
            else Text(text, color = LocalFlowTheme.current.textPrimary, fontSize = scaledSp(13f))
        }
    }
}

@Composable
private fun DocumentCard(text: String) {
    SettingsGroupCard { Text(text, color = LocalFlowTheme.current.textPrimary) }
}

private val markdownLink = Regex("""\[([^\]]+)]\(([^)]+)\)""")

@Composable
private fun MarkdownContent(content: String) {
    val context = LocalContext.current
    val theme = LocalFlowTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        content.lineSequence().filter(String::isNotBlank).forEach { raw ->
            val line = raw.trim()
            if (line.matches(Regex("[| :\\-]+"))) return@forEach
            val heading = line.startsWith("#") && ' ' in line
            val value = when {
                heading -> line.substringAfter(' ')
                line.startsWith("- ") || line.startsWith("* ") -> "• ${line.drop(2)}"
                line.startsWith("|") -> line.trim('|').split('|').joinToString("  ·  ") { it.trim() }
                else -> line
            }.replace("**", "").replace("`", "")
            val annotated = buildAnnotatedString {
                var previous = 0
                for (link in markdownLink.findAll(value)) {
                    append(value.substring(previous, link.range.first))
                    val url = link.groupValues[2]
                    if (Uri.parse(url).scheme == "https") {
                        withLink(LinkAnnotation.Url(url, TextLinkStyles(style = SpanStyle(color = theme.accent))) {
                            openUrl(context, url)
                        }) { append(link.groupValues[1]) }
                    } else append(link.groupValues[1])
                    previous = link.range.last + 1
                }
                append(value.substring(previous))
            }
            Text(annotated, color = if (heading) theme.textPrimary else theme.textSecondary,
                fontWeight = if (heading) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = scaledSp(if (heading) 16f else 14f))
        }
    }
}

@Composable
private fun LicenseRows(open: (String) -> Unit) {
    val context = LocalContext.current
    val notices by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) {
            val bundles = context.assets.list("fonts").orEmpty().filter { it.endsWith("-OFL.txt") }.map { "fonts/$it" } +
                context.assets.list("licenses").orEmpty().map { "licenses/$it" }
            val dependencies = runCatching { ZipFile(context.applicationInfo.sourceDir).use { apk ->
                apk.entries().asSequence().filter {
                    !it.isDirectory && it.size in 1..128_000 && it.name.startsWith("META-INF/") &&
                        (it.name.substringAfterLast('/').startsWith("LICENSE", true) ||
                            it.name.substringAfterLast('/').startsWith("NOTICE", true))
                }.map { "apk:${it.name}" }.distinct().sorted().toList()
            } }.getOrDefault(emptyList())
            bundles.sorted() + dependencies
        }
    }
    if (notices.isNotEmpty()) AboutSection(R.string.about_packaged_notices) {
        notices.forEachIndexed { index, path ->
            SettingsRow(noticeTitle(path), icon = Icons.Outlined.Description, showDivider = index < notices.lastIndex,
                onClick = { open(path) })
        }
    }
}

private fun noticeTitle(path: String): String {
    val file = path.substringAfterLast('/')
    return if (path.startsWith("apk:") && path.count { it == '/' } > 1) {
        "${path.substringBeforeLast('/').substringAfterLast('/')} · $file"
    } else file.removeSuffix(".txt")
}

private fun readAboutDocument(context: Context, path: String): String {
    val text = if (path.startsWith("apk:")) {
        ZipFile(context.applicationInfo.sourceDir).use { apk ->
            val entry = requireNotNull(apk.getEntry(path.removePrefix("apk:")))
            require(entry.size in 1..128_000)
            apk.getInputStream(entry).bufferedReader().use { it.readText() }
        }
    } else context.assets.open(path).bufferedReader().use { it.readText() }
    return text
}

private fun openUrl(context: Context, url: String) {
    val uri = Uri.parse(url)
    if (uri.scheme == "https" && uri.host != null) openIntent(context, Intent(Intent.ACTION_VIEW, uri))
}

private fun openIntent(context: Context, intent: Intent) {
    try { context.startActivity(intent) }
    catch (_: ActivityNotFoundException) { Toast.makeText(context, R.string.about_link_unavailable, Toast.LENGTH_SHORT).show() }
    catch (_: SecurityException) { Toast.makeText(context, R.string.about_link_unavailable, Toast.LENGTH_SHORT).show() }
}

private fun UpdateResult.label() = when (this) {
    UpdateResult.Idle -> R.string.about_updates
    UpdateResult.Checking -> R.string.about_update_checking
    UpdateResult.UpToDate -> R.string.about_update_current
    UpdateResult.Available -> R.string.about_update_available
    UpdateResult.Offline -> R.string.about_update_offline
    UpdateResult.Unavailable -> R.string.about_update_unavailable
    UpdateResult.RateLimited -> R.string.about_update_rate_limit
    UpdateResult.NoRelease -> R.string.about_update_no_release
    UpdateResult.InvalidMetadata -> R.string.about_update_unverified
    UpdateResult.Incompatible -> R.string.about_update_incompatible
    UpdateResult.NotConfigured -> R.string.about_update_not_configured
}

private fun TransferError.label() = when (this) {
    TransferError.Storage -> R.string.about_update_no_space
    TransferError.Interrupted -> R.string.about_update_interrupted
    TransferError.Invalid -> R.string.about_update_invalid_apk
    TransferError.Permission -> R.string.about_update_allow_installs
    TransferError.Installer -> R.string.about_update_installer_error
}
