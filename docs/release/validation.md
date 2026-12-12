# Local validation and release promotion

Use Python 3.11 or later with PyYAML available to the python command, JDK 21, Gradle Wrapper 9.6.1 and Android SDK 37 with Build Tools 37.0.0. Set ANDROID_HOME to the SDK and place its platform-tools on PATH. Authenticate Git for read access to the two private libraries. Run scripts/setup-libraries.sh. Pin updates require a reviewed revision in that script and review of the included projects' Kotlin, AGP and Compose requirements.

Run scripts/check.sh to check the wrapper checksum, fixed library revisions, source formatting, domain imports, resolved dependency policy, JVM tests, Android Lint, and debug/release packaging. Pass --offline after populating the cache. Android Lint provides Kotlin and resource analysis. The formatting gate uses EditorConfig whitespace rules. Inspect app/build/reports/dependency-policy/modules.txt when reviewing upgrades. Run python3 scripts/check-advisories.py to query OSV for the public Maven coordinates and versions in the resolved report. It saves advisory IDs under app/build/reports/dependency-policy and exits nonzero on matches or network failures.

Run scripts/build-release.sh for a local R8 build. It generates a short-lived validation key, signs copies of the APK and AAB, and verifies the package, version, certificate, checksums and release debuggability. apksigner checks APK signature schemes. bundletool validates bundle structure. jarsigner verifies every signed bundle entry against a temporary trust store. The local signing key is discarded on exit. Each invocation produces a different certificate. Install review builds only in an isolated test profile or AVD. Use the debug APK for repeated local upgrades with the same debug signer.

The output directory build/validation-release holds SHA256SUMS, the public certificate fingerprint, source revision and worktree status. An unborn or dirty working tree can produce local review artifacts. A promotion requires a clean commit. Preserve copies of the approved unsigned candidate APK and AAB for future protected signing. An upload certificate identifies uploads to Play. The distribution certificate identifies installed builds delivered by Play App Signing.

## Branches and trust

Use feature/* or fix/* for development and candidate for integration. Protect candidate and main with review requirements. Keep runner secrets in the protected folio-validation environment. Configure FOLIO_LIBRARIES_READ_TOKEN with read-only access to both library repositories. Limit environment access to reviewed branches. Workflows accepting pull requests do not read the private library secret. Limit changes to workflows, Gradle files and validation scripts to trusted reviewers.

The candidate job runs the local checks and instrumentation on a dedicated emulator, validates review signatures and archives the unsigned artifacts with SHA-256, package metadata, tree and source SHA. The promotion job checks that the source PR belongs to the repository's candidate branch and verifies the proposed tree against the candidate archive. Promote the exact candidate tree through the reviewed PR or a fast-forward. The release workflow recovers the candidate SHA from the merged PR or validates the tag commit directly for a fast-forward. Artifact retention is 30 days. If the archive expires, repeat candidate validation before promotion. Production signing, GitHub Release publication and Play publication require separate authorization and infrastructure.

## CI suspension

The checkout originally had no configured remote. See docs/engineering/baseline.md for the GitHub lookup outcome. No workflow was uploaded or run remotely. Every runner job requires CI_ENABLED to be exactly true. Leave the repository Actions permission disabled and CI_ENABLED=false.

Once the canonical repository is confirmed, a repository administrator can run the following with OWNER/REPO replaced by the verified Folio identity.

```sh
gh api repos/OWNER/REPO/actions/permissions
gh api --method PUT repos/OWNER/REPO/actions/permissions -F enabled=false
gh variable set CI_ENABLED --repo OWNER/REPO --body false
gh api repos/OWNER/REPO/actions/permissions --jq .enabled
gh variable get CI_ENABLED --repo OWNER/REPO
```

To reactivate under future authorization, review the runner budget, environment protections, private dependency access and branch protections. Test local checks first. Enable Actions while the variable is false, then set CI_ENABLED=true for subsequent eligible events. No workflow has a manual dispatch trigger.

After separately authorizing production signing in a protected environment, verify final assets using scripts/verify-artifacts.sh with independently approved version, APK signer, AAB upload signer and both file digests. Keep private keys and passwords outside the workspace. Compare final bytes with the release manifest before attaching files to a release. Do not promote assets built from a changed tree.
