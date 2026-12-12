# Android device validation

Measurements used an isolated Android 17 / API 37, x86_64 16 KB page-size emulator with synthetic data. The initial test configuration used 1080 × 2400 pixels at 420 dpi, two virtual CPUs, 2048 MiB RAM and SwiftShader. The MVP APK was installed first and updated in place with the debug candidate.

## Cold process start

The command was `adb -s emulator-5584 shell am start -W -S -n dev.folio.notes/.app.MainActivity`. Android reported these TotalTime values in milliseconds. One candidate launch reported UNKNOWN and delivered its intent to an existing instance. It is excluded.

| Debug build | Cold samples | Median | Range |
| --- | ---: | ---: | --- |
| 0.1.0 | 7 | 3959 ms | 3152–4746 ms |
| 0.2.0 development build | 6 | 3865 ms | 2627–7762 ms |

The host was compiling in parallel under memory pressure and the emulator subsequently terminated. These figures describe this run only. They do not demonstrate an improvement or a release-device latency budget. The local raw logs are in `build/qa/device/startup-mvp.txt` and `build/qa/device/startup-debug.txt`.

## Device checks

The integration run on the isolated API 37 emulator passed 27 instrumented tests in 28.21 s. The integrated revision 4386840 passed all 27 again in 36.025 s, including a real Compose split and undo of a pasted completed task. The suite covered Room repositories and an upgrade from the MVP schema, notification delivery and advance scheduling, Compose editing and undo, organizing notes, preferences, and accessibility semantics. Snackbar tests exercised dismiss and undo, bidirectional swipes, cancelled gestures, queue advancement, timeout and a theme change with a long message.

The visual pass used a 540 × 1200 pixel display at 240 dpi (360 × 800 dp), then 480 × 1080 pixels at the same density for the compact captures. Local evidence in `build/qa/device/` includes the empty library, grid and list with a synthetic note, editor, reminder sheet, drawer, settings, dark theme, 130% and 200% font scale and landscape. The images use synthetic content.

Two Android system palette presets changed the live library background from RGB(248, 250, 243) to RGB(255, 247, 252). Switching the system to night mode changed it to RGB(16, 13, 17). Colors were sampled from the real device screenshots.

### Figma comparison

Frame 13:4 shows the empty library at 360 × 800 dp. In the first implementation capture the title truncated at standard font size and the document glyph lacked its tonal shape. In revision 95034ed the title fits and the tonal cookie shape is visible. Frames 14:5, 15:3, 17:6 and 18:5 were also compared. The drawer now has destination counts and section headings, settings has a single compact preview, and the interval picker has a tonal row with a chevron. The editor retains the floating toolbar above the system IME. The first 360 dp comparison also identified excessive space around the grid/list controls and settings rows. A subsequent revision reduced header control widths, tightened group spacing and moved the current preference to the trailing edge. The local side-by-side is in `build/qa/device/figma-comparison.png`. System status icons and dynamic surface colors vary with the Android image and system palette.

## Optimized release smoke on Android 13

The R8 release APK with SHA-256 `d9dcd57f41037df1e01bd0d3ba6ad38fa3be072ae83c87ec18f1796466c022ab` was installed on a separate fresh API 33 Google APIs x86_64 AVD, with 1536 MiB, two vCPUs, 540 × 1200 pixels and SwiftShader. Twelve cold process starts measured a median of 1289.5 ms (838–2251 ms). After launch the empty library used 32,879 KiB total PSS and 118,976 KiB RSS. The capture script created a synthetic note, opened the interval selector, chose 15 minutes, dismissed the sheet, saved the note and switched views. Across this whole scripted UI session Android gfxinfo recorded 377 frames, 47 janky frames (12.47%), p50 16 ms, p95 65 ms and p99 200 ms. The host emulator and startup conditions differ from the API 37 debug runs.

On API 33, the debug in-memory Room integration fixture inserted 1,000 synthetic notes in 268 ms, searched in 2 ms, opened and analyzed a 32,470-character note in 3 ms, and saved an edit in 8 ms. These are individual operation timings. Storage measurements use the host SQLite harness for repeated samples.


## Minimum Android version

An isolated AOSP API 26 x86_64 emulator installed and started the optimized validation APK (SHA-256 `43fb645cc2830ce771f519f2cae3c83957389aa5bb8b16b9a6cfccd1597ee5ab`). The library opened in 717 ms on the first measured start. The appearance screen explained dynamic color availability, exposed manual palettes and switched the library to Amber immediately. Screenshots in `build/qa/device/api26/` include the settings selector and resulting library. A subsequent optimized build from 8c39eca (SHA-256 `6802fc04620a68c4893ed64670151ac6b90d64912baef9d502063ba5f28adf94`) also installed and launched on API 26 in 735 ms.

## Input, gestures and accessibility settings

Separate integrated runs passed 30/30 tests on API 26 (20.441 s) and API 37 (34.362 s). A previous API 33 run reproduced three Gboard failures. After correcting field transformation identity and IME composition handling, all 28 tests in that revision passed on API 33 (31.670 s). A rapid shell keyboard input probe had stored only "GsrPro" from "GestureProof" in the note body, while the title and search fields retained the complete string. The corrected editor retained eleven consecutive copies (132 characters) on reopening and in SQLite. The suite now checks rapid keyboard input and active IME composition against persisted Markdown.

On the API 37 emulator with system gesture navigation, a left-edge drag held at partial progress visibly moved the editor and displayed Android's back arrow. Reversing the drag restored the same screenshot and accessibility tree. A completed edge gesture with duration scales at zero returned to the library and the note reopened intact. The dispatcher test additionally observed editor geometry at partial progress, cancellation and commit. Local evidence includes `back-cancel.mp4`, `back-{before,progress,cancelled}.png` and `predictive-state.txt`.

