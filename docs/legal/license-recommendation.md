# Project license recommendation

Status: updated for Folio 1.0.0 on 2026-12-13; still a recommendation awaiting owner decision. This document does not grant a license. No LICENSE file exists or has been created; until the owner adds one, Folio's own code remains all rights reserved. Supporting evidence: docs/legal/dependency-audit.md.

History: the first draft (2026-12-13, release 0.4.x) compared the five candidates and found the private-library blocker. The 1.0.0 update adds the verified dependency result, the concrete private-library plan, the ready-to-drop LICENSE plan and the brand note text. The recommendation did not change.

## Facts that constrain the choice

Verified against primary sources on 2026-12-13:

- The Apache License 2.0 is compatible with GPL version 3 but not with GPL version 2 (GNU license list, https://www.gnu.org/licenses/license-list.html). The Apache Software Foundation states the same one-way compatibility: Apache 2 software can be included in GPLv3 projects, but GPLv3 software cannot be included in Apache projects (https://www.apache.org/licenses/GPL-compatibility.html).
- The Mozilla Public License 2.0 has file-level copyleft: changes to MPL files must be shared, while files under other licenses may be combined with them (https://www.mozilla.org/en-US/MPL/2.0/FAQ/). It can be combined with GPL code through the "Secondary License" mechanism unless the files are marked as incompatible.
- SPDX identifiers: GPL-3.0-only, GPL-3.0-or-later, MPL-2.0, Apache-2.0, MIT (https://spdx.org/licenses/). OSI approves all five (https://opensource.org/licenses).
- Resolved release runtime classpath (2026-12-13): 152 artifacts, all Apache-2.0 except one BSD-3-Clause artifact (protobuf, repackaged in DataStore) and the MIT-licensed Fluent UI System Icons geometry. No copyleft or proprietary dependency. None of the binaries ships a NOTICE file, so Apache-2.0 section 4(d) requires no extra text. All are compatible with each of the five candidates.
- The two private composite builds, fluent-icons-compose and expressive-motion-compose, state in their own LICENSES/README.md that no license has been chosen and that all rights are reserved.
- All 105 commits in Folio are by one author, so the owner is the sole copyright holder of the original code and can choose either license freely.

## Comparison

| Aspect | GPL-3.0-only | GPL-3.0-or-later | MPL-2.0 | Apache-2.0 | MIT |
| --- | --- | --- | --- | --- | --- |
| Copyleft | Strong, whole work | Strong, whole work | Weak, per file | None | None |
| Closed-source forks allowed | No | No | Yes, if MPL files stay open | Yes | Yes |
| Express patent grant | Yes | Yes | Yes | Yes | No |
| Includes Apache-2.0 / MIT / BSD dependencies | Yes | Yes | Yes | Yes | Yes |
| Can be included in a GPLv3 project | Yes | Yes | Yes (Secondary License) | Yes | Yes |
| Trademark language | Not granted implicitly | Same | Section 2.3 grants no trademark rights | Section 6 grants no trademark rights | Silent |
| Future license upgrades | None | Allowed (later GPL versions) | Allowed per terms | Not applicable | Not applicable |
| Contribution friction | Moderate | Moderate | Low | Low | Lowest |
| Fit with the Android ecosystem | Acceptable, some stores and companies avoid it | Same | Good | Best (AndroidX, Kotlin are Apache-2.0) | Good |

## Recommendation

Primary: Apache-2.0 for the Folio application source, and the same license for the two companion libraries, with the Fluent MIT notice preserved. Reasons: it matches every other license in the dependency tree, includes an explicit patent grant, imposes a NOTICE/attribution duty only, and Section 6 explicitly keeps names, logos and marks out of the grant. It maximizes reuse and community contribution for a small project.

Alternative if the owner's priority is preventing closed-source or rebranded proprietary derivatives: GPL-3.0-or-later (the "or later" form keeps the project upgradeable). As sole copyright holder, the owner can license the code under GPL and still distribute the app through stores. GPL-3.0-only is more restrictive for the future and is recommended only if the owner wants to review later GPL versions before accepting them. MPL-2.0 is a middle path and is a reasonable choice if the owner wants improvements to core files shared but is comfortable with proprietary combinations. MIT is acceptable but lacks a patent grant and trademark language and is therefore not recommended.

In both cases the brand assets stay outside the code license (see "Brand assets").

## Ready-to-drop LICENSE plan (not applied)

Nothing below has been committed. When the owner decides, one commit performs all of it.

Apache-2.0 path:

1. Add LICENSE at the repository root with the unmodified canonical text of https://www.apache.org/licenses/LICENSE-2.0.txt (11358 bytes, SHA-256 cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30, identical to app/src/main/res/raw/license_apache_2_0.txt). Do not fill in the appendix in LICENSE itself.
2. Add NOTICE (optional but recommended) with:

   ```
   Folio
   Copyright <YEAR_FIRST>-<YEAR_LAST> <COPYRIGHT HOLDER>

   This product includes icon geometry derived from the Fluent UI System Icons
   (https://github.com/microsoft/fluentui-system-icons), Copyright (c) 2020
   Microsoft Corporation, licensed under the MIT License.
   The name "Folio", the Folio logo, wordmark and app icon are not licensed
   under the Apache License; see BRANDING.md.
   ```

3. SPDX header, optional, one line at the top of each new Kotlin file: `// SPDX-License-Identifier: Apache-2.0` (and `// Copyright <YEAR> <COPYRIGHT HOLDER>`).
4. README.md: add a "License" section: "Source code: Apache-2.0, see LICENSE. Name, logo and brand assets: see BRANDING.md." Add links to PRIVACY.md, SECURITY.md and the build prerequisites.
5. Add the same LICENSE (and the Fluent MIT file and NOTICE already present) to fluent-icons-compose and expressive-motion-compose, and update their LICENSES/README.md rows from "Not chosen yet".
6. Add inventory entries for the two libraries to app/src/main/res/raw/third_party_licenses.json (spdx Apache-2.0, license text apache_2_0) and keep scripts/check-licenses.py passing.
7. Update docs/release/release-readiness.md (Project license and Private dependencies rows).

GPL-3.0-or-later path: the same steps, with LICENSE holding the canonical GPLv3 text from https://www.gnu.org/licenses/gpl-3.0.txt, SPDX tag `GPL-3.0-or-later`, a short per-file notice or the SPDX tag, a license entry in the notices screen for "Folio itself", and a contribution policy that requires inbound GPL-compatible code (DCO recommended). Store distribution by the sole copyright holder is unaffected.

## Private dependencies and building from source

Verified 2026-12-13: with git configuration and credential helpers disabled, `git ls-remote https://github.com/Bruno0416/<repo>.git` fails ("Repository not found / Authentication failed") for both fluent-icons-compose and expressive-motion-compose, and both web and raw URLs return HTTP 404. (An earlier run on the developer machine succeeded only through the gh credential helper and is not evidence of public access.) scripts/setup-libraries.sh clones both at pinned commits (720d98d1bfe17ac754f929d78dec08dd10b77a95 and 218c36f54e834add4e05be9d6347e82a591023c5, both present on main and candidate) and settings.gradle.kts includes them as composite builds, so a fresh external clone cannot build Folio. This is a blocker for a public source release regardless of license.

Options evaluated:

1. Publish both repositories under the same license as the app. Smallest change: setup-libraries.sh, the composite builds and the pinned SHAs keep working unchanged; reviewers see the exact source that is compiled. Cost: the owner commits to publishing two small libraries (62 and 74 tracked files).
2. Publish versioned artifacts (Maven Central, GitHub Packages or a Maven repository). Cleanest consumption model, but it needs publishing infrastructure and signing, a change to settings.gradle.kts and dependency verification, and it still requires the source and a license to be public for the open-source claim. AGENTS.md also forbids publishing without explicit authorization. Reasonable later, not for 1.0.0.
3. Vendor the sources into the Folio repository. Works offline and removes the clone step, but it moves library history out of its repository, duplicates the generated icon catalogue and breaks the rule that the libraries' source stays outside Folio history.
4. Keep them private and state that Folio is source-available only to the owner. Not compatible with an open-source license for Folio and leaves the app unreproducible. Not recommended.

Recommendation: option 1, executed before the Folio source is published. Steps (all owner actions, none performed by this audit):

1. Choose the library license (same as Folio, Apache-2.0 recommended) and add LICENSE plus the license row update in each library's LICENSES/README.md, README.md and (for fluent-icons-compose) keep LICENSES/NOTICE and FluentUISystemIcons-MIT.txt.
2. Scan both repositories' full history and files for secrets, local paths, signing material and personal data (local.properties is not tracked; confirm). Decide about the author e-mail address in commit history.
3. Tag the pinned commits (for example v0.1.0 for each) so the SHA in setup-libraries.sh is reachable from a tag.
4. Change repository visibility to public and keep GitHub Actions disabled or gated as documented in the libraries' docs/reenable-ci.md.
5. From a clean directory with no credentials, run `git clone https://github.com/Bruno0416/<repo>.git` for both, then scripts/setup-libraries.sh and `./gradlew testDebugUnitTest lintDebug assembleDebug` on a fresh Folio clone; record the output as release evidence.
6. Then publish Folio.

Until step 4 is done, the release candidate is reproducible only by someone with access to the private repositories.

## Brand assets

The code license should not cover the name "Folio", the logo, the wordmark, the app icon and other files under branding/. Recommended: a separate BRANDING.md that states these assets are all rights reserved (or licensed separately, for example CC BY-ND or a custom policy), that forks must use a different name and icon, and that nominative references are fine. Apache-2.0 Section 6 and MPL-2.0 Section 2.3 already withhold trademark rights; GPL does not grant them either, but a written policy removes ambiguity. Screenshots and store listings need the same decision.

Draft text for BRANDING.md (not applied; replace the bracketed items):

```
# Folio brand and trademark note

"Folio", the Folio mark, the wordmark, the lockups and the app icon (the files
under branding/, the launcher icons in app/src/main/res and the store listing
graphics) are the property of [COPYRIGHT HOLDER]. They are not part of the
software licensed under [Apache-2.0 | GPL-3.0-or-later] and no trademark or
design rights are granted by that license.

You may: build, run, study, modify and redistribute the source code under its
license; refer to the project by name to say what your work is based on or
compatible with ("a fork of Folio"); show unmodified screenshots of the app in
reviews, articles and documentation.

You may not, without written permission: publish a modified or unmodified
build under the name Folio or with the Folio icon or wordmark; use the marks in
a way that suggests endorsement or origin; register confusingly similar names,
icons or package names.

If you publish a fork, give it a different name, icon and application ID.

Third-party marks: Fluent UI System Icons are (c) Microsoft Corporation (MIT);
Material Design, Jetpack Compose and Android are marks of their owners. Nothing
here implies endorsement by them. The wordmark outlines were derived from the
Inter typeface, Copyright (c) 2016 The Inter Project Authors
(https://github.com/rsms/inter), SIL Open Font License 1.1; the font is not
distributed with this project.

Contact: [E-MAIL OR ISSUE TRACKER]
```

Provenance of the brand assets was reviewed in docs/legal/dependency-audit.md: single author, no third-party artwork, wordmark is outlined paths only, Inter is not in the repository or in the APK. One small gap: add the Inter copyright line above to branding/guidelines/visual-identity.md next to the existing OFL mention.

## Decisions required from the owner

1. Which license for Folio's code (Apache-2.0 recommended; GPL-3.0-or-later as the copyleft alternative).
2. Which license for fluent-icons-compose and expressive-motion-compose (same as Folio recommended), and publishing both before the Folio source is published (option 1 above).
3. Whether the Fluent supplement paths in app/src/main/java/dev/folio/notes/design/FluentSupplementIcons.kt keep their MIT notice in source (they must keep it in the notices screen).
4. A brand and trademark policy for the name, logo, wordmark, icon and screenshots (draft above).
5. How contributions are accepted: inbound under the project license (Apache-2.0 Section 5 already provides this), a Developer Certificate of Origin (recommended with GPL), or a CLA.
6. Copyright holder line and year range for the license header and notices (for example, the owner's legal name or GitHub handle). Note that the git author e-mail is personal and appears in public history once published.
7. Whether a NOTICE file is wanted for Apache-2.0 attribution (optional; none is required by any dependency).
8. Material 3: bump 1.5.0-beta02 to the stable 1.5.0 (recommended) or record an owner exception for the beta (see docs/legal/dependency-audit.md).

After the decision, the LICENSE file, README license section, SPDX headers if wanted, the in-app notices screen and docs/release/release-readiness.md must be updated together.
