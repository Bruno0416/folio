# Haptics

Haptic feedback goes through `HapticFeedbackController`, which is provided as `LocalFolioHaptics`. Feature code fires a semantic `AppHaptic` event. It never calls `View.performHapticFeedback` or a `Vibrator` directly.

## Policy

A haptic plays only when Folio's **Haptic feedback** setting is on and Android's touch feedback setting is on (`HapticPolicy.allows`). `ViewHapticController` uses `View.performHapticFeedback`, which honours the system setting and needs no `VIBRATE` permission. Compose's own haptics, such as long-press and text handles, are wrapped by `GatedHapticFeedback`, so they follow the Folio setting too.

`DedupingHaptics` drops identical events that arrive within 60 ms. A single gesture therefore produces one pulse even if two layers react to it.

## Event matrix

| Event | Used for | API 34+ | API 30–33 | API 26–29 |
| --- | --- | --- | --- | --- |
| `Selection` | Segmented buttons, choice sheets, drawer scope and the folder picker; only when the value changes | `SEGMENT_TICK` | `CLOCK_TICK` | `CLOCK_TICK` |
| `ToggleOn` / `ToggleOff` | Switches, Markdown checkboxes, pin, favorite and formatting toggles | `TOGGLE_ON` / `TOGGLE_OFF` | `CLOCK_TICK` | `CLOCK_TICK` |
| `Confirm` | Destructive confirmations, restore, a reminder scheduled or removed, a PIN set | `CONFIRM` | `CONFIRM` | `CONTEXT_CLICK` |
| `Reject` | Wrong PIN, PIN confirmation mismatch, empty or duplicate folder name | `REJECT` | `REJECT` | `LONG_PRESS` |
| `Threshold` | Snackbar swipe crossing the dismiss threshold | `GESTURE_THRESHOLD_ACTIVATE` | `CLOCK_TICK` | `CLOCK_TICK` |
| `PinInput` / `PinDelete` | PIN keypad | `KEYBOARD_TAP` | `KEYBOARD_TAP` | `KEYBOARD_TAP` |
| `LongPress` | Reserved; maps to `LONG_PRESS` | `LONG_PRESS` | `LONG_PRESS` | `LONG_PRESS` |

Long-pressing a card to open its actions uses the Compose framework long-press haptic from `combinedClickable`. `GatedHapticFeedback` applies the same Folio setting to it.

## Privacy and saturation

- Every PIN digit and every delete produces the same pulse. The keypad never signals which digit was pressed, how many digits remain or whether a partial PIN is correct. `Reject` fires only after a complete attempt fails.
- No haptics during typing in the Markdown editor, scrolling, list placement or animation frames.
- Turning **Haptic feedback** off is silent. Turning it on plays one confirmation through `performBypassingPreference`, which still respects the system setting.

## Testing

`FolioFeedbackTest` covers:

- the policy matrix;
- deduplication;
- selection and toggle semantics;
- the per-API constant mapping;
- that PIN digits typed at human speed each produce feedback.

Tests use a recording controller. Production code never logs haptic events.
