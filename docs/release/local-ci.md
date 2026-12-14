# Local CI

GitHub Actions stays disabled for quota reasons. Every job in .github/workflows is gated on `vars.CI_ENABLED == 'true'`, and that variable stays unset. scripts/ci-local.sh runs the same four workflows on this machine. It does not enable Actions, change CI_ENABLED, start remote workflows, push, tag or publish anything.

## How it works

The workflow YAML is the single source of truth. For each job, ci-local.sh reads `.github/workflows/<file>.yml` from the commit under test. It runs every `run:` block verbatim with `bash --noprofile --norc -eo pipefail`, the shell GitHub uses. It evaluates `${{ }}` expressions in `env:` and `with:` from an explicit local context. Any expression without a local value, any expression inside a `run:` block, and any step key it does not understand (`if`, `shell`, `working-directory`, an unknown action) stops the run. A workflow change that needs a new local equivalent therefore fails loudly and never runs silently.

The runner sets `GITHUB_ACTIONS=true`, `CI=true` and the usual `GITHUB_*` and `RUNNER_TEMP` variables, so the scripts take their CI code paths, for example `refs/remotes/origin/candidate` in verify-candidate.sh and verify-promotion.sh. It applies `GITHUB_ENV` and `GITHUB_PATH` between steps, enforces `timeout-minutes` and queues runs of the same `concurrency` group with flock.

GitHub-hosted services are replaced as follows:

- actions/checkout is a `git clone --shared` of the commit into a private workspace under build/ci-local/work. All branch refs are removed from the clone. Only the refs the workflow reads are recreated, and only inside the clone. The push URL points at an invalid location. The clone is verified clean.
- The companion libraries are cloned from the pinned revisions in this checkout's third_party and verified by setup-libraries.sh. When a revision is missing locally, setup-libraries.sh clones it from GitHub over anonymous HTTPS, as on a runner. Both libraries are public, so no credentials are needed.
- actions/upload-artifact copies into build/ci-local/runs/<run id>/artifacts/<name>. Like v4, it follows symlinks, skips hidden files, honours `if-no-files-found` and refuses to overwrite an existing artifact. Artifact files are read-only.
- `gh` is a shim. It serves `run list`, `run download` and `api repos/<repo>/commits/<sha>/pulls` from local run records and answers `auth setup-git` with a no-op. It refuses every other command with exit 97.
- `sdkmanager` is a shim. It checks that each requested package is installed and never installs anything.
- A `git` guard refuses `push`, `send-pack` and `request-pull`.
- Each run writes run.json (workflow, event, branch, SHA, tree, conclusion, steps, tools and every local deviation) and log.txt next to its artifacts. Only a run with conclusion `success` can be found by fetch-candidate.sh.

## Phases

Each phase runs on its own. JDK 21, Android SDK build-tools 37.0.0 and platform android-37.0, jq, openssl, zip, unzip and a Python with PyYAML (the same requirement as check.sh) are needed. Set ANDROID_HOME, or let it default to ~/Android/Sdk.

```sh
scripts/ci-local.sh quality [--commit REV]
ANDROID_SERIAL=emulator-5554 scripts/ci-local.sh candidate --avd folio-ci [--commit REV] [--main main]
scripts/ci-local.sh promotion --dry-run --candidate SHA [--main main]
scripts/ci-local.sh release --dry-run --candidate SHA [--tag v1.0.0] \
    --notes docs/release/RELEASE_NOTES-v1.0.0.md --image path/to/release-v1.0.0.png
ANDROID_SERIAL=emulator-5554 scripts/ci-local.sh all --dry-run --avd folio-ci \
    --notes docs/release/RELEASE_NOTES-v1.0.0.md --image path/to/release-v1.0.0.png
```

- quality and candidate validate a committed revision (default HEAD) in a clean workspace. Uncommitted changes are never included.
- `--main` defaults to the local main branch. It stands in for origin/main in the versionCode check, the promotion merge and the release ancestry check. If origin/main is newer, fetch it and pass `--main origin/main`.
- release defaults `--tag` to `v` plus the candidate's versionName and `--notes` to docs/release/RELEASE_NOTES-<tag>.md when that file exists. Without `--image`, the release assets step is recorded as skipped.
- candidate needs a named disposable AVD. The script refuses to start unless ANDROID_SERIAL is an `emulator-N` serial, the emulator reports the AVD name passed with `--avd` (or CI_LOCAL_AVD), `ro.kernel.qemu` is 1 and boot has completed. Instrumentation installs over the app on that device, so use an AVD without personal data. The script never creates, boots or wipes an AVD. Boot one yourself, for example `emulator -avd folio-ci -no-snapshot -no-window`.
- candidate records the commit and tree, checks the workspace is still clean after the job, and stores `candidate-<sha>` like the Actions artifact.
- promotion and release refuse to run without `--dry-run`. They print the publication commands that would follow, prefixed with `WOULD RUN:`, and run none of them.
- all runs quality, candidate, promotion and release for one commit and stops at the first failure.

