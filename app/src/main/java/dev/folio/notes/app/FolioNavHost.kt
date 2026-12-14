package dev.folio.notes.app

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.animation.EnterTransition
import dev.folio.notes.design.LocalMotionMode
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.State
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import dev.folio.notes.design.FolioSnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.folio.notes.R
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.feature.editor.EditorScreen
import dev.folio.notes.feature.editor.EditorViewModel
import dev.folio.notes.feature.library.LibraryScreen
import dev.folio.notes.feature.library.LibraryViewModel
import dev.folio.notes.feature.library.MoveToFolderSheet
import dev.folio.notes.feature.reminders.ui.ReminderPickerSheet
import dev.folio.notes.feature.settings.SettingsScreen
import dev.folio.notes.feature.about.AboutScreen
import dev.folio.notes.feature.about.LicenseDetailScreen
import dev.folio.notes.feature.about.LicensesScreen
import dev.folio.notes.feature.about.PrivacyPolicyScreen
import dev.folio.notes.feature.about.ProjectLicenseScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

private object FolioRoutes {
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val ABOUT_PRIVACY = "about/privacy"
    const val ABOUT_LICENSES = "about/licenses"
    const val ABOUT_PROJECT_LICENSE = "about/project-license"
    const val ABOUT_LICENSE = "about/licenses/{componentId}"
    fun aboutLicense(componentId: String): String = "about/licenses/${Uri.encode(componentId)}"
    const val LOCKED = "locked?move={move}&open={open}&security={security}"
    fun locked(move: String? = null, open: String? = null, security: Boolean = false): String =
        "locked?move=${Uri.encode(move.orEmpty())}&open=${Uri.encode(open.orEmpty())}&security=$security"
    const val EDITOR_PATTERN =
        "editor/{noteId}?isNew={isNew}&folderId={folderId}&favorite={favorite}"

