# RC2 device qualification

## Editor input benchmark

The matched runs use isolated API 26 x86_64 emulators, a 540 × 1200 px display at 240 dpi, two virtual CPUs, SwiftShader, and the R8 APKs. The emulator raises a requested 1024 MiB guest RAM allocation to its supported minimum. The operating system, compositor, font, fixture body and measurement helper must match for both builds. Store test APKs, frames, photos of synthetic notes and per-round data under the ignored `build/qa/rc2` directory.

Build the independent input helper with `ANDROID_HOME=… scripts/benchmarks/device-input/build.sh`. Install its `build/qa/rc2/probe/helper.apk` and the exact Folio APK on a disposable emulator. The harness writes synthetic notes and reads its synthetic database through the AOSP emulator's root shell. It refuses to run on a physical device. Run from the repository root:

```sh
python3 scripts/benchmarks/device-input/measure.py \
  --serial emulator-5582 --avd folio-api26 --out build/qa/rc2/rc1-latency
```

Each of the five rounds opens a fresh note, pastes the same deterministic Markdown (including headings, paragraphs and checklists), and verifies every persisted UTF-8 byte against the fixture. Each round warms up with five hardware key events and measures twenty additional single-character insertions at the end. The probe injects key down/up on the guest and watches for a change in at least ten dark, near-neutral pixels in the editor region of a guest screenshot. This excludes the colored caret, keyboard and system bars. It captures the raw key, changed pixel count and screenshot preparation time. The experiment measures an upper bound on visible latency, including screenshot and scan overhead. It does not measure Gboard suggestions, a physical panel's scanout or an isolated rendering stage.

After every round, the host verifies the complete source plus **all** injected characters against SQLite. The per-round `-frames.txt` files contain Android gfxinfo jank and framestats, `-meminfo-*.txt` give PSS breakdowns, and the JSON records contain process CPU ticks, paste-to-persistence observation time and a SHA-256 of the expected durable content. Percentiles use nearest rank. Missed observations remain explicit in the per-round JSON. The original RC1 six/twelve-key observations use a different sampling procedure.

## Upgrade evidence

`scripts/benchmarks/device-input/upgrade.py` verifies signed debug APK replacement on an initially blank, named API 26 AVD. It launches the baseline APK, changes the real list preference, inserts synthetic cases for an active pinned favorite, an archived note, a trashed note with archive history, dates, a Unicode folder, Markdown and a scheduled reminder. The RC1 fixture also includes an independent pending early notification. The script installs the new APK using `adb install -r`, launches it, compares the stored rows and DataStore bytes, checks folder normalization and runs SQLite quick_check. Its JSON binds the two tested APK hashes. Release APK upgrade compatibility depends on the signing certificate separately.

## Matched RC1 reference

The source is `d8e22b2`. The optimized APK has SHA-256 `3b25fa94de5e5dac9eb7cf6f9ee9e239d90e0925523db6b4518e7ff0916aeb33`. The four sizes below each produced 100 visible observations, with every character accounted for in the database.

| UTF-16 units | Observed / attempted | Median ms | P95 ms | P99 ms | Max ms | Median PSS MiB | Janky / frames | Median process CPU ticks / round |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1000 | 100 / 100 | 45.0 | 75 | 107 | 122 | 32.8 | 18 / 513 | 87 |
| 20000 | 100 / 100 | 61.0 | 85 | 108 | 124 | 35.6 | 197 / 553 | 207 |
| 100000 | 100 / 100 | 167.0 | 230 | 261 | 309 | 45.2 | 382 / 652 | 642 |
| 500000 | 100 / 100 | 828.0 | 1160 | 1331 | 1755 | 94.6 | 370 / 792 | 2888 |

The first R8 rendering prototype on a fresh matched AVD measured medians of 127 ms and 501 ms at 100,000 and 500,000 units respectively. Each estimate used five observations after five warm-ups. These pilots informed the next editor iteration. The 100-sample measurements for the delivered artifact are reported separately.

## API 37 infrastructure

The RC1 emulator log recorded the QEMU main loop missing its watchdog for 17.7 and 15.2 seconds before the disconnect. Those diagnostics do not establish an application exception. RC2 serializes emulator use and retains the guest fingerprint, preflight memory snapshot, crash buffer, AndroidJUnitRunner output and APK hashes for the full run.

## Delivered R8 results

Five independent rounds per size on the dedicated API 26 AVD produced these results for the shipped review APK at ba4fcc8. Android reported 1,530,892 KiB of guest RAM. The same 400 visible input operations and persistence checks were used for both releases.

