package dev.folio.notes.feature.settings

import dev.folio.notes.design.AppIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import dev.folio.notes.design.FolioSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.folio.notes.R
import dev.folio.notes.core.contracts.AppearanceStore
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.ContentDensity
import dev.folio.notes.core.model.EditorTextSize
import dev.folio.notes.core.model.LibraryLayoutMode
import dev.folio.notes.core.model.ManualPalette
import dev.folio.notes.core.model.ThemeMode
import dev.folio.notes.design.LocalFolioSpacing
import dev.folio.notes.design.supportsDynamicColor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    appearanceStore: AppearanceStore,
    onNavigateBack: () -> Unit,
) {
    val settings by appearanceStore.settings.collectAsStateWithLifecycle()
    val loadError by appearanceStore.loadError.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showResetConfirm by remember { mutableStateOf(false) }

    val resetDoneMessage = stringResource(R.string.settings_reset_done)
    val dynamicSupported = supportsDynamicColor()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = AppIcons.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        snackbarHost = { FolioSnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (loadError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = stringResource(R.string.settings_load_error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { scope.launch { appearanceStore.retryLoad() } }) {
                            Text(text = stringResource(R.string.action_retry))
                        }
                    }
                }
            }

            // Live miniature preview
            SettingsSectionHeader(title = stringResource(R.string.settings_preview_section))
            AppearanceLivePreview(settings = settings)

            // Appearance section
            SettingsSectionHeader(title = stringResource(R.string.settings_appearance_section))

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PreferenceChoice(
                    title = stringResource(R.string.settings_theme_label),
                    icon = AppIcons.Theme,
                    selected = settings.themeMode,
                    options = ThemeMode.entries,
                    labels = listOf(R.string.settings_theme_system, R.string.settings_theme_light, R.string.settings_theme_dark),
                    position = GroupPosition.First,
                    onSelect = { scope.launch { appearanceStore.setThemeMode(it) } },
                )
                val dynamicActive = dynamicSupported && settings.useDynamicColor
                PreferenceRow(
                    title = stringResource(R.string.settings_dynamic_color_title),
                    value = if (dynamicSupported) stringResource(
                        R.string.settings_dynamic_color_subtitle, paletteDisplayName(settings.manualPalette),
                    ) else stringResource(R.string.settings_dynamic_color_unavailable),
                    icon = AppIcons.Palette,
                    position = GroupPosition.Middle,
                    enabled = dynamicSupported,
                    onClick = { scope.launch { appearanceStore.setUseDynamicColor(!dynamicActive) } },
                    trailing = { Switch(checked = dynamicActive, onCheckedChange = null, enabled = dynamicSupported) },
                )
                PreferenceChoice(
                    title = stringResource(R.string.settings_palette_label),
                    icon = AppIcons.Palette,
                    selected = settings.manualPalette,
                    options = ManualPalette.entries,
                    labels = listOf(R.string.palette_indigo, R.string.palette_green, R.string.palette_rose, R.string.palette_amber),
                    position = GroupPosition.Last,
                    enabled = !dynamicActive,
                    disabledValue = stringResource(R.string.settings_palette_preserved_hint),
                    onSelect = { scope.launch { appearanceStore.setManualPalette(it) } },
                )
            }
            SettingsSectionHeader(title = stringResource(R.string.settings_reading_section))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PreferenceChoice(
                    title = stringResource(R.string.settings_layout_label),
                    icon = AppIcons.GridView,
                    selected = settings.layoutMode,
                    options = LibraryLayoutMode.entries,
                    labels = listOf(R.string.view_grid, R.string.view_list),
                    position = GroupPosition.First,
                    onSelect = { scope.launch { appearanceStore.setLayoutMode(it) } },
                )
                PreferenceChoice(
                    title = stringResource(R.string.settings_density_label),
                    icon = AppIcons.ViewList,
                    selected = settings.density,
                    options = ContentDensity.entries,
                    labels = listOf(R.string.density_comfortable, R.string.density_compact),
                    position = GroupPosition.Middle,
                    onSelect = { scope.launch { appearanceStore.setDensity(it) } },
                )
                PreferenceChoice(
                    title = stringResource(R.string.settings_editor_text_size_label),
                    icon = AppIcons.Title,
                    selected = settings.editorTextSize,
                    options = EditorTextSize.entries,
                    labels = listOf(R.string.editor_text_small, R.string.editor_text_normal, R.string.editor_text_large),
                    position = GroupPosition.Last,
                    onSelect = { scope.launch { appearanceStore.setEditorTextSize(it) } },
                )
            }

            // Reset appearance button
            FilledTonalButton(
                onClick = { showResetConfirm = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Icon(
                    imageVector = AppIcons.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.settings_reset_action))
            }

            Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(text = stringResource(R.string.settings_reset_dialog_title)) },
            text = { Text(text = stringResource(R.string.settings_reset_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        scope.launch {
                            appearanceStore.resetAppearance()
                            snackbarHostState.showSnackbar(resetDoneMessage)
                        }
                    },
                ) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp),
    )
}

@Composable
private fun AppearanceLivePreview(
    settings: AppearanceSettings,
) {
    val spacing = LocalFolioSpacing.current
    val previewFontSize = when (settings.editorTextSize) {
        EditorTextSize.SMALL -> 13.sp
        EditorTextSize.NORMAL -> 15.sp
        EditorTextSize.LARGE -> 18.sp
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(spacing.noteItemGap),
        ) {
            if (settings.layoutMode == LibraryLayoutMode.GRID) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.noteItemGap),
                ) {
                    PreviewNoteCard(
                        title = stringResource(R.string.settings_preview_note_title),
                        body = stringResource(R.string.settings_preview_note_body),
                        tasksLabel = stringResource(R.string.settings_preview_note_tasks),
                        pinned = true,
                        favorite = true,
                        bodyFontSize = previewFontSize,
                        modifier = Modifier.weight(1f),
                    )
                    PreviewNoteCard(
                        title = stringResource(R.string.scope_unfiled),
                        body = stringResource(R.string.empty_all_title),
                        tasksLabel = null,
                        pinned = false,
                        favorite = false,
                        bodyFontSize = previewFontSize,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                PreviewNoteCard(
                    title = stringResource(R.string.settings_preview_note_title),
                    body = stringResource(R.string.settings_preview_note_body),
                    tasksLabel = stringResource(R.string.settings_preview_note_tasks),
                    pinned = true,
                    favorite = true,
                    bodyFontSize = previewFontSize,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun PreviewNoteCard(
    title: String,
    body: String,
    tasksLabel: String?,
    pinned: Boolean,
    favorite: Boolean,
    bodyFontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalFolioSpacing.current
    Surface(
        color = if (pinned) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        shape = RoundedCornerShape(spacing.cardRadius),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = spacing.cardPaddingHorizontal,
                vertical = spacing.cardPaddingVertical,
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (pinned) {
                    Icon(
                        imageVector = AppIcons.PushPin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                if (favorite) {
                    Icon(
                        imageVector = AppIcons.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = bodyFontSize),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (tasksLabel != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.CheckBox,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = tasksLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun paletteDisplayName(palette: ManualPalette): String =
    when (palette) {
        ManualPalette.INDIGO -> stringResource(R.string.palette_indigo)
        ManualPalette.GREEN -> stringResource(R.string.palette_green)
        ManualPalette.ROSE -> stringResource(R.string.palette_rose)
        ManualPalette.AMBER -> stringResource(R.string.palette_amber)
    }
