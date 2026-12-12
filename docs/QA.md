# Folio Android v0.1.0 QA report

This historical report records the MVP validation. Of the 22 acceptance criteria, 19 passed, none failed and three still required physical or manual checks (CA18, CA19 and CA20).

## Environment

| Component | Resolved version |
|---|---|
| Launcher and daemon JDK | Eclipse Adoptium OpenJDK 21.0.12 |
| Gradle / Android Gradle Plugin | 9.6.1 / 9.5.3 |
| Kotlin and Compose compiler / KSP | 2.3.21 / 2.3.12 |
| Compile / target / minimum SDK | 37 / 36 / 26 |
| Compose BOM | 2026.06.00, stable UI, Foundation and Animation 1.12.0 |
| Material 3 Expressive | androidx.compose.material3:material3:1.5.0-beta02 |
| Room runtime, KTX, compiler and tests | 2.8.4, exported schema app/schemas/dev.folio.notes.data.db.FolioDatabase/1.json |
| DataStore Preferences / Navigation Compose | 1.1.7 / 2.9.6 |
| Coroutines Android and Test / Lifecycle and ViewModel Compose | 1.10.2 / 2.10.0 |
| Core KTX / Activity Compose | 1.18.0 / 1.13.0 |
| Test device | emulator-5554, Medium_Phone(AVD) - 17, Android 17 / API 37, sdk_gphone16k_x86_64 |
| Host | Linux 7.3.8-1-cachyos, x86_64 |

The MVP had a single app module, zero handwritten Java sources and no alpha, snapshot or nightly dependencies in the six configurations audited.

MaterialExpressiveTheme and MotionScheme.expressive() in FolioTheme.kt supplied tonal roles, shapes from 16 to 24 dp, navigation transitions and spatial/effect springs that respected system animation scale. FolioComponents.kt used FilledTonalToggleButton with ButtonGroupDefaults leading, middle and trailing shapes for the library layout selector and settings groups for theme, layout, density and editor text. EditorFormattingToolbar.kt used HorizontalFloatingToolbar above the keyboard. LoadingIndicator distinguished initial loading from the empty state.

## MVP artifact and manifest

The original debug APK at app/build/outputs/apk/debug/app-debug.apk measured 21,955,795 bytes (about 20.9 MiB). Its SHA-256 was `52c5e71baf49b12d3e1526ef191c599040d1a1e01459d6add53935797e3403b9`. Subsequent builds reuse this path.

The merged release manifest at app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml requested POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED and the internal signature permission DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION. It requested no internet, shared storage or exact alarm permissions. Backup was disabled with allowBackup, data_extraction_rules.xml and backup_rules.xml. ReminderAlarmReceiver and ReminderBootReceiver were unexported.

## Commands executed for v0.1.0

All commands below exited with code zero.

| Command | Observation |
|---|---|
| `./gradlew --version` | Gradle 9.6.1, Kotlin 2.3.21 and JVM 21.0.12 |
| `./gradlew :app:dependencyInsight --dependency androidx.compose.material3:material3 --configuration debugRuntimeClasspath` | Material 3 resolved to 1.5.0-beta02 |
| `./gradlew :app:dependencies --configuration <configuration>` | Six debug/release compile/runtime, unit-test and Android-test configurations inspected. Material 3 was the only reported beta |
| `./gradlew :app:testDebugUnitTest` | 79/79 JVM tests passed |
| `./gradlew :app:lintDebug` | Zero lint errors |
| `./gradlew :app:assembleDebug` | Produced the APK recorded above |
| `./gradlew :app:connectedDebugAndroidTest` | 17/17 instrumented tests passed on the API 37 AVD |

## MVP acceptance matrix

