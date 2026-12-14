package dev.folio.notes.feature.about

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.folio.notes.R
import dev.folio.notes.design.AppIcons
import dev.folio.notes.design.FolioEmptyState
import dev.folio.notes.design.FolioLoadingState
import dev.folio.notes.design.LocalFolioSpacing
import dev.folio.notes.design.SettingsGeometry
import dev.folio.notes.design.SettingsListItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Loads a raw text resource off the main thread; null when it is missing or unreadable. */
private suspend fun Resources.readRaw(id: Int): String? = withContext(Dispatchers.IO) {
    runCatching { openRawResource(id).bufferedReader().use { it.readText() } }.getOrNull()
}

/** Loads the license catalog off the main thread. */
internal suspend fun Resources.loadLicenseCatalog(): List<LicensedComponent> =
    readRaw(R.raw.third_party_licenses)?.let { withContext(Dispatchers.Default) { LicenseCatalog.parse(it) } }.orEmpty()

/** Privacy policy rendered from the bundled Markdown. The policy is written in English only. */
@Composable
fun PrivacyPolicyScreen(onNavigateBack: () -> Unit) {
    val resources = LocalResources.current
    var blocks by remember { mutableStateOf<List<DocumentBlock>?>(null) }
    LaunchedEffect(resources) {
        val text = resources.readRaw(R.raw.privacy_policy).orEmpty()
        blocks = withContext(Dispatchers.Default) { DocumentMarkdown.parse(text) }
    }
    val english = LocalConfiguration.current.locales[0].language == "en"
    AboutScaffold(stringResource(R.string.about_privacy_policy), onNavigateBack, remember { SnackbarHostState() }) { padding ->
        val loaded = blocks
        if (loaded == null) {
            FolioLoadingState(Modifier.fillMaxSize().padding(padding))
            return@AboutScaffold
        }
        SelectionContainer(Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = LocalFolioSpacing.current.screenMargin + 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!english) {
                    Text(
                        stringResource(R.string.about_document_english_only),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                loaded.forEach { DocumentBlockText(it) }
                Spacer(Modifier.height(16.dp))
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}

@Composable
private fun DocumentBlockText(block: DocumentBlock) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    when (block) {
        is DocumentBlock.Heading -> Text(
            inlineText(block.text),
            style = when (block.level) {
                1 -> type.headlineSmall
                2 -> type.titleLarge
                else -> type.titleMedium
            },
            color = colors.onSurface,
            modifier = Modifier.padding(top = if (block.level == 1) 0.dp else 8.dp).semantics { heading() },
        )
        is DocumentBlock.Paragraph -> Text(inlineText(block.text), style = type.bodyLarge, color = colors.onSurfaceVariant)
        is DocumentBlock.Bullet -> Row(Modifier.padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("•", style = type.bodyLarge, color = colors.primary)
            Text(inlineText(block.text), style = type.bodyLarge, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
        }
    }
}

private fun inlineText(text: String) = buildAnnotatedString {
    DocumentMarkdown.inline(text).forEach { span ->
        if (span.bold) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(span.text) } else append(span.text)
    }
}

/**
 * Folio's own licence, read offline from the bundled copy of the root LICENSE file. The GPL is
 * plain text, so it is shown verbatim in a monospace face, one paragraph per block, always left to
 * right because the official text is English. Titles and numbered sections are marked as headings
 * so screen readers can move between them.
 */
@Composable
fun ProjectLicenseScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var paragraphs by remember { mutableStateOf<List<PlainParagraph>?>(null) }
    LaunchedEffect(resources) {
        val text = resources.readRaw(R.raw.project_license).orEmpty()
        paragraphs = withContext(Dispatchers.Default) { PlainTextDocument.paragraphs(text) }
    }
    val english = LocalConfiguration.current.locales[0].language == "en"
    AboutScaffold(stringResource(R.string.about_license), onNavigateBack, snackbarHostState) { padding ->
        val loaded = paragraphs
        if (loaded == null) {
            FolioLoadingState(Modifier.fillMaxSize().padding(padding))
            return@AboutScaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LocalFolioSpacing.current.screenMargin),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SelectionContainer {
                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.about_project_license_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.about_project_license_identifier, ProjectLicense.SPDX),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(R.string.about_project_license_copyright),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!english) {
                        Text(
                            stringResource(R.string.about_document_english_only),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            SettingsListItem(
                title = stringResource(R.string.about_project_license_online),
                supporting = ProjectLicense.OFFICIAL_URL.removePrefix("https://"),
                icon = AppIcons.Language,
                position = dev.folio.notes.design.GroupPosition.Single,
                onClick = {
                    if (!openExternalLink(context, ProjectLicense.OFFICIAL_URL)) {
                        scope.launch {
                            snackbarHostState.showSnackbar(resources.getString(R.string.about_link_failed), duration = SnackbarDuration.Short)
                        }
                    }
                },
                trailing = {
                    Icon(
                        AppIcons.OpenExternal,
                        contentDescription = stringResource(R.string.about_opens_browser),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
            // The official text is English: keep it left to right even in Arabic.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                SelectionContainer {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            textDirection = TextDirection.Ltr,
                        )
                        loaded.forEach { paragraph ->
                            Text(
                                paragraph.text,
                                style = if (paragraph.heading) style.copy(fontWeight = FontWeight.SemiBold) else style,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = if (paragraph.heading) Modifier.semantics { heading() } else Modifier,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

/** Alphabetical list of third-party components. */
@Composable
fun LicensesScreen(onNavigateBack: () -> Unit, onOpenComponent: (String) -> Unit) {
    val resources = LocalResources.current
    var components by remember { mutableStateOf<List<LicensedComponent>?>(null) }
    LaunchedEffect(resources) { components = resources.loadLicenseCatalog() }
    AboutScaffold(stringResource(R.string.about_licenses), onNavigateBack, remember { SnackbarHostState() }) { padding ->
        val loaded = components
        when {
            loaded == null -> FolioLoadingState(Modifier.fillMaxSize().padding(padding))
            loaded.isEmpty() -> FolioEmptyState(
                icon = AppIcons.Licenses,
                title = stringResource(R.string.about_licenses_empty),
                subtitle = null,
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = LocalFolioSpacing.current.screenMargin,
                    end = LocalFolioSpacing.current.screenMargin,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(SettingsGeometry.RowGap),
            ) {
                itemsIndexed(loaded, key = { _, c -> c.id }) { index, component ->
                    SettingsListItem(
                        title = component.name,
                        supporting = listOf(component.version, component.licenseName).filter { it.isNotBlank() }.joinToString(" · "),
                        icon = AppIcons.Licenses,
                        position = SettingsGeometry.position(index, loaded.size),
                        onClick = { onOpenComponent(component.id) },
                        trailing = {
                            Icon(AppIcons.OpenChoice, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                    )
                }
            }
        }
    }
}

/** Metadata, project link and full licence text for one component. */
@Composable
fun LicenseDetailScreen(componentId: String, onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var component by remember { mutableStateOf<LicensedComponent?>(null) }
    var licenseText by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(componentId) {
        val found = resources.loadLicenseCatalog().firstOrNull { it.id == componentId }
        component = found
        licenseText = found?.licenseResource?.let { name ->
            @Suppress("DiscouragedApi") // Names come from the bundled catalog, not from R.
            val id = resources.getIdentifier(name, "raw", context.packageName)
            if (id != 0) resources.readRaw(id) else null
        }
        loaded = true
    }
    val title = component?.name ?: stringResource(R.string.about_licenses)
    AboutScaffold(title, onNavigateBack, snackbarHostState) { padding ->
        val item = component
        if (!loaded) {
            FolioLoadingState(Modifier.fillMaxSize().padding(padding))
            return@AboutScaffold
        }
        if (item == null) {
            FolioEmptyState(AppIcons.Licenses, stringResource(R.string.about_licenses_empty), null, Modifier.fillMaxSize().padding(padding))
            return@AboutScaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LocalFolioSpacing.current.screenMargin),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SelectionContainer {
                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        R.string.about_license_version to item.version,
                        R.string.about_license_author to item.author,
                        R.string.about_license_license to listOf(item.licenseName, item.spdx).filter { it.isNotBlank() }.distinct().joinToString(" · "),
                    ).filter { it.second.isNotBlank() }.forEach { (label, value) ->
                        Text(stringResource(label, value), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (item.copyright.isNotBlank()) {
                        Text(item.copyright, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (item.url.isNotBlank()) {
                SettingsListItem(
                    title = stringResource(R.string.about_license_website),
                    supporting = item.url.removePrefix("https://"),
                    icon = AppIcons.Language,
                    position = dev.folio.notes.design.GroupPosition.Single,
                    onClick = {
                        if (!openExternalLink(context, item.url)) {
                            scope.launch {
                                snackbarHostState.showSnackbar(resources.getString(R.string.about_link_failed), duration = SnackbarDuration.Short)
                            }
                        }
                    },
                    trailing = {
                        Icon(
                            AppIcons.OpenExternal,
                            contentDescription = stringResource(R.string.about_opens_browser),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                )
            }
            val text = licenseText
            if (text != null) {
                SelectionContainer {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}
