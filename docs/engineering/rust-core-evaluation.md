# Persistent native core evaluation

## Decision under review

The reviewed Android app keeps Kotlin for Markdown and Room as the sole database owner. The isolated experiment shows a measurable benefit from keeping a large text buffer and its line index resident across edits. The decision about shipping that code depends on how the UI consumes those edits, visual latency and behavioral parity. No experimental dependency belongs to the release or review Gradle graph.

## Production inventory and previous evaluation

At the start of this investigation the checked-out revision was 985c030 on fix/0.2.0-rc2, with 32 reachable commits and four local branches. An all-branch history search found no tracked Cargo project, Rust source, UniFFI or Folio JNI library in those revisions. The production editor calls DefaultMarkdownEngine in the Kotlin domain layer. The editor UI holds the field value, selection and IME state. Room owns schema v2, migrations, transactions and search. The R8 artifact still corresponds to ba4fcc8. Onefetch describes repository content, which excludes the former prototype archive under the ignored build directory.

The APK contains eight shared objects: AndroidX graphics path and DataStore shared counter for each of four ABIs. The bytes match their AndroidX AARs; their exported symbols and upstream builds identify graphics and shared-counter functionality. Neither provides an editor, Markdown parser or SQLite backend. [Artifact inventory](install-diagnostics.md)

The recoverable archive at build/reports/engineering/rust-probe-source.zip contains index.rs, bridge.c, Bench.kt and run.sh. Inspection of the code and three raw result files establishes the following.

- Each side retained a preallocated **dense line-offset array** across calls. The earlier Kotlin comparator used IntArray. The production Kotlin segmented Markdown layout was evaluated in a different experiment.
- Each sample inserted at the middle, updated downstream offsets, read a checksum and reversed the change. Native code held the index, not an editable text document. The full-transfer case additionally transcoded the entire Java source from UTF-16 to UTF-8 and back and allocated a Java String.
- Three warmed desktop JVM forks measured batches of eight pairs. At 499,994 units the reported P95 per pair was 1.186 µs in Kotlin, 6.647 µs for fragment JNI and 1,424.425 µs with full transfer. Fragment JNI includes index work and conversion; the difference from Kotlin does not isolate the cost of an empty JNI call.
- The host script invoked rustc -O, native CPU targeting and panic=abort. It did not request whole-program LTO. It produced a release-optimized desktop archive and linked a JNI library. There were no Android ABI timings, editor history, visible ranges, Markdown parsing, SQLite, user-visible frame timing, sustained evolving text or per-edit memory measurements in that comparison.

The historical decision retained the existing engine and avoided adding a native dependency. It did not test the persistent document architecture implemented below. [Original probe report](rust-evaluation.md) · [Historical ADR](../decisions/0001-editor-runtime.md)

## Persistent experiment and text coordinates

The experiment in experiments/editor opens a Rope once per session, maps checked UTF-16 offsets to scalar and line positions and applies fragment edits to the retained document. Rope structure is shared between revisions used for undo and redo. JNI exports open, close, edit and range/state queries. The caller can obtain visible source, changed block styles, selection or a complete snapshot. Handles resolve through a synchronized registry. Invalid handles, ranges, malformed UTF-16 and split surrogate pairs have explicit failure paths. Panics are caught at the interface. Production would additionally require revision-aware cancellation, focus/IME ownership, complete Markdown grammar and a complete accessibility and grapheme-navigation contract.

The measured corpus includes tasks, headings, accents, emoji and RTL text. The two engines' visible block spans, transformed source, directional selection and restoration were checked for the exercised cases before timing. The native parser's supported grammar is narrower than the production parser. The experiment compares concrete operations on this corpus; it cannot establish interchangeability for arbitrary user documents. [Editor methods, memory and raw results](persistent-editor-results.md)

## Android runtime and adaptation

