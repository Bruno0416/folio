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
