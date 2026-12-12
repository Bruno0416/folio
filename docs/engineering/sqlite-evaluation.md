# Android SQLite ownership experiment

Keep Room as Folio's storage owner. On a 100,000-note fixture, adding targeted indexes to the existing DAO reduced median folder fetch from 30.08 to 4.57 ms and favorite fetch from 39.34 to 12.32 ms. The same indexes increased bulk import time from 660 to 943 ms and occupied another 10.33 MB. The Rust process took 25.48 and 27.40 ms for those fetches on the current schema. A separate product change could test each index individually against the expected distribution of note libraries.

## Compared implementations

- **Room** uses Folio's production v2 database builder and generated DAO code from the RC2 diagnostic APK at ba4fcc8. Each read subscribes to the production flow and consumes its first complete list of mapped summaries or its aggregate counts.
- **Indexed Room** uses the same compiled code. Its synthetic database has three additional composite indexes covering folder and active order, favorite and active order, and trash and trash order.
- **Rust SQLite** uses rusqlite 0.43.0 in a release binary with thin LTO. It opens its own synthetic file from the Android shell and dynamically links the same device SQLite library that Room reaches through Android's framework. It materializes every column in each result row as a Rust SQL value and retains the list through the measurement. A production Rust owner returning those rows to Kotlin would also pay for bridge conversion, delivery and invalidation. This extra work was not measured.

All three ran serially inside an independent API 33 Google APIs x86_64 AVD with two virtual CPUs, 2 GiB of configured RAM and 4 KiB guest pages. The instrument and debug target were AOT-compiled using Android's `speed` filter. R8 release Room performance and physical ARM timings were not measured. No code or schema from this experiment is linked to Folio.

## Workload and checks

The export of Room schema v2 and the actual SELECT statements supply the input to the runner. Each dataset contains 96 folders, unfiled notes, reminders, pinned notes, favorites, archived and trashed notes. Bodies contain short Markdown checklists and reproducible substrings. Titles include *Café* and folder names include *Árbol*. Searches cover titles, bodies, normalized accents, folder names, mid-word text and a literal underscore. Each database is a separate on-disk file. Insert and update operations operate on synthetic rows only.

All 12 connections reported identical SQLite source identifiers, WAL, FULL synchronous mode, a 4,096-byte page size, a 4 MiB page-cache target, and a 100-page autocheckpoint threshold. Kotlin sets these pragmas across the Android connection pool. Initial calibration exposed a cache difference between pooled readers and writers and a different native WAL threshold. Only the subsequent matched runs contribute to this report.

The fixture import uses the same set-based SQL in one transaction. Single insert, single save including search-key maintenance, a transaction of 20 repeated edits and a whole-table search-key rebuild use the same SQL on both paths. These timings isolate storage work. The write harness calls Room's SQLite handle directly. They exclude the product's normalization, ViewModel, Markdown parsing and autosave debounce. The Rust measurement does not include rendering or JNI. Neither implementation had a simultaneous reader or writer from another process.

Each read has two warm-ups and 12 timed iterations. Ordinary writes have two warm-ups and 24 timed iterations. Rebuild has two warm-ups and three timed iterations. Initialization and import are single observations in each fresh database. Percentiles use nearest rank. The CSV omits P95 below ten samples and P99 below 100. Timings include query execution, result materialization and an ordered-ID checksum for reads. The OS page cache remained warm during repeated accesses. A shared host ran other work during the experiment.

All 132 ordered-result or count comparisons matched. After all writes, each database contained its original note count plus 26 scratch inserts and passed SQLite quick_check. A second check hashed every user-model column in all three tables ordered by primary key. All three variants produced identical SHA-256 at each size. [Ordered result signatures](../../experiments/storage/results/signatures.csv) · [Full content hashes](../../experiments/storage/results/content-sha256.tsv)

## Measurements

The table gives median end-to-end query time in milliseconds. Each cell lists current Room, indexed Room and Rust SQLite in that order.

| Notes | Content search | Folder list | Favorites | Aggregate counts |
|---:|---:|---:|---:|---:|
| 1,000 | 2.17 / 1.98 / 1.09 | 1.03 / 0.83 / 0.17 | 1.14 / 0.97 / 0.18 | 0.87 / 0.85 / 0.27 |
| 10,000 | 12.18 / 12.03 / 10.61 | 2.83 / 1.18 / 1.65 | 3.21 / 1.62 / 1.83 | 3.22 / 3.02 / 2.38 |
| 50,000 | 62.21 / 61.14 / 57.88 | 15.00 / 2.58 / 13.16 | 17.89 / 5.97 / 14.54 | 17.30 / 17.01 / 17.05 |
| 100,000 | 120.00 / 119.28 / 135.51 | 30.08 / 4.57 / 25.48 | 39.34 / 12.32 / 27.40 | 34.20 / 34.46 / 32.18 |

At 100,000 notes, the first row gives one-time import duration. The following rows give median / P95 in milliseconds where the sample size permits.