After the grouped settings and header updates, the 320 dp-wide emulator showed the settings choices at 130% and 200% font scale. Scrolling reached Reset and opened its confirmation dialog. The review captures for the editor, early reminder and settings in `docs/screenshots/0.2.0/` came from the 360 dp emulator.

## Large Markdown documents on the real editor

The API 37 Compose integration fixture opened synthetic mixed-heading and checklist notes from the library, edited the start, middle and end, returned to the library and compared the complete persisted Markdown with the expected result. The table gives elapsed milliseconds for a single debug run. Each edit includes an explicit selection change, any resulting scroll or re-layout, input dispatch and Compose test idling. Save includes the return transition and repository verification.

| UTF-16 units | Open | Start edit | Middle edit | End edit | Save and verify |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 1,000 | 392 | 746 | 517 | 517 | 241 |
| 20,000 | 297 | 700 | 483 | 467 | 256 |
| 100,000 | 473 | 916 | 833 | 750 | 393 |
| 500,000 | 1,294 | 2,564 | 2,317 | 2,284 | 980 |

Before limiting text decoration to the viewport, the 100,000-unit note took 3,229 ms to open and 12,701 ms for its first edit. At 500,000 units, Compose failed to become idle within 60 seconds. With viewport decoration but before the distant-cursor scroll correction, the 500,000-unit middle and end edits took 13,566 and 14,069 ms. All four final documents passed exact storage comparisons in one 20.335-second run. The raw local outputs are in `build/qa/device/{long,window,cursor}-editor-*.txt`.

Revision fead23f passed 36/36 tests on API 37 in 99.473 s. The final app revision 2c9120a passed 37/37 in 84.313 s, including the new test that manually scrolls a focused note and checks that its reading position holds. It also passed that regression in isolation (3.815 s). The device logs are `api37-final-suite.txt`, `api37-final37.txt` and `api37-manual-reading.txt` in `build/qa/device/`.

With the real TalkBack service bound on API 37, the accessibility manager reported touch exploration enabled and a ten-second interactive timeout. The drawer's Folio heading received accessibility focus, which appeared as TalkBack's visible green outline in `talkback-focus.png`. This confirms service binding and one focus target. Spoken output and a complete screen-reader walkthrough were not evaluated.

## Warm input methodology for the optimized APK

The isolated API 26 AVD received a signed R8 validation APK and a separate synthetic clipboard helper. The helper filled the Android clipboard with mixed paragraphs, headings and checklists ending in an identifiable final task. A normal Android paste inserted the document into a new note. After its first durable save, six shell keyboard inputs appended “FolioX” at the active caret without moving the selection. Each input completed before the next began. SQLite checks used only the synthetic AVD and compared the saved Markdown byte for byte. Input-to-durable time includes polling and the app's autosave delay. Android gfxinfo counters were reset before this sequence.

Six additional physical key events appended “abcdef”. An independent instrumented helper sampled the editor region of the display until at least ten dark glyph pixels changed. The sample region excluded status bars, app bars, the formatting toolbar, the keyboard and the colored caret. Each time is an upper bound from key injection through detection in a screenshot, including capture and pixel comparison. This is a six-key observation with software rendering. The local harness sources and raw observations are in `build/qa/device/hot-harness/` and `build/qa/device/r8-*`. The smoke check also records screenshots of the end of the pasted document.

For release comparison, revision 8c39eca used the R8 APK with SHA-256 `6802fc04620a68c4893ed64670151ac6b90d64912baef9d502063ba5f28adf94`. At 20,000 characters the six visible changes took 432–490 ms (median 453 ms). The separate six-key gfxinfo window recorded 29 janky frames out of 43 and a 300 ms P95 frame duration. A 100,000-character comparison on that earlier release was interrupted by emulator disconnection while three AVDs shared the host. It provides no complete timing series.

The final R8 APK from d8e22b2, SHA-256 `3b25fa94de5e5dac9eb7cf6f9ee9e239d90e0925523db6b4518e7ff0916aeb33`, installed as version 0.2.0 without the debuggable flag. Android reported 515 ms for the first launch on API 26 (one observation). Only the API 26 emulator ran during these measurements, with 1024 MiB RAM, two virtual CPUs and SwiftShader. The table gives elapsed milliseconds.

| UTF-16 units | Paste to durable save | Key to visible change, median (range) | Key to durable save, median | Janky / rendered frames | Frame P95 |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 1,000 | 460 | 43.5 (41–49) | 416 | 0 / 26 | 5 |
| 20,000 | 478 | 62 (55–74) | 528 | 9 / 40 | 27 |
| 100,000 | 552 | 156.5 (142–170) | 523 | 18 / 28 | 109 |
| 500,000 | 1,516 | 777.5 (660–859) | 943.5 | 16 / 36 | 600 |

Each note retained its entire source plus all 12 additional characters. The 500,000-unit capture shows the final labeled checkbox rendered above the active caret and the keyboard. The per-key response on that stress fixture remains visibly slow. Raw records include `api26-final-installed.txt`, `r8-final-<size>.txt`, `r8-final-<size>-end.png` and `r8-final-<size>-gfxinfo.txt`. The final debug suite on API 33 passed 37/37, including the previously failing editor idle case, as recorded by the clean candidate gate in `build/reports/engineering/candidate-d8e22b2.log`. The previous revision passed 37/37 on API 37. Its gate rerun with d8e22b2 was interrupted by the emulator's disconnection.