    fun editorRoute(
        noteId: String,
        isNew: Boolean,
        folderId: String? = null,
        favorite: Boolean = false,
    ): String {
        val encodedId = Uri.encode(noteId)
        val encodedFolder = folderId?.let { Uri.encode(it) }.orEmpty()
        return "editor/$encodedId?isNew=$isNew&folderId=$encodedFolder&favorite=$favorite"
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FolioNavHost(
    container: AppContainer,
    appearanceSettings: AppearanceSettings,
    pendingOpenNoteId: String?,
    onPendingOpenNoteConsumed: () -> Unit,
) {
    dev.folio.notes.feature.reminders.ui.FirstNotificationPermission {
        container.reminderService.refreshNotificationAvailability()
        container.applicationScope.launch {
            container.reminderService.reconcileReminders(dev.folio.notes.core.model.ReconcileTrigger.NOTIFICATION_SETTINGS_CHANGED)
        }
    }
    val navController = rememberNavController()
    val context = LocalContext.current
    val resources = LocalResources.current
    val coroutineScope = rememberCoroutineScope()
    val noteSnackbarHostState = remember { SnackbarHostState() }

    val libraryViewModel: LibraryViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LibraryViewModel(
                    notesRepository = container.notesRepository,
                    foldersRepository = container.foldersRepository,
                    reminderService = container.reminderService,
                    appearanceStore = container.appearanceStore,
                    clock = container.clock,
                ) as T
            }
        },
    )

    val folders by libraryViewModel.folders.collectAsStateWithLifecycle()

    suspend fun openPendingNote(targetId: String) {
        val existing = container.notesRepository.getNote(targetId)
        if (existing != null) {
            navController.navigate(
                FolioRoutes.editorRoute(noteId = targetId, isNew = false),
            ) {
                popUpTo(FolioRoutes.LIBRARY) { inclusive = false }
                launchSingleTop = true
            }
        } else if (container.vault.isPrivate(targetId)) {
            navController.navigate(FolioRoutes.locked(open = targetId)) {
                popUpTo(FolioRoutes.LIBRARY)
                launchSingleTop = true
            }
        } else {
            navController.popBackStack(FolioRoutes.LIBRARY, inclusive = false)
            noteSnackbarHostState.showSnackbar(
                message = resources.getString(R.string.msg_note_not_found),
                duration = SnackbarDuration.Short,
            )
        }
    }

    // Handle deep-link from reminder notifications (cold start or singleTop onNewIntent).
    // The request is consumed only after it is handled: clearing it first changes this effect's
    // key, and the recomposition would cancel the lookup before it navigates (seen when a
    // notification brings a stopped activity back to the front).
    LaunchedEffect(pendingOpenNoteId) {
        val targetId = pendingOpenNoteId ?: return@LaunchedEffect
        try {
            openPendingNote(targetId)
        } finally {
            onPendingOpenNoteConsumed()
        }
    }

    // The graph keeps the transition lambdas it was built with, so they read the motion policy
    // through this state when a navigation starts. A preference change applies to the next
    // navigation without restarting Folio.
    val navMotion by rememberNavMotion()

    NavHost(
        navController = navController,
        startDestination = FolioRoutes.LIBRARY,
        enterTransition = { navMotion.forwardEnter(divisor = 6) },
        exitTransition = { navMotion.fadeExit() },
        popEnterTransition = { navMotion.fadeEnter() },
        popExitTransition = { navMotion.backExit() },
    ) {
        composable(
            route = FolioRoutes.LIBRARY,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
        ) {
            LibraryScreen(
                viewModel = libraryViewModel,
                appearanceSettings = appearanceSettings,
                reminderService = container.reminderService,
                clock = container.clock,
                snackbarHostState = noteSnackbarHostState,
                onCreateNewNote = { folderId, isFavorite ->
                    val newId = UUID.randomUUID().toString()
                    navController.navigate(
                        FolioRoutes.editorRoute(
                            noteId = newId,
                            isNew = true,
                            folderId = folderId,
                            favorite = isFavorite,
                        ),
                    )
                },
                onOpenNote = { noteId ->
                    navController.navigate(
                        FolioRoutes.editorRoute(noteId = noteId, isNew = false),
                    )
                },
                onOpenLocked = { navController.navigate(FolioRoutes.locked()) { launchSingleTop = true } },
                onLockNote = { id -> navController.navigate(FolioRoutes.locked(move = id)) { launchSingleTop = true } },
                onOpenSettings = {
                    navController.navigate(FolioRoutes.SETTINGS) { launchSingleTop = true }
                },
                onOpenAbout = {
                    navController.navigate(FolioRoutes.ABOUT) { launchSingleTop = true }
                },
            )
        }

        composable(
            route = FolioRoutes.EDITOR_PATTERN,
            arguments = listOf(
                navArgument("noteId") { type = NavType.StringType },
                navArgument("isNew") {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument("folderId") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("favorite") {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
        ) { backStackEntry ->
            val noteId = backStackEntry.arguments?.getString("noteId").orEmpty()
            val isNew = backStackEntry.arguments?.getBoolean("isNew") ?: false
            val rawFolder = backStackEntry.arguments?.getString("folderId").orEmpty()
            val initialFolderId = rawFolder.ifEmpty { null }
            val initialFavorite = backStackEntry.arguments?.getBoolean("favorite") ?: false

            val editorViewModel: EditorViewModel = viewModel(
                viewModelStoreOwner = backStackEntry,
                key = "editor_$noteId",
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return EditorViewModel(
                            noteId = noteId,
                            isNewDraft = isNew,
                            initialFolderId = initialFolderId,
                            initialFavorite = initialFavorite,
                            notesRepository = container.notesRepository,
                            reminderService = container.reminderService,
                            markdownEngine = container.markdownEngine,
                            clock = container.clock,
                            applicationScope = container.applicationScope,
                        ) as T
                    }
                },
            )

            val editorUiState by editorViewModel.uiState.collectAsStateWithLifecycle()
            var showFolderSheet by remember { mutableStateOf(false) }
            var showReminderSheet by rememberSaveable { mutableStateOf(false) }

            val resolvedFolderName = remember(editorUiState.folderId, folders) {
                editorUiState.folderId?.let { id ->
                    folders.firstOrNull { it.folder.id == id }?.folder?.name
                }
            }

            fun showEditorMessage(message: String, undoAction: (() -> Unit)? = null) {
                coroutineScope.launch {
                    val result = noteSnackbarHostState.showSnackbar(
                        message = message,
                        actionLabel = if (undoAction != null) {
                            resources.getString(R.string.action_undo)
                        } else {
                            null
                        },
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        undoAction?.invoke()
                    }
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                EditorScreen(
                    viewModel = editorViewModel,
                    editorTextSize = appearanceSettings.editorTextSize,
                    folderName = resolvedFolderName,
                    onNavigateBack = {
                        coroutineScope.launch(Dispatchers.Main.immediate) {
                            navController.popBackStack()
                        }
                    },
                    onLockNote = {
                        navController.navigate(FolioRoutes.locked(move = noteId)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenFolderPicker = {
                        coroutineScope.launch {
                            editorViewModel.ensurePersistedForMetadataAction()
                            showFolderSheet = true
                        }
                    },
                    onOpenReminderSheet = {
                        coroutineScope.launch {
                            val persisted = editorViewModel.ensurePersistedForMetadataAction()
                            if (persisted) {
                                showReminderSheet = true
                            } else {
                                showEditorMessage(resources.getString(R.string.reminder_error_empty_note))
                            }
                        }
                    },
                    onShowSnackbar = ::showEditorMessage,
                    onCopyText = { text ->
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Folio", text))
                    },
                    markdownEngine = container.markdownEngine,
                )

                FolioSnackbarHost(
                    hostState = noteSnackbarHostState,
                    modifier = Modifier
                        // The editor keeps its messages at the top, clear of the formatting bar
                        // and the keyboard; the safe drawing inset keeps them below the status
                        // bar and any display cutout.
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
                )
            }

            if (showFolderSheet) {
                MoveToFolderSheet(
                    currentFolderId = editorUiState.folderId,
                    folders = folders,
                    onSelectFolder = { folderId, folderName ->
                        editorViewModel.setFolder(folderId)
                        showEditorMessage(resources.getString(R.string.msg_note_moved, folderName))
                    },
                    onDismiss = { showFolderSheet = false },
                )
            }

            if (showReminderSheet) {
                ReminderPickerSheet(
                    noteId = noteId,
                    existingReminder = editorUiState.reminder,
                    reminderService = container.reminderService,
                    clock = container.clock,
                    onDismiss = { showReminderSheet = false },
                    onResultMessage = { message -> showEditorMessage(message) },
                )
            }
        }

        composable(
            route = FolioRoutes.LOCKED,
            arguments = listOf(
                navArgument("move") { type = NavType.StringType; defaultValue = "" },
                navArgument("open") { type = NavType.StringType; defaultValue = "" },
                navArgument("security") { type = NavType.BoolType; defaultValue = false },
            ),
            enterTransition = { navMotion.forwardEnter(divisor = 12) },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
        ) { entry ->
            dev.folio.notes.feature.locked.LockedScreen(
                vault = container.vault,
                markdownEngine = container.markdownEngine,
                appearance = appearanceSettings,
                onExit = { navController.popBackStack() },
                movePublicNoteId = entry.arguments?.getString("move")?.ifEmpty { null },
                openPrivateNoteId = entry.arguments?.getString("open")?.ifEmpty { null },
                startInSecuritySettings = entry.arguments?.getBoolean("security") == true,
                onMoved = {
                    navController.popBackStack(FolioRoutes.LIBRARY, inclusive = false)
                    coroutineScope.launch {
                        noteSnackbarHostState.showSnackbar(resources.getString(R.string.private_moved), duration = SnackbarDuration.Short)
                    }
                },
            )
        }

        composable(route = FolioRoutes.SETTINGS) {
            SettingsScreen(
                appearanceStore = container.appearanceStore,
                onOpenSecurity = { navController.navigate(FolioRoutes.locked(security = true)) { launchSingleTop = true } },
                onNavigateBack = { navController.popBackStack() },
            )
        }

        composable(route = FolioRoutes.ABOUT) {
            AboutScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenPrivacyPolicy = { navController.navigate(FolioRoutes.ABOUT_PRIVACY) { launchSingleTop = true } },
                onOpenLicenses = { navController.navigate(FolioRoutes.ABOUT_LICENSES) { launchSingleTop = true } },
                onOpenProjectLicense = { navController.navigate(FolioRoutes.ABOUT_PROJECT_LICENSE) { launchSingleTop = true } },
            )
        }

        composable(route = FolioRoutes.ABOUT_PROJECT_LICENSE) {
            ProjectLicenseScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable(route = FolioRoutes.ABOUT_PRIVACY) {
            PrivacyPolicyScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable(route = FolioRoutes.ABOUT_LICENSES) {
            LicensesScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenComponent = { id -> navController.navigate(FolioRoutes.aboutLicense(id)) { launchSingleTop = true } },
            )
        }

        composable(
            route = FolioRoutes.ABOUT_LICENSE,
            arguments = listOf(navArgument("componentId") { type = NavType.StringType }),
        ) { entry ->
            LicenseDetailScreen(
                componentId = entry.arguments?.getString("componentId").orEmpty(),
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}

/** Navigation transitions under the current motion policy. Reduced modes switch screens at once. */
internal class NavMotion(
    val reduced: Boolean,
    val spatial: FiniteAnimationSpec<IntOffset>,
    val effects: FiniteAnimationSpec<Float>,
) {
    fun forwardEnter(divisor: Int): EnterTransition =
        if (reduced) EnterTransition.None else slideInHorizontally(spatial) { it / divisor } + fadeIn(effects)

    fun fadeEnter(): EnterTransition = if (reduced) EnterTransition.None else fadeIn(effects)

    fun fadeExit(): ExitTransition = if (reduced) ExitTransition.None else fadeOut(effects)

    fun backExit(): ExitTransition =
        if (reduced) ExitTransition.None else slideOutHorizontally(spatial) { it / 6 } + fadeOut(effects)
}

/**
 * The current [NavMotion] as state. Read it inside transition lambdas so a graph built once follows
 * the motion preference live.
 */
@Composable
internal fun rememberNavMotion(): State<NavMotion> = rememberUpdatedState(
    NavMotion(
        reduced = LocalMotionMode.current.reduced,
        spatial = MaterialTheme.motionScheme.defaultSpatialSpec(),
        effects = MaterialTheme.motionScheme.defaultEffectsSpec(),
    ),
)