| ID | Result | Exercise and evidence |
|---|---|---|
| CA01 | PASS | Gradle dependency inspection and source audit confirmed the single Kotlin application module, six dependency configurations and exported Room schema. |
| CA02 | PASS | A clean offline install on emulator-5554 started cold in 770 ms. The empty library opened without a permission prompt. In FolioEndToEndIntegrationTest, one tap on “Nueva nota” focused the editor body. |
| CA03 | PASS | FolioEndToEndIntegrationTest.ca02_ca03, FolioRoomRepositoriesTest and EditorViewModelAutosaveTest covered closing three empty drafts with zero rows left, then creating an untitled two-line note with the first line used once as its card title. |
| CA04 | PASS | EditorViewModelAutosaveTest.immediateExitBefore300ms_flushesCleanlyOnApplicationScope flushed before the debounce elapsed without duplicating the ID. Room tests confirmed exact emoji and accented text after reload. |
| CA05 | PASS | The ViewModel tests delayedRepositoryResponse_neverRevertsNewerLocalTextOrMarksNewerRevisionSaved and writeFailure_retainsTextPromptsBeforeExitAndRetrySavesOnceWithoutDuplication preserved newer text, displayed “No se pudo guardar” and saved once after retry. |
| CA06 | PASS | FolioEndToEndIntegrationTest.ca06_ca07 and DefaultMarkdownEngineTest covered the Universidad example with a heading, tasks, bold text and a quote. Multiline paste preserved the Markdown source. |
| CA07 | PASS | MarkdownEditorComposeTest and ca06_ca07 toggled only the first task marker. Undo and redo switched the progress count between 0/2 and 1/2, and the reopened library showed “1 de 2”. |
| CA08 | PASS | DefaultMarkdownEngineTest, EditorUndoManagerTest and MarkdownEditorComposeTest covered 35+ parameterized T20 cases including headings 1–3, bullets, numbered lists, tasks, quotes, inline styles and code, arithmetic asterisks, escapes, incomplete syntax, backwards “café ☕” selection, Enter, Backspace and physical Ctrl+B/I/Z/Shift+Z shortcuts. |
| CA09 | PASS | FolioRoomRepositoriesTest on real Room verified trimmed names, rejection of blank and case-insensitive duplicates, moving notes and deleting a folder transactionally. Active, archived and trashed notes survived as unfiled. |
| CA10 | PASS | Room and LibraryViewModel tests exercised pinning A, favoriting B and A, then unpinning A. Pinned and other groups kept distinct rows and preserved contentUpdatedAtEpochMillis. |
| CA11 | PASS | Room repository and reminder service integration tests archived and unarchived a pinned favorite with a reminder. The note left active views and retained its folder, pin, favorite and alarm. |
| CA12 | PASS | FolioRoomRepositoriesTest.trashRestoreAndDeletePermanentlyHandleRemindersAndArchiveMemory confirmed trash canceled the alarm, preserved wasArchivedBeforeTrash, restored the archive state and permanently deleted both note and reminder. |
| CA13 | PASS | FolioRoomRepositoriesTest.searchSupportsAccentInsensitiveLiteralWildcardsAndStrictScoping and TextNormalizerTest matched “reunion” to “Reunión”. SQL LIKE escaped percent and underscore, and each query stayed within its scope. |
| CA14 | PASS | The grid/list exercise switched midway through a 100-note library and returned from the editor. FolioEndToEndIntegrationTest.ca14_ca15 and screenshots recorded AppearanceStore synchronization, stable note IDs and a DataStore-backed firstVisibleNoteId anchor. |
| CA15 | PASS | DataStoreAppearanceStoreTest and ca14_ca15 covered light/dark modes, four palettes, dynamic colors, density, font size and live preview. A pre-draw listener prevented a theme flash. Resetting preferences preserved notes and folders. The pre-Android 12 path was reviewed in source only. |
| CA16 | PASS | DefaultReminderServiceTest and RealNotificationAndAccessibilityTest covered denied permission and a blocked channel. The schedule persisted as BLOCKED_NO_PERMISSION (“Sin notificación”) and reconciled on re-enable. NotificationManager reported the “Recordatorios” channel and VISIBILITY_PRIVATE. |
| CA17 | PASS | JVM and Room reminder tests scheduled two notes at the same time, changed one and delivered its stale alarm. Note ID and revision distinguished URIs and request codes. Notification IDs stayed stable by note. The stale callback returned IGNORED_STALE_VERSION. |
| CA18 | NOT RUN | Deterministic reminder tests covered boot, clock/zone changes, UTC instant preservation and MISSED_OFFLINE without duplicate notifications. A full emulator reboot with a live upcoming and expired alarm remained outstanding. |
| CA19 | NOT RUN | RealNotificationAndAccessibilityTest.ca19_ca20_compact320dpAndFontScale200 and the compact screenshot showed usable actions at 320 dp and 200% font. Rotation with the soft keyboard visible and manual predictive-back cancellation remained outstanding. |
| CA20 | NOT RUN | Automated checks covered Role.Checkbox, Spanish labels for the FAB, menu, actions and favorite, and touch targets of at least 48 dp. The audible TalkBack journey with animation scale zero remained outstanding. |
| CA21 | PASS | FolioEndToEndIntegrationTest.ca21_performanceBenchmark_1000NotesAnd20kCharNote measured 288 ms to insert 1,000 notes, 2–3 ms for accent-insensitive literal search, 7 ms to open and parse 32,470 characters across 1,200+ lines, and 12 ms to edit and save. The debug run observed no ANR or library-wide parse per keystroke. |
| CA22 | PASS | Gradle and adb built and installed the app on emulator-5554. All 79 unit tests and 17 instrumented tests passed, lint reported zero errors and the installed app completed its basic journey. |

