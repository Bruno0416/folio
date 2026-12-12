# Folio 0.2.0 RC2 qualification

The [RC1 matrix](acceptance.md) is historical. The [device report](rc2-devices.md) and [visual review](rc2-visual.md) document the RC2 observations. The optimized and diagnostic APKs use different certificates. Existing installations signed with the lost RC1 release key require a separate device or AVD for this review.

## Original release criteria

| Criteria | Status | Evidence for RC2 |
|---|---|---|
| ENG-01, ENG-02, ENG-03 | PASS | The branch descends from the governance-first MVP refactor. The source, changelog and English project guides remain available. |
| ENG-04, ENG-05 | PASS | Source formatting and architecture rules, Android Lint, strict hashes and Gradle dependency policy passed. OSV returned no advisories for the 186 checked coordinates. |
| ENG-06, ENG-07 | PASS | Read-only GitHub API checks returned false for repository Actions, false for CI_ENABLED and zero workflow runs. |
| ENG-08, ENG-09 | PASS | Four local workflow files passed YAML checks and actionlint. The wrapper, JVM tests, lint, debug and release builds run locally. |
| ENG-10 | PASS | Separate APK and AAB verifiers reject wrong certificate, changed bytes, wrong checksum, wrong version and missing signature. |
| ARCH-01, ARCH-02, ARCH-03 | PASS | Automated source boundaries passed. Markdown decisions remain Kotlin domain logic, the visual text adapter is Compose-owned, and Room remains the only persistence owner. |
| ARCH-04 | PASS | Populated v1 migration through the production Room builder checks IDs, bodies, timestamps and organizational state. See device and upgrade receipts. |
| ARCH-05 | PASS | ADR 0001 retains Kotlin. The ART profile isolates text copying, layout and drawing overhead in Android. |
| LIB-01, LIB-02, LIB-03 | PASS | Both clean private libraries were verified at their RC1 commit pins before build. The checks found no vendored replacement or new dependency. |
| EDIT-01, EDIT-02, EDIT-03, EDIT-04, EDIT-05, EDIT-07 | PASS | JVM and Compose regressions cover structural commands, mixed task states, directional selections, composing text, Unicode and undo. The 96-cell host run compared every resulting layout with a full parse. |
| EDIT-06 | FAIL | Applying and undoing the multiline toolbar transformation passed. Undo after splitting an existing task intermittently left the split intact in the full API 26 and 33 suites. |
| EDIT-08 | FAIL | The matched workload met all four thresholds. The varied Unicode/RTL fixture still exceeded the targets at 100k and 500k (250 and 1,061 ms median, five observed inputs each). |
| UI-01 | PASS | Compare the visual report and approved native/dynamic-color exceptions. |
| UI-02, UI-03, UI-04, UI-05, UI-06 | PASS | Private Fluent filled icons, connected rows, expressive empty states, inset-derived shapes, system colors and the retained manual palette were reviewed. |
| UI-07, UI-08 | PASS | Themed snackbar suite covers explicit dismiss, bidirectional swipe, cancellation, timeout, queueing, Undo and theme changes. |
| UI-09, UI-10, UI-11 | PASS | Final motion, back cancellation and large-font capture evidence is in the device report. |
| REM-01, REM-02, REM-03, REM-04, REM-05 | PASS | Reminder and migration suites cover custom early intervals, independent deliveries, stale revisions, legacy rows and permission states. |
| QA-01, QA-02, QA-03 | PASS | All 96 JVM tests passed, including repository and autosave coverage. Room migration and integration cases passed. Device instrumentation executed on APIs 26, 33 and 37. Failed Compose cases are detailed below. |
| QA-04, QA-05 | PASS | Android traces, isolated layout measurements, synthetic live typing runs and visual triptychs were collected. |
| QA-06 | PASS | Signed universal APK installed, checksum read back and smoke tested. |
| QA-07 | FAIL | Undo intermittency and repeated manual-scroll failure on API 26 preclude regression sign-off. |
| DOC-01, DOC-02, DOC-03 | PASS | User-first README and English setup, build, CI, release and signing guides remain available. RC2 adds a review installation guide and reproducible benchmarks. |

