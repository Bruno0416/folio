# Keep structural editing in Kotlin

## Context and measurements

Folio stores editable Markdown strings. Toolbar selections, Compose input ranges and undo snapshots use UTF-16 offsets. A block operation scans touched lines, normalizes markers, and returns one source replacement with the new anchor and focus. Enter and Backspace inspect the current line. Materializing a new document string still copies the unaffected text.

The following host JVM microbenchmark ran on an AMD Ryzen 7 7700X, x86-64 Linux, OpenJDK 21.0.13.1 with a 512 MiB heap. Each sample starts from the same immutable synthetic document. Each combination used 50 warmups and 201 timed edits. Values are microseconds. The zero-line scenario splits a completed task. Other scenarios apply quotes to a selection. **The MVP only converted one line**, so its multiline timings measure different work.

| Characters | Selected lines | MVP P50 / P95 / P99 | Revised P50 / P95 / P99 |
|---:|---:|---:|---:|
| 1000 | 0 | 12.2 / 32.9 / 97.7 | 3.2 / 7.4 / 26.6 |
| 20000 | 0 | 29.3 / 96.0 / 167.8 | 12.6 / 20.4 / 91.0 |
| 20000 | 100 | 16.0 / 51.6 / 84.9 | 25.4 / 100.8 / 317.9 |
| 20000 | 1000 | 13.7 / 77.3 / 106.9 | 95.5 / 156.0 / 303.5 |
| 100000 | 0 | 84.9 / 276.0 / 382.9 | 60.5 / 226.7 / 402.3 |
| 100000 | 100 | 155.2 / 247.8 / 335.9 | 18.8 / 79.8 / 166.0 |
| 100000 | 1000 | 207.7 / 343.9 / 385.8 | 67.1 / 259.3 / 313.0 |
| 500000 | 0 | 368.6 / 504.9 / 584.5 | 285.1 / 447.7 / 540.7 |
| 500000 | 100 | 366.4 / 542.6 / 654.1 | 58.0 / 73.6 / 118.5 |
| 500000 | 1000 | 383.6 / 515.8 / 593.1 | 78.8 / 104.6 / 218.6 |

Reproduce the revised measurements from the project root with a Kotlin compiler and JDK 21.

```sh
src=app/src/main/java/dev/folio/notes
kotlinc "$src/core/model/MarkdownModels.kt" "$src/core/contracts/MarkdownEngine.kt" \
    "$src/feature/editor/domain/DefaultMarkdownEngine.kt" scripts/benchmarks/EditorBenchmark.kt \
    -include-runtime -d /tmp/folio-editor-benchmark.jar
java -Xmx512m -jar /tmp/folio-editor-benchmark.jar
```

## Decision and consequences

Keep Kotlin for structural editing and Room as the sole database owner. The host results support localizing prefix recognition and line scanning. They do not establish Android frame latency. Parsing, layout, accessibility overlays, garbage collection and snapshot history still affect long documents. Device typing, paste, heap and frame traces are needed to decide where further optimization belongs.

A Rust text processor would introduce a JNI boundary and require translating UTF-16 selection coordinates to UTF-8 byte offsets. An efficient implementation would need incremental fragment transfer, revision tracking, ABI builds and cross-runtime conformance tests. Moving SQLite ownership as well would require a migration plan, equivalent query semantics and recovery tests. Neither alternative currently has a measured end-to-end advantage. This decision adds no native dependency and requires no migration of note text.

## Incremental layout analysis

Typing and toolbar edits reuse the preceding Markdown layout. The engine finds the common source prefix and suffix, reparses complete lines intersecting the replacement, and adjusts trailing line indices and UTF-16 offsets. Output transformation uses the ViewModel layout when it matches the live source and incrementally analyzes pending IME text otherwise. Mapping a source position to rendered text uses binary search over replacement ends and cumulative length deltas.

A deterministic differential test compared 1,500 consecutive random edits to full parsing, including newlines, empty replacements, emoji, accents and formatting. Both layouts must agree on every line, span, offset and task count.

