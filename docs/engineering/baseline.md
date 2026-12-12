# MVP baseline

Inspected on 2026-12-12 before feature changes. The working tree had no tracked files, commits, tags, remote or branches with commits. The unborn branch was master. An isolated copy of the original build inputs is available locally at /tmp/folio-mvp.eAwnOG. Its sorted sha256sum manifest (excluding local.properties) hashes to 9356ba363317a1e29350415d0cfe2cce247ad532e0ab2c5454d5080e31caa980.

The single app module uses feature-specific Compose screens and ViewModels, shared domain contracts, Room repositories, a standalone Kotlin Markdown engine and Android alarm receivers. Schema 1 is exported under app/schemas. The package is dev.folio.notes, version 0.1.0 (1). Release shrinking was disabled and production signing was unconfigured.

| Input | Baseline |
|---|---|
| Gradle / AGP | 9.6.1 / 9.5.3 |
| Kotlin / KSP | 2.3.21 / 2.3.12 |
| min / target / compile SDK | 26 / 36 / 37 |
| Material 3 / Compose BOM | 1.5.0-beta02 / 2026.06.00 |
| Room / DataStore | 2.8.4 / 1.1.7 |
| Existing debug APK | 21,955,795 bytes |
| Existing APK SHA-256 | 52c5e71baf49b12d3e1526ef191c599040d1a1e01459d6add53935797e3403b9 |
| Tests discovered | 69 test annotations across JVM and instrumentation sources |
| Coverage, startup, editor and storage latency | No comparable measurements in the initial repository |

No GitHub remote was configured. GitHub CLI could not resolve Bruno0416/folio and listing the owner's visible repositories found no matching name or description. Remote Actions suspension and CI_ENABLED cannot be verified until the repository is identified. At baseline no remote existed. The maintainer later requested a private repository. See the release validation guide for the verified suspension state. Local commit a104a16 preserves the original Android build inputs.

The isolated offline Gradle build completed in 38 seconds (28 tasks executed and 28 restored from cache). The JVM task restored reports covering 79 cases with no failures, errors or skips. Android Lint reported 16 warnings and no errors. Debug packaging succeeded. To repeat, run ./gradlew --offline :app:testDebugUnitTest :app:lintDebug :app:assembleDebug with the dependency cache populated. Use --no-build-cache --rerun-tasks for fresh execution.
