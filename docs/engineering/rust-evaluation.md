# Bounded Rust index experiment

## Question and scope

The Android 8 runtime measurements for revision 59ec5ed exposed a document-size cost in incremental layout analysis. This experiment isolates one possible native boundary: update absolute UTF-16 line-start offsets after a middle edit and undo that edit. Each implementation retains its own dense index between calls. Both preallocate enough space for the largest insertion, shift the suffix, read affected and downstream offsets, and reverse the changes. A Rust-only speedup here would still need to offset integration and data-transfer costs in the application.

The synthetic source repeats a checked Markdown task containing accented text, bold syntax and a supplementary-plane emoji. Typing inserts one accented letter. Paste inserts twelve task lines containing emoji. The JVM and native implementations check the same resulting offset checksum. The surrounding Kotlin engine's span parsing, selection mapping, immutable layout construction, rendering, history and persistence are outside this bounded comparison.

## Methods

1. Kotlin updates an IntArray in the JVM.
2. Kotlin calls Rust over real JNI, passing the persistent native index handle and the edited Java String fragment. A small C shim acquires and releases the fragment's UTF-16 storage.
3. The full-transfer variant also acquires the entire prior Java document, builds a UTF-8 Rust String, encodes it into a new Vec of UTF-16 units, constructs a new Java String through JNI, and releases it. The same native fragment edit then runs. This isolates a plausible cost of a whole-document bridge.

Linux x86_64, Ryzen 7 7700X, OpenJDK 21.0.13.1 with a fixed 256 MiB Java heap, Kotlin 2.4.21 and rustc 1.95.0. Rust used optimization level 3, native CPU targeting and panic=abort. Three fresh JVM forks each performed 15,000 index warmups, then 200 warmups per size/operation/method. Each reported sample averages eight sequential insert-and-undo pairs. Each fork retained 101 samples. The table gives the median of the three per-fork P95 values, in microseconds per complete pair. Percentiles of batches smooth individual JNI, allocation and GC outliers. This host probe used a desktop JNI runtime, not an Android ABI.

| UTF-16 units | Operation | Kotlin | JNI fragment | JNI full document + fragment |
|---:|---|---:|---:|---:|
| 990 | type | 0.160 | 0.092 | 2.675 |
| 990 | paste | 0.095 | 0.157 | 2.653 |
| 19,998 | type | 0.093 | 0.310 | 46.058 |
| 19,998 | paste | 0.176 | 0.402 | 43.975 |
| 99,990 | type | 0.268 | 1.388 | 196.562 |
| 99,990 | paste | 0.316 | 1.479 | 191.637 |
| 499,994 | type | 1.186 | 6.647 | 1,424.425 |
| 499,994 | paste | 1.957 | 9.181 | 1,400.778 |

## Decision and implications

Keep the Kotlin editor and Room. At the stress size, a primitive-array Kotlin index updates much faster than the Android editor's complete layout analysis. These timings cannot be subtracted across runtimes, but the native fragment path shows no consistent saving that could justify moving the index across JNI. The whole-document path adds allocation and transcoding on every edit. The subsequent bounded-segment Kotlin implementation reduced the 500k Android typing-plus-analysis P95 from 303.486 ms to 10.496 ms on the same API 26 AVD. Screen latency remains a separate measurement. [Final Android measurements](../decisions/0001-editor-runtime.md).

Moving only the index to Rust requires storing revision-scoped native handles, coordinating cancellation and undo, and reconciling UTF-8 byte indices with UTF-16 offsets and IME selections. Moving the editor and SQLite together would additionally require a single schema owner, migration testing, JNI integration, 16 KiB ELF validation and ARM64/x86_64 tooling. The repository's SQLite measurements already exercise the Kotlin/Room ownership model. This index probe provides no measurements in favor of replacing it.

The stripped host probe shared object was approximately 1.2 MB. Android ABI builds, release APK growth, startup cost and Android JNI latency were not measured. Folio ships none of the prototype code and adds no native editor or database dependency. No data migration follows from this decision.

The temporary source was developed in /tmp/folio-rust-index-evaluation. A local source archive and the three raw TSV files live in build/reports/engineering as rust-probe-source.zip and rust-native-fork-1.tsv through rust-native-fork-3.tsv. Unpack the archive into a temporary directory and run bash run.sh with JAVA_HOME pointing to JDK 21 to reproduce the experiment. The paired Android engine measurements are in android-editor-benchmark.md.
