package dev.folio.notes.feature.library

import dev.folio.notes.core.model.LibraryCounts
import dev.folio.notes.feature.reminders.ui.earlyIntervalLabel
import dev.folio.notes.feature.reminders.ui.ReminderPickerSheet
import dev.folio.notes.design.AppIcons
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.bruno0416.motion.MotionNavigation
import io.github.bruno0416.motion.MotionPreset
import io.github.bruno0416.motion.rememberMotionSpec
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import dev.folio.notes.design.FolioMenu
import dev.folio.notes.design.FolioMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import dev.folio.notes.design.FolioSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.folio.notes.R
import dev.folio.notes.core.contracts.ReminderService
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.Folder
import dev.folio.notes.core.model.FolderWithCount
import dev.folio.notes.core.model.LibraryContentState
import dev.folio.notes.core.model.LibraryLayoutMode
import dev.folio.notes.core.model.NoteScope
import dev.folio.notes.core.model.NoteSummary
import dev.folio.notes.core.model.ReminderScheduleState
import dev.folio.notes.design.ExpressiveSegmentedGroup
import dev.folio.notes.design.FolioDateTimeFormatter
import dev.folio.notes.design.FolioEmptyState
import dev.folio.notes.design.FolioLoadingState
import dev.folio.notes.design.LocalFolioSpacing
import dev.folio.notes.design.SegmentedOption
import kotlinx.coroutines.launch

private sealed interface LibraryRowItem {
    val key: String

    data class Header(
        override val key: String,
        val title: String,
    ) : LibraryRowItem

