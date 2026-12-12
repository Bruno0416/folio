# RC2 visual and interaction review

The design source is Folio file `ojUydkIbTWqUutYzhvW6xK`. The review used frame-specific screenshots and component design context, including dimensions, typography, geometry and colors. The approved file was accessed read-only. Historical RC1 captures are under `build/qa/device/`. Local RC2 reference images and component descriptions are under `build/qa/rc2/figma/`. All device fixtures use synthetic notes. [Approved design](https://www.figma.com/design/ojUydkIbTWqUutYzhvW6xK/Folio?node-id=6-7) · [RC1 audit](reminder-design.md)

## Reminder states

The state filenames apply to both the RC1 and RC2 capture directories. Each reference is a distinct 360 × 800 frame. Android uses local system calendar strings, the user's time zone, system font scaling, system bars and dynamic color. The built-in date dialog preserves locale-aware keyboard input and calendar navigation. The 24-hour picker uses typed time entry when a clock face does not fit the available window. Action buttons and selector rows preserve 48 dp touch targets. The native dialogs show one actionable state at a time; the custom interval and removal design frames also include explanatory examples.

| State | Figma | Capture | RC1 discrepancy | RC2 treatment |
|---|---|---|---|---|
| Create | 17:6 | 01-create.png | Alarm glyph uncontained, year on every date | 36 dp tonal glyph container, 60 dp date/time tiles, same-year compact date |
| No advance | 17:57 | 02-none.png | Summary values wrap early | Summary on surfaceContainer, compact right-aligned time |
| Thirty minutes | 17:110 | 03-advance.png | Selected interval neutral | Active interval on primaryContainer |
| Interval choices | 17:166 | 04-intervals.png | Separate radio rows and missing back arrow | Connected 48 dp rows, 2 dp gaps, trailing selected check, back affordance, single selectable group |
| Custom amount | 17:212 | 05-custom.png | Dialog over sheet, separated unit chips | Dialog over note, contained unit choices with concentric 16/12 dp corners and 4 dp inset; invalid amount blocks confirmation |
| Date | 17:252 | 06-date.png | Two modal layers behind calendar | Native Material calendar over note with filled confirmation |
| Time | 17:352 | 07-time.png | Two layers, no 24-hour cue | Clock over note with explicit 24-hour title and filled confirmation |
| Main time in past | 17:389 | 08-past-main.png | Neutral tiles | Both invalid time controls use errorContainer |
| Advance in past | 17:446 | 09-past-advance.png | Warning used general error treatment | Distinct tertiary warning, interval-change and main-only actions |
| Previous day | 17:506 | 10-cross-midnight.png | Excess length with year | Short date and explicit previous-day label |
| Edit | 17:562 | 11-edit.png | Remove was outlined and consumed half the width | Compact error-container remove action and expanding primary save |
| Early delivered | 17:622 | 12-early-delivered.png | Dated values wrap early | Neutral delivered interval, independent main and early summaries |
| Overdue | 17:682 | 13-overdue.png | Neutral invalid tiles | Both invalid tiles tinted with error role, overdue guidance retained |
| Remove | 17:741 | 14-remove.png | Confirmation over sheet | Confirmation over note and filled destructive action |
| Permission denied | 17:767 | 15-permission.png | Uncontained settings action | Error panel icon, distinct filled Android settings action |
| Channel blocked | 17:825 | 16-channel.png | Uncontained settings action | Same banner geometry, channel-specific action |
| Alarm registration failed | 17:883 | 17-error.png | No status glyph, text-only retry | Warning glyph and filled retry action |

## Library, appearance and accessibility

| Area | Reference | Finding and treatment |
|---|---|---|
| Library, grid and list | 13:4, 13:51, 13:204 | Existing empty shape, toolbar, pinned section and stable cards were compared against the design. |
| Drawer | 14:5 | The RC1 capture showed hard divider lines between connected groups. Group spacing now separates destinations. The drawer is 308 dp wide and uses surfaceContainerLow, primaryContainer selection and 24 dp group end corners. |
| Settings | 18:5, 20:368 | The RC1 320 dp / 200% capture broke “sistema” across three lines to fit a trailing value. Values move below the label at large text sizes. Rows have a 56 dp minimum and grow with their content. The Material You row exposes a single switch with its checked state. |
| Reminder sheet at 200% | 20:331 | Date and time tiles stack vertically. Edit actions wrap into separate full-width rows. |
| Editor | 15:3, 20:485 | Floating formatting bar and native IME remain part of the editor. Its dark and dynamic colors follow system roles. |
| Snackbar | 12:528 | Product specification overrides the inverted reference surface. Close, swipe and Undo retain independent semantics. |

## Interaction changes

Choosing a library action previously removed its sheet immediately, skipping the exit transition. The sheet now finishes the native Material hide transition before dispatching one selection. The options list can scroll when the system font size reduces the available height. Preference selections apply immediately and animate their sheet closed. A successful scheduling operation persists first and plays the sheet exit. An interval choice changes the content within the same sheet. A modal date, time, removal or custom dialog replaces the sheet while preserving its draft.
