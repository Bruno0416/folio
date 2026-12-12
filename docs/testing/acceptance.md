# Folio 0.2.0 engineering acceptance

The baseline and release validation guides identify the starting inputs, private dependencies, toolchain and promotion procedure. The MVP report is historical. Current device evidence is recorded separately in device-validation.md. Local binary evidence belongs in build/qa and build/validation-release.

| Criteria | Status | Evidence and scope |
|---|---|---|
| ENG-01, ENG-02 | PASS | Root governance and formatting conventions were established before feature edits. Original sources remain available at a104a16. |
| ENG-03 | PASS | Product, development, architectural, historical QA and release documentation are in English. Spanish UI resources are preserved. |
| ENG-04 | PASS | EditorConfig, source-check.py, Android Lint, strict Gradle checksum verification and checkDependencyPolicy are integrated into scripts/check.sh. |
| ENG-05 | PASS | Six resolved classpaths were inspected. The 186-module report and OSV query results live in app/build/reports/dependency-policy. |
| ENG-06, ENG-07 | PASS | GitHub API verified repository-level Actions disabled, CI_ENABLED=false, zero runs after private repository creation. |
| ENG-08 | PASS | Four guarded workflows pass YAML checks and actionlint. Signing requires a separate protected environment. |
| ENG-09 | PASS | Local scripts exercise JVM tests, dependency rules, lint, both builds and artifact checks. Candidate validation targets a named disposable emulator. |
| ENG-10 | PASS | APK and AAB each reject incorrect signer, version, checksum, modified content and missing signing. |
| ARCH-01, ARCH-02, ARCH-03 | PASS | Feature-owned adapters and presentation use shared pure Kotlin contracts. Room retains one owner. Source boundary checks run with every local quality pass. |
| ARCH-04 | PASS | MvpMigrationTest opens a populated schema-1 fixture through the production database builder and checks preserved note, folder and reminder data. |
| ARCH-05 | PASS | ADR 0001 compares full and incremental parsing, structural operations and JNI tradeoffs. Kotlin remains the editor runtime. |
| LIB-01, LIB-02, LIB-03 | PASS | Clean bootstrapping resolved the two independent WallHub Git revisions. Semantic icon getters and motion feedback use their public APIs. |
| EDIT-01, EDIT-02, EDIT-03, EDIT-04, EDIT-05, EDIT-06 | PASS | StructuralEditingTest and MarkdownEditorComposeTest exercise mixed selections, line starts, paste, split, checkbox state, backspace and atomic undo. |
| UI-02, UI-03, UI-04 | PASS | AppIcons serves product vectors. Library groups, preference sheets and tonal empty states were inspected on a disposable Android 17 emulator. |
| UI-06 | PASS | Two real system palettes yielded distinct colors. Dark mode and manual palette restoration use independent preference fields. |
| UI-07, UI-08 | PASS | FolioSnackbarHostTest exercises action, explicit dismiss, swipe in both directions, cancelled gestures, queue, timeout, long text and theme change. |
| REM-01, REM-02, REM-03, REM-04, REM-05 | PASS | Unit, real Room and picker tests cover primary and early delivery, stale schedules, permission state and legacy reminders. Android delivery uses inexact alarms. |
| QA-04 | PASS | Host editing and SQLite distributions, emulator cold starts, RSS/PSS and gfxinfo measurements are documented with conditions. |
| DOC-01, DOC-02, DOC-03 | PASS | README includes actual captures. Setup, contribution and release guides document clean dependency checkout, local checks, signing boundaries and CI suspension. |
| EDIT-07 | PASS | Differential Unicode edits, composing input with Android 13 Gboard and rapid hardware text injection exercise the UTF-16 edit path. The final saved text is checked in Room. |
| UI-09 | PASS | System motion settings are respected by the Compose animation clock and private motion effects. Editor navigation was exercised with animations disabled. |
| UI-10 | PASS | The activity back dispatcher drove a 75% gesture, observed the editor move, cancelled to identical bounds, and committed a subsequent gesture with content read back from Room. A real injected edge gesture on the virtual-navigation AVD produced identical before/after screenshots on cancellation and reached the library when committed. |
| QA-01, QA-02, QA-03 | PASS | JVM regression tests and real Android instrumentation cover the Markdown engine, Room migration, reminders, preferences, end-to-end editing and snackbar behavior. The integrated JVM suite passed all 93 tests. API 37 ran 37/37 tests at 2c9120a. API 33 with Gboard ran 37/37 on d8e22b2, including the previously blocking checkbox regression, manual scrolling and exact storage of a 500,000-character note. |
| QA-05 | PASS | Five core screens were compared side by side, and all 17 reminder states were rendered and compared with their respective Figma frames. See the device report for coverage and open visual differences. |
| QA-06 | PASS | The locally signed APK passed apksigner, checksum, package/version and ABI checks. The APK SHA-256 is 3b25fa94de5e5dac9eb7cf6f9ee9e239d90e0925523db6b4518e7ff0916aeb33 and the manifest identifies d8e22b2 as its source. |
| UI-05 | PASS | The nested settings preview computes its exterior radius from its inner card radius and actual padding in both densities. Grouped controls use connected corner shapes, with independent pill and circle controls. |
| UI-11 | PASS | The 320 dp settings screen was exercised at 130% and 200% font scale, including scrolling to reset and operating its dialog. Library and landscape captures are in the disposable-device report. |
| EDIT-08 | FAIL | The 500,000-character fixture opens, accepts edits at three positions and round-trips the exact Markdown. Direct cursor jumps reduced distant selection and editing from 13.6–14.1 seconds to 2.28–2.32 seconds in the debug harness. On the final R8 APK the six-key median to observed ink was 156.5 ms at 100,000 characters and 777.5 ms at 500,000 on API 26. |
| UI-01 | FAIL | Core screens and components were compared with Figma and adjusted. Exact visual equivalence for every component, variant and accessibility frame has not been demonstrated. The reminder design audit records individual reference states. |
| QA-07 | PASS | The high-severity composing-text loss, rapid-input loss, save-before-trash failure and API 33 recomposition loop have passing regressions. The audit retains large-document latency and visual discrepancies as open findings. |

## Candidate receipts

The clean candidate run at d8e22b2 passed 93 JVM tests and 37 Android tests. Lint produced 25 warnings, one hint and zero errors in that clone. An independent integration run produced 16 warnings, one hint and zero errors. Tool suggestions for available dependency upgrades depend on the metadata available at analysis time. Both used the same pinned versions. The candidate check queried 186 Maven coordinates and received no OSV advisories. Repeating the release checks rejected five negative cases per artifact. Local promotion accepted the reviewed tree and hashes and rejected copies with a changed version or AAB hash.

Local evidence paths are build/reports/engineering/candidate-d8e22b2.log, build/reports/engineering/integrated-d8e22b2.log, and build/reports/engineering/promotion-d8e22b2*.log. The unsigned receipt is in build/candidate. The locally signed artifacts, certificate fingerprint and source manifest are in build/validation-release. Branch main still contains the MVP baseline. GitHub contains no commits or workflows.
