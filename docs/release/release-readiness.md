# Folio 1.0.0 release readiness

Snapshot: 2026-12-13, branch release/1.0.0. This is the readiness record for the first public release candidate. It is not a publication approval. Nothing was pushed, tagged, published or signed with a production key, and GitHub Actions stayed disabled. Evidence lives outside Git under `build/artifacts/v1.0.0-candidate/` (reports, originals, marketing, verification) and is packaged separately for review.

The 0.4.2 snapshot of this file is preserved in Git history (commit f78ec0a).

## Classification

| Dimension | Status | Reason |
| --- | --- | --- |
| Visual | Ready for owner review | Brand kit, banners, release banner generator, social preview, feature graphic and an eight-image gallery in English and Spanish built from real captures. |
| Technical | Ready for owner review | Local quality, candidate, promotion and release workflows reproduced; unit, instrumented and device QA results recorded. |
| Legal | Blocked | Project license not chosen; the two private libraries are not public and not licensed, so an outside clone cannot build. |
| Distribution | Blocked | No production signing key exists yet; the candidate is signed only with disposable validation keys. |

## Readiness matrix

| Area | Status | Evidence | Remaining work |
| --- | --- | --- | --- |
| Version | Complete | `app/build.gradle.kts`: versionName 1.0.0, versionCode 12 (0.4.2 was 11). | None. |
| Production identity | Complete | Production applicationId `dev.folio.notes`, label "Folio", About shows "Version 1.0.0". Review builds keep `dev.folio.notes.review` and "Folio Review". | None. |
| About | Complete | Project shows "GitHub repository" (https://github.com/Bruno0416/folio); the developer profile appears only in Credits. Issue and release rows stay hidden until those pages are public. | Confirm the repository link anonymously after publication. |
| Privacy and security texts | Approved | PRIVACY.md (draft notice replaced by "Last updated"), SECURITY.md (supported versions now refer to releases). A unit test keeps draft markers out of the bundled policy. | Enable GitHub private vulnerability reporting at publication. |
| External entry points | Fixed | Other apps could open a chosen public note or pick a navigation destination through MainActivity's extras. Reminder notifications now carry a private token; MainActivity drops all other extras. Report: `reports/security/security-audit.md`. | None. A separate defect kept a background notification tap from opening its note; it is fixed (the request is consumed after navigation) and verified for background, foreground, cold and forged launches. |
| Private notes | Verified | FLAG_SECURE on every Locked surface, black screencaps and hidden Recents thumbnail on the release APK, no plaintext drafts in restoration state or logs, throttling verified. | Documented residuals: wall-clock throttling, outer Keystore key without user authentication, PIN length visible on the keypad. |
| Permissions and backup | Verified | Release manifest: POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, USE_BIOMETRIC, USE_FINGERPRINT and an androidx signature permission. No INTERNET. allowBackup=false, all backup and transfer domains excluded. | None. |
| Screenshot exception | Removed | The FLAG_SECURE exception existed only in a disposable worktree with applicationId `dev.folio.notes.screenshots`; the worktree, APK and AVD were deleted. `PrivateSurface.kt` still adds FLAG_SECURE. Provenance patch (demo PIN redacted): `originals/screenshot-variant.patch`. | None. |
| Dependencies | Complete | Material 3 moved from 1.5.0-beta02 to stable 1.5.0. No alpha or beta on the release classpath for Material 3. OSV: 201 coordinates, 0 advisories. | None. |
| Third-party licenses | Complete | 34 components, 152 artifacts; `scripts/check-licenses.py` passes; no NOTICE obligations. `docs/legal/dependency-audit.md`. | Add the two Folio libraries once they are licensed. |
| Project license | Owner decision | `docs/legal/license-recommendation.md` (recommendation: Apache-2.0, separate brand terms). No LICENSE file. About keeps its License row hidden. | Choose the license and copyright line, add LICENSE, enable the About row. |
| Private libraries | Blocked | Unauthenticated `git ls-remote` of fluent-icons-compose and expressive-motion-compose fails. | License and publish both at the pinned commits, then verify a credential-free clone builds. |
| Local CI | Complete | `scripts/ci-local.sh`, `docs/release/local-ci.md`, negative tests (67 rejections). | Real GitHub Actions has not run and stays disabled. |
| Production signing | Owner decision | Only the review identity (`.review-signing`, outside Git) and disposable keys exist. | Create and back up the production (upload) key under an agreed custody plan, then sign the approved bytes. |
| Branding | Ready for owner review | `assets/`, `tools/branding/`, contact sheets under `marketing/`. | Owner approval. |
| README and docs | Ready for owner review | README, CHANGELOG, release notes (`docs/release/RELEASE_NOTES-v1.0.0.md`), CONTRIBUTING, setup, release process. Download links are written for publication and marked inactive. | Verify links anonymously after publication. |
| Device matrix | Partial | API 26, 31, 33 and 37 tested on release APKs; 320 dp, 130 % and 200 % font, Arabic RTL, landscape, AMOLED, Material You on API 31 and 37, gesture and three-button navigation. Report: `reports/qa/qa-report.md`. | Biometrics, TalkBack, a hardware keyboard and notifications on API 31 not exercised; fast injected typing once dropped a character (unconfirmed, likely an injection artifact). |

## Owner decisions

1. Project license, copyright holder line and contribution terms.
2. License, visibility and publication of fluent-icons-compose and expressive-motion-compose.
3. Production signing key creation, custody and backup.
4. Brand terms for name, logo and screenshots.
5. Approval of the branding, gallery and README.
6. Publication: repository visibility, promotion to candidate and main, tag, release.
