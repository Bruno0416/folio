package dev.folio.notes.feature.about

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.folio.notes.BuildConfig
import dev.folio.notes.R
import dev.folio.notes.design.AppIcons
import dev.folio.notes.design.LocalFolioSpacing
import dev.folio.notes.design.SettingsGeometry
import dev.folio.notes.design.SettingsGroup
import dev.folio.notes.design.SettingsListItem
import dev.folio.notes.design.SettingsSectionHeader
import dev.folio.notes.design.rememberFolioMotion
import dev.folio.notes.design.shapedClickable
import kotlinx.coroutines.launch

/** Sheets opened from About. Saved by name so they survive rotation. */
internal enum class AboutSheet { Storage, PrivateSecurity, Permissions, Credits }

/** One row of an About section. */
private data class AboutRow(
    val title: Int,
    val supporting: Int?,
    val icon: ImageVector,
    val external: Boolean,
    val onClick: () -> Unit,
)

/**
 * About Folio. Static content only, so there is no ViewModel: sections reuse the Settings rows and
 * geometry, sheets explain storage, private notes and permissions, and gated links stay hidden
 * until [AboutLinks] allows them.
 */
@Composable
fun AboutScreen(
    onNavigateBack: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenProjectLicense: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }

    fun message(text: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text, duration = SnackbarDuration.Short)
        }
    }

    fun openLink(url: String) {
        if (!openExternalLink(context, url)) message(resources.getString(R.string.about_link_failed))
    }

    val privacy = listOf(
        AboutRow(R.string.about_privacy_policy, R.string.about_privacy_policy_summary, AppIcons.PrivacyPolicy, false, onOpenPrivacyPolicy),
        AboutRow(R.string.about_storage, R.string.about_storage_summary, AppIcons.Storage, false) { sheet = AboutSheet.Storage.name },
        AboutRow(R.string.about_private_security, R.string.about_private_security_summary, AppIcons.PrivateSecurity, false) {
            sheet = AboutSheet.PrivateSecurity.name
        },
        AboutRow(R.string.about_permissions, R.string.about_permissions_summary, AppIcons.Permissions, false) {
            sheet = AboutSheet.Permissions.name
        },
    )
    val legal = AboutLegalRow.entries.map { row ->
        when (row) {
            AboutLegalRow.OpenSourceLicenses ->
                AboutRow(R.string.about_licenses, R.string.about_licenses_summary, AppIcons.Licenses, false, onOpenLicenses)
            AboutLegalRow.Credits ->
                AboutRow(R.string.about_credits, R.string.about_credits_summary, AppIcons.Credits, false) { sheet = AboutSheet.Credits.name }
            AboutLegalRow.ProjectLicense ->
                AboutRow(R.string.about_license, R.string.about_project_license_short, AppIcons.License, false, onOpenProjectLicense)
        }
    }
    val project = buildList {
        add(AboutRow(R.string.about_github_repository, null, AppIcons.SourceCode, true) { openLink(AboutLinks.REPOSITORY) })
        if (AboutLinks.ISSUES_AND_RELEASES_PUBLISHED) {
            add(AboutRow(R.string.about_report_issue, null, AppIcons.ReportIssue, true) { openLink(AboutLinks.ISSUES) })
            add(AboutRow(R.string.about_release_notes, null, AppIcons.ReleaseNotes, true) { openLink(AboutLinks.RELEASES) })
        }
    }

    AboutScaffold(stringResource(R.string.about_title), onNavigateBack, snackbarHostState) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LocalFolioSpacing.current.screenMargin),
            verticalArrangement = Arrangement.spacedBy(LocalFolioSpacing.current.sectionHeaderToContent),
        ) {
            AboutHeader(onCopied = { message(resources.getString(R.string.about_version_copied)) })
            AboutSection(R.string.about_section_privacy, privacy, first = true)
            AboutSection(R.string.about_section_legal, legal)
            AboutSection(R.string.about_section_project, project)
            Spacer(Modifier.height(16.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }

    val current = sheet?.let { name -> AboutSheet.entries.firstOrNull { it.name == name } }
    if (current != null) {
        AboutInfoSheet(current, onDismiss = { sheet = null }, onLink = ::openLink)
    }
}

@Composable
private fun AboutSection(title: Int, rows: List<AboutRow>, first: Boolean = false) {
    // A section whose rows are all gated off disappears with its heading.
    if (rows.isEmpty()) return
    SettingsSectionHeader(stringResource(title), first = first)
    SettingsGroup {
        rows.forEachIndexed { index, row ->
            val external = row.external
            SettingsListItem(
                title = stringResource(row.title),
                supporting = row.supporting?.let { stringResource(it) },
                icon = row.icon,
                position = SettingsGeometry.position(index, rows.size),
                onClick = row.onClick,
                trailing = {
                    Icon(
                        imageVector = if (external) AppIcons.OpenExternal else AppIcons.OpenChoice,
                        contentDescription = if (external) stringResource(R.string.about_opens_browser) else null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
        }
    }
}

/** Mark, name, version, tagline and author. A long press on the version copies the build label. */
@Composable
internal fun AboutHeader(onCopied: () -> Unit) {
    val context = LocalContext.current
    val motion = rememberFolioMotion()
    // Reduced and Disabled motion start visible, so the header lands at once.
    val visible = remember { MutableTransitionState(motion.reduced).apply { targetState = true } }
    val review = AboutVersion.isReview(BuildConfig.APPLICATION_ID, BuildConfig.BUILD_TYPE)
    val version = if (review) {
        stringResource(R.string.about_version_review, BuildConfig.VERSION_NAME)
    } else {
        stringResource(R.string.about_version, BuildConfig.VERSION_NAME)
    }
    val copyLabel = stringResource(R.string.about_copy_version)
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedVisibility(
            visibleState = visible,
            enter = motion.enter { fadeIn(motion.effects()) + scaleIn(motion.spatial(), initialScale = 0.88f) },
        ) {
            // Decorative: the name below carries the identity for screen readers.
            Image(painterResource(R.drawable.folio_mark), contentDescription = null, modifier = Modifier.size(96.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = version,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(top = 2.dp)
                .shapedClickable(
                    shape = RoundedCornerShape(SettingsGeometry.IconRadius),
                    role = null,
                    onLongClickLabel = copyLabel,
                    onLongClick = {
                        copyVersion(context)
                        onCopied()
                    },
                    onClick = {},
                )
                .padding(horizontal = 12.dp, vertical = 12.dp),
        )
        Text(
            text = stringResource(R.string.about_tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.about_by, AboutLinks.DEVELOPER),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

private fun copyVersion(context: Context) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val text = AboutVersion.clipboardText(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong())
    clipboard.setPrimaryClip(ClipData.newPlainText("Folio", text))
}
