# Motion

Folio animates with the pinned `expressive-motion-compose` library and the Material 3 Expressive motion scheme. Code reads one policy and never checks the system animator scale on its own.

## Motion modes

`MotionMode.resolve(userReduceMotion, animatorDurationScale)` in `FolioFeedback.kt` selects one of three modes:

| Mode | When | Behaviour |
| --- | --- | --- |
| `Expressive` | Default | Spatial springs, scale and slide, and the expressive motion scheme |
| `Reduced` | **Reduce motion** is on in Settings › Accessibility | Opacity and colour changes only; no scale, slide or overshoot; the standard motion scheme |
| `Disabled` | The system animator scale is 0 | Same as Reduced; Android also shortens the remaining animations to zero |

`FolioTheme` provides `LocalMotionMode`. It also sets `LocalReducedMotion`, so every `rememberMotionSpec(...)` caller and `MotionNavigation.fadeThrough` follow the Folio setting without extra plumbing.

## Inventory

| Surface | Expressive | Reduced |
| --- | --- | --- |
| Library scope, layout and content state (`AnimatedContent`, `fadeThrough`) | Fade through with scale | Cross-fade |
| Private library states: loading, empty, no match, notes, failure | Fade with 0.96 scale | Fade |
| Private top bar ↔ search bar | Fade through | Cross-fade |
| Dialogs (`FolioAlertDialog`) | Fade + scale 0.88 in, 0.94 out | Fade |
| Bottom sheets | Material sheet motion | Material sheet motion (system-scaled) |
| Snackbar | Fade + slide from the bottom | Fade |
| Markdown checkbox | Colour animation; checkmark fades and scales from 0.6 | Colour animation and fade |
| Formatting toolbar active state | Container and content colour animation | Same |
| Favorite and pin icons in the editor | `popOnChange` | No pop |
| Grid and list items | `animateItem` placement | Placement without spring overshoot |
| Predictive back | Material and Navigation predictive back; private search closes before leaving Locked | Same; no scale preview |

## Rules

- Use `rememberMotionSpec(...)` and the `MotionNavigation` helpers. Do not hard-code durations.
- Reduced motion removes scale, slide and overshoot. It never removes the state change.
- Do not play an exit animation before the action it confirms. Apply the result first.
- Wrap animated content in a `key` or `contentKey` that matches the meaning of the change, so typing does not re-run the transition.
