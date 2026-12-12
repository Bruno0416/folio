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

## Android captures

The API 33 state suite passed all five instrumented tests in 22.325 seconds against the RC2 reminder implementation. The run produced all 17 new PNGs at 540 × 1200 pixels, with 240 dpi Android density. The test checks the selection group's selected semantics, returns from interval selection, and verifies that the sheet is absent underneath the custom and remove dialogs. The Linux-side triptychs in `build/qa/rc2/comparisons/states-*.jpg` show Figma, RC1 and RC2 from left to right at equal logical width. Raw captures are in `build/qa/rc2/screenshots/reminder-states/`; the runner transcript is `build/qa/rc2/api33-visual-tests.txt`.

All 17 states were examined. The grouped selector, dialog backdrop, tonal selections, invalid fields, grouped date/time tiles, compact removal action and settings/retry affordances now match their intended hierarchy. RC2's state 4 exercises the default selection instead of Figma's 30-minute sample. States 9 and 10 use an existing reminder and expose edit actions. States 15–17 use an empty advance interval. State 5 captures invalid input and then asserts a successful valid submission. Android's native calendar and clock use a larger accessible layout and platform-localized controls. The removal snackbar follows the active Folio theme after confirmation.

The integrated API 33 journey produced light and dark settings, the manual/dynamic switch, populated grid and list, drawer, editor with Gboard, inline favorite and pin changes, reminder selection, note actions, a themed Undo snackbar and landscape captures in `build/qa/rc2/screenshots/`. `recordings/library-editor-reminder.mp4` under the same RC2 evidence root covers 63.54 seconds at 540 × 1200. It contains 584 encoded video frames. The frames show the editor toolbar above Gboard, the keyboard leaving before interval selection, stable icon bounds, frame continuity returning to the library and opening the drawer. The recording was used for visual review. Its frame delivery under SwiftShader is unsuitable for estimating physical-device refresh or jank. Android's window size, night mode, orientation, font scaling, hardware-keyboard setting and accessibility timeout were restored.

At 320 dp and 200%, the RC2 capture confirmed vertically stacked reminder tiles and the new text-first preference layout. It also uncovered a remaining ellipsis on the library scope. The follow-up moves the scope title below the navigation and view controls at large text sizes, as specified in frame 20:283. The original failure capture is retained as `library-320-2.0-before-title.png`.

## Final API 37 review

The final device capture used commit `ba4fcc81c3680783eec504c93af2b0e2d35380f8` and installed debug APK SHA-256 `ba2365fd35f33ded5259e17a96d881ebf99b48eb3c1197f5ea0eef4c389e19ec`. The 17 reminder images came from the final 40-test API 37 run. The walkthrough used a 540 × 1200 pixel display at 240 dpi and a temporary 320 dp width at 200% font scale. The device settings receipt records their restoration.

| Criterion | Verdict | Final evidence |
|---|---|---|
| UI-01 | PASS | Side-by-side comparisons cover the 17 reminder states, grid, list, drawer, editor, settings and compact library. Pin and favorite indicators appear above the grid title and alongside the list title. The full library heading fits below the controls at 320 dp and 200%. |
| RC2-08 | PASS | All 17 states from page 6:7 appear in the final API 37 capture set. Each state was compared against its own frame. |
| RC2-09 | PASS | The nine interval choices form a connected group. A trailing check identifies the selected option, the custom entry has a chevron, and the back control returns to the picker. |
| RC2-10 | PASS | The date, time, custom interval and removal dialogs appear over the note. Native calendar/time entry, system window dimming and locale account for differences in dialog dimensions and labels. |
| RC2-11 | PASS | The final pairs show primary-container selection, invalid-time tiles, permission and failure panels, an independent warning for an early notice in the past, and the grouped end/corner shapes. |
| RC2-12 | PASS | The API 33 snackbar capture shows the themed surface, Undo and close above the FAB. The final API 37 suite passed both swipe directions, cancelled swipe, explicit close, timeout, queue and theme-change tests. |
| RC2-13 | FAIL | Drawer closure and sheet positioning are corrected. Four captured frames still briefly lose the keyboard layer immediately before the keyboard starts its exit. |
| RC2-14 | PASS | Predictive Back exposed the editor and preserved its semantics after cancellation. A subsequent committed gesture reached the library. The final instrumented test also verified editor bounds and text persistence. |

The reviewed deviations preserve Android behavior and the release's product decisions. System colors follow the actual device seed. The selector retains 48 dp targets, making the nine-row sheet taller than the illustration with 46 dp rows. Android provides calendar localization, IME chrome and system-bar sizes. The creation FAB uses the filled edit glyph available in the pinned Fluent catalog. Compact settings keeps the live preview available and allows vertical scrolling. Card excerpts remain abbreviated; the editor displays the full source. The themed snackbar follows the explicit product exception.

### Recorded transitions

All 381 encoded frames of the 29.44-second final clip were decoded in presentation order. The frame index, timestamps, per-frame green-channel extrema, modal-pixel fraction and consecutive-frame differences were recorded after area-downsampling to 108 × 240. Timestamped montages were inspected at the keyboard and drawer transitions. The largest single-color fraction across the clip was 90.64%. Full-window content remained visible throughout.

- **Editor to reminder.** At 10.092–10.141 seconds (frames 167–170), the keyboard pixels disappear while the toolbar remains at the keyboard's previous height. The keys return at 10.159 seconds and then slide away. This interruption spans approximately 67 ms. From 10.226 seconds the sheet enters from the bottom and settles without the previous keyboard-sized gap. The title and body remain visible. The recording alone cannot assign the transient to Folio, Gboard or the emulator compositor.
- **Drawer to settings.** From 27.956 to approximately 28.022 seconds the drawer retracts across the library. The drawer is offscreen before the settings crossfade appears at 28.27 seconds. The library remains visible between the two transitions.
- **Predictive Back.** The progress capture differs from the before image in 27,055 of 583,200 content-region pixels. After cancellation, 84 pixels differ and the recorded accessibility labels are identical. The comparison excludes system bars, uses exact RGB equality and does not establish pixel identity. The committed capture shows the library. SwiftShader screen recordings do not measure a physical display's refresh rate.

The local review bundle under `build/artifacts/v0.2.0-rc2/` contains the final video in `recordings/final-editor-reminder-drawer.mp4`, frame metrics in `reports/final-visual-frame-metrics.tsv`, and raw screenshots, side-by-side Figma comparisons and the timestamped montages in `screenshots/final-api37/`. The earlier API 33 evidence remains separately identifiable.