| UTF-16 units | Observed / attempted | Median ms | P95 ms | P99 ms | Max ms | Median PSS MiB | Janky / frames | Median process CPU ticks / round |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1000 | 100 / 100 | 44.0 | 48 | 49 | 88 | 34.2 | 1 / 790 | 86 |
| 20000 | 100 / 100 | 45.0 | 60 | 77 | 78 | 37.5 | 56 / 785 | 141 |
| 100000 | 100 / 100 | 63.0 | 83 | 114 | 128 | 45.9 | 628 / 877 | 311 |
| 500000 | 100 / 100 | 158.0 | 181 | 192 | 197 | 88.5 | 710 / 1132 | 1148 |

The medians meet the four targets. At 500,000 units, median latency fell from 828 to 158 ms and median process CPU ticks per round fell from 2,888 to 1,148. Janky frames still occurred during sampled rounds, particularly in long documents. Visible-ink latency measures individual characters typed at the end of the reference document. It does not characterize every interaction, input method or document shape.

## Additional document shapes

Each cell reports the median of five visible insertions at the end of the note, in milliseconds. The smaller sample is exploratory. The probe reads the complete persisted source after each round. An empty cell indicates an unmeasured combination.

| Fixture | 20k | 100k | 500k |
|---|---:|---:|---:|
| headings | 43 | 102 | — |
| lists | 63 | 61 | — |
| long | 43 | 60 | — |
| plain | 46 | 48 | 110 |
| short | 33 | 78 | — |
| tasks | 44 | 74 | — |
| unicode | 64 | 250 | 1061 |

The repeated Unicode fixture mixes Arabic, combining accents and emoji sequences. Its 500k median was 1,061 ms (maximum 3,539 ms). Input integrity passed. The long-document responsiveness criterion remains open despite the improvement on the matched reference fixture. No matched RC1 result is available for these additional shapes.

The first supplementary plain-text fixture briefly had an empty body because the tap that created the note preceded editor focus. QA focused the body, repeated the fixture paste, and verified the entire expected SQLite source before measuring input. Setup time is excluded from the visible-ink measurements. Across the completed supplementary rounds the probe detected all 80 measured glyphs.

## Upgrade and regression runs

The API 26 validation used separate Folio AVD userdata for the R8 review installation, the MVP upgrade and the RC1 upgrade. API 33 used its own Folio AVD and ADB server. The real APK updates ran with matching debug certificates. Both preserved the three populated note fixtures, organization, reminder and appearance preference. RC1 also retained its pending 15-minute early notification. SQLite quick_check returned ok. The release smoke verified the installed base APK against the distributed hash, created and checked a task, added it to favorites, scheduled a reminder with early notice, opened settings and reopened the note after stopping the process.

| Frozen test target | Result | Observation |
|---|---:|---|
| JVM | 96/96 | Zero failures or skips. |
| API 26 | 38/40 | Undo after a task split and scrolling a focused editor failed. Isolated Undo passed. The scroll failure reproduced in isolation. |
| API 33, first full run | 39/40 | Undo after a task split failed. Isolated repetitions produced both outcomes. |
| API 37 | 40/40 | Full suite against ba4fcc8, 87.57 s. |

The scroll test invokes ScrollBy(0, 1600) and checks that the resulting vertical position increases by more than 800 after idle. The assertion failed twice on API 26. The runner did not record the final coordinates. This test used Compose semantics. The separate physical Predictive Back and assisted spoken TalkBack validation are documented in the visual and accessibility reports. TalkBack audio was recorded at 4051601; spoken output was not re-recorded on ba4fcc8.

On API 33 the exact frozen diagnostic APK subsequently passed a second full run (40/40 in 72.563 s). The single test failed once and passed three times across four isolated attempts. A separate build with diagnostic logging passed all eight isolated runs, three class runs and its full suite. In the logged successful cases Undo restored the source and cursor. No failing callback trace established the root cause. The later green run does not erase the initial failure.

## Unicode rendering trace

On the exact R8 APK, a separate system trace captured six verified edits in the 500k Unicode fixture. The Android main thread recorded 31 Choreographer#doFrame spans (median 477 ms) and 30 Record View#draw() spans (median 474 ms). Drawing accounted for 11.389 s within 11.515 s of observed frame work. These are nested spans. The ART method trace was empty, so this evidence locates the cost in frame drawing but cannot identify a particular Android or application method.
