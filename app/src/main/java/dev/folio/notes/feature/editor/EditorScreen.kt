package dev.folio.notes.feature.editor

import dev.folio.notes.design.AppIcons
import dev.folio.notes.feature.reminders.ui.earlyIntervalLabel
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import io.github.bruno0416.motion.MotionPreset
import io.github.bruno0416.motion.predictiveBackScale
import io.github.bruno0416.motion.rememberMotionSpec
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import dev.folio.notes.design.FolioMenu
import dev.folio.notes.design.FolioMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.folio.notes.R
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.model.EditorTextSize
import dev.folio.notes.core.model.TextSelectionRange
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import dev.folio.notes.feature.editor.domain.MarkdownTransformPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    editorTextSize: EditorTextSize,
    folderName: String?,
    onNavigateBack: () -> Unit,
    onOpenFolderPicker: () -> Unit,
    onOpenReminderSheet: () -> Unit,
    onShowSnackbar: (message: String, undoAction: (() -> Unit)?) -> Unit,
    onCopyText: (String) -> Unit,
    modifier: Modifier = Modifier,
    onLockNote: (() -> Unit)? = null,
    markdownEngine: MarkdownEngine = remember { DefaultMarkdownEngine() },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current

    // Room and the retained ViewModel own the document. Android's saved-instance
    // bundle travels over Binder and must never contain the body or its edit history.
    val titleState = rememberSaveable(uiState.noteId, saver = listSaver(
        save = { listOf(it.selection.start, it.selection.end) },
        restore = { offsets ->
            val title = uiState.title
            val selection = TextRange(offsets[0].coerceIn(0, title.length), offsets[1].coerceIn(0, title.length))
            TextFieldState(title, selection)
        },
    )) { TextFieldState(uiState.title) }
    var bodyState by remember(viewModel) {
        mutableStateOf(TextFieldValue(uiState.bodyMarkdown, TextRange(uiState.bodySelection.start, uiState.bodySelection.end)))
    }

    val bodyFocusRequester = remember { FocusRequester() }
    val scrollState = rememberScrollState()
    val bringIntoViewRequester = remember { BringIntoViewRequester() }

    var isBodyFocused by remember { mutableStateOf(false) }
    var bodyTopInContent by remember { mutableIntStateOf(0) }
    var bodyTextLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var measuredBody by remember { mutableStateOf<String?>(null) }
    var bodyTransformPlan by remember { mutableStateOf<MarkdownTransformPlan?>(null) }
    var pendingDiscreteEdit by remember { mutableStateOf(false) }
    var isSyncingProgrammatically by remember { mutableStateOf(false) }
    var appliedTextSyncVersion by remember { mutableLongStateOf(uiState.textSyncVersion) }

    fun captureVisibleEdits() {
        val current = viewModel.uiState.value
        if (!current.isLoaded || current.isReadOnly || appliedTextSyncVersion != current.textSyncVersion) return
        viewModel.onTitleChanged(titleState.text.toString())
        viewModel.onBodyChanged(
            bodyState.text,
            TextSelectionRange(bodyState.selection.start, bodyState.selection.end),
            isDiscreteEdit = pendingDiscreteEdit,
        )
        pendingDiscreteEdit = false
    }

    // An explicit toolbar command accepts the visible IME candidate. Gboard
    // also marks previously committed words as composing during selection.
    fun applyEditorCommand(command: () -> Unit) {
        captureVisibleEdits()
        command()
    }

    fun openReminder() {
        captureVisibleEdits()
        keyboardController?.hide()
        onOpenReminderSheet()
    }

    var isExitInFlight by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showDeleteForeverDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.showDiscardErrorDialog) {
        if (uiState.showDiscardErrorDialog) {
            isExitInFlight = false
        }
    }

    val requestExit: () -> Unit = {
        if (!isExitInFlight) {
            captureVisibleEdits()
            isExitInFlight = true
            viewModel.flushAndExit(
                onComplete = {
                    coroutineScope.launch(Dispatchers.Main.immediate) {
                        onNavigateBack()
                    }
                },
            )
        }
    }

    val noteNotFoundMessage = stringResource(R.string.editor_note_not_found)
    val copiedMessage = stringResource(R.string.editor_copied_snackbar)
    val movedToTrashMessage = stringResource(R.string.editor_moved_to_trash_snackbar)
    val restoredMessage = stringResource(R.string.editor_restored_snackbar)
    val archivedMessage = stringResource(R.string.editor_archived_snackbar)
    val unarchivedMessage = stringResource(R.string.editor_unarchived_snackbar)

    // Navigate back cleanly if an existing note is no longer available (e.g., stale notification)
    LaunchedEffect(uiState.noteNotFound) {
        if (uiState.noteNotFound) {
            onShowSnackbar(noteNotFoundMessage, null)
            onNavigateBack()
        }
    }

    // New draft automatically focuses body and opens keyboard; existing note opens in reading position
    LaunchedEffect(uiState.isNewDraft) {
        if (uiState.isNewDraft && !uiState.isReadOnly) {
            bodyFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    // Flush pending edits when app moves to background
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                captureVisibleEdits()
                viewModel.flushInBackground()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val backProgress = remember { Animatable(0f) }
    val backMotion = rememberMotionSpec(MotionPreset.Snappy)
    PredictiveBackHandler(enabled = !isExitInFlight) { events ->
        try {
            events.collect { event -> backProgress.snapTo(event.progress) }
            requestExit()
        } catch (cancelled: CancellationException) {
            coroutineScope.launch { backProgress.animateTo(0f, backMotion.spatial()) }
            throw cancelled
        }
    }
    LaunchedEffect(uiState.showDiscardErrorDialog) {
        if (uiState.showDiscardErrorDialog) backProgress.animateTo(0f, backMotion.spatial())
    }

    // Sync programmatic ViewModel updates (initial load, undo/redo, toolbar, checkbox) into TextFieldStates
    LaunchedEffect(uiState.textSyncVersion) {
        isSyncingProgrammatically = true
        try {
            if (titleState.text.toString() != uiState.title) {
                titleState.setTextAndPlaceCursorAtEnd(uiState.title)
            }
            val desiredBody = uiState.bodyMarkdown
            val desiredSelection = TextRange(
                start = uiState.bodySelection.start.coerceIn(0, desiredBody.length),
                end = uiState.bodySelection.end.coerceIn(0, desiredBody.length),
            )
            if (bodyState.text != desiredBody || bodyState.selection != desiredSelection) {
                bodyState = TextFieldValue(desiredBody, desiredSelection)
            }
            appliedTextSyncVersion = uiState.textSyncVersion
        } finally {
            isSyncingProgrammatically = false
        }
    }

    // Push user title edits to ViewModel
    LaunchedEffect(titleState) {
        snapshotFlow { titleState.text.toString() }
            .distinctUntilChanged()
            .collect { currentTitle ->
                if (!isSyncingProgrammatically && appliedTextSyncVersion == viewModel.uiState.value.textSyncVersion) {
                    viewModel.onTitleChanged(currentTitle)
                }
            }
    }

    // Push user body text & selection edits to ViewModel (suspends while composing or syncing)
    LaunchedEffect(viewModel) {
        snapshotFlow {
            Triple(
                bodyState.text,
                bodyState.selection,
                bodyState.composition != null,
            )
        }
            .distinctUntilChanged()
            .collect { (currentBody, currentSelection, isComposing) ->
                if (isSyncingProgrammatically || appliedTextSyncVersion != viewModel.uiState.value.textSyncVersion) return@collect
                val range = TextSelectionRange(currentSelection.start, currentSelection.end)
                if (!isComposing) {
                    val discrete = pendingDiscreteEdit
                    pendingDiscreteEdit = false
                    viewModel.onBodyChanged(
                        newBody = currentBody,
                        newSelection = range,
                        isDiscreteEdit = discrete,
                    )
                }
            }
    }

    // Keep the active cursor line comfortably visible above the contextual formatting toolbar
    LaunchedEffect(bodyState.selection, bodyState.text, isBodyFocused, scrollState.viewportSize) {
        if (!isBodyFocused || bodyState.text.isEmpty()) return@LaunchedEffect
        // Scrolling changes the measured visual window. Only a new caret, edit
        // or resized viewport should request another scroll to the cursor.
        val (layout, plan) = snapshotFlow {
            val measured = bodyTextLayout
            val projection = bodyTransformPlan
            if (measured != null && projection != null && measuredBody == bodyState.text) measured to projection else null
        }.first { it != null } ?: return@LaunchedEffect
        val textLength = layout.layoutInput.text.length
        if (textLength == 0) return@LaunchedEffect
        val rawCursor = bodyState.selection.end
        val mappedCursor = plan.mapOriginalToTransformed(rawCursor).coerceIn(0, textLength)
        val cursorRect = layout.getCursorRect(mappedCursor)
        val extraToolbarClearancePx = with(density) { 88.dp.toPx() }
        val expandedRect = Rect(
            left = cursorRect.left,
            top = cursorRect.top,
            right = cursorRect.right.coerceAtLeast(cursorRect.left + 1f),
            bottom = cursorRect.bottom + extraToolbarClearancePx,
        )
        // A distant hardware or accessibility selection should not animate through
        // thousands of intervening paragraphs and rebuild their visual windows.
        val viewport = scrollState.viewportSize
        val caretY = bodyTopInContent + cursorRect.top.toInt()
        val distance = caretY - scrollState.value
        if (viewport > 0 && (distance < -2L * viewport || distance > 3L * viewport)) {
            scrollState.scrollTo((caretY - viewport / 2).coerceIn(0, scrollState.maxValue))
        }
        bringIntoViewRequester.bringIntoView(expandedRect)
    }

    if (!uiState.isLoaded) {
        dev.folio.notes.design.FolioLoadingState(modifier.fillMaxSize())
        return
    }

    val colorScheme = MaterialTheme.colorScheme
    val typographyScale = remember(editorTextSize) { editorTypographyScaleFor(editorTextSize) }

    Scaffold(
        modifier = modifier.fillMaxSize().predictiveBackScale({ backProgress.value }),
        containerColor = colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.surface,
                    scrolledContainerColor = colorScheme.surfaceContainerLow,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = requestExit,
                    ) {
                        Icon(
                            imageVector = AppIcons.ArrowBack,
                            contentDescription = stringResource(R.string.editor_nav_back),
                        )
                    }
                },
                title = {
                    if (uiState.saveStatus == SaveStatus.SAVING) {
                        Text(
                            text = stringResource(R.string.editor_status_saving),
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (!uiState.isTrashed) {
                        IconButton(onClick = { viewModel.toggleFavorite() }) {
                            Icon(
                                imageVector = if (uiState.isFavorite) {
                                    AppIcons.Star
                                } else {
                                    AppIcons.StarOutline
                                },
                                contentDescription = stringResource(
                                    if (uiState.isFavorite) {
                                        R.string.editor_action_favorite_remove
                                    } else {
                                        R.string.editor_action_favorite_add
                                    },
                                ),
                                tint = if (uiState.isFavorite) {
                                    colorScheme.primary
                                } else {
                                    colorScheme.onSurfaceVariant
                                },
                            )
                        }

                        IconButton(onClick = { viewModel.togglePinned() }) {
                            Icon(
                                imageVector = if (uiState.isPinned) {
                                    AppIcons.PushPin
                                } else {
                                    AppIcons.PinInactive
                                },
                                contentDescription = stringResource(
                                    if (uiState.isPinned) {
                                        R.string.editor_action_pin_remove
                                    } else {
                                        R.string.editor_action_pin_add
                                    },
                                ),
                                tint = if (uiState.isPinned) {
                                    colorScheme.primary
                                } else {
                                    colorScheme.onSurfaceVariant
                                },
                            )
                        }

                        IconButton(
                            onClick = ::openReminder,
                        ) {
                            Icon(
                                imageVector = if (uiState.reminder != null) {
                                    AppIcons.NotificationsActive
                                } else {
                                    AppIcons.ReminderInactive
                                },
                                contentDescription = stringResource(
                                    if (uiState.reminder != null) {
                                        R.string.editor_action_reminder_active
                                    } else {
                                        R.string.editor_action_reminder
                                    },
                                ),
                                tint = if (uiState.reminder != null) {
                                    colorScheme.primary
                                } else {
                                    colorScheme.onSurfaceVariant
                                },
                            )
                        }

                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(
                                    imageVector = AppIcons.MoreVert,
                                    contentDescription = stringResource(R.string.editor_action_more),
                                )
                            }
                            FolioMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                            ) {
                                FolioMenuItem(
                                    first = true,
                                    text = {
                                        Text(
                                            text = folderName
                                                ?: stringResource(R.string.editor_action_no_folder),
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(AppIcons.Folder, contentDescription = null)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onOpenFolderPicker()
                                    },
                                )
                                FolioMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(
                                                if (uiState.isArchived) {
                                                    R.string.editor_action_unarchive
                                                } else {
                                                    R.string.editor_action_archive
                                                },
                                            ),
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (uiState.isArchived) {
                                                AppIcons.Unarchive
                                            } else {
                                                AppIcons.Archive
                                            },
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.toggleArchived { nowArchived ->
                                            onShowSnackbar(
                                                if (nowArchived) archivedMessage else unarchivedMessage,
                                                null,
                                            )
                                        }
                                    },
                                )
                                if (onLockNote != null) {
                                    FolioMenuItem(
                                        text = { Text(stringResource(R.string.action_lock_note)) },
                                        leadingIcon = { Icon(AppIcons.Lock, null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            captureVisibleEdits()
                                            viewModel.flushAndExit {
                                                coroutineScope.launch(Dispatchers.Main.immediate) { onLockNote() }
                                            }
                                        },
                                    )
                                }
                                FolioMenuItem(
                                    last = true,
                                    destructive = true,
                                    text = { Text(stringResource(R.string.editor_action_trash)) },
                                    leadingIcon = {
                                        Icon(AppIcons.DeleteOutline, contentDescription = null)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        captureVisibleEdits()
                                        viewModel.moveToTrash { result ->
                                            if (result.trashed) {
                                                onShowSnackbar(movedToTrashMessage) {
                                                    viewModel.restoreFromTrash()
                                                }
                                            }
                                            onNavigateBack()
                                        }
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("editor_scroll")
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp),
            ) {
                if (uiState.isTrashed) {
                    TrashedReadOnlyBanner(
                        onRestore = {
                            viewModel.restoreFromTrash {
                                onShowSnackbar(restoredMessage, null)
                            }
                        },
                        onDeleteForever = { showDeleteForeverDialog = true },
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }

                if (uiState.saveStatus == SaveStatus.ERROR) {
                    SaveErrorBanner(
                        onRetry = { viewModel.retrySave() },
                        onCopy = {
                            onCopyText(viewModel.getCopyableContent())
                            onShowSnackbar(copiedMessage, null)
                        },
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }

                // Optional subtle folder / reminder metadata row
                if (!folderName.isNullOrBlank() || uiState.reminder != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    ) {
                        if (!folderName.isNullOrBlank()) {
                            AssistChip(
                                onClick = { if (!uiState.isReadOnly) onOpenFolderPicker() },
                                label = { Text(folderName) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = AppIcons.Folder,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                        }
                        if (uiState.reminder != null) {
                            AssistChip(
                                onClick = { if (!uiState.isReadOnly) openReminder() },
                                label = {
                                    Text(uiState.reminder?.earlyMinutes?.let { earlyIntervalLabel(it) }
                                        ?: stringResource(R.string.editor_action_reminder))
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = AppIcons.NotificationsActive,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                        }
                    }
                }

                // Single-line optional Title field
                val titleStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = typographyScale.titleSize,
                    lineHeight = typographyScale.titleLineHeight,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                )
                val titleContentDesc = stringResource(R.string.editor_title_content_description)
                val titlePlaceholder = stringResource(R.string.editor_title_placeholder)

                BasicTextField(
                    state = titleState,
                    readOnly = uiState.isReadOnly,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = titleStyle,
                    cursorBrush = SolidColor(colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
                    onKeyboardAction = {
                        bodyFocusRequester.requestFocus()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 12.dp)
                        .semantics { contentDescription = titleContentDesc }
                        .testTag(EDITOR_TITLE_FIELD_TAG),
                    decorator = { innerTextField ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (titleState.text.isEmpty()) {
                                Text(
                                    text = titlePlaceholder,
                                    style = titleStyle.copy(
                                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    ),
                                )
                            }
                            innerTextField()
                        }
                    },
                )

                // Continuous inline Markdown body editor
                MarkdownTextField(
                    state = bodyState,
                    onValueChange = { proposed ->
                        bodyState = applyMarkdownInput(bodyState, proposed, markdownEngine) { pendingDiscreteEdit = true }
                    },
                    documentSource = uiState.bodyMarkdown,
                    documentLayout = uiState.documentLayout,
                    markdownEngine = markdownEngine,
                    editorTextSize = editorTextSize,
                    isReadOnly = uiState.isReadOnly,
                    isFocused = isBodyFocused,
                    focusRequester = bodyFocusRequester,
                    onFocusChanged = { focused -> isBodyFocused = focused },
                    onToggleCheckbox = { lineIndex -> applyEditorCommand { viewModel.onToggleTaskCheckbox(lineIndex) } },
                    onToggleInlineStyle = { style -> applyEditorCommand { viewModel.onToggleInlineStyle(style) } },
                    onUndo = { applyEditorCommand { viewModel.undo() } },
                    onRedo = { applyEditorCommand { viewModel.redo() } },
                    onTextLayoutChanged = { layoutResult, plan, source ->
                        measuredBody = source
                        bodyTextLayout = layoutResult
                        bodyTransformPlan = plan
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPlaced { bodyTopInContent = it.positionInParent().y.toInt() }
                        .bringIntoViewRequester(bringIntoViewRequester),
                )

                // Breathing room at bottom so final lines stay clear of floating formatting toolbar
                Spacer(modifier = Modifier.height(120.dp))
            }

            // Contextual expressive formatting toolbar above keyboard
            if (!uiState.isReadOnly) {
                EditorFormattingToolbar(
                    activeFormatting = uiState.activeFormatting,
                    canUndo = uiState.canUndo,
                    canRedo = uiState.canRedo,
                    onSetBlockType = { blockType -> applyEditorCommand { viewModel.onSetBlockType(blockType) } },
                    onToggleInlineStyle = { style -> applyEditorCommand { viewModel.onToggleInlineStyle(style) } },
                    onUndo = { applyEditorCommand { viewModel.undo() } },
                    onRedo = { applyEditorCommand { viewModel.redo() } },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 12.dp),
                )
            }
        }
    }

    // Explicit confirmation before discarding a draft whose save failed
    if (uiState.showDiscardErrorDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDiscardErrorDialog() },
            title = { Text(stringResource(R.string.editor_discard_dialog_title)) },
            text = { Text(stringResource(R.string.editor_discard_dialog_message)) },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.retrySave() },
                ) {
                    Text(stringResource(R.string.editor_discard_dialog_retry))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { viewModel.dismissDiscardErrorDialog() }) {
                        Text(stringResource(R.string.editor_discard_dialog_stay))
                    }
                    TextButton(
                        onClick = { viewModel.confirmDiscardAndExit(onComplete = onNavigateBack) },
                    ) {
                        Text(
                            text = stringResource(R.string.editor_discard_dialog_discard),
                            color = colorScheme.error,
                        )
                    }
                }
            },
        )
    }

    // Confirmation before permanent deletion from Trash
    if (showDeleteForeverDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteForeverDialog = false },
            title = { Text(stringResource(R.string.editor_delete_forever_dialog_title)) },
            text = { Text(stringResource(R.string.editor_delete_forever_dialog_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteForeverDialog = false
                        viewModel.deletePermanently(onComplete = onNavigateBack)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.editor_delete_forever_confirm),
                        color = colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteForeverDialog = false }) {
                    Text(stringResource(R.string.editor_delete_forever_cancel))
                }
            },
        )
    }
}

