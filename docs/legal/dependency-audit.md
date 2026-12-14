# Dependency and licensing audit, Folio 1.0.0

Date: 2026-12-13. Branch release/1.0.0 at 9cd9f66. Scope: releaseRuntimeClasspath, the two private composite builds, the in-app notices inventory, Material 3 version policy, known vulnerabilities and brand-asset provenance. This is an engineering audit, not legal advice.

Update 2026-12-14 (licensing decision): Folio is GPL-3.0-only; fluent-icons-compose and expressive-motion-compose are Apache-2.0, with the Fluent icon path data still MIT (Copyright (c) Microsoft Corporation). Both libraries now answer anonymous HTTPS requests. The inventory gained an entry for each library (36 components), and F3 and the private-dependency verdict below are resolved. See [licensing.md](licensing.md).

## Evidence

| Check | Command | Result |
| --- | --- | --- |
| Release runtime classpath | `./gradlew --offline :app:dependencies --configuration releaseRuntimeClasspath` (JDK 21.0.13) | 152 distinct group:artifact pairs in 45 Maven groups, plus 2 composite projects |
| Inventory vs classpath | `python3 scripts/check-licenses.py deps.txt` | "License check passed: 152 artifacts, 34 components." |
| Known vulnerabilities | `python3 scripts/check-advisories.py` | "Checked 201 Maven coordinates. 0 returned advisories." (exit 0) |
| NOTICE files in dependency binaries | Scan of every resolved jar/aar in the Gradle cache for NOTICE, LICENSE, COPYING | No NOTICE file in any artifact (AndroidX, Kotlin, kotlinx, Okio, DataStore, protobuf, JetBrains annotations). AndroidX AARs carry only META-INF/androidx/.../LICENSE.txt (the Apache text); jspecify carries legal/LICENSE |
| Release APK contents | Listing of app/build/outputs/apk/release/app-release-unsigned.apk | assets/licenses/fluent-ui-system-icons-LICENSE.txt only; no .ttf/.otf/.woff, no font resources; native libs are libandroidx.graphics.path.so and libdatastore_shared_counter.so (both AndroidX, Apache-2.0) |
| Tracked fonts | `git ls-files` for ttf, otf, woff | none |

## Runtime dependencies and licenses