    data class NoteItem(
        val note: NoteSummary,
    ) : LibraryRowItem {
        override val key: String get() = note.id
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    appearanceSettings: AppearanceSettings,
    reminderService: ReminderService,
    clock: FolioClock,
    snackbarHostState: SnackbarHostState,
    onCreateNewNote: (folderId: String?, isFavorite: Boolean) -> Unit,
    onOpenNote: (noteId: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLocked: () -> Unit = {},
    onLockNote: (String) -> Unit = {},
) {
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val currentScope by viewModel.currentScope.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isSearchActive by viewModel.isSearchActive.collectAsStateWithLifecycle()
    val libraryContent by viewModel.contentState.collectAsStateWithLifecycle()
    val searchResult by viewModel.searchResult.collectAsStateWithLifecycle()
    val filtered = isSearchActive && searchQuery.isNotBlank()
    val contentState = if (filtered) {
        searchResult?.takeIf { it.scope == currentScope && it.query == searchQuery }?.state
            ?: LibraryContentState.InitialLoading
    } else libraryContent
    val libraryGrid = rememberLazyGridState()
    val libraryList = rememberLazyListState()
    val searchGrid = rememberLazyGridState()
    val searchList = rememberLazyListState()
    val motion = rememberMotionSpec(MotionPreset.Snappy)
    val searchBackProgress = remember { Animatable(0f) }
    val keyboard = LocalSoftwareKeyboardController.current
    val imeVisible = WindowInsets.isImeVisible
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var hadSearchKeyboard by remember(isSearchActive) { mutableStateOf(false) }
    var openingNote by remember { mutableStateOf(false) }
    val openNote: (String) -> Unit = { id ->
        openingNote = true
        onOpenNote(id)
    }
    LaunchedEffect(imeVisible, isSearchActive) {
        if (isSearchActive && imeVisible) {
            hadSearchKeyboard = true
            openingNote = false
        } else if (isSearchActive && hadSearchKeyboard && !openingNote &&
            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.closeSearch()
        }
    }
    fun closeSearch() {
        viewModel.closeSearch()
        keyboard?.hide()
    }
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val anchorNoteId by viewModel.anchorNoteId.collectAsStateWithLifecycle()

    var actionSheetNote by remember { mutableStateOf<NoteSummary?>(null) }
    var moveFolderNote by remember { mutableStateOf<NoteSummary?>(null) }
    var reminderSheetNote by remember { mutableStateOf<NoteSummary?>(null) }
    var trashWarningNote by remember { mutableStateOf<NoteSummary?>(null) }
    var permanentDeleteNote by remember { mutableStateOf<NoteSummary?>(null) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renameFolderTarget by remember { mutableStateOf<Folder?>(null) }
    var deleteFolderTarget by remember { mutableStateOf<Folder?>(null) }

    var destinationPending by remember { mutableStateOf(false) }
    var openingLocked by remember { mutableStateOf(false) }
    fun openSecondaryDestination(navigate: () -> Unit) {
        if (destinationPending) return
        destinationPending = true
        scope.launch {
            try {
                drawerState.close()
                navigate()
            } finally {
                destinationPending = false
                openingLocked = false
            }
        }
    }

    val scopeTitle = resolveScopeTitle(currentScope, folders)

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    PredictiveBackHandler(enabled = !drawerState.isOpen && isSearchActive) { events ->
        try {
            events.collect { event -> searchBackProgress.snapTo(event.progress) }
            closeSearch()
            searchBackProgress.snapTo(0f)
        } catch (cancelled: CancellationException) {
            scope.launch { searchBackProgress.animateTo(0f, motion.spatial()) }
            throw cancelled
        }
    }

    fun showBriefMessage(message: String, undoAction: (() -> Unit)? = null) {
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = if (undoAction != null) resources.getString(R.string.action_undo) else null,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                undoAction?.invoke()
            }
        }
    }

    fun executeTrash(note: NoteSummary) {
        viewModel.moveToTrash(note.id) { res ->
            if (res.trashed) {
                val msg = if (res.hadReminder) {
                    resources.getString(R.string.msg_note_trashed_with_reminder)
                } else {
                    resources.getString(R.string.msg_note_trashed)
                }
                showBriefMessage(msg) {
                    viewModel.restoreFromTrash(note.id)
                }
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            FolioNavigationDrawerContent(
                currentScope = currentScope.takeUnless { openingLocked },
                lockedSelected = openingLocked,
                counts = viewModel.counts.collectAsStateWithLifecycle().value,
                folders = folders,
                onSelectScope = { selected ->
                    viewModel.selectScope(selected)
                    scope.launch { drawerState.close() }
                },
                onCreateFolderClick = { showCreateFolderDialog = true },
                onRenameFolderClick = { folder -> renameFolderTarget = folder },
                onDeleteFolderClick = { folder -> deleteFolderTarget = folder },
                onOpenSettings = { openSecondaryDestination(onOpenSettings) },
                onOpenLocked = {
                    if (!destinationPending) {
                        openingLocked = true
                        openSecondaryDestination(onOpenLocked)
                    }
                },
            )
        },
    ) {
        Scaffold(
            topBar = {
                AnimatedContent(
                    targetState = isSearchActive,
                    transitionSpec = { MotionNavigation.fadeThrough(motion.reducedMotion) },
                    label = "Library search toolbar",
                    modifier = Modifier.graphicsLayer {
                        if (!motion.reducedMotion) translationX = 16.dp.toPx() * searchBackProgress.value
                    },
                ) { searching ->
                    if (searching) {
                        LibrarySearchTopBar(
                            scopeTitle = scopeTitle,
                            query = searchQuery,
                            onQueryChange = viewModel::updateSearchQuery,
                            onClear = viewModel::clearSearchQuery,
                            onClose = ::closeSearch,
                        )
                    } else {
                        val stackTitle = LocalDensity.current.fontScale >= 1.5f
                        Column {
                            TopAppBar(
                                title = {
                                    if (!stackTitle) Text(
                                        text = scopeTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                navigationIcon = {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Menu,
                                            contentDescription = stringResource(R.string.cd_open_menu),
                                        )
                                    }
                                },
                                actions = {
                                    IconButton(onClick = viewModel::openSearch) {
                                        Icon(
                                            imageVector = AppIcons.Search,
                                            contentDescription = stringResource(R.string.cd_search_notes),
                                        )
                                    }
                                    ExpressiveSegmentedGroup(
                                        options = listOf(
                                            SegmentedOption(
                                                value = LibraryLayoutMode.GRID,
                                                label = stringResource(R.string.view_grid),
                                                icon = AppIcons.GridView,
                                                contentDescription = stringResource(R.string.cd_view_grid),
                                            ),
                                            SegmentedOption(
                                                value = LibraryLayoutMode.LIST,
                                                label = stringResource(R.string.view_list),
                                                icon = AppIcons.ViewList,
                                                contentDescription = stringResource(R.string.cd_view_list),
                                            ),
                                        ),
                                        selected = appearanceSettings.layoutMode,
                                        onSelect = viewModel::setLayoutMode,
                                        iconOnly = true,
                                        modifier = Modifier.padding(end = 8.dp),
                                    )
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                ),
                            )
                            if (stackTitle) {
                                Text(
                                    text = scopeTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                                        .semantics { heading() },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            floatingActionButton = {
                if (viewModel.canCreateNoteInCurrentView()) {
                    val fabLabel = stringResource(R.string.fab_new_note)
                    ExtendedFloatingActionButton(
                        onClick = {
                            val targetFolderId = (currentScope as? NoteScope.Folder)?.folderId
                            val initialFav = currentScope is NoteScope.Favorites
                            onCreateNewNote(targetFolderId, initialFav)
                        },
                        icon = {
                            Icon(
                                imageVector = AppIcons.Edit,
                                contentDescription = null,
                            )
                        },
                        text = {
                            Text(text = fabLabel)
                        },
                        modifier = Modifier
                            .testTag("library_fab_new_note")
                            .semantics { contentDescription = fabLabel },
                    )
                }
            },
            snackbarHost = { FolioSnackbarHost(hostState = snackbarHostState) },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .then(if (isSearchActive) Modifier.imePadding() else Modifier),
            ) {
                AnimatedVisibility(
                    visible = isSearchActive,
                    enter = fadeIn(motion.effects()), exit = fadeOut(motion.effects()),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.search_scope_label, scopeTitle),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                when (val state = contentState) {
                    LibraryContentState.InitialLoading -> {
                        FolioLoadingState(modifier = Modifier.fillMaxSize())
                    }

                    LibraryContentState.Empty -> {
                        ScopeEmptyState(
                            scope = currentScope,
                            onCreateNote = {
                                val targetFolderId = (currentScope as? NoteScope.Folder)?.folderId
                                val initialFav = currentScope is NoteScope.Favorites
                                onCreateNewNote(targetFolderId, initialFav)
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    is LibraryContentState.EmptySearch -> {
                        AnimatedVisibility(
                            visibleState = remember { MutableTransitionState(false).apply { targetState = true } },
                            enter = fadeIn(motion.effects()),
                        ) {
                            FolioEmptyState(
                                icon = AppIcons.Search,
                                title = stringResource(R.string.empty_search_title),
                                subtitle = stringResource(R.string.empty_search_subtitle, state.query, scopeTitle),
                                actionLabel = stringResource(R.string.action_clear_search),
                                onAction = viewModel::clearSearchQuery,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    is LibraryContentState.Error -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                    Text(
                                        text = stringResource(R.string.error_load_notes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = viewModel::retryLoad) {
                                        Text(text = stringResource(R.string.action_retry))
                                    }
                                }
                            }
                            if (state.previousContent != null) {
                                LibraryNotesCollection(
                                    content = state.previousContent,
                                    currentScope = currentScope,
                                    layoutMode = appearanceSettings.layoutMode,
                                    anchorNoteId = if (filtered) null else anchorNoteId,
                                    gridState = if (filtered) searchGrid else libraryGrid,
                                    listState = if (filtered) searchList else libraryList,
                                    clock = clock,
                                    onAnchorChanged = viewModel::updateAnchorNoteId,
                                    onOpenNote = openNote,
                                    onOpenActions = { actionSheetNote = it },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    is LibraryContentState.Content -> {
                        LibraryNotesCollection(
                            content = state,
                            currentScope = currentScope,
                            layoutMode = appearanceSettings.layoutMode,
                            anchorNoteId = if (filtered) null else anchorNoteId,
                            gridState = if (filtered) searchGrid else libraryGrid,
                            listState = if (filtered) searchList else libraryList,
                            clock = clock,
                            onAnchorChanged = viewModel::updateAnchorNoteId,
                            onOpenNote = openNote,
                            onOpenActions = { actionSheetNote = it },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }

    // Note Actions Bottom Sheet
    actionSheetNote?.let { note ->
        NoteActionsBottomSheet(
            note = note,
            onDismiss = { actionSheetNote = null },
            onTogglePin = {
                val willPin = !note.isPinned
                viewModel.togglePinned(note)
                showBriefMessage(
                    if (willPin) resources.getString(R.string.msg_note_pinned)
                    else resources.getString(R.string.msg_note_unpinned),
                )
            },
            onToggleFavorite = {
                val willFav = !note.isFavorite
                viewModel.toggleFavorite(note)
                showBriefMessage(
                    if (willFav) resources.getString(R.string.msg_note_favorited)
                    else resources.getString(R.string.msg_note_unfavorited),
                )
            },
            onMoveFolder = { moveFolderNote = note },
            onReminder = { reminderSheetNote = note },
            onToggleArchive = {
                val willArchive = !note.isArchived
                viewModel.setArchived(note.id, willArchive)
                val msg = when {
                    willArchive && note.reminder != null ->
                        resources.getString(R.string.msg_note_archived_with_reminder)
                    willArchive ->
                        resources.getString(R.string.msg_note_archived)
                    else ->
                        resources.getString(R.string.msg_note_unarchived)
                }
                showBriefMessage(msg) {
                    viewModel.setArchived(note.id, !willArchive)
                }
            },
            onMoveToTrash = {
                if (note.reminder != null) {
                    trashWarningNote = note
                } else {
                    executeTrash(note)
                }
            },
            onRestore = {
                viewModel.restoreFromTrash(note.id)
                val msg = if (note.wasArchivedBeforeTrash) {
                    resources.getString(R.string.msg_note_restored_archive)
                } else {
                    resources.getString(R.string.msg_note_restored)
                }
                showBriefMessage(msg)
            },
            onDeletePermanently = { permanentDeleteNote = note },
            onLockNote = { onLockNote(note.id) },
        )
    }

    // Move to Folder Sheet
    moveFolderNote?.let { note ->
        MoveToFolderSheet(
            currentFolderId = note.folderId,
            folders = folders,
            onSelectFolder = { targetId, targetName ->
                val previousFolderId = note.folderId
                viewModel.moveNoteToFolder(note.id, targetId)
                showBriefMessage(resources.getString(R.string.msg_note_moved, targetName)) {
                    viewModel.moveNoteToFolder(note.id, previousFolderId)
                }
            },
            onDismiss = { moveFolderNote = null },
        )
    }

    // Reminder Picker Sheet
    reminderSheetNote?.let { note ->
        ReminderPickerSheet(
            noteId = note.id,
            existingReminder = note.reminder,
            reminderService = reminderService,
            clock = clock,
            onDismiss = { reminderSheetNote = null },
            onResultMessage = { message -> showBriefMessage(message) },
        )
    }

    // Trash reminder warning dialog
    trashWarningNote?.let { note ->
        TrashReminderWarningDialog(
            onConfirm = { executeTrash(note) },
            onDismiss = { trashWarningNote = null },
        )
    }

    // Permanent delete confirmation
    permanentDeleteNote?.let { note ->
        PermanentDeleteConfirmDialog(
            onConfirm = {
                viewModel.deletePermanently(note.id)
                showBriefMessage(resources.getString(R.string.msg_note_deleted_permanently))
            },
            onDismiss = { permanentDeleteNote = null },
        )
    }

    // Create Folder dialog
    if (showCreateFolderDialog) {
        FolderNameDialog(
            title = stringResource(R.string.folder_new_title),
            confirmLabel = stringResource(R.string.action_create),
            onSubmit = viewModel::createFolder,
            onDismiss = { showCreateFolderDialog = false },
        )
    }

    // Rename Folder dialog
    renameFolderTarget?.let { folder ->
        FolderNameDialog(
            title = stringResource(R.string.folder_rename_title),
            confirmLabel = stringResource(R.string.action_save),
            initialName = folder.name,
            onSubmit = { newName -> viewModel.renameFolder(folder.id, newName) },
            onDismiss = { renameFolderTarget = null },
        )
    }

    // Delete Folder confirmation
    deleteFolderTarget?.let { folder ->
        DeleteFolderConfirmDialog(
            folder = folder,
            onConfirm = { viewModel.deleteFolder(folder.id) },
            onDismiss = { deleteFolderTarget = null },
        )
    }
}

@Composable
private fun LibraryNotesCollection(
    content: LibraryContentState.Content,
    currentScope: NoteScope,
    layoutMode: LibraryLayoutMode,
    anchorNoteId: String?,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    clock: FolioClock,
    onAnchorChanged: (String?) -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenActions: (NoteSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalFolioSpacing.current
    val pinnedHeader = stringResource(R.string.section_pinned)
    val otherHeader = stringResource(R.string.section_other)
    val overdueHeader = stringResource(R.string.section_overdue)
    val upcomingHeader = stringResource(R.string.section_upcoming)

    val renderItems = remember(content, pinnedHeader, otherHeader, overdueHeader, upcomingHeader) {
        buildList {
            if (content.overdueReminderNotes.isNotEmpty() || content.upcomingReminderNotes.isNotEmpty()) {
                if (content.overdueReminderNotes.isNotEmpty()) {
                    add(LibraryRowItem.Header("header_overdue", overdueHeader))
                    content.overdueReminderNotes.forEach { add(LibraryRowItem.NoteItem(it)) }
                }
                if (content.upcomingReminderNotes.isNotEmpty()) {
                    if (content.overdueReminderNotes.isNotEmpty()) {
                        add(LibraryRowItem.Header("header_upcoming", upcomingHeader))
                    }
                    content.upcomingReminderNotes.forEach { add(LibraryRowItem.NoteItem(it)) }
                }
            } else {
                if (content.pinnedNotes.isNotEmpty()) {
                    add(LibraryRowItem.Header("header_pinned", pinnedHeader))
                    content.pinnedNotes.forEach { add(LibraryRowItem.NoteItem(it)) }
                    if (content.otherNotes.isNotEmpty()) {
                        add(LibraryRowItem.Header("header_other", otherHeader))
                    }
                }
                content.otherNotes.forEach { add(LibraryRowItem.NoteItem(it)) }
            }
        }
    }

    var previousLayout by rememberSaveable { mutableStateOf(layoutMode) }
    LaunchedEffect(layoutMode) {
        if (previousLayout == layoutMode) return@LaunchedEffect
        previousLayout = layoutMode
        val targetId = anchorNoteId ?: return@LaunchedEffect
        val targetIndex = renderItems.indexOfFirst { it is LibraryRowItem.NoteItem && it.note.id == targetId }
        if (targetIndex >= 0) {
            when (layoutMode) {
                LibraryLayoutMode.GRID -> gridState.scrollToItem(targetIndex)
                LibraryLayoutMode.LIST -> listState.scrollToItem(targetIndex)
            }
        }
    }

    val currentFirstVisibleNoteId by remember(layoutMode, renderItems, gridState, listState) {
        derivedStateOf {
            val firstIndex = when (layoutMode) {
                LibraryLayoutMode.GRID -> gridState.firstVisibleItemIndex
                LibraryLayoutMode.LIST -> listState.firstVisibleItemIndex
            }
            renderItems.drop(firstIndex)
                .firstOrNull { it is LibraryRowItem.NoteItem }
                ?.let { (it as LibraryRowItem.NoteItem).note.id }
        }
    }

    LaunchedEffect(currentFirstVisibleNoteId) {
        if (currentFirstVisibleNoteId != null) {
            onAnchorChanged(currentFirstVisibleNoteId)
        }
    }

    val showFolderChip = currentScope !is NoteScope.Folder && currentScope !is NoteScope.Unfiled

    BoxWithConstraints(modifier = modifier) {
        val fontScale = LocalDensity.current.fontScale
        val availableWidth = (maxWidth - spacing.screenMargin * 2).coerceAtLeast(152.dp)
        val gridColumns = if (fontScale >= 1.6f) {
            1
        } else {
            ((availableWidth + spacing.noteItemGap) / (152.dp + spacing.noteItemGap))
                .toInt()
                .coerceAtLeast(1)
        }

        if (layoutMode == LibraryLayoutMode.GRID) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(gridColumns),
                state = gridState,
                contentPadding = PaddingValues(
                    start = spacing.screenMargin,
                    end = spacing.screenMargin,
                    top = 8.dp,
                    bottom = 96.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(spacing.noteItemGap),
                verticalArrangement = Arrangement.spacedBy(spacing.noteItemGap),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(
                    items = renderItems,
                    key = { it.key },
                    span = { item ->
                        when (item) {
                            is LibraryRowItem.Header -> GridItemSpan(maxLineSpan)
                            is LibraryRowItem.NoteItem -> GridItemSpan(1)
                        }
                    },
                ) { item ->
                    when (item) {
                        is LibraryRowItem.Header -> {
                            LibrarySectionHeader(
                                title = item.title,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = if (item == renderItems.firstOrNull()) 0.dp else spacing.noteItemGap),
                            )
                        }
                        is LibraryRowItem.NoteItem -> {
                            NoteGridCard(
                                note = item.note,
                                showFolderChip = showFolderChip,
                                clock = clock,
                                onClick = { onOpenNote(item.note.id) },
                                onOpenActions = { onOpenActions(item.note) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = spacing.screenMargin,
                    end = spacing.screenMargin,
                    top = 8.dp,
                    bottom = 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.noteItemGap),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(
                    items = renderItems,
                    key = { it.key },
                ) { item ->
                    when (item) {
                        is LibraryRowItem.Header -> {
                            LibrarySectionHeader(
                                title = item.title,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = if (item == renderItems.firstOrNull()) 0.dp else spacing.noteItemGap),
                            )
                        }
                        is LibraryRowItem.NoteItem -> {
                            NoteListRowCard(
                                note = item.note,
                                showFolderChip = showFolderChip,
                                clock = clock,
                                onClick = { onOpenNote(item.note.id) },
                                onOpenActions = { onOpenActions(item.note) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibrarySectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(horizontal = 4.dp)
            .semantics { heading() },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteGridCard(
    note: NoteSummary,
    showFolderChip: Boolean,
    clock: FolioClock,
    onClick: () -> Unit,
    onOpenActions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalFolioSpacing.current
    val (displayTitle, previewBody) = remember(note.title, note.previewText) {
        note.displayTitleAndPreview()
    }
    val containerColor = if (note.isPinned && !note.isTrashed) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(spacing.cardRadius),
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onOpenActions,
            ),
    ) {
        Column(
            modifier = Modifier.padding(
                start = spacing.cardPaddingHorizontal,
                end = 6.dp,
                top = spacing.cardPaddingVertical,
                bottom = spacing.cardPaddingVertical,
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NoteStatusIcons(note)
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = displayTitle ?: stringResource(R.string.note_untitled),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (displayTitle != null) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 4.dp),
                )
                IconButton(
                    onClick = onOpenActions,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.MoreVert,
                        contentDescription = stringResource(R.string.cd_note_actions),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (previewBody.isNotBlank()) {
                Text(
                    text = previewBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 10.dp),
                )
            }

            NoteIndicatorsRow(
                note = note,
                showFolderChip = showFolderChip,
                clock = clock,
                modifier = Modifier.padding(end = 10.dp, top = 2.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteListRowCard(
    note: NoteSummary,
    showFolderChip: Boolean,
    clock: FolioClock,
    onClick: () -> Unit,
    onOpenActions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalFolioSpacing.current
    val (displayTitle, previewBody) = remember(note.title, note.previewText) {
        note.displayTitleAndPreview()
    }
    val containerColor = if (note.isPinned && !note.isTrashed) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(spacing.cardRadius),
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onOpenActions,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = spacing.cardPaddingHorizontal,
                    end = 4.dp,
                    top = spacing.listRowPaddingVertical,
                    bottom = spacing.listRowPaddingVertical,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        modifier = Modifier.weight(1f),
                        text = displayTitle ?: stringResource(R.string.note_untitled),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (displayTitle != null) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    NoteStatusIcons(note)
                }
                if (previewBody.isNotBlank()) {
                    val compactListPreview = remember(previewBody) {
                        previewBody.lineSequence()
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .joinToString(" · ")
                    }
                    Text(
                        text = compactListPreview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                NoteIndicatorsRow(
                    note = note,
                    showFolderChip = showFolderChip,
                    clock = clock,
                )
            }

            IconButton(
                onClick = onOpenActions,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = AppIcons.MoreVert,
                    contentDescription = stringResource(R.string.cd_note_actions),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NoteStatusIcons(note: NoteSummary) {
    if ((!note.isPinned || note.isTrashed) && !note.isFavorite) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (note.isPinned && !note.isTrashed) {
            Icon(
                imageVector = AppIcons.PushPin,
                contentDescription = stringResource(R.string.cd_note_pinned),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
        }
        if (note.isFavorite) {
            Icon(
                imageVector = AppIcons.Star,
                contentDescription = stringResource(R.string.cd_note_favorite),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun NoteIndicatorsRow(
    note: NoteSummary,
    showFolderChip: Boolean,
    clock: FolioClock,
    modifier: Modifier = Modifier,
) {
    val hasIndicators = note.totalTasks > 0 ||
        note.reminder != null ||
        (showFolderChip && note.folderName != null)

    if (!hasIndicators) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (note.totalTasks > 0) {
                val progressText = stringResource(
                    R.string.note_tasks_progress,
                    note.completedTasks,
                    note.totalTasks,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.CheckBox,
                        contentDescription = pluralStringResource(
                            R.plurals.cd_tasks_progress,
                            note.totalTasks,
                            note.completedTasks,
                            note.totalTasks,
                        ),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = progressText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (showFolderChip && note.folderName != null) {
                Text(
                    text = note.folderName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        note.reminder?.let { reminder ->
            val now = clock.nowEpochMillis()
            val overdue = reminder.isOverdue(now)
            val blocked = reminder.scheduleState == ReminderScheduleState.BLOCKED_NO_PERMISSION
            val formattedTime = FolioDateTimeFormatter.formatShortReminder(
                reminder.triggerAtEpochMillis,
                clock.zoneId(),
            )
            val label = buildString {
                append(formattedTime)
                reminder.earlyMinutes?.let {
                    append(" · ")
                    append(earlyIntervalLabel(it))
                }
                if (overdue) {
                    append(" · ")
                    append(stringResource(R.string.reminder_overdue_badge))
                } else if (blocked) {
                    append(" · ")
                    append(stringResource(R.string.reminder_no_notification_badge))
                }
            }
            val tint = if (overdue || blocked) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.primary
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (blocked) AppIcons.NotificationsOff else AppIcons.NotificationsActive,
                    contentDescription = stringResource(R.string.cd_note_reminder),
                    tint = tint,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibrarySearchTopBar(
    scopeTitle: String,
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = AppIcons.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                )
            }
        },
        title = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_placeholder, scopeTitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
        },
        actions = {
            val motion = rememberMotionSpec(MotionPreset.Snappy)
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(motion.effects()), exit = fadeOut(motion.effects()),
            ) {
                IconButton(onClick = onClear) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = stringResource(R.string.cd_clear_search),
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    )
}

@Composable
private fun FolioNavigationDrawerContent(
    counts: LibraryCounts?,
    currentScope: NoteScope?,
    lockedSelected: Boolean,
    folders: List<FolderWithCount>,
    onSelectScope: (NoteScope) -> Unit,
    onCreateFolderClick: () -> Unit,
    onRenameFolderClick: (Folder) -> Unit,
    onDeleteFolderClick: (Folder) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLocked: () -> Unit,
) {
    ModalDrawerSheet(
        modifier = Modifier.width(308.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )

            DrawerHeading(stringResource(R.string.drawer_library))
            DrawerScopeItem(
                first = true,
                count = counts?.active,
                label = stringResource(R.string.scope_all),
                icon = if (currentScope is NoteScope.All) AppIcons.Description else AppIcons.NoteRegular,
                selected = currentScope is NoteScope.All,
                onClick = { onSelectScope(NoteScope.All) },
            )
            DrawerScopeItem(
                count = counts?.favorites,
                label = stringResource(R.string.scope_favorites),
                icon = if (currentScope is NoteScope.Favorites) AppIcons.Star else AppIcons.StarOutline,
                selected = currentScope is NoteScope.Favorites,
                onClick = { onSelectScope(NoteScope.Favorites) },
            )
            DrawerScopeItem(
                count = counts?.reminders,
                label = stringResource(R.string.scope_reminders),
                icon = if (currentScope is NoteScope.Reminders) AppIcons.NotificationsActive else AppIcons.ReminderInactive,
                selected = currentScope is NoteScope.Reminders,
                onClick = { onSelectScope(NoteScope.Reminders) },
            )
            DrawerScopeItem(
                label = stringResource(R.string.drawer_locked),
                icon = if (lockedSelected) AppIcons.Lock else AppIcons.LockRegular,
                selected = lockedSelected,
                onClick = onOpenLocked,
            )
            DrawerScopeItem(
                count = counts?.archived,
                label = stringResource(R.string.scope_archive),
                icon = if (currentScope is NoteScope.Archive) AppIcons.Archive else AppIcons.ArchiveRegular,
                selected = currentScope is NoteScope.Archive,
                onClick = { onSelectScope(NoteScope.Archive) },
            )
            DrawerScopeItem(
                last = true,
                count = counts?.trashed,
                label = stringResource(R.string.scope_trash),
                icon = if (currentScope is NoteScope.Trash) AppIcons.Delete else AppIcons.TrashRegular,
                selected = currentScope is NoteScope.Trash,
                onClick = { onSelectScope(NoteScope.Trash) },
            )


            Spacer(Modifier.height(LocalFolioSpacing.current.sectionToNextHeader))

            // Personal folders header + inline create button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.drawer_folders_header),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onCreateFolderClick,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.CreateNewFolder,
                        contentDescription = stringResource(R.string.cd_create_folder),
                    )
                }
            }

            Spacer(Modifier.height(LocalFolioSpacing.current.sectionHeaderToContent))
            DrawerScopeItem(
                first = true,
                last = folders.isEmpty(),
                count = counts?.unfiled,
                label = stringResource(R.string.scope_unfiled),
                icon = if (currentScope is NoteScope.Unfiled) AppIcons.Folder else AppIcons.FolderOff,
                selected = currentScope is NoteScope.Unfiled,
                onClick = { onSelectScope(NoteScope.Unfiled) },
            )
            folders.forEachIndexed { index, folderWithCount ->
                val folder = folderWithCount.folder
                val isSelected = currentScope is NoteScope.Folder && currentScope.folderId == folder.id
                var menuExpanded by remember(folder.id) { mutableStateOf(false) }
                NavigationDrawerItem(
                    label = {
                        Text(
                            text = folder.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    icon = {
                        Icon(
                            imageVector = if (isSelected) AppIcons.Folder else AppIcons.FolderOff,
                            contentDescription = null,
                        )
                    },
                    badge = {
                        val countCd = pluralStringResource(
                            R.plurals.folder_note_count,
                            folderWithCount.activeNoteCount,
                            folderWithCount.activeNoteCount,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = folderWithCount.activeNoteCount.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.semantics {
                                    contentDescription = countCd
                                },
                            )
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.MoreVert,
                                        contentDescription = stringResource(
                                            R.string.cd_folder_options,
                                            folder.name,
                                        ),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                FolioMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                ) {
                                    FolioMenuItem(
                                        first = true,
                                        leadingIcon = { Icon(AppIcons.Edit, null) },
                                        text = { Text(text = stringResource(R.string.action_rename)) },
                                        onClick = {
                                            menuExpanded = false
                                            onRenameFolderClick(folder)
                                        },
                                    )
                                    FolioMenuItem(
                                        last = true,
                                        destructive = true,
                                        leadingIcon = { Icon(AppIcons.Delete, null) },
                                        text = {
                                            Text(
                                                text = stringResource(R.string.action_delete),
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onDeleteFolderClick(folder)
                                        },
                                    )
                                }
                            }
                        }
                    },
                    shape = drawerItemShape(false, index == folders.lastIndex),
                    colors = drawerItemColors(),
                    selected = isSelected,
                    onClick = { onSelectScope(NoteScope.Folder(folder.id)) },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 1.dp),
                )
            }

            Spacer(Modifier.height(LocalFolioSpacing.current.sectionToNextHeader))

            DrawerHeading(stringResource(R.string.drawer_application))
            DrawerScopeItem(
                first = true,
                last = true,
                label = stringResource(R.string.drawer_settings),
                icon = AppIcons.Settings,
                selected = false,
                onClick = onOpenSettings,
            )

            Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

@Composable
private fun DrawerHeading(title: String) {
    Text(title, Modifier.padding(start = 24.dp, end = 24.dp, bottom = LocalFolioSpacing.current.sectionHeaderToContent).semantics { heading() },
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

private fun drawerItemShape(first: Boolean, last: Boolean): RoundedCornerShape {
    val top = if (first) 24.dp else 4.dp
    val bottom = if (last) 24.dp else 4.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
private fun drawerItemColors() = NavigationDrawerItemDefaults.colors(
    unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
)

@Composable
private fun DrawerScopeItem(
    count: Int? = null,
    first: Boolean = false,
    last: Boolean = false,
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    NavigationDrawerItem(
        shape = drawerItemShape(first, last),
        colors = drawerItemColors(),
        label = { Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        icon = { Icon(imageVector = icon, contentDescription = null) },
        badge = count?.let { { Text(it.toString()) } },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 1.dp),
    )
}

@Composable
private fun ScopeEmptyState(
    scope: NoteScope,
    onCreateNote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (scope) {
        NoteScope.All -> FolioEmptyState(
            icon = AppIcons.Description,
            title = stringResource(R.string.empty_all_title),
            subtitle = stringResource(R.string.empty_all_subtitle),
            modifier = modifier,
        )
        is NoteScope.Folder -> FolioEmptyState(
            icon = AppIcons.Folder,
            title = stringResource(R.string.empty_folder_title),
            subtitle = stringResource(R.string.empty_folder_subtitle),
            modifier = modifier,
        )
        NoteScope.Unfiled -> FolioEmptyState(
            icon = AppIcons.FolderOff,
            title = stringResource(R.string.empty_unfiled_title),
            subtitle = stringResource(R.string.empty_unfiled_subtitle),
            modifier = modifier,
        )
        NoteScope.Favorites -> FolioEmptyState(
            icon = AppIcons.Star,
            title = stringResource(R.string.empty_favorites_title),
            subtitle = stringResource(R.string.empty_favorites_subtitle),
            modifier = modifier,
        )
        NoteScope.Reminders -> FolioEmptyState(
            icon = AppIcons.NotificationsActive,
            title = stringResource(R.string.empty_reminders_title),
            subtitle = stringResource(R.string.empty_reminders_subtitle),
            modifier = modifier,
        )
        NoteScope.Archive -> FolioEmptyState(
            icon = AppIcons.Archive,
            title = stringResource(R.string.empty_archive_title),
            subtitle = stringResource(R.string.empty_archive_subtitle),
            modifier = modifier,
        )
        NoteScope.Trash -> FolioEmptyState(
            icon = AppIcons.Delete,
            title = stringResource(R.string.empty_trash_title),
            subtitle = stringResource(R.string.empty_trash_subtitle),
            modifier = modifier,
        )
    }
}

@Composable
private fun resolveScopeTitle(
    scope: NoteScope,
    folders: List<FolderWithCount>,
): String = when (scope) {
    NoteScope.All -> stringResource(R.string.scope_all)
    NoteScope.Favorites -> stringResource(R.string.scope_favorites)
    NoteScope.Reminders -> stringResource(R.string.scope_reminders)
    NoteScope.Archive -> stringResource(R.string.scope_archive)
    NoteScope.Trash -> stringResource(R.string.scope_trash)
    NoteScope.Unfiled -> stringResource(R.string.scope_unfiled)
    is NoteScope.Folder -> folders.firstOrNull { it.folder.id == scope.folderId }?.folder?.name
        ?: stringResource(R.string.drawer_folders_header)
}