The device runs used a separate x86_64 API 33 emulator. The visual experiment uses a separate R8 laboratory app; the RC2 production observations are identified separately. These ART measurements time code running in the Android runtime before Compose frame presentation. Pure Rust is timed inside the library. The JNI column includes the bridge and value conversion. A Kotlin snapshot can reuse an existing immutable String; returning a complete native snapshot must also materialize and transfer it.

| 500k UTF-16 units on Android | Kotlin P50 | Pure Rust P50 | Persistent JNI P50 |
|---|---:|---:|---:|
| Insert in middle | 4.096 ms | 0.00166 ms | 0.00206 ms |
| Split task | 2.080 ms | 0.00169 ms | 0.00204 ms |
| Convert 1,000 selected lines | 4.138 ms | 1.597 ms | 1.602 ms |
| Get full snapshot | 0.00013 ms | 0.267 ms | 2.424 ms |

The Android operation probe has ten observations per cell. The following adapter experiment has 105 per size and mode. It edits one evolving document per round and verifies the final source. The delta-only adapter omits the immutable UI text mirror; the existing Compose field needs one. The mirror and snapshot modes include this adaptation but exclude rendering, disk I/O and notification scheduling.

| UTF-16 units | Kotlin P95 | JNI delta P95 | JNI + Kotlin mirror P95 | JNI + full snapshot P95 |
|---|---:|---:|---:|---:|
| 1000 | 0.0995 ms | 0.0036 ms | 0.0076 ms | 0.0064 ms |
| 20000 | 0.9875 ms | 0.0031 ms | 0.0963 ms | 0.1677 ms |
| 100000 | 2.7630 ms | 0.0033 ms | 1.6086 ms | 2.4662 ms |
| 500000 | 7.9096 ms | 0.0038 ms | 3.7065 ms | 4.9309 ms |
| 1000000 | 15.2101 ms | 0.0050 ms | 9.3555 ms | 6.3438 ms |

## End-to-end visible input

A separate optimized Compose field used the same fixture and drawing path with either the Kotlin production analyzer or the persistent JNI adapter with an immutable UI mirror. A second process measured injected key to visible glyph. It verified source and cursor across all 12 rounds. Order was counterbalanced. The results describe typing in the first task of this laboratory field, not all behavior of the production app. They do not compare API 33 timings against RC2's API 26 dashboard.

| UTF-16 units | Measured keys per mode | Kotlin median / P95 | Rust JNI + mirror median / P95 |
|---|---:|---:|---:|
| 20,000 | 40 | 81 / 93 ms | 80.5 / 92 ms |
| 100,000 | 40 | 163.5 / 182 ms | 167.5 / 187 ms |
| 500,000 | 20 | 571 / 649 ms | 594 / 657 ms |

These two-round comparisons did not demonstrate a visual benefit from substituting the engine under this field. The larger engine-only advantage does not persist through this visual contract. Differences of a few milliseconds should not be generalized to other devices, renderers or document shapes. [Visual experiment and raw observations](rc21-visual-probe.md)

## Memory, binaries and lifecycle

On API 33 at one million units, whole-process RSS after the adapter run was 140,444 KiB for Kotlin, 121,832 KiB for delta JNI, 124,488 KiB for mirror JNI and 125,124 KiB for snapshot JNI. Each mode ran in its own process. RSS includes ART, the harness and allocator retention; it is not an allocation count or a leak test. Close releases a document and stale IDs are rejected. A native core in production would need lifecycle-driven close, crash/process-death recovery and generation checks before it could return edits from background work.