Utilities used by the phases and the tests:

```sh
scripts/ci-local.sh lint-workflows        # pinned actionlint, check-workflows.py, bash -n, shellcheck if installed
scripts/ci-local.sh fetch-candidate SHA --dest DIR
scripts/ci-local.sh sign --inputs DIR --out DIR [--cert-out FILE]
scripts/ci-local.sh release-assets --signed DIR --cert SHA256 --tag v1.0.0 --notes FILE --image FILE --out DIR
scripts/ci-local.sh verify-release-assets DIR --cert SHA256 --tag v1.0.0
```

lint-workflows uses actionlint from PATH. Otherwise it downloads actionlint 1.7.12 into build/tools/actionlint-1.7.12 and checks the archive against the pinned SHA-256 `8aca8db96f1b94770f1b0d72b6dddcb1ebb8123cb3712530b08cc387b349a3d8`. quality puts the same binary on PATH, so check.sh also runs actionlint.

## Signing in the dry run

release.yml/sign needs the production upload key from the folio-production environment. Locally the job runs with a disposable key instead. ci-local.sh generates a fresh RSA 3072 PKCS12 key (`CN=Folio DISPOSABLE local CI key - not for distribution`, valid for two days) in a mode 700 temporary directory and passes it through the same `secrets.*` and `vars.FOLIO_UPLOAD_CERT_SHA256` names. It deletes the key on exit. The `Sign approved bytes` step then runs unchanged: apksigner, jarsigner, verify-artifacts.sh and the jq manifest rewrite. The local dry run never uses the production upload key or the persistent review key in .review-signing.

## Release assets

The release phase, given `--notes` and `--image`, turns the signed output into the user-facing layout under build/ci-local/runs/<id>/release-assets:

```text
dist/                      user-facing, attach to the GitHub release
  Folio.apk                stable name, so releases/latest/download/Folio.apk always works
  RELEASE_NOTES.md         copied from --notes
  release-v1.0.0.png       copied from --image, checked to be a PNG
  folio-release.pem        public certificate of the signing key
  Folio-1.0.0-source.tar.gz  complete corresponding source, both libraries at their pinned revisions
  manifest.json
  SHA256SUMS               every other file in dist/
play/                      not user-facing, Play upload only
  folio-1.0.0.aab
  SHA256SUMS
```

The tag must match `^v[0-9]+\.[0-9]+\.[0-9]+$` and equal `v` plus the versionName in the signed manifest. The step first checks the signed SHA256SUMS, then runs verify-artifacts.sh with the expected certificate. manifest.json records the tag, version, source commit and tree, signing label, certificate, and the size and SHA-256 of the APK, notes, image and AAB. It never lists itself or SHA256SUMS. dist/SHA256SUMS covers every file in dist, including manifest.json. This one-way chain avoids circular hashes. Verification copies each directory into a fresh temporary directory and runs `sha256sum --strict -c`. It requires SHA256SUMS to list exactly the files present, cross-checks manifest.json against the files, and runs verify-apk.sh and verify-aab.sh. A dry run labels the signing `disposable-local-ci (not for distribution)` and sets `"distributable": false`. Never publish those files.

## Tests

- scripts/test-promotion-negatives.sh builds synthetic APK and AAB files with aapt2 and bundletool in a throwaway repository. It proves that verify-promotion.sh, fetch-candidate.sh (through the gh shim), the release.yml sign job, verify-artifacts.sh and the release-asset checks reject each failure below. Every rejection has an accepted baseline that differs by one mutation. Covered cases: modified APK or AAB (also with regenerated SHA256SUMS), altered manifest (debuggable, signing, tree, applicationId, size, build type), wrong hash, wrong commit or tree, wrong version (coherent 1.0.1 archive, APK and AAB mismatch, package.txt), debuggable bundle, each missing file, unexpected certificate, re-signed APK, tampered signing inputs, tags that do not match, non-PNG image, extra or missing distribution files. Unauthorized builds covered: a commit outside the candidate branch, an unmerged target tree, and candidate runs from a feature branch, a failed run, another workflow, another repository or a pull_request event. It also runs test-apk-verification.sh and test-aab-verification.sh on the signed output. `--real-candidate build/candidate` adds checks on a real archive against this checkout's candidate branch, using copies only.
- scripts/test-ci-local.sh runs `ci-local.sh all --dry-run` end to end in a throwaway repository. It uses a stub gradlew that emits synthetic outputs, stub companion libraries and a fake adb that reports a booted disposable AVD. Every workflow step, script, signing command and asset check runs for real. The test then checks that no refs or working-tree files changed and that the workspaces were removed.

