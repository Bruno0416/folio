# Project license recommendation

Status: draft for owner decision, 2026-12-13. This document does not grant a license. No LICENSE file exists or has been created; until the owner adds one, Folio's own code remains all rights reserved.

## Facts that constrain the choice

Verified against primary sources on 2026-12-13:

- The Apache License 2.0 is compatible with GPL version 3 but not with GPL version 2 (GNU license list, https://www.gnu.org/licenses/license-list.html). The Apache Software Foundation states the same one-way compatibility: Apache 2 software can be included in GPLv3 projects, but GPLv3 software cannot be included in Apache projects (https://www.apache.org/licenses/GPL-compatibility.html).
- The Mozilla Public License 2.0 has file-level copyleft: changes to MPL files must be shared, while files under other licenses may be combined with them (https://www.mozilla.org/en-US/MPL/2.0/FAQ/). It can be combined with GPL code through the "Secondary License" mechanism unless the files are marked as incompatible.
- SPDX identifiers: GPL-3.0-only, GPL-3.0-or-later, MPL-2.0, Apache-2.0, MIT (https://spdx.org/licenses/). OSI approves all five (https://opensource.org/licenses).
- Every packaged runtime dependency is Apache-2.0, except one BSD-3-Clause artifact (protobuf, repackaged in DataStore) and the MIT-licensed Fluent UI System Icons geometry (see third_party_licenses.json and reports/licenses). All are compatible with each of the five candidates.
- The two private composite builds, fluent-icons-compose and expressive-motion-compose, state in their own README and LICENSES/README.md that no license has been chosen and that all rights are reserved.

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

## Private dependencies and building from source

setup-libraries.sh clones https://github.com/Bruno0416/fluent-icons-compose and expressive-motion-compose at pinned revisions. An unauthenticated request to both repository URLs returned HTTP 404 on 2026-12-13, so outside contributors cannot build Folio from a public clone. This is a technical blocker for a public source release regardless of the license chosen. Options for the owner: publish both libraries under the same license as the app (preferred), vendor the required sources into the Folio repository, or publish them as versioned artifacts. Their license must be chosen at the same time, because a public Folio under Apache-2.0 or GPL that depends on all-rights-reserved code would not be buildable or redistributable by others.

## Brand assets

The code license should not cover the name "Folio", the logo, the wordmark, the app icon and other files under branding/. Recommended: a separate BRANDING or TRADEMARKS document stating that these assets are all rights reserved (or licensed separately, for example CC BY-ND or a custom policy), that forks must use a different name and icon, and that nominative references are fine. Apache-2.0 Section 6 and MPL-2.0 Section 2.3 already withhold trademark rights; GPL does not grant them either, but a written policy removes ambiguity. Screenshots and store listings need the same decision.

## Decisions required from the owner

1. Which license for Folio's code (Apache-2.0 recommended; GPL-3.0-or-later as the copyleft alternative).
2. Which license for fluent-icons-compose and expressive-motion-compose, and whether they become public.
3. Whether the Fluent supplement paths in app/src/main/java/dev/folio/notes/design/FluentSupplementIcons.kt keep their MIT notice in source (they must keep it in the notices screen).
4. A brand and trademark policy for the name, logo, wordmark, icon and screenshots.
5. How contributions are accepted: inbound under the project license (Apache-2.0 Section 5 already provides this), a Developer Certificate of Origin, or a CLA.
6. Copyright holder line and year range for the license header and notices (for example, the owner's legal name or GitHub handle).
7. Whether a NOTICE file is wanted for Apache-2.0 attribution.

After the decision, the LICENSE file, README license section, SPDX headers if wanted, the in-app notices screen and docs/release/release-readiness.md must be updated together.