The two stripped editor libraries total 1,049,952 bytes (507,896 arm64 and 542,056 x86_64). Raw deflate streams total 495,899 bytes. These figures bound the two-ABI payload, before APK packaging, alignment, Kotlin glue and startup costs. Folio also ships 32-bit ABIs; a production migration would need a supported fallback or additional builds. Both experimental 64-bit libraries have 16 KiB-aligned load segments. The x86_64 build ran under ART. Execution of the ARM64 probe on a physical device was not measured. The review APK contains no experimental editor library. [Alignment guidance](https://developer.android.com/guide/practices/page-sizes)

## Storage comparison

The storage experiment used independent synthetic databases, including 100,000 notes. Room and the Rust binary execute on Android using the same platform SQLite source revision. The indexed alternative changes only the experimental indexes. The benchmark compares complete result projections, data hashes, query plans and connection settings across variants. It exercises the existing substring behavior, including matches inside words, folder names and accent-normalized queries. No experimental process opened a user's database. [SQLite methods, results and raw plans](sqlite-evaluation.md)

| 100,000 notes, API 33 | Room | Room + indexes | Rust + SQLite |
|---|---:|---:|---:|
| Content substring, median | 120.00 ms | 119.28 ms | 135.51 ms |
| List folder, median | 30.08 ms | 4.57 ms | 25.48 ms |
| List favorites, median | 39.34 ms | 12.32 ms | 27.40 ms |
| Import batch, one timed transaction | 659.77 ms | 942.89 ms | 671.90 ms |
| Database size | 43.34 MB | 53.67 MB | 43.33 MB |

The indexed alternative sped up folder and favorite listing at the cost of about 10.3 MB at 100k and a slower batch import. Content substring search remained costly in every alternative. Returning the same database from Rust would still require delivering and invalidating Kotlin UI projections. The Rust harness's SQLite timings do not include that production JNI integration.

The CLI measurement uses the emulator platform SQLite for an identical engine comparison. The separately cross-compiled executable with its own SQLite was approximately 2.27 MB for x86_64 and 2.26 MB for arm64. This is a size experiment; production storage would still need packaging, a supported SQLite integration, JNI and a migration/recovery strategy.

## Architecture options and migration

| Option | Demonstrated benefit | Integration, risk and appropriate use |
|---|---|---|
| A. Kotlin + Room | Current app covers inline formatting, IME, persistence, undo and accessibility. Targeted indexes improve frequent selective reads. | Lowest maintenance. A later index-only migration would need a schema export, populated upgrade tests and representative write workloads. Suitable for shipping now. |
| B. Kotlin UI + Rust editor + Room | Delta operations on a resident rope cut large-document editing time. Range reads avoid full snapshots. | Suitable for continued editor research. A production adapter must preserve selection direction, revision order, IME composition, accessible offsets and crash-safe autosave. A shared immutable String reduces the observed benefit. Requires native CI for each ABI, allocator and handle tests, native crash symbolication and parity on complex Markdown. |
| C. Kotlin editor + Rust storage | Some standalone queries or open measurements favor the native executable. The same database engine runs in both cases. | Results do not justify replacing Room. Requires one new owner for schema, transaction lifetimes, migration history, observers, scheduling and cancellation. No established benefit on the largest substring-search case. |
| D. Kotlin UI + Rust editor and storage | A native document could exchange deltas internally with a future store. | No end-to-end measurement establishes a benefit from migration of both layers. It combines the risks of B and C and requires compatible recovery for existing notes and reminders. Consider only if independent product-level bottlenecks justify each ownership change. |

**Recommendation.** Keep option A for Folio. Carry only option B forward as an experiment. Preserve one storage owner. A subsequent go/no-go for the editor should require inline grammar and selection parity, long-note Unicode rendering on physical ARM64, no regression on short notes, undo and IME tests, and improved visible latency on identical optimized builds. The current production Unicode stress trace located 11.389 s of 11.515 s of observed main-thread frame work inside recording view drawing; accelerating an index update alone cannot eliminate that work. [Production visible-input evidence](../testing/rc2-devices.md)

At 100k notes, the measured peak RSS/CPU for the storage workloads was 122,220 KiB/13,602 ms for Room, 121,664 KiB/12,993 ms for indexed Room and 17,856 KiB/12,990 ms for the standalone Rust process. The Rust executable did not host Compose, ART or Room. Subtracting these figures would overstate the memory savings of embedding native storage in an Android process.
