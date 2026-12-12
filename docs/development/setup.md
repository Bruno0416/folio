# Development setup

Use JDK 21, SDK platform 37 and the checked-in Gradle wrapper. Set ANDROID_HOME to the installed SDK directory. Each included build resolves the SDK independently. A local.properties file in the app root alone is insufficient.

Run scripts/setup-libraries.sh with authenticated Git access to Bruno0416/fluent-icons-compose and Bruno0416/expressive-motion-compose. It checks out the same exact revisions used by WallHub under the ignored third_party directory. Neither project publishes Maven artifacts. Gradle substitutes the fluent-icons and motion coordinates using the included builds. No GitHub token belongs in Gradle files.

To update, review the upstream API, license notices, Gradle catalog and release notes. Change the pinned revisions in the setup script, update the local checkouts explicitly, and run the script again. AGP must agree across all three builds. Folio uses AGP 9.4.1 and Kotlin Compose plugin 2.4.21 to match both libraries. A baseline attempt with AGP 9.5.3 failed variant compatibility checks. Run JVM, emulator, lint and artifact checks before accepting an update.

Use ./gradlew :app:testDebugUnitTest :app:lintDebug for routine validation. For instrumentation, build :app:assembleDebug and :app:assembleDebugAndroidTest, install both on the designated disposable emulator and execute AndroidJUnitRunner. Use an explicit adb serial when other devices are attached. Keep local artifacts under build directories and private test captures outside version control.

The formatting check enforces whitespace and line endings, and the source check rejects Android or database imports in domain packages. Android Lint covers Android-specific static analysis. This release keeps the existing Kotlin style and avoids introducing overlapping ktlint and Detekt rule sets. Run python scripts/check-workflows.py with PyYAML installed and actionlint against the four YAML files when editing CI. For lockfile and schema changes, inspect the exported JSON and run the populated migration test on an emulator.

## Dependency checksums

Gradle verifies artifact and module metadata SHA-256 values against gradle/verification-metadata.xml. The initial inventory was generated for the Linux Android development and validation toolchain. Private included builds are separately pinned and checked by Git revision. When changing a dependency or onboarding another host platform, review the failing coordinates, obtain the expected bytes or checksum from the configured publisher, and regenerate only the necessary entries. Review the metadata diff together with the catalog change. Keep strict verification enabled for the normal build.