The following host JVM measurements cover layout analysis only. Each sample inserts one character halfway through a document of checked tasks with bold text and emoji. The benchmark used 30 warmups and 101 measurements per case on the same Ryzen 7 7700X and OpenJDK 21 host with a 512 MiB heap. Values are milliseconds.

| UTF-16 units | Full median / P95 | Incremental median / P95 |
|---:|---:|---:|
| 989 | 0.050 / 0.086 | 0.093 / 0.176 |
| 19,987 | 0.451 / 0.679 | 0.304 / 0.470 |
| 99,981 | 0.628 / 1.060 | 0.987 / 1.445 |
| 499,997 | 3.025 / 4.347 | 1.691 / 2.558 |

The common-prefix/suffix scan and suffix rebasing still depend on document size. Incremental analysis reduced P95 at 20k and 500k in this run and increased it at 1k and 100k. Rendering, input dispatch, autosave and scrolling require device measurements. Reproduce after building the editor benchmark jar above.

```sh
kotlinc scripts/benchmarks/AnalysisBenchmark.kt -cp /tmp/folio-editor-benchmark.jar -d /tmp/folio-analysis-benchmark.jar
java -Xmx512m -cp /tmp/folio-editor-benchmark.jar:/tmp/folio-analysis-benchmark.jar AnalysisBenchmarkKt
```

### Bounded layout segments on Android Runtime

The first incremental implementation still copied every trailing line and span after an insertion. On the API 26 x86_64 emulator this took 303.486 ms at P95 for continuous typing in 500,000 UTF-16 units. The revised implementation keeps slices of immutable parser arrays and stores the UTF-16 and line shifts once per slice. It resolves absolute coordinates on indexed access and uses binary search to identify spans on touched lines. Slices reference their backing arrays directly. The engine repacks a list when it exceeds 64 slices or its retained backing entries exceed four times its live length plus 256 entries. Scattered edits that trigger repacking can still cost a full pass. The common-prefix and common-suffix scans use region comparisons, and copying an edited String still scales with its length.

The table compares the same standalone ART benchmark before and after the change. The disposable API 26 emulator used two virtual CPUs, 2 GiB of RAM and a 256 MiB benchmark heap. Both runs used D8 release mode with 20 warmups and 101 measured operations per case. The continuous typing sample inserts the next character at the cursor and analyzes its new immutable source. Values are milliseconds. Mean CPU time is for the benchmark thread.

| UTF-16 units | Typing before P50 / P95 / P99 | Typing after P50 / P95 / P99 | Typing CPU before / after | Paste 12 lines P95 before / after |
|---:|---:|---:|---:|---:|
| 1,000 | 0.594 / 0.703 / 1.019 | 0.346 / 0.442 / 0.480 | 0.614 / 0.359 | 0.780 / 0.439 |
| 20,000 | 10.444 / 12.102 / 12.434 | 0.745 / 1.293 / 1.452 | 10.452 / 0.817 | 10.746 / 1.292 |
| 100,000 | 51.874 / 54.767 / 56.048 | 1.818 / 2.590 / 2.933 | 51.591 / 1.908 | 52.372 / 2.786 |
| 500,000 | 276.428 / 303.486 / 353.157 | 7.063 / 10.496 / 11.865 | 278.705 / 6.946 | 461.267 / 9.323 |

All scenario checksums agreed. ART's process allocation counter decreased across some final samples, so its differences cannot quantify per-operation allocations for this run. At 100k and 500k, the typing sample still exceeds 2 ms at P95. Screen layout, rendering and input delivery require separate measurement. A further regression test compares full parsing against 220 edits at scattered positions, verifies offsets through repacking, retains earlier immutable revisions and exercises a large deletion.

Reproduce with `scripts/benchmarks/android-editor.sh --build` followed by `scripts/benchmarks/android-editor.sh SERIAL` against a disposable Folio AVD with ANDROID_HOME set. The local raw tables are `build/reports/engineering/android-editor-api26.tsv` and `build/reports/engineering/android-editor-api26-segmented-final.tsv`.
