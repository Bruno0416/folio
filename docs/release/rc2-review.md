# Folio 0.2.0 RC2 manual review

RC1 is the local candidate commit d8e22b2. Its additional evidence is at 1192786. RC2 starts from both commits on fix/0.2.0-rc2. The application ID is dev.folio.notes. RC2 increments versionCode from 2 to 3 and keeps versionName 0.2.0 and Room schema 2. The private library revisions remain 720d98d1bfe17ac754f929d78dec08dd10b77a95 (Fluent) and 218c36f54e834add4e05be9d6347e82a591023c5 (motion).

## Installing the review APK

Use an Android 8.0 or later device or an independent disposable AVD. Open the optimised APK using Android's package installer, or run adb -s SERIAL install followed by the APK path. For a later build signed with the same review key, adb install -r retains the existing installation and its data. Opening settings, switching the manual palette, or restarting Folio should preserve all notes.

The RC1 release build generated a temporary password and key under mktemp and removed them at script exit. The receipt retains the public fingerprint ad3d8da0e58811ec2b0df568349db0c14b2672338a88ad1d656cafa96ca97a82. The private key was unavailable during RC2 recovery. A higher versionCode cannot overcome a certificate mismatch. On a device already holding the RC1 release APK, keep that installation and its notes intact. Use a different device or a separate emulator for RC2. Android users and work profiles on the same device share the installed package's signing identity.

The dedicated RC2 review key and password live in the Git-ignored .review-signing/identity directory with owner-only permissions. Keep that directory across review builds and exclude it from shared artifacts. It is solely for local review. The debug APK retains the development machine's existing Android debug signer. An existing debug installation can upgrade if its application ID and certificate match.

## Build and verification

Run scripts/build-release.sh --persistent-review to produce the signed APK and AAB with the disposable-key CI path still available as the default. The script verifies signatures, metadata, hashes, source correspondence and tampering before switching the local validation receipt. For the named RC2 diagnostic and release files, use scripts/package-review.sh rc2 from the frozen revision. Each verified release receipt remains available under build/validation-releases. Never distribute the signer directory.

The preflight found 36 GiB of free disk space. It preserved the original APK, AAB, public certificate fingerprint, benchmarks and screenshots. Read-only GitHub API checks returned Actions disabled, CI_ENABLED=false and zero workflow runs.
