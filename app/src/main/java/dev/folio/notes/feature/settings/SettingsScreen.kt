package dev.folio.notes.feature.settings

import dev.folio.notes.core.model.AppFont
import dev.folio.notes.design.AppIcons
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import dev.folio.notes.design.AppHaptic
import dev.folio.notes.design.GroupPosition
import dev.folio.notes.design.LocalFolioHaptics
import dev.folio.notes.design.SettingsGroup
import dev.folio.notes.design.FolioAlertDialog
import dev.folio.notes.design.SettingsListItem
import dev.folio.notes.design.SettingsSectionHeader
import dev.folio.notes.app.AppLocales
import androidx.activity.compose.LocalActivity
import dev.folio.notes.design.supportsDynamicColor
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    appearanceStore: AppearanceStore,
    onNavigateBack: () -> Unit,
    onOpenSecurity: (() -> Unit)? = null,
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
            verticalArrangement = Arrangement.spacedBy(LocalFolioSpacing.current.sectionHeaderToContent),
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
            SettingsSectionHeader(title = stringResource(R.string.settings_preview_section), first = true)
            AppearanceLivePreview(settings = settings)

            // Appearance section
            SettingsSectionHeader(title = stringResource(R.string.settings_appearance_section))

            SettingsGroup {
                PreferenceChoice(
                    title = stringResource(R.string.settings_theme_label),
                    description = stringResource(R.string.settings_theme_description),
                    icon = AppIcons.Theme,
                    selected = settings.themeMode,
                    options = ThemeMode.entries,
                    labels = listOf(
                        R.string.settings_theme_system,
                        R.string.settings_theme_light,
                        R.string.settings_theme_dark,
                        R.string.settings_theme_amoled,
                    ),
                    position = GroupPosition.First,
                    onSelect = { scope.launch { appearanceStore.setThemeMode(it) } },
                )
                val dynamicActive = dynamicSupported && settings.useDynamicColor
                SettingsListItem(
                    title = stringResource(R.string.settings_dynamic_color_title),
                    supporting = if (dynamicSupported) stringResource(R.string.settings_dynamic_color_description) else stringResource(R.string.settings_dynamic_color_unavailable),
                    icon = AppIcons.Palette,
                    position = GroupPosition.Middle,
                    enabled = dynamicSupported,
                    checked = dynamicActive,
                    onClick = { scope.launch { appearanceStore.setUseDynamicColor(!dynamicActive) } },
                )
                PreferenceChoice(
                    title = stringResource(R.string.settings_palette_label),
                    description = stringResource(R.string.settings_palette_description),
                    icon = AppIcons.Palette,
                    selected = settings.manualPalette,
                    options = ManualPalette.entries,
                    labels = listOf(R.string.palette_indigo, R.string.palette_green, R.string.palette_rose, R.string.palette_amber),
                    position = GroupPosition.Middle,
                    enabled = !dynamicActive,
                    onSelect = { scope.launch { appearanceStore.setManualPalette(it) } },
                )
                PreferenceChoice(
                    title = stringResource(R.string.settings_font),
                    description = stringResource(R.string.settings_font_description),
                    icon = AppIcons.Title,
                    selected = settings.font,
                    options = AppFont.entries,
                    labels = listOf(R.string.font_folio, R.string.font_system),
                    position = GroupPosition.Last,
                    onSelect = { scope.launch { appearanceStore.setFont(it) } },
                )
            }
            SettingsSectionHeader(title = stringResource(R.string.settings_reading_section))
            SettingsGroup {
                PreferenceChoice(
                    title = stringResource(R.string.settings_layout_label),
                    description = stringResource(R.string.settings_layout_description),
                    icon = AppIcons.GridView,
                    selected = settings.layoutMode,
                    options = LibraryLayoutMode.entries,
                    labels = listOf(R.string.view_grid, R.string.view_list),
                    position = GroupPosition.First,
                    onSelect = { scope.launch { appearanceStore.setLayoutMode(it) } },
                )
                PreferenceChoice(
                    title = stringResource(R.string.settings_density_label),
                    description = stringResource(R.string.settings_density_description),
                    icon = AppIcons.ViewList,
                    selected = settings.density,
                    options = ContentDensity.entries,
                    labels = listOf(R.string.density_comfortable, R.string.density_compact),
                    position = GroupPosition.Last,
                    onSelect = { scope.launch { appearanceStore.setDensity(it) } },
                )
            }
            SettingsSectionHeader(title = stringResource(R.string.settings_editor_section))
            SettingsGroup {
                PreferenceChoice(
                    title = stringResource(R.string.settings_editor_text_size_label),
                    description = stringResource(R.string.settings_editor_text_size_description),
                    icon = AppIcons.Title,
                    selected = settings.editorTextSize,
                    options = EditorTextSize.entries,
                    labels = listOf(R.string.editor_text_small, R.string.editor_text_normal, R.string.editor_text_large),
                    position = GroupPosition.First,
                    onSelect = { scope.launch { appearanceStore.setEditorTextSize(it) } },
                )
                SettingsListItem(
                    title = stringResource(R.string.settings_reset_action),
                    supporting = stringResource(R.string.settings_reset_description),
                    icon = AppIcons.RestartAlt,
                    position = GroupPosition.Last,
                    onClick = { showResetConfirm = true },
                    trailing = { Icon(AppIcons.OpenChoice, null) },
                )
            }

            SettingsSectionHeader(title = stringResource(R.string.settings_accessibility_section))
            SettingsGroup {
                SettingsListItem(
                    title = stringResource(R.string.settings_reduce_motion_title),
                    supporting = stringResource(R.string.settings_reduce_motion_description),
                    icon = AppIcons.ReduceMotion,
                    position = GroupPosition.First,
                    checked = settings.reduceMotion,
                    onClick = { scope.launch { appearanceStore.setReduceMotion(!settings.reduceMotion) } },
                )
                val haptics = LocalFolioHaptics.current
                SettingsListItem(
                    title = stringResource(R.string.settings_haptics_title),
                    supporting = stringResource(R.string.settings_haptics_description),
                    icon = AppIcons.Haptics,
                    position = GroupPosition.Last,
                    checked = settings.hapticsEnabled,
                    // Turning haptics off produces no vibration; turning them on gives one light confirmation.
                    toggleHaptics = false,
                    onClick = {
                        val enable = !settings.hapticsEnabled
                        scope.launch { appearanceStore.setHapticsEnabled(enable) }
                        if (enable) haptics.performBypassingPreference(AppHaptic.ToggleOn)
                    },
                )
            }

            SettingsSectionHeader(title = stringResource(R.string.settings_language_section))
            SettingsGroup {
                val activity = LocalActivity.current
                val currentLanguage = remember(activity) { activity?.let(AppLocales::current) }
                val systemLabel = stringResource(R.string.settings_language_system)
                PreferenceChoice(
                    title = stringResource(R.string.settings_language_title),
                    description = stringResource(R.string.settings_language_description),
                    icon = AppIcons.Language,
                    selected = currentLanguage,
                    options = listOf<String?>(null) + AppLocales.supported,
                    label = { tag -> if (tag == null) systemLabel else AppLocales.nativeName(tag) },
                    position = GroupPosition.Single,
                    onSelect = { tag -> activity?.let { AppLocales.apply(it, tag) } },
                )
            }

            if (onOpenSecurity != null) {
                SettingsSectionHeader(title = stringResource(R.string.settings_security_title))
                SettingsListItem(
                    title = stringResource(R.string.drawer_locked),
                    supporting = stringResource(R.string.settings_security_summary),
                    icon = AppIcons.Lock,
                    position = GroupPosition.Single,
                    onClick = onOpenSecurity,
                    trailing = { Icon(AppIcons.OpenChoice, null) },
                )
            }

            Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showResetConfirm) {
        val haptics = LocalFolioHaptics.current
        FolioAlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = stringResource(R.string.settings_reset_dialog_title),
            icon = AppIcons.RestartAlt,
            text = { Text(text = stringResource(R.string.settings_reset_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        dismiss {
                            haptics.perform(AppHaptic.Confirm)
                            scope.launch {
                                appearanceStore.resetAppearance()
                                snackbarHostState.showSnackbar(resetDoneMessage)
                            }
                        }
                    },
                ) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { dismiss() }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }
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
        shape = RoundedCornerShape(spacing.cardRadius + spacing.screenMargin),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(spacing.screenMargin),
            verticalArrangement = Arrangement.spacedBy(spacing.noteItemGap),
        ) {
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
