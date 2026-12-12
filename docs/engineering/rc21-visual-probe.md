# Visual input latency of a persistent JNI editor

## Experiment

A separate laboratory application compares two input adapters inside the same R8-optimized Compose 1.12.1 BasicTextField. The Kotlin path passes the previous source, layout and new field value to Folio's actual DefaultMarkdownEngine.analyzeEdit. The native path opens a persistent Rust document on activity creation. Each measured callback submits the inserted UTF-16 unit and its offset, checks the returned task-prefix style, and retains the new Compose field value as the Kotlin text mirror. Both modes render the same source, make the first task prefix bold with the same VisualTransformation and preserve the same cursor. The probe validates its single-key insertion workload explicitly.

The size is measured in UTF-16 units. Each fixture repeats a completed checklist, a heading, and a paragraph with decomposed accents, Arabic and emoji. Input begins inside the first task at offset seven. An independent process injects hardware key events, then examines screenshots for a change of ten neutral dark pixels in the text region. The red caret is excluded. Each key is followed by a 350 ms pause. Sampling includes screenshot acquisition and color classification, so measurements are upper bounds on the time to detectable visible change. The experiment does not measure physical panel scanout or sustained keyboard throughput.

Each mode receives five warm-up keys per round. Round one tests Kotlin then Rust, and round two reverses that order. The source and cursor must match the exact expected pattern after every round. The native snapshot is checked against that source. Kotlin's incremental layout is independently checked against a complete parse. Samples with fewer than ten changed pixels are retained in the raw receipt and excluded from the distribution.

The APK contains one benchmark Activity with a debug signing certificate, R8 enabled and no networking or storage access. The target device is the dedicated x86_64 Google API 33 lab emulator, 540 × 1200 at 240 dpi, two virtual CPUs, 4 GiB configured guest RAM, software graphics (lavapipe), serial emulator-5698. The separate user-facing Folio emulator remains outside the experiment.

## Results

| UTF-16 units | Adapter | Rounds | Attempts | Visible | Median ms | P95 ms | Maximum ms |
|---:|---|---:|---:|---:|---:|---:|---:|
| 20000 | kotlin | 2 | 40 | 40 | 81.0 | 93 | 100 |
| 20000 | mirror | 2 | 40 | 40 | 80.5 | 92 | 96 |
| 100000 | kotlin | 2 | 40 | 40 | 163.5 | 182 | 193 |
| 100000 | mirror | 2 | 40 | 40 | 167.5 | 187 | 197 |
| 500000 | kotlin | 2 | 20 | 20 | 571.0 | 649 | 671 |
| 500000 | mirror | 2 | 20 | 20 | 594.0 | 657 | 660 |

Every measured insertion was observed (200/200). The 60 warm-up insertions also survived the integrity check. The median difference at 500k was +23 ms for JNI with the Compose text mirror. This two-round experiment provides no evidence of a visible latency gain from replacing the edit adapter. It cannot exclude a small improvement or establish an effect on other devices, inputs or the full editor. Raw observations and per-round medians are in [observations.tsv](../../experiments/visual/results/observations.tsv) and [summary.tsv](../../experiments/visual/results/summary.tsv).

The experimental APK SHA-256 was 97fd701d0dfe5b62a059268162fb8890531ad9fc055a19ee4abd82e27396d13f and the separate input helper SHA-256 was d8d28d3e8c214106c747835f0bd5fa9d9c504b3cb1084bb439467893f6741b19. The exact test APK, input-helper receipt, per-run instrumentation output and integrity readbacks are retained under build/rc21/visual.

## Scope

The benchmark measures the visual consequences of changing the two adapters for this field. It retains Compose's full text value and layout in both modes. It renders the first active prefix only. Folio also styles a viewport, manages full Markdown commands and undo, autosaves, and renders an editor screen. This probe does not implement or qualify these product behaviors. The R8 RC2 drawing trace and the mixed-document API 26 results remain the reference for the shipped product. [RC2 measured workloads](../testing/rc2-devices.md)

## Reproduction

Build the Android x86_64 native experiment first, then run the following from the repository root with JDK 21 and the Android SDK configured. The previous RC2 helper APK is reused if present. The project, APK and raw output are generated under build/rc21/visual. The app's signing identity is for the disposable test package only.

```sh
experiments/visual/build.sh
experiments/visual/run.sh
SIZES=500000 SAMPLES=10 experiments/visual/run.sh
python3 experiments/visual/report.py build/rc21/visual
```
