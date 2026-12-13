# Haptics

Haptic feedback goes through `HapticFeedbackController`, which is provided as `LocalFolioHaptics`. Feature code fires a semantic `AppHaptic` event. It never calls `View.performHapticFeedback` or a `Vibrator` directly.

## Policy

A haptic plays only when Folio's **Haptic feedback** setting is on and Android's touch feedback setting is on (`HapticPolicy.allows`).

- `ViewHapticController` calls `View.performHapticFeedback` without `FLAG_IGNORE_GLOBAL_SETTING`. Android therefore drops the request when touch feedback is off, and no `VIBRATE` permission is needed.
- Compose's own haptics, such as long-press and text handles, are wrapped by `GatedHapticFeedback`, so they follow the Folio setting too.
- Folio never falls back to the `Vibrator` service when Android refuses a request.

`DedupingHaptics` drops identical events that arrive within 60 ms, so a press that reaches two layers produces one pulse. Shared components own their haptic, so call sites must not add a second one:

- `NoteCard` and its overflow button;
- `SettingsListItem`;
- `ExpressiveRadioListItem`, which is silent for the active value;
- `ExpressiveSheetAction`;
- `ExpressiveSegmentedGroup`;
- `FolioMenuItem`;
- `FolioSearchTopBar`;
- the text field clear button;
- `FolioEmptyState`;
- `FolioSnackbarHost`.

`FolioDialogScope.dismiss(haptic)` plays a haptic only for explicit buttons. Back and outside taps are silent.

## Why 0.3.2 felt silent

| Cause | Effect |
| --- | --- |
| No event for presses | The FAB, cards, overflow, drawer, search, Settings, Locked and most buttons produced nothing |
| `TOGGLE_ON` / `TOGGLE_OFF` on API 34+ | On API 37 they play a TICK primitive at 0.5 and a LOW_TICK at 0.2. The second is imperceptible on many motors |
| `CLOCK_TICK` below API 34 | Plays TEXTURE_TICK, the weakest prebaked effect |
| Duplicated events at some call sites | Pin, favorite, restore and the folder picker fired two events; deduplication hid only identical ones |

The effects were measured with `cmd vibrator_manager feedback` and `dumpsys vibrator_manager` on API 37.

## Event matrix

| Event | Used for | Constant (API 26–29 / 30–33 / 34+) | Platform effect (API 37) |
| --- | --- | --- | --- |
| `Tap` | FAB, cards, overflow, opening menus, sheets, pickers, search, the drawer, toolbar actions, Cancel | `VIRTUAL_KEY` | CLICK |
| `Navigation` | Settings, Locked, Security, back and close buttons | `VIRTUAL_KEY` | CLICK |
| `Selection` | A different value in radio sheets, segmented buttons and drawer destinations | `CONTEXT_CLICK` / `CONTEXT_CLICK` / `SEGMENT_TICK` | TICK |
| `ToggleOn` | Switch on, task checked, pin, favorite, formatting on | `VIRTUAL_KEY` | CLICK |
| `ToggleOff` | Switch off, task unchecked, unpin, unfavorite, formatting off | `CONTEXT_CLICK` | TICK |
| `Confirm` | Archive, trash, restore, move, a reminder saved or removed, folder saved, PIN accepted, reset | `VIRTUAL_KEY` / `CONFIRM` / `CONFIRM` | CLICK |
| `Reject` | Wrong PIN after a complete attempt, mismatch, invalid folder name | `LONG_PRESS` / `REJECT` / `REJECT` | DOUBLE_CLICK |
| `Threshold` | Snackbar swipe crossing the dismiss point | `CONTEXT_CLICK` / `CONTEXT_CLICK` / `GESTURE_THRESHOLD_ACTIVATE` | TICK |
| `PinInput` / `PinDelete` | PIN keypad | `KEYBOARD_TAP` | CLICK |
| `LongPress` | Compose long press on cards (framework) | `LONG_PRESS` | HEAVY_CLICK |

On and off states stay distinguishable: on plays a CLICK, off a lighter TICK.

## Never

- Typing, spaces, Enter, autocorrection, automatic Markdown processing, autosave, programmatic cursor moves or IME input.
- Recomposition, restoring preferences, scrolling, list placement or animation frames.
- Re-selecting the value that is already active.
- Anything after Folio's setting is turned off. Turning the setting off is silent. Turning it on plays one confirmation through `performBypassingPreference`, which still respects Android's setting.
- A pattern that depends on the PIN. Every digit and every delete plays the same pulse, and `Reject` fires only after a complete attempt. A biometric unlock adds no haptic to BiometricPrompt's own.

## Timing

The haptic plays when the press is accepted, before navigation or the action starts (`withFeedback`). The controller holds the activity's root view, which outlives dialogs, sheets and destinations.

`Confirm` plays when the operation reports success, where a result is available:

- move to trash in the library;
- restore in the editor;
- private trash and move to public, after the vault write;
- saving and removing a reminder;
- folder save;
- PIN results.

Archive, unarchive, restore from the library sheet and move to folder are local Room updates that offer Undo and return no result. They confirm at the press. This is a deliberate exception.

## Diagnostics

Debug builds install `LogcatHapticTrace`. Read its output with `adb logcat -s FolioHaptics`. Each line contains:

- the calling Folio class;
- the event;
- the platform constant;
- the outcome: `Dispatched`, `RefusedByPlatform`, `DisabledInFolio`, `Deduplicated` or `ViewDetached`;
- Android's touch feedback setting and the API level.

The trace never contains text, note content, queries or which PIN key was pressed. Release and review builds install no trace, and R8 removes the class.

## Verification levels

1. **Semantic event:** `HapticCoverageTest` and the JVM tests use a recording controller.
2. **Request sent to Android and accepted:** the debug trace reports `Dispatched`.
3. **Played by the vibrator service:** `dumpsys vibrator_manager` lists the effect.
4. **Physically felt:** only a person holding a real device can check this. An emulator cannot validate intensity.
