# Interaction changes in 0.3.0

## Search and navigation

Library and search share a toolbar slot. Only the toolbar changes through the motion library’s fade-through transition. Search and browse each own scroll state for grid and list. The library query stays subscribed while search is visible. Each search result includes its scope and query so a late result cannot replace a newer query. The search field retains the selection managed by Compose.

A committed back gesture, the back button or dismissing the search keyboard restores browsing. A cancelled predictive gesture returns the toolbar to its original position. Opening a note suppresses keyboard-dismissal navigation while the editor takes focus. When the library leaves the screen, both note-summary streams discard their replay buffers. Returning to the library queries Room again, including after the user moves a public note into Locked.

Settings navigation waits for the drawer’s actual close operation. Repeated taps share a pending-navigation guard. Its supplied preferences come from the application’s existing appearance state.

## Menus and section geometry

The editor overflow, editor block and inline formatting selectors, and drawer folder menu share one Compose popup. Its geometry follows the local Morph Expressive reference at revision `016f333199969bc409266a600ce796cbaff0db28`. The outside radius is 24 dp, the padding is 4 dp and the exposed row corner is 20 dp. Intermediate row corners and inter-row gaps are smaller. Rows have a 48 dp minimum height. Value selectors expose a selected state. Action rows use normal, disabled or destructive treatments as appropriate. The existing note-card action sheet keeps the established bottom-sheet interaction.

The popup uses Material’s anchor positioning and native popup focus handling. Material controls the anchor-relative reveal. Folio’s shared motion preset controls the corner transition and keeps the full corner radius when reduced motion is active. Settings and drawer sections use 8 dp below their headers and 16 dp before the next section. Library headers use the same ratio with the active card density.

Drawer destinations use Fluent Regular when inactive and the matching Filled icon when selected. Settings remains a Filled action. Locked has no count.

## Automated coverage

`LibraryViewModelTest` exercises selecting scopes, restoring the original browsing context, rejecting superseded results and clearing retained public summaries when the library is no longer observed. `FolioMenuTest` exercises action selection, disabled items and dismissal on a device.

## Review evidence

On API 33, the R8 review APK from `3245be1` was exercised on `folio-install-rc21-api33` with synthetic notes. The test selected Favorites, opened and exited Settings, queried a missing term with the software keyboard active, created a disposable note and folder, and opened their contextual actions. Separate screenshots show the drawer in All notes and Favorites, the grouped editor and folder menus, the existing card action sheet, and the section spacing at 320 dp in dark mode with 130% and 200% text. The capture at 200% includes the scrolled preference rows. The emulator’s original density, dimensions, font setting and night mode were restored.

The permission explanation opened Android’s Folio notification settings. Returning preserved the same date, main time and selected five-minute lead. This run exercised the app-level permission path. On the final signed build, disabling only the Reminders channel led directly to Android’s channel-specific screen. After re-enabling that channel, the form retained its selected time and date and enabled scheduling.

The R8 search capture exposed a partly covered empty-state action above Gboard. Commit `0dce1e6` consumes the scaffold insets and applies IME padding to search content. The permission capture also exposed Spanish weekday labels in English. Commit `02fb7e8` uses the active locale for their formatting. The original captures document the observations before these two fixes. The final search recording shows the in-content clear action above Gboard; activating it restored results with the keyboard visible. The final channel screenshots show the localized weekday.

Local screenshots, recordings and the permission round-trip transcript are in `build/qa/v030/visual/`. The three recordings cover search, drawer and Settings navigation, and the editor menu. All seven JVM library-state tests passed. The test for replay eviction simulates six seconds away from the library before resubscribing.
