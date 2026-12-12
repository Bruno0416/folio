# Persistent editor experiment

The experiment lives in `experiments/editor`. It has its own Cargo manifest and lockfile. The Android application does not reference it. All data are synthetic.

## Document contract

A session opens one UTF-8 Ropey B-tree from a UTF-16 JVM array. The rope indexes bytes, Unicode scalars, UTF-16 code units and LF-delimited lines. Native operations accept source UTF-16 coordinates and convert only the affected ranges. A mutex guards a registry of monotonic opaque integer handles. Closing a handle removes its document and history; accessing a closed handle raises an exception. This registry serializes concurrent sessions. The JNI boundary catches unwinds, validates bounds, converts malformed UTF-16 into a typed error and uses checked JNI array APIs. No pointer is exposed to Kotlin. Constructing a document and taking a full snapshot transfer its complete text.

Forward commands implement replacement, checkbox state, task splitting, joining, and a single transaction for multiline checkbox formatting. The adapter exposes directional selection, visible text, block spans, the changed lines' spans and a snapshot. Undo/redo restore structurally shared rope revisions and selection. The undo queue retains up to 64 revisions. Span triples contain style kind, UTF-16 start and exclusive end. Forward-edit dirty spans describe the last change that created the current revision. After history navigation a client must request visible spans for the restored revision. The experiment supports paragraph, heading, quote, bullet and task prefixes. Full inline syntax, ordered lists, IME composition, accessibility, grapheme navigation, stale-revision rejection and Compose rendering remain outside this prototype. Neither app schema nor notes are migrated.

A single flat UTF-8 string would move the suffix on middle insertions. A gap buffer has inexpensive local typing but moving its gap to a distant selection, obtaining UTF-16 offsets and retaining history would require additional machinery. Ropey's existing line/UTF-16 metrics and shared clones allow us to test those costs without implementing a custom piece table. This experiment does not separate language effects from representation, history, parsing scope or the UI contract.

## Verification and measurement

The Kotlin path compiles Folio's actual DefaultMarkdownEngine and models directly from the checkout. The fixture combines a completed task, an accented word, a supplementary-plane emoji, an Arabic paragraph, a combining accent and a heading. Sizes count UTF-16 code units. Short fixtures omit transforms larger than their real line count. For every measured operation the harness first compares the entire resulting text, all supported block spans and offsets, and both selection endpoints between Kotlin and JNI. It checks full restoration after the native inverse. Additional checks cover an invalid handle, ill-formed input, a position inside a surrogate pair, reversed selection, an empty task, and undo/redo. The native test suite also verifies 200 edits from concurrent workers and rejection of the closed handle. Serialization prevents a data race, while callers with stale positions may still edit an unintended range. A real adapter needs expected-revision checks, ordered notifications, lifecycle-bound close and process-death recovery from the single persistence owner. Unsupported Markdown syntax has no parity claim.

The host ran Linux x86_64 on an AMD Ryzen 7 7700X with OpenJDK 21.0.13.1, Kotlin 2.4.21, and rustc 1.95.0. Cargo release uses optimization level 3, thin LTO, one codegen unit, unwinding and stripped symbols. The Kotlin JVM uses a 400 MiB maximum heap and two active processors. Each workload has three rounds of 12 warm-up and 35 measured operations. Modes run in a fixed order on a shared workstation. Individual modes do not have independent trials of the whole experiment. P95/P99 describe the pooled samples, not confidence bounds. Each general workload begins at the same logical base; the sustained workload includes 32 consecutive advancing edits. The dedicated adapter test below retains the growing document throughout each round.

The pure-Rust batch is invoked once from the JVM per round. An internal monotonic clock measures only Rust operations. JNI and locking are outside that clock. The JNI path times the Kotlin call, encoding/copy of the affected text, registry lookup, edit and returned primitive or range. Rust snapshot timing materializes UTF-8; JNI snapshot additionally transfers a UTF-16 array and constructs a JVM string. Kotlin's source is already an immutable String and its snapshot reuses the reference. Only the production Kotlin path computes a general Markdown layout. Rust computes local block styles on an edit and can parse a requested range on demand. The compared fixture has no inline spans and all resulting spans are checked. These results apply to that subset.

## Host results

Middle insertion, microseconds (median / P95). Each cell has 105 samples.

