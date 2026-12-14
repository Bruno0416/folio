# Licensing decision record

Status: decided by the owner for Folio 1.0.0 (recorded 2026-12-14). This document records the decision and where it is applied. It does not itself grant a licence; the licence is the [LICENSE](../../LICENSE) file. Supporting evidence: [dependency-audit.md](dependency-audit.md).

History: this file replaces docs/legal/license-recommendation.md (two drafts on 2026-12-13). Those drafts compared GPL-3.0-only, GPL-3.0-or-later, MPL-2.0, Apache-2.0 and MIT, recommended Apache-2.0 with GPL-3.0-or-later as the copyleft alternative, and identified the private-library blocker. The full comparison remains in Git history.

## Decision

| Scope | Licence | SPDX | Copyright |
| --- | --- | --- | --- |
| Folio (this repository) | GNU General Public License, version 3 only | `GPL-3.0-only` | Copyright (C) 2026 Bruno0416 |
| [fluent-icons-compose](https://github.com/Bruno0416/fluent-icons-compose), owner's code | Apache License 2.0 | `Apache-2.0` | Bruno0416 |
| Fluent icon path data in fluent-icons-compose and FluentSupplementIcons | MIT License | `MIT` | Copyright (c) Microsoft Corporation |
| [expressive-motion-compose](https://github.com/Bruno0416/expressive-motion-compose) | Apache License 2.0 | `Apache-2.0` | Bruno0416 |
| Name and logo | Not a licence; identification policy in [TRADEMARKS.md](../../TRADEMARKS.md) | | |

Folio is "version 3 only". The "or any later version" option is deliberately not offered, so the `GPL-3.0-or-later` identifier must not be used anywhere for Folio.

Development started in 2026, which gives the copyright year.

## Why this is consistent

- Every dependency on the release runtime classpath is Apache-2.0, BSD-3-Clause (protobuf, repackaged in DataStore) or MIT (Fluent icon geometry). All three are compatible with GPLv3; Apache-2.0 is compatible with GPLv3 but not with GPLv2 (https://www.gnu.org/licenses/license-list.html, https://www.apache.org/licenses/GPL-compatibility.html). No dependency is copyleft or proprietary.
- The combined APK is conveyed as a GPLv3 work. Apache-2.0 and MIT components keep their own notices, which the app shows under About Folio › Open-source licenses.
- All Folio commits are by one author, the sole copyright holder, so the owner was free to choose the licence.

## Where it is applied

- `LICENSE`: the unmodified text of https://www.gnu.org/licenses/gpl-3.0.txt, 35149 bytes, SHA-256 `3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986`. The text was obtained on 2026-12-14 from three independent copies that agree byte for byte: the Internet Archive capture of www.gnu.org/licenses/gpl-3.0.txt, `COPYING` in GNU Hello 2.12.1 from ftp.gnu.org, and Debian's `common-licenses/GPL-3`. A unit test pins the hash.
- In-app licence: the build task `copyBundledDocuments` in `app/build.gradle.kts` copies the root `LICENSE` unchanged into generated resources as `res/raw/project_license`, in the same way `PRIVACY.md` becomes `res/raw/privacy_policy`. There is no second copy in the source tree. About Folio › License shows the licence name, the identifier `GPL-3.0-only`, the copyright line, a link to https://www.gnu.org/licenses/gpl-3.0.html and the full English text. `AboutContentTest` checks that the bundled file equals the root file.
- Third-party notices: `app/src/main/res/raw/third_party_licenses.json` lists fluent-icons-compose and expressive-motion-compose as Apache-2.0 and keeps the separate MIT entry for Fluent UI System Icons. `scripts/check-licenses.py` maps the `io.github.bruno0416` artifacts to those entries.
- README (badge, License, Download and Build from source sections), [CONTRIBUTING.md](../../CONTRIBUTING.md) (inbound = outbound), [TRADEMARKS.md](../../TRADEMARKS.md) and the 1.0.0 release notes.

## Source headers

Folio's Kotlin, Gradle and script files have no per-file header convention: none of the 157 Kotlin and Gradle files carries a copyright or SPDX line. Rather than mass-editing the source tree, the licence is declared once, in `LICENSE`, the README License section and this record. Contributors may add `SPDX-License-Identifier: GPL-3.0-only` to new files, but it is not required. Files that carry their own third-party notice, such as the MIT notice for the Fluent supplement paths, keep it.

## Corresponding source

The release APK combines Folio with the two companion libraries, which are built from source as Gradle composite builds. GitHub's automatic "Source code" archives contain only this repository, so each release also publishes `Folio-<version>-source.tar.gz` with both libraries at the revisions pinned in `scripts/setup-libraries.sh`. A clone plus `scripts/setup-libraries.sh` gives the same source; both libraries are public and cloned over HTTPS without credentials.

## Brand

The GPL governs copying and modification of every file in the repository, including the artwork. The name and logo are additionally used to identify official builds. [TRADEMARKS.md](../../TRADEMARKS.md) asks forks to use a different name, icon and application ID, allows attribution, states that it adds no further restriction under GPLv3 section 7, and does not claim a registered trademark. The Inter typeface used to outline the wordmark is not distributed (see the dependency audit).
