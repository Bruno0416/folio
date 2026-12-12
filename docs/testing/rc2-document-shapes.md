# RC2 editor document-shape checks

The host benchmark exercises the production Kotlin incremental parser at the start, middle and end of eight document shapes. Each cell inserts 10 warm-up characters followed by 100 timed inserts. After the series, the runner verifies the entire resulting source and compares every line, span and task count with a fresh parse. The Unicode fixture includes combining accents, surrogate pairs, a family emoji sequence and Arabic. It inserts at source boundaries. Device tests cover IME operations.

All 96 cells completed on a Ryzen 7 7700X with OpenJDK 21.0.13.1, a 512 MiB heap and one JVM processor. The 9,600 measured inserts cover 1,000, 20,000, 100,000 and 500,000 UTF-16 units. At 500,000 units the highest P95 among all shapes was 4.626 ms, at the start of one continuous paragraph. That edit reparses the whole changed line. The rest of the shapes were all below 0.4 ms at P95 at that size. This test measures source creation and Kotlin parsing. The separate on-device pixel benchmark covers visible input.

From the repository root, reproduce the table with a local Kotlin CLI and JDK:

```sh
mkdir -p build/qa/rc2
src=app/src/main/java/dev/folio/notes
kotlinc "$src/core/model/MarkdownModels.kt" "$src/core/contracts/MarkdownEngine.kt" \
    "$src/feature/editor/domain/DefaultMarkdownEngine.kt" scripts/benchmarks/EditorShapeBenchmark.kt \
    -include-runtime -d build/qa/rc2/shape-benchmark.jar
java -Xmx512m -XX:ActiveProcessorCount=1 -jar build/qa/rc2/shape-benchmark.jar > build/qa/rc2/editor-shapes.tsv
```

Each TSV row gives the sample count, median, P95, P99, maximum wall time and mean thread CPU time, in microseconds. The host and emulator share a machine. Host results cannot be substituted for Android frame times.