| UTF-16 units | Kotlin | Rust core | Persistent JNI |
|---:|---:|---:|---:|
| 1000 | 27.61 / 53.00 | 1.33 / 1.42 | 1.31 / 1.39 |
| 20000 | 53.00 / 146.38 | 1.06 / 1.10 | 1.32 / 1.51 |
| 100000 | 73.17 / 109.33 | 1.91 / 2.04 | 2.28 / 2.35 |
| 500000 | 340.99 / 429.51 | 2.12 / 2.42 | 2.59 / 2.77 |
| 1000000 | 508.20 / 6,379.62 | 1.60 / 1.93 | 1.87 / 2.24 |

Other 500k workloads, microseconds (median / P95). The paste inserts 440 UTF-16 units.

| Operation | Kotlin | Rust core | Persistent JNI |
|---|---:|---:|---:|
| insert_start | 215.83 / 1,067.92 | 1.21 / 1.29 | 1.47 / 1.57 |
| insert_end | 288.62 / 350.72 | 1.85 / 2.00 | 2.17 / 2.34 |
| sustained32 | 9,507.64 / 13,891.54 | 55.68 / 58.50 | 61.89 / 71.16 |
| delete | 238.71 / 318.24 | 1.71 / 1.82 | 1.95 / 2.02 |
| split_task | 160.23 / 208.80 | 1.90 / 2.07 | 2.14 / 2.26 |
| join_lines | 172.32 / 287.31 | 1.26 / 1.32 | 1.53 / 1.60 |
| toggle_task | 857.19 / 1,141.88 | 1.52 / 1.73 | 1.95 / 2.55 |
| checklist_100_reversed | 333.93 / 942.44 | 149.44 / 160.00 | 138.21 / 175.57 |
| checklist_1000_reversed | 463.42 / 608.27 | 1,655.62 / 1,966.77 | 1,894.76 / 3,268.23 |
| paste | 339.72 / 486.89 | 15.38 / 19.65 | 16.35 / 22.25 |
| visible_160 | 0.10 / 0.13 | 0.34 / 0.37 | 1.03 / 1.08 |
| visible_block_styles | 0.64 / 0.79 | 4.32 / 4.64 | 4.34 / 4.95 |
| snapshot | 0.08 / 0.09 | 27.93 / 31.07 | 1,411.88 / 1,687.66 |

## Kotlin adapter costs

The second harness starts a fresh JVM for each mode and runs three independently opened sessions at each size. Each session inserts 45 characters, with the first ten used for warm-up. Every final source and cursor are checked against the expected document. The delta path returns the cursor and changed spans. The mirror path additionally updates an immutable Kotlin String. The snapshot path reconstructs the entire Kotlin String from Rust after each edit. The Kotlin control updates its source and production layout. No mode drives the IME, Compose layout or frame drawing. Values are host median / P95 microseconds.

| UTF-16 units | Kotlin control | Native delta | Delta + String mirror | Full snapshot |
|---:|---:|---:|---:|---:|
| 1000 | 82.25 / 132.59 | 2.72 / 5.00 | 5.38 / 11.32 | 5.37 / 29.87 |
| 20000 | 51.21 / 97.72 | 1.84 / 3.91 | 9.75 / 20.15 | 35.62 / 93.75 |
| 100000 | 90.89 / 259.24 | 2.51 / 3.01 | 40.03 / 327.43 | 102.73 / 172.76 |
| 500000 | 224.30 / 1,458.40 | 2.42 / 3.92 | 184.95 / 1,373.56 | 1,510.35 / 2,434.83 |
| 1000000 | 478.55 / 2,742.63 | 1.91 / 2.43 | 583.93 / 1,039.16 | 1,737.75 / 2,540.53 |

Process high-water RSS after the 1M workload, in MiB, was kotlin 396.1, delta 154.9, mirror 367.7, snapshot 324.4. These values include the VM, initialization, warm-up, input fixture, validation and prior sizes. GC timing influences the readings. The combined general harness peaked at 467 MiB. The [raw host samples](../../experiments/editor/results/host.tsv) include medians, P95, P99 and maxima for every measured combination.

## Android ART execution

The Android comparison ran under app_process on a separate API 33 x86_64 emulator. The device fingerprint is in the results directory. The release Rust library and D8-converted Kotlin harness used the same process and fixture for each comparison. This tests the actual Android JNI runtime. The general suite used two rounds of three warm-up and five measured samples per operation. With ten samples its P95 equals the largest observation. P99 is omitted. The four adapter modes each ran in a fresh process with 105 observations per size. These timings end before Compose receives a value. They do not establish input-to-pixel improvement.