## RC2 criteria

| ID | Status | Evidence |
|---|---|---|
| RC2-01 | PASS | Original source d8e22b2, evidence 1192786 and the RC1 signed receipt remain available. |
| RC2-02 | PASS | ART sampling and system trace located full-document copies in output transformation and layout-cache comparison. Platform layout and full glyph drawing were isolated. |
| RC2-03 | PASS | At 100k and 500k units visible-ink medians fell from 167 to 63 ms and 828 to 158 ms. All 400 inputs were observed and preserved. |
| RC2-04 | PASS | Visible medians at 1k and 20k fell from 45 to 44 ms and 61 to 45 ms. |
| RC2-05 | FAIL | Structural engine tests passed. The end-to-end Undo assertion after Enter intermittently failed on API 26 and 33. |
| RC2-06 | PASS | Reversed and forward selections, mixed task states, a single undo step and splitting an existing task were exercised. |
| RC2-07 | PASS | Exact Markdown readback, a 504k-unit activity recreation, cursor continuity, Gboard composition and a simultaneous delete/save regression passed. |
| RC2-08 | PASS | Seventeen Android captures from the reminder-state instrumentation were compared with individual Figma frames. |
| RC2-09 | PASS | Connected selector rows, back, selection check and custom units were exercised. See the visual comparison sheets. |
| RC2-10 | PASS | Custom, removal, date and time dialogs replace the underlying sheet. The native time and date controls retain adaptive sizing and OS locale. |
| RC2-11 | PASS | Compared error and warning surfaces, connected rows and nested control radii in the 17-state capture set and the compact matrix. |
| RC2-12 | PASS | All seven snackbar instrumented cases passed on API 37, including both swipe directions, cancellation, Undo and theme change. |
| RC2-13 | FAIL | The final drawer transition is continuous. The keyboard disappears for four frames (about 67 ms) before sliding away on editor-to-reminder navigation. See rc2-visual.md. |
| RC2-14 | PASS | The final API 37 physical edge gesture produced visible progress, restored the editor on cancellation and navigated on completion. The sole changed pixels after cancellation were the blinking caret. |
| RC2-15 | PASS | The final offline lint XML has zero errors, nine external dependency-update notices and one deliberate targetSdk compatibility warning. No project-actionable warnings or baseline. |
| RC2-16 | PASS | AndroidJUnitRunner completed all 40 tests in 87.570 seconds on API 37 at ba4fcc8. The superseded 4051601 run recorded a reproducible manual-scroll failure. |
| RC2-17 | PASS | Guest audio from Google TalkBack was captured on API 37. Accessible-node focus and activation covered the 15 requested actions at 4051601. The report distinguishes assisted focus navigation from unassisted human exploration. |
| RC2-18 | PASS | On dedicated API 26 AVDs both compatible debug upgrades preserved populated fixtures and preferences. The optimized RC1 and RC2 APKs have different signers. |
| RC2-19 | PASS | All 93 original JVM tests plus three new cases passed. All 40 Android tests ran on each requested API; the complete suite passed on API 37. Cross-device failures remain explicitly recorded. |
| RC2-20 | PASS | GitHub API verified Actions disabled, CI_ENABLED=false and zero runs. |
| RC2-21 | PASS | No push, production tag, main merge, release publication or production signing occurred. |
| RC2-22 | PASS | The final universal R8 APK passed apksigner, version, debuggable, alignment, integrity and certificate checks. |
| RC2-23 | PASS | The installed API 26 base APK hash matches the deliverable. A completed, favorited checklist and a 15-minute early reminder survived a process stop and reopen. Settings opened and SQLite quick_check returned ok. |
| RC2-24 | PASS | The archive contains SHA256SUMS and a build manifest naming the frozen revision. The three delivered files passed an independent checksum readback. |
| RC2-25 | PASS | RC2 includes English technical reports, changelog, install instructions, raw receipts, screenshots and recordings. |