| Operation | Room | Indexed Room | Rust SQLite |
|---|---:|---:|---:|
| import | 659.77 | 942.89 | 671.90 |
| open | 8.86 | 12.04 | 4.24 |
| insert | 0.11 / 0.42 | 0.17 / 0.56 | 0.17 / 0.46 |
| save | 0.07 / 0.09 | 0.10 / 0.14 | 0.12 / 0.14 |
| edit burst 20 | 0.27 / 0.34 | 0.38 / 0.52 | 0.17 / 0.25 |
| title | 117.81 / 120.83 | 117.16 / 118.73 | 114.74 / 117.91 |
| content | 120.00 / 122.57 | 119.28 / 124.94 | 135.51 / 149.34 |
| accent | 115.83 / 120.45 | 115.57 / 118.64 | 128.16 / 143.95 |
| folder search | 121.00 / 123.48 | 120.39 / 122.99 | 118.71 / 162.06 |
| substring | 121.05 / 125.20 | 120.61 / 124.25 | 126.27 / 136.39 |
| literal | 115.28 / 117.71 | 117.26 / 126.53 | 112.37 / 114.06 |
| folder list | 30.08 / 32.91 | 4.57 / 4.95 | 25.48 / 26.39 |
| favorites | 39.34 / 43.09 | 12.32 / 12.75 | 27.40 / 27.98 |
| archive | 35.90 / 40.84 | 31.57 / 33.07 | 10.45 / 11.06 |
| trash | 17.99 / 20.81 | 17.15 / 18.51 | 8.86 / 9.38 |
| rebuild | 120.22 | 119.89 | 92.43 |

The content query traverses the active-order index and evaluates literal substring matching across normalized note text or folder names. The Rust version retains that scan. The baseline folder and favorite queries traverse active records in display order. With the trial indexes SQLite searches their specific folder/favorite key and returns matching records in the expected order. Trash originally required a temporary B-tree to sort. Its dedicated index removes the sort, with a smaller observed latency change. [Full latency distributions](../../experiments/storage/results/latencies.csv) · [Query plans](../../experiments/storage/results/plans.csv)

At 100k, peak RSS was 119.36 MiB for Room, 118.81 MiB for indexed Room and 17.44 MiB for the standalone Rust process. The Room process includes ART, the app and the instrumentation. Migrating storage alone would retain the Kotlin application process and add native memory. Process CPU for the full measured workload was 13.60, 12.99 and 12.99 seconds respectively. Database files after checkpoint were 43,339,776, 53,669,888 and 43,331,584 bytes. Room owns additional metadata pages. [Resources for all fixture sizes](../../experiments/storage/results/resources.csv)

## Shipping and migration implications

The machine-matched Rust process uses a private platform SQLite link from a shell executable. Android restricts private native libraries for application processes. A distributable Rust storage layer needs a supported database engine and a lifecycle and observation contract for Kotlin. [Android platform library guidance](https://developer.android.com/about/versions/nougat/android-7.0-changes#ndk)

A separate build with SQLite bundled into the benchmark produced stripped ELF executables of 2,268,952 bytes on x86_64 and 2,260,440 bytes on arm64-v8a. All LOAD segments use 16 KiB alignment. Their zlib-compressed sizes were 1,171,647 and 1,120,646 bytes. These executable sizes include the CLI and benchmark harness. A final JNI shared library, packaging alignment and ABI split choices determine the actual APK impact. The bundled x86_64 process completed a 1k smoke run. The arm64 binary was cross-built and inspected. It was not executed on the user's phone. The delivered APK's size impact from the experiment is zero.

Changing database ownership requires Room v1/v2 import and validation, one schema migration owner, rollback and recovery tests, faithful normalization and substring handling, cross-language cancellation, invalidation around writes, reminder delivery coordination and fixture tests across upgrades. A production switch also requires native dependency updates, dual-ABI support and Android packaging checks. These costs are not justified by the scan timings. A separate optimization study could test a documented, rebuildable substring index under both short and long search tokens, including literal percent signs, underscores and accents.

## Reproduction

Use an independent newly created API 33 Google APIs x86_64 AVD named `folio-rc21-storage33`, port 5702 and a private ADB server on port 5072. The scripts verify its name and serial. Never point them at a personal device. The Room target must be the RC2 debug APK with matching debug certificate for the instrumentation. Build prerequisites are JDK 21, Android SDK build-tools 37.0.0, platform 33, NDK 28.2.13676358, the Kotlin CLI, the Rust x86_64 Android target and the repo's compiled debug classes and pinned Gradle artifacts. The arm64 Android Rust target is required only for the size experiment.

```sh
out=build/rc21/storage
mkdir -p "$out"
adb -P 5072 -s emulator-5702 emu avd name
adb -P 5072 -s emulator-5702 pull /system/lib64/libsqlite.so "$out/libsqlite3.so"
bash experiments/storage/build.sh
adb -P 5072 -s emulator-5702 install build/artifacts/v0.2.0-rc2/folio-0.2.0-rc2-debug.apk
adb -P 5072 -s emulator-5702 install "$out/storage-runner.apk"
adb -P 5072 -s emulator-5702 shell cmd package compile -m speed -f dev.folio.notes
adb -P 5072 -s emulator-5702 shell cmd package compile -m speed -f dev.folio.qa.storage
bash experiments/storage/run.sh
bash experiments/storage/verify-content.sh
python3 experiments/storage/summarize.py "$out/final" "$out/tables"
bash experiments/storage/size.sh
```

The programs reject existing benchmark databases. Preserve the receipt and start from a separate fresh benchmark AVD for independent repetition. The run on this host used 31 GiB of initially available disk. The matched and size-specific Cargo target directories together consumed 59 MiB before cleanup. The synthetic benchmark AVD and the user review AVD use different userdata and ADB ports.
