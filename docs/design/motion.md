# Motion

Folio animates with the pinned `expressive-motion-compose` library and the Material 3 Expressive motion scheme. All motion follows one policy, `FolioMotion`, in `design/FolioMotion.kt`. No code checks the system animator scale on its own.

## Motion modes

`MotionMode.resolve(userReduceMotion, animatorDurationScale)` selects one of three modes:

| Mode | When | Behaviour |
| --- | --- | --- |
| `Expressive` | Default | Spatial springs, scale, slide and the expressive Material motion scheme |
| `Reduced` | **Reduce motion** is on in Settings › Accessibility | Decorative motion is removed. State changes land in their final value on the next frame |
| `Disabled` | The system animator scale is 0 | Same as Reduced. Compose also shortens every remaining animation to zero |

`FolioTheme` provides:

- `LocalMotionMode`;
- `LocalReducedMotion`, so the library's own helpers such as `popOnChange` follow the Folio setting;
- the Material motion scheme from `materialMotionScheme(mode)`.

The preference is collected with `collectAsStateWithLifecycle`. A change recomposes the theme, so it applies to the next animation without a restart. Navigation transitions read the policy through `rememberUpdatedState` when a navigation starts, because the navigation graph keeps the lambdas it was built with.

## Why 0.3.2 looked the same in both modes

The 0.3.2 Reduced mode did three things:

- it swapped `MotionScheme.expressive()` for `MotionScheme.standard()`, which still slides sheets, the drawer, menus and switches with springs;
- it called the library's reduced specs, which only shorten tweens and critically damp springs;
- it used the library's 100–150 ms cross-fades.

`FolioNavHost` ignored the mode entirely, so screens kept sliding in. The per-destination transitions of Locked were also captured when the graph was built.

## Policy

- **`FolioMotion`** (`rememberFolioMotion(preset)`):
  - `spatial()` and `effects()` return `snap()` when reduced;
  - `spatialOrNull()` and `effectsOrNull()` return `null` for `animateItem`;
  - `enter {}` and `exit {}` return `EnterTransition.None` and `ExitTransition.None`;
  - `content {}` and `fadeThrough()` return `InstantContentTransform`.
- **`ReducedMotionScheme`** is the Material scheme in Reduced and Disabled modes. Every spatial spec and the default and slow effects specs are `snap()`. It covers ModalBottomSheet, the navigation drawer, Switch, RadioButton, Checkbox, SegmentedListItem and ListItem.
- **`fastEffectsSpec`** keeps a 100 ms linear opacity change (`ReducedFeedbackFadeMillis`). The Material ripple reads it (with `fastSpatialSpec`). Snapping it would hide the press feedback of a quick tap, as happens with Android's own animations off.
- **`InstantMotionScheme`** also snaps the fast effects spec. Material 1.5 drives a bottom sheet's hide and the drawer's close with that spec, and dropdown menus fade with it. `InstantMaterialMotionWhenReduced` wraps the following surfaces, and `ReducedMaterialMotionInside` gives their content back the reduced scheme, so rows keep the press fade:
  - `FolioMenu`;
  - every `ModalBottomSheet` (library actions and folder picker, preference choices, reminder picker);
  - the library's `ModalNavigationDrawer`.

## Inventory

| Surface | Expressive | Reduced and Disabled |
| --- | --- | --- |
| Screen change (`FolioNavHost`) | Slide 1/6 width + fade; back fades and slides out | Immediate |
| Opening the editor | Slide + fade | Immediate |
| Opening Locked | Slide 1/12 + fade | Immediate |
| Drawer opened by the menu button | Spring slide | Immediate (snap) |
| Dialogs (`FolioAlertDialog`) | Fade + scale 0.88 in, 0.94 out | Immediate |
| Bottom sheets | Spring slide and scrim fade | Immediate |
| Dropdown menus (`FolioMenu`) | Expand from the anchor | Immediate |
| Favorite and pin icons | `popOnChange` | No pop |
| Markdown checkbox | Colour change, check mark fades and scales from 0.6 | Immediate |
| Formatting toolbar active state | Colour animation | Immediate |
| Library scope, layout and state (`AnimatedContent`) | Fade through with scale | Immediate |
| Search bar ↔ top bar | Fade through | Immediate |
| Text fields (Morph corners, label, clear button) | Spring and fade | Immediate |
| Grid and list placement (`animateItem`) | Default placement and fade | Immediate |
| Private library states and items | Fade with 0.96 scale, placement | Immediate |
| PIN step and dots | Slide + fade, width spring | Immediate |
| PIN error | Static error text | Static error text |
| Snackbar | Fade + slide from the bottom | Immediate; swipe still follows the finger |
| Switch, radio, checkbox (Material) | Spring thumb and colour | Immediate; the ripple keeps its 100 ms fade |
| Theme change | Not interpolated | Not interpolated |

## Preserved interactions

Reduce motion keeps everything the user moves directly:

- predictive back;
- the search predictive-back preview, which follows the finger and snaps back on cancel;
- drawer, sheet and snackbar drags;
- scrolling and flings (Compose runs flings at a fixed scale);
- cursor movement and text selection;
- ripples;
- haptics.

Continuation animations after a gesture are snapped.

If the mode changes while an animation runs, that animation finishes with the spec it started with, which is at most a few hundred milliseconds, and the next one follows the new mode. State is never lost.

## Exceptions outside Folio's control

- System window animations of the keyboard (IME insets), BiometricPrompt and the system back preview animation of the activity are drawn by Android.
- Material's `LoadingIndicator` keeps its indeterminate morph, because it shows ongoing work.

## Rules

- Use `rememberFolioMotion(...)` and its helpers. Never call `rememberMotionSpec` or `MotionNavigation` directly, and never hard-code durations.
- Reduced motion removes slide, scale, overshoot and decorative fades. It never removes the state change.
- Do not play an exit animation before the action it confirms. Apply the result first.
- Key animated content by the meaning of the change, so typing does not re-run a transition.

## Evidence

`MotionPolicyRenderTest` captures the following at 16, 50, 100, 150 and 250 ms with the Compose test clock: dialogs, the sheet opening and hiding, menus, the drawer opening and closing, content swaps, the switch and navigation through `rememberNavMotion`. It plays each one in Expressive, then Reduced, then Expressive again, in a single composition. It runs on both a normal emulator and one with the animator scale set to 0.
