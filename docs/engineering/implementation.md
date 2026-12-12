# Delivery record

| Phase | Result |
|---|---|
| 0 | Captured immutable MVP inputs, reproduced the original build, added governance, editor conventions and ignore rules. |
| 1 | Added local checks and guarded quality, candidate, promotion and release workflows. Verified the newly authorized private remote has no runs. |
| 2–3 | Kept a single app module, moved adapters to features and integrated pinned private composite builds. Aligned AGP and Kotlin after Gradle rejected incompatible Android variants. |
| 4–6 | Implemented multiline editing, incremental analysis, additive Room migration and literal normalized folder search. Benchmarked Kotlin and SQLite and retained their data ownership. |
| 7–11 | Consulted Figma in read-only mode. Applied tonal groups, system colors, Fluent icons, reminder intervals, motion, swipe-to-dismiss snackbars and predictive-back handling. |
| 12 | Used disposable emulators, synthetic data, real input connections, screenshots and release artifacts. Device-validation.md records the scope and limits. |
| 13–15 | Updated English guides, audited storage and editor behavior, corrected regressions and prepared local review artifacts. Main retains the original build baseline. |

## Findings addressed

- A composing word could be omitted during a save on exit or backgrounding. Explicit exit and background capture now use the live text field selection and text.
- Moving a note to trash could proceed after a failed save. The editor now retains the unsaved state and waits for a successful save.
- Android 13 Gboard could keep a composition active when a toolbar action or committed newline arrived. The engine now handles explicit commands separately from automatic transformations during composition.
- Cold-process alarm reconciliation could mark an in-flight inexact signal missed. The reconciliation policy distinguishes process startup from alarm loss at reboot.
- The release verifier accepted a tag without a matching promotion PR. It now checks the exact merged same-repository candidate PR, target tree, candidate receipt and artifact hashes.
- The 360 dp library header truncated the standard title. Device comparison also identified missing drawer counters, a second preview card and an incorrect early-notice control. The resulting changes use a compact title, one aggregate count query, a single preview and a tonal selector.
- Rapid physical input dropped committed characters while the editor recreated its Compose output transformation. Keeping that transformation stable across layout updates restored the entire typed string in the database.
- Incremental parsing still copied downstream records after local edits. A bounded sequence of immutable segments now carries offsets until materialization. See the runtime decision for the repeated Android measurements and the separate JNI probe.

## Audit disposition

| Severity | Finding | Verification |
|---|---|---|
| High | Unsaved composing text, missing rapidly typed characters and failed content writes before trash could lose edits. | Real Gboard and hardware-input regressions, Room readback and explicit save-failure handling. |
| High | A stale early notification or stale release tag could refer to a replaced schedule or a different validated revision. | Revision checks, independent delivery states and promotion provenance checks. Remote release execution remains suspended. |
| Medium | Long-document analysis copied most downstream layout records on every edit. | Differential and retained-revision tests plus comparative ART measurements at four sizes. |
| Medium | Appearance controls and nested preview shape differed from the design reference. | Restored group order, trailing preference values, icon containers and density-dependent concentric radii. Device report records visual coverage. |
- A dedicated 500,000-character Compose stress case exposed the difference between fast Kotlin decisions and visible editing time. The original whole-field transformation passed small-note tests yet timed out while displaying the stress fixture. Its initial 100,000-character input took 12.7 s on the debug emulator.
- The editor now styles a window of logical lines and jumps directly to a distant selection before requesting its final visible rectangle. The API 37 debug harness opened 500,000 characters in 1.29 s and edited at the middle and end in 2.32 and 2.28 s. All three insertions survived reopening the stored Markdown.
- The reminder audit identified missing cancellation confirmation, overdue recovery and permission-specific guidance. The picker now presents these states, asks before removal and exposes a retry after registration failure. The service preserves an already delivered early notice when saving the same time and interval.
- A clean API 33 candidate run reproduced a high-severity editor recomposition loop after checking a task with Gboard open. The debugger showed two distinct TextLayoutResult instances comparing equal for the same rendered projection. Treating equal measurements as unchanged prevents the callback from repeatedly publishing identical layout. The full library → editor → toggle → library flow is the regression case.
