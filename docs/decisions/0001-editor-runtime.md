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
