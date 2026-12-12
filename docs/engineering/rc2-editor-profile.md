# Editor input and rendering investigation

The baseline is the optimized RC1 application at d8e22b2. On the disposable API 26 emulator, the prior end-to-end medians were 43.5, 62, 156.5 and 777.5 ms for 1k, 20k, 100k and 500k UTF-16 units. P95 Kotlin edit plus Markdown analysis took 0.442, 1.293, 2.590 and 10.496 ms. These measurements use different clocks and workloads. Subtracting one from the other would not isolate rendering.

## Platform layout isolation

An independent instrumentation process on the RC1 API 26 AVD appended one character to an identical mixed Markdown fixture at each size. Android's StaticLayout rebuilt the entire layout with simple line breaking. DynamicLayout observed a retained SpannableStringBuilder and reflowed the changed paragraph. Both used 24 px antialiased text and a width of 460 px. The styled fixtures applied bold spans near the caret. Each cell used three warm-ups and 30 measured appends for the first two sizes, 15 for the others. Values are elapsed median milliseconds.

| UTF-16 units | StaticLayout plain | StaticLayout styled | DynamicLayout styled |
| ---: | ---: | ---: | ---: |
| 1,000 | 0.107 | 0.104 | 0.022 |
| 20,000 | 1.492 | 1.597 | 0.026 |
| 100,000 | 7.796 | 8.146 | 0.021 |
| 500,000 | 36.936 | 39.489 | 0.024 |

This experiment isolates line reflow from composing input, Folio styling, glyph drawing and presentation. Rebuilding the platform layout scales with the document but does not explain the full RC1 delay by itself. The raw samples summary is under `build/qa/rc2/editor/layout-rc1-api26.csv`.

## Pipeline inspection

The Compose field owns the IME session, global selection, clipboard and hardware input. The input transformation inspects a single change. Ordinary letters bypass structural Enter and Backspace. The field prepares a visual projection and builds the platform paragraph from the transformed source. Source offset lookup is logarithmic and Folio bounds the applied spans and checkbox overlays to a window around visible lines. The field still measures a whole Android paragraph. In Compose UI Text 1.12.1, TextLayout.paint uses TextAndroidCanvas, which expands the vertical clip reported to Android Layout.draw to Int.MAX_VALUE. An enclosing scroll viewport does not bound that drawing loop.

In RC1, the undo coalescer counts every newline in both document revisions for ordinary typing. The Markdown layout already records the exact logical line count. The view model and field may each run incremental analysis when their snapshots arrive in different orders. Content persistence has its own 300 ms debounce. Room work may overlap subsequent keystrokes.

## Sampled RC1 process

After the unprofiled timing rounds finished, ART sampled the optimized RC1 process every 1 ms during six additional hardware key presses at the end of the 500k fixture. The app remained on the existing note. A simultaneous API 26 atrace collection recorded input, view, graphics, scheduler, Dalvik and database events. The trace contained 12.17 seconds of wall time and 5.96 seconds of sampled main-thread CPU. Sampling, host input spacing and R8 method inlining limit attribution. The following costs are inclusive and overlap.

| Main-thread operation | CPU across trace |
| --- | ---: |
| Compose TextFieldLayoutStateCache lookup and layout | 3,170 ms |
| String.charAt across all stacks (exclusive) | 2,270 ms |
| Android Layout.getDesiredWidth | 1,249 ms |
| Android Layout drawing | 1,029 ms |
| Android StaticLayout/BoringLayout construction | 304 ms |

The most common character-access stacks traverse TextFieldLayoutStateCache from cursor anchor updates, measurement, accessibility and drawing. Others originate in Folio's OutputTransformation. Applying many small replacements to TextFieldBuffer moves its internal PartialGapBuffer outside its current gap and materializes the complete source repeatedly. Native glyph measurements and RecordingCanvas draw calls account for additional time. The trace does not separate keyboard prediction latency from event dispatch. The hardware-key experiment bypasses Gboard's prediction engine. The timing of raster presentation comes from the separate pixel benchmark. Raw files are in `build/qa/rc2/editor/rc1-methods.trace` and `rc1-system.trace`.

The first R8 experiment kept the original input adapter, removed redundant projection invalidation and used viewport drawing for collapsed, noncomposing carets. In five measured edits, 100k improved from a matched RC1 median of 167 ms to 127 ms, and 500k from 828 ms to 501 ms. The sample was used for deciding whether to continue, not for acceptance. The second experiment uses the value-based overload of the same Compose BasicTextField. Its VisualTransformation constructs the projected String and spans in a forward pass and supplies the existing offset mapping directly. The field receives the full width so Compose can avoid independently measuring maximum intrinsic width when possible. The ViewModel still receives exact Markdown and directional selection, and owns structural history and persistence.
