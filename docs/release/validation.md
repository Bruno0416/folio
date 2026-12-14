# Local validation and release promotion

Use Python 3.11 or later with PyYAML available to the python command, JDK 21, Gradle Wrapper 9.6.1 and Android SDK 37 with Build Tools 37.0.0. Set ANDROID_HOME to the SDK and place its platform-tools on PATH. Run scripts/setup-libraries.sh; it clones the two public companion libraries over anonymous HTTPS. Pin updates require a reviewed revision in that script and review of the included projects' Kotlin, AGP and Compose requirements.

Run scripts/check.sh to check the wrapper checksum, fixed library revisions, source formatting, domain imports, resolved dependency policy, JVM tests, Android Lint, and debug/release packaging. Pass --offline after populating the cache. Android Lint provides Kotlin and resource analysis. The formatting gate uses EditorConfig whitespace rules. ktlint would add Kotlin syntax and layout checks. Detekt would add complexity and style rules. Neither tool was in the original build or its local plugin cache. The current gates use the shipped Android Lint/Kotlin toolchain and a source check for whitespace and import boundaries. They do not evaluate full ktlint or Detekt rule sets. Inspect app/build/reports/dependency-policy/modules.txt when reviewing upgrades. Run python3 scripts/check-advisories.py to query OSV for the public Maven coordinates and versions in the resolved report. It saves advisory IDs under app/build/reports/dependency-policy and exits nonzero on matches or network failures.

Run scripts/build-release.sh for a local R8 build. It generates a short-lived validation key, signs copies of the APK and AAB, and verifies the package, version, certificate, checksums and release debuggability. apksigner checks APK signature schemes. bundletool validates bundle structure. jarsigner verifies every signed bundle entry against a temporary trust store. The local signing key is discarded on exit. Each invocation produces a different certificate. Install review builds only in an isolated test profile or AVD. Use the debug APK for repeated local upgrades with the same debug signer.

The output directory build/validation-release holds SHA256SUMS, the public certificate fingerprint, source revision and worktree status. An unborn or dirty working tree can produce local review artifacts. A promotion requires a clean commit. Preserve copies of the approved unsigned candidate APK and AAB for future protected signing. An upload certificate identifies uploads to Play. The distribution certificate identifies installed builds delivered by Play App Signing.

## Branches and trust

Use feature/* or fix/* for development and candidate for integration. Protect candidate and main with review requirements. Keep runner secrets in the protected folio-validation environment. The workflows still read FOLIO_LIBRARIES_READ_TOKEN from the time the libraries were private; the libraries are now public, so it no longer grants anything the clone needs. Removing it from the workflows is a separate, reviewed workflow change. Limit environment access to reviewed branches. Workflows accepting pull requests do not read the library token secret. Limit changes to workflows, Gradle files and validation scripts to trusted reviewers.

The candidate job runs the local checks and instrumentation on a dedicated emulator, validates review signatures and archives the unsigned artifacts with SHA-256, package metadata, tree and source SHA. The promotion job checks that the source PR belongs to the repository's candidate branch and verifies the proposed tree against the candidate archive. Promote the exact candidate tree through a reviewed PR. The release workflow requires the tagged SHA to match the merged PR commit and obtains the candidate SHA from that PR. A direct push to main cannot supply this provenance. Artifact retention is 30 days. If the archive expires, repeat candidate validation before promotion. After tag validation, release.yml stages the unsigned inputs. A separate signing job requires both CI_ENABLED=true and RELEASE_SIGNING_ENABLED=true. Before authorizing it, configure the folio-production environment with required reviewers, selected tag restrictions and restricted access to the upload credentials. Store FOLIO_UPLOAD_KEYSTORE_B64, FOLIO_STORE_PASSWORD, FOLIO_KEY_PASSWORD and FOLIO_KEY_ALIAS in that environment only. Set FOLIO_UPLOAD_CERT_SHA256 there from an independently verified public upload certificate. The signer consumes the staged bytes and verifies them after signing. Its output contains signed assets, release notes, the unsigned manifest, the signed manifest and checksums. GitHub Release and Play publication remain separate authorized operations. Keep RELEASE_SIGNING_ENABLED unset throughout this delivery.

## CI suspension

The checkout originally had no configured remote. The maintainer subsequently authorized creating the empty private Bruno0416/folio repository. The repository Actions permission was set to disabled, CI_ENABLED was verified as false, and the run count was zero. No code or workflow was pushed. Every runner job requires CI_ENABLED to be exactly true. Keep both suspension controls in place until reactivation is approved.

A repository administrator can repeat the suspension and verify both settings for Folio.

```sh
gh api repos/Bruno0416/folio/actions/permissions
gh api --method PUT repos/Bruno0416/folio/actions/permissions -F enabled=false
gh variable set CI_ENABLED --repo Bruno0416/folio --body false
gh api repos/Bruno0416/folio/actions/permissions --jq .enabled
gh variable get CI_ENABLED --repo Bruno0416/folio
```

To reactivate under future authorization, review the runner budget, environment protections, private dependency access and branch protections. Test local checks first. Enable Actions while the variable is false, then set CI_ENABLED=true for subsequent eligible events. No workflow has a manual dispatch trigger.

After separately authorizing production signing in a protected environment, verify final assets using scripts/verify-artifacts.sh with independently approved version, APK signer, AAB upload signer and both file digests. Keep private keys and passwords outside the workspace. Compare final bytes with the release manifest before attaching files to a release. Do not promote assets built from a changed tree.

For offline branch validation, scripts/verify-candidate.sh accepts the local candidate ref. Run it at the exact candidate commit in a clean checkout with ANDROID_SERIAL naming a dedicated emulator. On GitHub the same entry point requires the fetched origin/candidate commit. The advisory query requires network access.

Local candidate validation compares versionCode with the local main branch, allowing first-time validation while the private remote is empty. In Actions both candidate and main resolve to fetched origin refs. Local promotion verification likewise uses the local candidate branch. Never create a remote-tracking ref to simulate a published candidate.

## Preparing a GitHub Release

Once publishing is expressly authorized, use the protected signing job's downloaded signed-release archive and the already reviewed production tag. Review RELEASE_NOTES.txt, preserve both manifests, and run sha256sum -c SHA256SUMS inside the signed directory. Verify the certificate against the separately recorded upload fingerprint. The CLI commands below prepare the draft on the private Folio repository and attach the approved bytes. They require an existing tag and an explicit maintainer-supplied tag name.

```sh
: "${FOLIO_RELEASE_TAG:?Set the already reviewed production tag name}"
gh release create "$FOLIO_RELEASE_TAG" --repo Bruno0416/folio --verify-tag --draft \
  --title "Folio $FOLIO_RELEASE_TAG" --notes-file RELEASE_NOTES.txt \
  Folio.apk Folio.aab manifest.json unsigned-manifest.json SHA256SUMS
```

Publishing the draft is a separate maintainer action. This version was built locally and has no production tag or GitHub Release.