| Group (version resolved) | Components | License | Inventory id |
| --- | --- | --- | --- |
| androidx.* (Activity 1.13.0, Annotation 1.5.0/1.9.1, AppCompat 1.2.0, Arch Core 2.2.0, Autofill 1.0.0, Biometric 1.1.0, Collection 1.5.0, Concurrent 1.1.0, Core 1.0.0/1.18.0, view-support 1.0.0 to 1.1.1, DataStore 1.1.7, Emoji2 1.4.0, Fragment 1.7.1, Graphics 1.0.1, Lifecycle 2.11.0, Navigation 2.9.6, NavigationEvent 1.0.0, ProfileInstaller 1.4.0, Room 2.8.4, SavedState 1.4.0, SQLite 2.6.2, Startup 1.1.1, Tracing 1.2.0, Window 1.5.0) | about 95 artifacts | Apache-2.0 | androidx-* (23 entries) |
| androidx.compose.* (BOM 2026.06.00; animation, foundation, runtime, ui 1.12.1; material-ripple 1.12.0) | 33 artifacts including the BOM | Apache-2.0 | androidx-compose |
| androidx.compose.material3 1.5.0-beta02 (material3, material3-android, material3-ripple) | 4 artifacts | Apache-2.0 | androidx-compose-material3 |
| org.jetbrains.kotlin (stdlib 2.4.21, parcelize runtime 1.9.22, 1.8.0 jdk stubs) | 5 | Apache-2.0 | kotlin |
| org.jetbrains.kotlinx (coroutines 1.10.2, serialization 1.7.3) | 7 | Apache-2.0 | kotlinx-coroutines, kotlinx-serialization |
| org.jetbrains annotations 23.0.0 | 1 | Apache-2.0 | jetbrains-annotations |
| com.squareup.okio 3.4.0 | 2 | Apache-2.0 | okio |
| org.jspecify 1.0.0 | 1 | Apache-2.0 | jspecify |
| com.google.guava listenablefuture 1.0 (empty conflict-resolution artifact) | 1 | Apache-2.0 | guava-listenablefuture |
| Protocol Buffers, repackaged in androidx.datastore:datastore-preferences-external-protobuf 1.1.7 | 1 | BSD-3-Clause (Copyright 2008 Google Inc.) | protobuf-javalite |
| Fluent UI System Icons geometry (via io.github.bruno0416:fluent-icons 0.1.0 and FluentSupplementIcons.kt), upstream revision e4d15eae757a9b04c9b22186c0b1806f7a7134cc | generated sources | MIT (Copyright (c) 2020 Microsoft Corporation) | fluent-ui-system-icons |
| io.github.bruno0416:fluent-icons 0.1.0 and io.github.bruno0416:motion 0.1.0 (the owner's own code, private composite builds) | 2 | None chosen, all rights reserved | not listed (see finding F3) |

Versions in third_party_licenses.json were compared with the resolved versions: all 34 match. The two JSON licence texts that matter were verified against primary sources: license_apache_2_0.txt is 11358 bytes with SHA-256 cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30, the checksum of the canonical Apache-2.0 text; license_mit_fluent.txt matches microsoft/fluentui-system-icons LICENSE (MIT, Copyright (c) 2020 Microsoft Corporation, fetched 2026-12-13); the BSD-3 text is the protobuf licence. No change to the JSON or the text files was necessary.

The Rust crates in experiments/editor (jni 0.21.1, ropey 1.6.1) are an offline benchmark and are not linked into the APK (no Folio native library in the APK), so they are out of the notice scope. If they ever ship, jni (MIT or Apache-2.0) and ropey (MIT) need entries.

## Apache-2.0 section 4 obligations for binaries

1. Give recipients a copy of the License: satisfied by license_apache_2_0.txt shown in the in-app notices (and by LICENSE.txt entries inside the AndroidX META-INF folders of the APK).
2. Modified files carry notices: Folio modifies no Apache-licensed dependency source.
3. Retain copyright, patent, trademark and attribution notices in source distributed: Folio redistributes no dependency source (the Gradle wrapper jar in gradle/wrapper is Apache-2.0, unmodified).
4. NOTICE (4d): a NOTICE text file must be reproduced only if the Work includes one. None of the resolved binaries contains a NOTICE file, so there is nothing to reproduce. Re-check with each dependency update (command in the report). A project NOTICE file of Folio's own is optional.

BSD-3-Clause (protobuf): binary redistribution must reproduce the copyright line, conditions and disclaimer: satisfied via license_bsd_3_protobuf.txt, provided the notices screen shows it. MIT (Fluent): copyright and permission notice must accompany copies: satisfied by license_mit_fluent.txt and by the AAR asset assets/licenses/fluent-ui-system-icons-LICENSE.txt that is present in the APK.

## Compatibility with candidate project licenses

| Dependency licence | Folio under Apache-2.0 | Folio under GPL-3.0-or-later |
| --- | --- | --- |
| Apache-2.0 | Compatible | Compatible (Apache-2.0 into GPLv3; one-way, not GPLv2) |
| BSD-3-Clause | Compatible | Compatible |
| MIT | Compatible | Compatible |

No dependency is copyleft, proprietary or non-commercial. Google's Play, AOSP and Material assets are not copied into the repository. Note for the GPL option: the combined APK would be distributed as a GPLv3 work; Apache-2.0 components keep their own licence. A GPL app distributed through Google Play is the owner's own choice as sole copyright holder, but any external contributions would then also need to be GPL-compatible inbound.

## Findings

F1 (no action). In-app inventory matches the resolved release classpath; checker passes.

F2 (owner decision). Material 3 resolves to 1.5.0-beta02. See the section below.

F3 (resolved 2026-12-14). Both libraries are now listed as Apache-2.0 entries "fluent-icons-compose" and "expressive-motion-compose", with https://github.com/Bruno0416 URLs; scripts/check-licenses.py maps their artifacts (io.github.bruno0416:fluent-icons, io.github.bruno0416:motion) to them, and the Fluent UI System Icons MIT entry stays. Original finding: the inventory had no entry for the owner's own libraries (fluent-icons and motion) because they are first-party and unlicensed. When the owner picks a licence, add an "expressive-motion-compose" and a "fluent-icons-compose" entry (or one "Folio libraries" entry) with the chosen SPDX id, so the notices screen is complete. scripts/check-licenses.py maps io.github.bruno0416 to the Fluent entry today.

F4 (low). The inventory names Okio 3.4.0 and kotlinx.coroutines as separate components with "Copyright 2013 Square, Inc." and "Copyright 2000-2024 JetBrains" lines; these are descriptive, not legally required, because the upstream artifacts ship no NOTICE. They were not corrected. The release-readiness item "confirm copyright lines against upstream NOTICE files" can be closed: there are no upstream NOTICE files in the resolved artifacts.

F5 (low, privacy). Git history of Folio and both libraries carries the owner's personal e-mail as the author address in every commit. Decide before making repositories public whether to rewrite or accept it. This audit did not alter history.

## Material 3 version policy

Resolved: androidx.compose.material3 1.5.0-beta02 (the version catalog pins material3 = "1.5.0-beta02"; the BOM 2026.06.00 would otherwise give 1.4.0, shown as "1.4.0 -> 1.5.0-beta02" in the dependency tree).

Primary source (developer.android.com/jetpack/androidx/releases/compose-material3, fetched 2026-12-13): 1.5.0-beta02 was published October 21, 2026; 1.5.0-rc01 November 4, 2026; stable 1.5.0 is listed as the current Stable Release with "Latest Update December 02, 2026"; 1.6.0-alpha02 is the current alpha. The 1.5.0 stable POM/module is on Google Maven (material3-1.5.0.module returned HTTP 200) and requires Compose foundation, runtime, ui, ui-text and material-ripple 1.12.0, which the current BOM already satisfies (1.12.1).

AGENTS.md rule: "No alpha, dynamic or silent upgrades." Beta02 is not alpha, so the literal rule is satisfied, and scripts and gradle/dependency-policy.gradle reject only alpha, snapshot and nightly. But release-readiness.md line 56 asks for a recorded decision for a beta, and a stable release that contains the same Expressive APIs now exists. The 1.5.0 stable line was the one the 1.5.0 alpha series promoted the Expressive APIs into (the release notes record "Promote expressive menu APIs", "Promote ToggleButtons to stable", "Graduate FAB and FAB Menu"), so the Expressive surface used by Folio should be present in the stable build; this has to be confirmed by compiling.

Recommendation (not applied): change material3 to 1.5.0 as a deliberate, reviewed version bump, then run ./gradlew testDebugUnitTest lintDebug assembleDebug, regenerate gradle/verification-metadata.xml for the new artifacts, update the version string in third_party_licenses.json (androidx-compose-material3) and the reports, and re-run check-licenses.py and check-advisories.py. If any Expressive API used by Folio is missing or has a changed signature in 1.5.0, record an owner exception for 1.5.0-beta02 (version, date, reason, expiry at the first patch release) in docs/decisions and in release-readiness.md instead. A release built on a beta without either action leaves a documented-policy gap.

## Private dependencies

Resolved 2026-12-14: an anonymous `git ls-remote` (global configuration and credential helpers disabled) of https://github.com/Bruno0416/fluent-icons-compose.git and https://github.com/Bruno0416/expressive-motion-compose.git succeeds, and both repository pages return HTTP 200. The record below is the state on 2026-12-13. The decision and its application are in [licensing.md](licensing.md).

Test performed 2026-12-13 from a directory outside the repository with the global git configuration and credential helpers disabled (`GIT_CONFIG_GLOBAL=/dev/null git -c credential.helper= ls-remote ...`): "remote: Repository not found. fatal: Authentication failed" for both repositories; `curl` to https://github.com/Bruno0416/<name> and to raw.githubusercontent.com/.../main/README.md returned 404 for both. A first `ls-remote` run that kept the default git configuration succeeded only because this machine has the gh credential helper configured; that result is not evidence of public access and was discarded.

At that time the pinned revisions (fluent-icons-compose 720d98d1bfe17ac754f929d78dec08dd10b77a95, expressive-motion-compose 218c36f54e834add4e05be9d6347e82a591023c5) were private, so an external contributor could not build Folio from a fresh clone. Folio 1.0.0 pins the public v0.1.0 releases instead: fluent-icons-compose d8c76bc94d1cead82d5b5deef7fb4eb7bbcd2a9a and expressive-motion-compose 5e7fdf2b913660a3719ca5eb87e1bffcdaa087d6, both Apache-2.0.

## Provenance of repository assets

- Branding (branding/): 47 SVG, JSON and script files authored for Folio (logo, app icon, palette, wordmark lockups, build scripts). Git history shows a single author. No third-party raster or vector artwork was found; the wordmark SVGs contain only outlined paths (no text, tspan or font-family elements).
- Inter (SIL Open Font License 1.1, Copyright (c) 2016 The Inter Project Authors, https://github.com/rsms/inter, text verified 2026-12-13): used only by branding/scripts/build-wordmark.py to outline "Folio" at wght 600, opsz 32. The font file is not in the repository (the script takes a path argument), not in the APK, and the app's typography uses Android's sans-serif. The OFL lets outlined glyph artwork be used and relicensed as part of a design; the font itself is not redistributed, so no OFL text must ship. Gap: the repository names the OFL in two docs but does not record the Inter copyright line. Recommended: add the line to branding/guidelines/visual-identity.md (text in the report).
- Fluent icons: geometry derived from microsoft/fluentui-system-icons at e4d15eae757a9b04c9b22186c0b1806f7a7134cc, MIT. Generated by scripts/generate.py in fluent-icons-compose (downloads official 24 dp SVGs at the pinned revision). The MIT text and NOTICE are in the library and in the APK. Microsoft trademarks are not granted by the MIT licence: the in-app and store text must not imply endorsement.
- Third-party tooling files: skills-lock.json references the "design-taste-frontend" agent skill (Leonxlnx/taste-skill); the skill itself (.agents/) is untracked. It is a development tool, not shipped. Check the upstream licence before the tracked lock file is made public if you want zero ambiguity.
- docs/screenshots (11 PNG): captured from the app with synthetic notes per AGENTS.md; confirm no personal data before publication (outside this audit's scope).
- gradle/wrapper/gradle-wrapper.jar: Gradle Wrapper, Apache-2.0, unmodified.
- Authorship: all 105 commits are by one author, so the owner is the sole copyright holder of Folio-original code, which is the prerequisite for choosing or later changing the licence.

## Update: Material 3 stable (1.0.0 candidate)

Following this audit's recommendation, Material 3 moved from 1.5.0-beta02 to the stable 1.5.0 in a separate commit. The project compiled unchanged, passed `--dependency-verification strict` (the metadata already listed 1.5.0) and the unit tests. `third_party_licenses.json` records 1.5.0. No beta or alpha library remains on the release runtime classpath for Material 3, so no beta exception is needed.
