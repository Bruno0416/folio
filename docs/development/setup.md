# Development setup

## Requirements

- JDK 21 to run Gradle. Android bytecode targets Java 17.
- Android SDK platform 37 and Build Tools 37.0.0. Set `ANDROID_HOME` to the SDK directory and put its `platform-tools` on `PATH`. Each included build resolves the SDK on its own, so a `local.properties` file in the app root alone is not enough.
- Python 3.11 or later, with PyYAML for the workflow check.
- The checked-in Gradle wrapper. Do not use a system Gradle.

The app supports API 26 (Android 8.0) and later and targets API 36.

## Companion libraries

Folio depends on two Compose libraries by the same author, `fluent-icons-compose` (icon geometry) and `expressive-motion-compose` (motion). Neither publishes Maven artifacts. `scripts/setup-libraries.sh` clones both into the ignored `third_party/` directory at the exact revisions pinned in the script and refuses to continue if a checkout is dirty or at a different revision. Gradle substitutes their coordinates with the included builds.

```sh
./scripts/setup-libraries.sh
```

Both repositories are currently private and unlicensed, so the script needs Git credentials with read access to them. Never put a token in Gradle files or the repository. Until the libraries are public, a fresh clone of Folio cannot be built without that access.

To update a library, review its API, license notices, Gradle requirements and changes, change the pinned revision in the setup script, update the local checkout explicitly and run the script again. AGP must agree across all three builds; check the current versions in `gradle/libs.versions.toml`. Review dependency and APK size changes, then run the JVM, emulator, lint and artifact checks before accepting an update.

## Building

```sh
./gradlew :app:assembleDebug          # debug APK in app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest      # JVM tests
./gradlew :app:lintDebug              # Android Lint
./gradlew :app:assembleRelease        # unsigned, minified release APK
```

Before review, run the full check from the repository root:

```sh
./scripts/check.sh
```

It verifies the wrapper checksum and library revisions, runs the source check (whitespace, line endings and Android or database imports in domain packages), the dependency policy, unit tests and lint, and builds the debug and release APKs and the release bundle with strict dependency verification. Pass `--offline` once the Gradle cache is populated. Inspect `app/build/reports/dependency-policy/modules.txt` and the lint report afterwards.

`scripts/ci-local.sh` runs the local equivalent of the repository's continuous integration, since GitHub Actions is disabled for this project. See [local CI](../release/local-ci.md) for what it covers.

## Instrumentation tests

Run instrumentation tests only on a named, disposable emulator with synthetic data:

```sh
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
```

Use an explicit serial whenever another device is attached. For Room schema changes, inspect the exported JSON under `app/schemas` and run the populated migration test.

## Signing overview

No signing material belongs in the repository.

- **Debug builds** use the local Android debug key. They install as `dev.folio.notes` and can update each other on the same machine.
- **Review builds** use the `review` build type, which installs as `dev.folio.notes.review` alongside a production install. `scripts/build-release.sh` signs local validation copies with a short-lived key generated for each run; with `--persistent-review` it uses a local review key kept in an ignored directory of the checkout so repeated review builds can update each other.
- **Production builds** (`dev.folio.notes`) are signed with a separate production key kept outside the repository and the workspace. That key has not been created yet; creating it and signing with it require the maintainer's explicit decision.

A debug build shares the production package name but not its certificate, so it cannot update a production install either.

Review and production builds have different package names and certificates, so neither can update the other and their data is separate. The [release process](../release/release-process.md) describes how artifacts move from a review candidate to a signed release.

## Dependency checksums

Gradle verifies artifact and module metadata SHA-256 values against `gradle/verification-metadata.xml`. The inventory was generated for the Linux Android toolchain. The companion libraries are pinned and checked by Git revision instead. When changing a dependency or adding a host platform, review the failing coordinates, obtain the expected checksum from the publisher and regenerate only the necessary entries. Review the metadata diff together with the catalog change. Keep strict verification enabled.

## Style and tooling

Follow `.editorconfig` and [AGENTS.md](../../AGENTS.md): four spaces for Kotlin and Gradle Kotlin DSL, two for YAML. Android Lint and the source check are the static analysis gates; ktlint and Detekt are not used. When editing workflow files, run `python3 scripts/check-workflows.py` and, if installed, `actionlint`.
