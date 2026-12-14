# Release process

This document describes how a Folio release moves from a development branch to signed, published files. It is a procedure, not a record: evidence for a particular release belongs in that release's review notes. The technical details of each verification script are in [validation](validation.md) and [local CI](local-ci.md).

GitHub Actions is disabled for this repository. Every step below runs locally on the maintainer's machine unless Actions is reactivated under a separate decision.

## 1. Development

- Work on `feature/<topic>` or `fix/<topic>`.
- Run `scripts/check.sh` and, where relevant, instrumentation tests on a disposable emulator.
- Merge into `candidate` through a reviewed change. `candidate` is the only integration branch.

## 2. Candidate verification

At the exact `candidate` commit, in a clean checkout, with `ANDROID_SERIAL` naming a dedicated emulator:

```sh
scripts/verify-candidate.sh
```

The script refuses to run unless `HEAD` equals `candidate`, the tree is clean and `versionCode` is greater than the one on `main`. It then runs the full local check, the dependency advisory query, the instrumentation tests on the emulator and a local R8 release build signed with a throwaway validation key. It writes the unsigned candidate APK and AAB to `build/candidate` together with `SHA256SUMS`, the source commit, the Git tree hash, the package line reported by `aapt2` and a `manifest.json` that binds all of them.

`scripts/ci-local.sh` wraps the routine local checks; see [local CI](local-ci.md).

Keep the candidate archive. It is the provenance for everything that follows.

## 3. Review builds

For manual testing on a device, the maintainer builds a review APK with the `review` build type (`dev.folio.notes.review`), signed with the local review key. Review builds:

- install beside a production build without replacing it;
- can update earlier review builds signed with the same review key;
- never become a public release and never share data with the production app.

## 4. Promotion to main

Promote the exact verified tree:

```sh
scripts/verify-promotion.sh build/candidate <target-commit> <reviewed-candidate-sha>
```

The script checks that the candidate commit is the reviewed one and is reachable from `candidate`, that the promotion target has the same Git tree, that the archived files still match `SHA256SUMS` and `manifest.json`, and that package name, version and bundle metadata agree with the source. A tree that differs from the verified candidate cannot be promoted; repeat candidate verification instead.

## 5. Signing

Two signing identities exist, with separate trust boundaries:

| Identity | Package | Used for | Status |
| --- | --- | --- | --- |
| Local review key | `dev.folio.notes.review` | Review and validation builds on the maintainer's devices and emulators | In use. Kept in an ignored directory of the local checkout. |
| Production key | `dev.folio.notes` | Public releases | In use since 1.0.0. RSA 4096, PKCS12, alias `folio-release`, kept outside the repository on the maintainer's machine with offline backups under the maintainer's control. Certificate SHA-256 `a1b2a7073f67d850bb42919e05b4251b84828d25a7d780e6b376018ffa3212c6`; the public certificate is attached to every release as `folio-release.pem`. |

Rules:

- No key, keystore, password or certificate private material is ever committed or written into the workspace.
- Production signing consumes the unsigned bytes from the verified candidate archive. It never rebuilds.
- Sign locally with `scripts/sign-release.sh --candidate <archive> --apk-sha256 <approved unsigned digest> --out <dir>`. It verifies the archive, the approved digest, alignment and the keystore certificate against the public certificate, reads the password from the terminal without echo, signs the APK (v2 and v3 for minSdk 26) and the AAB, and runs `scripts/verify-artifacts.sh`. Then build the public files with `scripts/ci-local.sh release-assets --signed <dir> --cert <fingerprint> --tag vX.Y.Z --notes <notes> --image <png> --pem <certificate> --source <archive> --out <dir>`, where the source archive comes from `scripts/source-archive.sh <commit> <file>` (Folio plus both libraries at their pinned revisions, reproducible byte for byte).
- After signing, verify the signed APK with `scripts/verify-artifacts.sh`, supplying the approved version, certificate fingerprint and file digests independently of the downloaded or signed files.
- The production certificate must stay the same for every future release. Losing it means users can no longer update in place.

## 6. Release files

A release publishes exactly these files:

| File | Contents |
| --- | --- |
| `Folio.apk` | The production-signed APK, under a stable name so `releases/latest/download/Folio.apk` always points at the latest release |
| `SHA256SUMS` | SHA-256 checksums of every other release file |
| `manifest.json` | Package, version, source commit, file checksums and signing certificate fingerprint |
| `folio-release.pem` | The public certificate of the production signing key |
| `Folio-<version>-source.tar.gz` | The complete corresponding source required by the GPL, including both companion libraries at their pinned revisions. GitHub's automatic "Source code" archives do not contain the libraries. |
| `RELEASE_NOTES.md` | The release notes |
| `release-v<version>.png` | The release banner |

Release notes live in `docs/release/RELEASE_NOTES-v<version>.md`. The release banner lives in `assets/banners/releases/`.

## 7. Publication checklist

This checklist has **not** been executed for 1.0.0. Each item needs the maintainer's explicit authorization.

- [x] Project license chosen (GPL-3.0-only); `LICENSE` added and the README License section updated.
- [ ] Companion libraries public (done, Apache-2.0), pins in `scripts/setup-libraries.sh` updated, and a fresh clone builds without credentials.
- [ ] GitHub private vulnerability reporting enabled.
- [ ] Candidate verified at the final commit; archive kept.
- [ ] Tree promoted to `main` with `scripts/verify-promotion.sh`.
- [ ] Production key created and stored outside the repository, with its certificate fingerprint recorded separately.
- [ ] Candidate APK signed with the production key and verified with `scripts/verify-artifacts.sh`.
- [ ] `SHA256SUMS` and `manifest.json` produced from the signed bytes and checked with `sha256sum --check`.
- [ ] Signed APK installed on a clean emulator: first launch, a note, a reminder and a private note work.
- [ ] Release tag created on the promoted `main` commit.
- [ ] Repository visibility changed to public.
- [ ] GitHub Release created from the tag with the release notes and the files listed above, first as a draft, then reviewed and published.
- [ ] README download links (`releases/latest/download/Folio.apk`, `releases/tag/v<version>`) checked anonymously after publication.

## Provenance

For every published release, record next to its review notes: the source commit and tree, the candidate archive checksums, the commands run with their results and any skipped checks, the certificate fingerprint used and the final file checksums. Preserve approved artifact hashes; never replace a published file with different bytes under the same name.