@Composable
private fun SaveErrorBanner(
    onRetry: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        color = colorScheme.errorContainer,
        contentColor = colorScheme.onErrorContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag(EDITOR_SAVE_ERROR_BANNER_TAG),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(
                text = stringResource(R.string.editor_save_error_title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onCopy) {
                    Text(
                        text = stringResource(R.string.editor_save_error_copy),
                        color = colorScheme.onErrorContainer,
                    )
                }
                TextButton(onClick = onRetry) {
                    Text(
                        text = stringResource(R.string.editor_save_error_retry),
                        color = colorScheme.onErrorContainer,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun TrashedReadOnlyBanner(
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        color = colorScheme.surfaceContainerHigh,
        contentColor = colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag(EDITOR_TRASH_BANNER_TAG),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text = stringResource(R.string.editor_trash_banner_message),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = onRestore) {
                    Text(stringResource(R.string.editor_trash_action_restore))
                }
                TextButton(onClick = onDeleteForever) {
                    Text(
                        text = stringResource(R.string.editor_trash_action_delete_forever),
                        color = colorScheme.error,
                    )
                }
            }
        }
    }
}

const val EDITOR_SAVE_ERROR_BANNER_TAG = "editor_save_error_banner"
const val EDITOR_TRASH_BANNER_TAG = "editor_trash_banner"