Both tests run in about a minute without Gradle, an emulator or network access, given build/tools/bundletool-all-1.18.3.jar.

## Equivalence matrix

| Workflow | Job | Local equivalent | Differences and what needs real GitHub |
| --- | --- | --- | --- |
| quality.yml | validate | `ci-local.sh quality`: clean clone of `--commit`, the job's run steps verbatim (JDK 21 selection through GITHUB_ENV/GITHUB_PATH, setup-libraries.sh, sdkmanager check, check.sh, check-advisories.py) | Not triggered by a push to feature/** or fix/**. A commit on another branch is recorded as feature/ci-local. Libraries come from this checkout's pinned clones of the public repositories instead of a network clone. Environment folio-validation protection is not applied. The host is your machine, not ubuntu-24.04. Gradle caches and the SDK are local and not reinstalled. actionlint runs inside check.sh, which a runner without actionlint skips. check-advisories.py still needs network access to OSV. |
| candidate.yml | validate | `ci-local.sh candidate --avd NAME` with ANDROID_SERIAL: clean clone, candidate and origin/candidate refs set to the commit inside the clone, origin/main set to `--main`, verify-candidate.sh verbatim, artifact `candidate-<sha>` in the local run store | The emulator step (sdkmanager install, avdmanager create folio-ci on android-35 google_apis x86_64, `sudo chmod /dev/kvm`, headless boot) is replaced by a check that ANDROID_SERIAL runs the named disposable AVD. The system image is whatever that AVD uses. No push to candidate takes place. Artifacts have no 30-day retention and stay until you delete build/ci-local. |
| promotion.yml | validate | `ci-local.sh promotion --dry-run --candidate SHA`: simulated pull_request merge commit of the candidate into `--main` inside the clone, the job's run step verbatim (source branch and repository checks, fetch-candidate.sh through the gh shim, verify-promotion.sh) | No PR exists. The merge ref is a local `git merge --no-ff`, the head repository is assumed to be this repository, and branch protection and required reviews are not evaluated. The candidate archive comes from the local run store, not from Actions. Nothing is merged. |
| release.yml | validate | `ci-local.sh release --dry-run --candidate SHA`: the tag commit is a simulated merge on main (or `--tag-commit` on `--main`). The job's run step runs verbatim. `gh api .../commits/<sha>/pulls` returns a merged-PR record built from the explicit `--candidate`. fetch-candidate.sh, verify-promotion.sh, the tag regex, versionName check and RELEASE_NOTES.txt run as on GitHub. Artifact `release-inputs-<sha>` | No tag is created or pushed. The PR lookup does not prove a real merged PR on GitHub. The provenance link from tag to PR is supplied by you. |
| release.yml | sign | Same run, after validate. The job's run steps run verbatim (`gh run download` of release-inputs through the shim, `sha256sum -c`, apksigner, jarsigner, verify-artifacts.sh, manifest rewrite) with a disposable key. Artifact `signed-release-<sha>` | RELEASE_SIGNING_ENABLED is not read. folio-production reviewers, tag restrictions and secrets are not involved. The certificate is the disposable one, so the output can never be distributed. Production signing needs separate authorization on GitHub. |
| (none) | release assets | `ci-local.sh release-assets` / the release phase with `--notes` and `--image`: dist/ and play/ layout, manifest.json, SHA256SUMS, clean-directory verification, tag check against versionName | No workflow produces this layout yet. Publishing (`gh release create`, Play upload) is only printed as `WOULD RUN:`. With real production-signed output, run `release-assets` with the independently verified FOLIO_UPLOAD_CERT_SHA256. |
| all | gates | check-workflows.py (in check.sh and lint-workflows) still enforces the CI_ENABLED and RELEASE_SIGNING_ENABLED gates and pinned actions | The local runner bypasses the gates by design and records that as a deviation in run.json. Workflow-level `permissions` cannot be emulated, because local scripts run with your user's rights. |

Only GitHub can show that the workflows still parse and schedule on the hosted runner, that the hosted image's tools (sdkmanager, JAVA_HOME_21_X64, KVM) behave as assumed, and that secrets, environments, branch protection, artifact retention and PR provenance are configured as documented in validation.md.