## Visual evidence and fixes

The eight captures in docs/screenshots were recorded on emulator-5554.

| File | Observation |
|---|---|
| 01_library_empty_light.png | Edge-to-edge light empty library with the extended FAB and no permission dialog |
| 02_editor_keyboard_universidad.png | Universidad note with heading, tasks, bold, quote and floating toolbar. The emulator showed its US hardware keyboard control instead of full-screen Gboard |
| 03_library_grid_light.png | Pinned and other grid sections, task progress “1 de 2”, folder and reminder |
| 04_library_list_light.png | Same ordering and actions in a list, with a two-line preview |
| 05_drawer_folders.png | Fixed drawer destinations and the Universidad folder |
| 06_reminder_sheet.png | Material pickers, battery delay notice and a readable HH:mm confirmation |
| 07_settings_dark.png | Dark preview, theme, Material You, four manual palettes, layout and density |
| 08_compact_font200.png | Reflow at 200% font scale without vertical clipping or overlap |

The MVP integration run found a main-thread navigation exception after flushAndExit completed on Dispatchers.IO. EditorScreen.kt and FolioNavHost.kt dispatched onNavigateBack through Dispatchers.Main.immediate. A ViewModel test also exposed a provisional empty draft left before the 300 ms debounce. flushBeforeExitInternal persisted its cleared content before discardEmptyNewDraft.

The extended FAB received an explicit accessible description for “Nueva nota”. The active quote bar moved 8 dp toward the left margin to clear its marker. Changes to LibraryScreen.kt and FolioComponents.kt corrected unpinned card contrast, premature ellipsis in list mode and reminder confirmation time formatting. The MVP screenshots were reviewed after those changes.

## Outstanding manual reproductions from v0.1.0

1. **CA18**. On a disposable emulator install the debug APK, permit notifications and create reminders two and five minutes ahead. Power off for three minutes or reboot after the first deadline. Verify the expired note appears under overdue and reopening the app does not duplicate a notification. Change the system time zone and confirm the future alarm fires at the original UTC instant.
2. **CA19**. Disable the emulator hardware keyboard or use a test device with Gboard visible. Rotate a long note to landscape while typing. Check the cursor remains above the toolbar, then cancel an in-progress back gesture and confirm the edit survives.
3. **CA20**. On the test device set animator, transition and window animation scales to zero and enable TalkBack. Navigate by focus through note creation, task toggling, favorite, archive and restore. Verify announcement of state and logical focus order.
