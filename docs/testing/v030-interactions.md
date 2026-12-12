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
