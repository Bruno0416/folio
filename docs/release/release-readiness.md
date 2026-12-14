# Folio 0.4.2 release readiness

Snapshot: 2026-12-13, branch feature/0.4.2-ux-polish. This is a working checklist, not a release approval. Items marked "Not verified" were not exercised in this snapshot. Nothing was published, pushed or signed with production keys.

Repository reachability: an unauthenticated `curl -sI https://github.com/Bruno0416/folio` returned HTTP 404 (not publicly reachable or not existing). The same request for fluent-icons-compose and expressive-motion-compose also returned 404. The GitHub profile https://github.com/Bruno0416 returned 200.

## Readiness matrix

| Area | Status | Evidence | Remaining work |
| --- | --- | --- | --- |
| Application functionality | Pending | Earlier QA and acceptance records in docs/testing (v031 to v033 QA, device validation). The 0.4.2 UI changes are in progress. | Run ./gradlew testDebugUnitTest lintDebug assembleDebug on the integrated tree; device pass on a disposable AVD. |
| Visual identity | Pending | branding/ holds logo, wordmark, colors and guidelines; 0.4.1 coral and 0.4.0 brand rounds under build/artifacts. | Final owner approval of icon and wordmark; confirm brand asset terms (see Owner decisions). |
| Accessibility | Pending | AGENTS.md rules; earlier visual and device validation docs. | Re-check compact width, large text, RTL (Arabic), keyboard access, screen reader labels and touch targets on changed 0.4.2 screens. |
| Localization | Pending | scripts/check-translations.py enforces the 20 locales; run at the end of this task. | Strings added by concurrent work must pass the checker; Arabic layout review. |
| Privacy | Draft complete | PRIVACY.md (draft), build/artifacts/v0.4.2-final-polish/reports/privacy/privacy-audit.md. No INTERNET permission, backup excluded, no analytics. | Owner approval of PRIVACY.md; decide on audit observations 1 and 3; host the policy at a public URL if a store listing needs one. |
| Private notes security | Pending review | AES-256-GCM, PBKDF2 600k, Keystore wrapping, biometric CryptoObject; docs/security/private-notes.md; updated SECURITY.md. | On-device verification of FLAG_SECURE, state restoration and lock-on-screen-off; independent review of the PIN search-space limitation. |
| Permissions | Complete | Release manifest: POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, USE_BIOMETRIC, USE_FINGERPRINT (library). | Prepare Play permission declarations if a store is used. |
| Project license | Owner decision | docs/legal/license-recommendation.md; no LICENSE file exists. | Owner chooses a license, copyright holder line and contribution terms; then add LICENSE and README section. |
| Third-party licenses | Draft complete | app/src/main/res/raw/third_party_licenses.json, license_*.txt, scripts/check-licenses.py passes on releaseRuntimeClasspath, reports/licenses and reports/dependencies. | Wire the in-app notices screen to the JSON; confirm copyright lines for Kotlin and other libraries against upstream NOTICE files; re-run the checker after dependency changes. |
| Private dependencies | Technical blocker | setup-libraries.sh clones two repositories pinned by revision; both returned HTTP 404 unauthenticated. Both state "no license chosen, all rights reserved". | Decide license and visibility, or vendor the sources; verify a clean clone builds without private access. |
| Clean build | Pending | AGENTS.md validation commands; scripts/check.sh exists. | Run scripts/check.sh from a clean checkout and inspect dependency and lint reports; record failures and skips. |
| Production signing | Owner decision | Local review signing only (.review-signing, scripts/build-release.sh). | Separate explicit authorization; keys stay outside the repository. |
| APK verification | Pending | scripts/verify-apk.sh, verify-aab.sh, verify-candidate.sh, artifact-manifest.py. | Run against the 0.4.2 candidate; bind tree, hashes, version and source commit. |
| Release workflows | Pending | .github/workflows: candidate, promotion, quality, release (draft-only). scripts/check-workflows.py. | Actions are not activated; activation needs explicit authorization. |
| Repository visibility | Owner decision | folio repository unauthenticated status 404. | Owner decides when and whether to publish; do not change visibility without authorization. |
| README | Partial | README.md describes features, Locked notes and a short Privacy section. | Add links to PRIVACY.md, SECURITY.md, license and build prerequisites after decisions above. |
| Promotional assets | Pending | docs/screenshots (0.2.0 set). | Capture current screenshots on a disposable emulator with synthetic notes; store listing text and feature graphic. |
| GitHub release | Not started | Release workflow is draft-only. | Create a draft release from a reviewed revision after candidate verification and owner approval. |

## Completed

- Merged-manifest privacy audit and report.
- PRIVACY.md draft and SECURITY.md update.
- Third-party license JSON, license texts and check script.
- License recommendation document.

## Pending

- Integrated build, unit tests, lint, translation check and device checks.
- Accessibility, RTL and large-text review of changed screens.
- Candidate build, artifact verification and provenance record.
- README links and promotional assets.

## Owner decisions

- Project license, copyright holder line, contribution terms.
- License and visibility of the two private libraries.
- Brand and trademark policy for name, logo, wordmark and screenshots.
- Approval of PRIVACY.md and SECURITY.md wording; enabling GitHub private vulnerability reporting before publication.
- Observations 1 and 3 in the privacy audit.
- Production signing, publication, repository visibility, Actions activation.

## Technical and distribution blockers

- Private composite builds are not publicly reachable and have no license; outsiders cannot build.
- Material 3 resolves to 1.5.0-beta02; AGENTS.md forbids alpha, and a beta needs an explicit, recorded decision or a stable version.
- No production signing key authorized; no store or release channel chosen.
