# Android Runtime editor measurements before segmented layout indexing

After these measurements, Folio adopted bounded layout segments. P95 typing plus analysis fell to 0.442, 1.293, 2.590 and 10.496 ms at 1k, 20k, 100k and 500k UTF-16 units. [Final benchmark and architecture decision](../decisions/0001-editor-runtime.md).

The Kotlin engine as of source revision 59ec5ed ran in a standalone ART process on the disposable folio-api26 AVD, Android 8.0 API 26, x86_64, image OSR1.180418.004/4931640. The AVD had two virtual CPUs and 2 GiB RAM. Android reported JIT enabled. The host was a Ryzen 7 7700X running Linux. Other validation work shared the host. The benchmark compiled Kotlin to JVM 1.8 bytecode, then to DEX with Build Tools 37.0.0 D8 in release mode. The ART heap limit was 256 MiB. No app signing key or user database was used.

Each row used 20 warmups and 101 measured samples, including normal garbage collection. Values below are milliseconds. Enter splits a checked task in the middle of a synthetic document. Quote applies a block style to the first 100 or 1,000 lines. Typing inserts consecutive characters into the middle of the evolving source and updates the previous layout. Paste inserts 12 Markdown lines and recomputes the layout from the original source. Documents contain short tasks and bold text. Times include creating the replacement source string. They exclude Compose rendering, Room, notification delivery and screen presentation. Thread CPU uses Android Debug.threadCpuTimeNanos.

| Initial UTF-16 units | Operation | Median | P95 | P99 | Mean thread CPU |
|---:|---|---:|---:|---:|---:|
| 1,000 | Enter | 0.026 | 0.030 | 0.031 | 0.032 |
| 1,000 | Type + analyze | 0.594 | 0.703 | 1.019 | 0.614 |
| 1,000 | Paste + analyze | 0.597 | 0.780 | 0.942 | 0.626 |
| 20,000 | Enter | 0.232 | 0.584 | 1.580 | 0.254 |
| 20,000 | Quote 100 lines | 0.624 | 1.913 | 1.977 | 0.638 |
| 20,000 | Quote 1,000 lines | 4.111 | 5.520 | 5.589 | 4.132 |
| 20,000 | Type + analyze | 10.444 | 12.102 | 12.434 | 10.452 |
| 20,000 | Paste + analyze | 9.143 | 10.746 | 11.256 | 9.158 |
| 100,000 | Enter | 1.078 | 2.421 | 2.620 | 1.102 |
| 100,000 | Quote 100 lines | 1.477 | 2.774 | 3.122 | 1.554 |
| 100,000 | Quote 1,000 lines | 5.039 | 6.150 | 6.373 | 5.120 |
| 100,000 | Type + analyze | 51.874 | 54.767 | 56.048 | 51.591 |
| 100,000 | Paste + analyze | 46.416 | 52.372 | 55.803 | 46.441 |
| 500,000 | Enter | 5.949 | 8.431 | 9.889 | 5.949 |
| 500,000 | Quote 100 lines | 6.161 | 7.995 | 8.334 | 6.061 |
| 500,000 | Quote 1,000 lines | 10.073 | 13.162 | 15.784 | 9.963 |
| 500,000 | Type + analyze | 276.428 | 303.486 | 353.157 | 278.705 |
| 500,000 | Paste + analyze | 301.070 | 461.267 | 524.472 | 322.958 |

At 20,000 UTF-16 units, structural Enter and 100-line transformations met the 2 ms and 16 ms P95 guidance. At 100,000 and 500,000 units, Enter exceeded 2 ms. All measured 100-line transformations stayed below 16 ms. Continuous insertion plus analysis exceeded a 16 ms frame at both larger sizes. Updating the common prefix/suffix and shifting downstream source offsets still scales with document length. This measurement supports further profiling of the Kotlin representation before adding a JNI bridge. It does not establish a frame-rate guarantee.

The raw TSV includes a process-level allocation counter. Android's approximate counter decreased in one window, so it cannot support per-edit allocation guarantees. At 500,000 units, typing and paste reported about 3.4 MB per measured edit. Peak app heap, composition latency and user-perceived frame timing require separate measurements.

Run from the repository root with kotlinc, JDK, Android SDK and adb on PATH. Use a disposable running Folio AVD.

```sh
scripts/benchmarks/android-editor.sh --build
scripts/benchmarks/android-editor.sh emulator-5582
```

The recorded TSV is in the ignored local evidence directory build/reports/engineering/android-editor-api26.tsv.
