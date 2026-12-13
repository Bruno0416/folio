# Snackbars

Every message goes through `FolioSnackbarHost`.

## Colours

The host uses theme-following tokens only:

- `surfaceContainerHighest` container;
- `onSurface` text;
- `primary` action;
- a 1 dp `outlineVariant` border, so the container stays visible on AMOLED black.

`inverseSurface` is never used.

## Placement and insets

- The caller's `modifier` is applied to the host's **outermost** node.
  - Up to 0.4.1 it was applied to an inner `SwipeToDismissBox`. The parent `Box` therefore ignored the alignment and inset padding.
  - As a result, the editor's messages were drawn at the top-start of the window, under the status bar and cutout.
- The editor anchors messages at `TopCenter`, padded once by `WindowInsets.safeDrawing.only(Top)`.
- Library and Settings use the `Scaffold` snackbar slot, which applies its own insets.
- The host adds horizontal `safeDrawing` padding plus 16 dp horizontally and 12 dp vertically.
- Status bar heights are never hardcoded.

## Behaviour

- Swipe and the close button dismiss without running the action.
- Undo runs only from its own button.
- Timeouts follow the accessibility manager's recommended duration.