Middle insertion under ART, median / P95 in microseconds.

| Units | Kotlin | Rust core | Persistent JNI |
|---:|---:|---:|---:|
| 1000 | 67.39 / 132.16 | 1.11 / 1.16 | 1.52 / 1.63 |
| 20000 | 98.34 / 438.45 | 1.41 / 1.46 | 1.80 / 1.86 |
| 100000 | 485.01 / 642.64 | 1.37 / 1.45 | 1.78 / 1.87 |
| 500000 | 4,095.64 / 5,751.73 | 1.66 / 1.77 | 2.06 / 2.85 |
| 1000000 | 6,979.60 / 12,187.59 | 1.50 / 1.57 | 1.91 / 6.93 |

Android adapters, median / P95 in microseconds, 105 samples per cell.

| Units | Kotlin control | Delta only | Delta + String mirror | Snapshot per key |
|---:|---:|---:|---:|---:|
| 1000 | 43.38 / 99.47 | 1.81 / 3.62 | 6.33 / 7.56 | 4.70 / 6.35 |
| 20000 | 121.79 / 987.55 | 1.88 / 3.05 | 66.45 / 96.33 | 56.34 / 167.72 |
| 100000 | 591.08 / 2,763.05 | 1.95 / 3.32 | 343.61 / 1,608.58 | 372.45 / 2,466.21 |
| 500000 | 3,141.43 / 7,909.63 | 2.33 / 3.78 | 1,934.24 / 3,706.47 | 2,004.57 / 4,930.89 |
| 1000000 | 6,216.67 / 15,210.07 | 2.27 / 5.04 | 4,677.70 / 9,355.46 | 4,355.18 / 6,343.77 |

The affected-line return is fast. Rebuilding either full Kotlin source representation costs milliseconds at large sizes. ART process high-water memory at the end of the 1M workload was kotlin 159.6 MiB, delta 133.5 MiB, mirror 136.0 MiB, snapshot 130.0 MiB. These metrics cover the whole test process and should not be combined with desktop timings.

## Android packaging and integration

NDK 28.2.13676358 produced release libraries for API 26 arm64-v8a (507,896 bytes) and x86_64 (542,056 bytes). All load segments have ELF alignment 0x4000. Both depend only on Android libc and libdl. The two uncompressed libraries total 1,049,952 bytes before ZIP overhead. Deflating their raw bytes at level 9 gives approximately 496 kB together. Neither number is a measured app-size delta. The experiment does not include a Compose/JNI integration APK, an ARM64 runtime test or a 16 KiB page-size device result. The x86_64 JNI binary executed on Android. The current release supports two additional 32-bit ABIs that this PoC does not build. Dropping those ABIs would change compatibility. [ELF receipts](../../experiments/editor/results/abi.json)

The result supports investigating a persistent editing session that exchanges deltas and visible ranges, provided the UI can consume it. JNI overhead for a small edit was much smaller than copying a large Java String. The 1,000-line checklist transaction can be slower in the prototype because it extracts and replaces each line region while constructing a new block. The host Kotlin snapshot is already available without a copy. To justify production integration we need full Markdown parity, IME composition, directional selections, grapheme-aware input, accessibility, revision cancellation, saved-state and autosave behavior, both 32-bit ABI decisions and end-to-end rendering evidence for long Unicode documents. Room ownership and database migrations are independent decisions.

## Reproduction

From the repository root, use JDK 21, Kotlin CLI and Rust. Install the pinned dependency sources into Cargo's cache before an offline build. Set ANDROID_NDK_ROOT and install both Rust Android standard-library targets for the ABI comparison. All Cargo targets are generated under build/rc21/editor/target.

```sh
bash experiments/editor/build.sh
export FOLIO_PROBE_LIB="$PWD/build/rc21/editor/target/release/libfolio_editor_probe.so"
java -Xmx400m -XX:ActiveProcessorCount=2 -cp build/rc21/editor/bench.jar BenchKt
for mode in kotlin delta mirror snapshot; do
    java -Xmx400m -XX:ActiveProcessorCount=2 \
        -cp build/rc21/editor/bench.jar:build/rc21/editor/adapter.jar AdapterKt "$mode"
done
```

The dedicated Android runner in experiments/editor/android-run.sh accepts an explicitly identified disposable lab device. The installed review app and the physical phone are outside this benchmark.
