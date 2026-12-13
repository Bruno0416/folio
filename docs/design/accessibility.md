# Accessibility

## Settings › Accessibility

These settings persist independently and are not affected by **Reset appearance**.

| Setting | Default | Effect |
| --- | --- | --- |
| Reduce motion | Off | Uses the `Reduced` motion mode: opacity and colour transitions only. Android's "Remove animations" overrides it with `Disabled`. |
| Haptic feedback | On | Enables Folio's semantic haptics. Android's touch-feedback setting must also be on. |

## Requirements for every change

- Touch targets are at least 48 × 48 dp. Inline checklist targets keep 48 dp of width and never overlap the next or previous line.
- Each control has a content description in Android resources. Switches use `Role.Switch` and checkboxes use `Role.Checkbox` with a tri-state value. Headings use heading semantics.
- Focus rings appear only in keyboard mode, and hardware keyboards can reach every action.
- Text scales to 200 %:
  - Settings rows move their trailing content below the text.
  - Dialog buttons wrap.
  - The PIN screen keeps its continue action visible.
- Contrast follows the Material roles. AMOLED keeps `onSurface` and `onSurfaceVariant`, which stay above 4.5:1 against true black.
- RTL layouts mirror directional icons. See [localization](localization.md).
- Errors in text fields are announced as a polite live region, with a warning icon in addition to colour.

## Validation

Before review, check each changed screen:

- at compact width (320 dp);
- at 200 % text;
- in Arabic (RTL);
- with TalkBack;
- with a hardware keyboard.
