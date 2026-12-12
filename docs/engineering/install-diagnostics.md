# RC2 Android installation diagnostics

## Physical-device status

The ADB inventory during the RC2.1 investigation contained emulators only. No authorized OnePlus transport was available. The phone model, Android version, page size, free space, user profiles, installed package certificates and Package Manager failure code remain unverified. RC2 and the archived RC1 release have different certificates. This explains why a direct update of an RC1 installation would fail, conditional on the phone actually having that installation. The physical-device failure remains **unconfirmed**.

## Exact delivered file

| Property | RC2 optimized review of the main package |
|---|---|
| Artifact | build/artifacts/v0.2.0-rc2/folio-0.2.0-rc2.apk |
| Source revision | ba4fcc81c3680783eec504c93af2b0e2d35380f8 |
| SHA-256 | 7a515f082e35a68fefe4a618102c9d85a6b9f809e80425f6702507d773daece1 |
| Size | 2,381,315 bytes |
| Package and version | dev.folio.notes, 0.2.0, version code 3 |
| Android | minSdk 26, targetSdk 36, compileSdk 37 |
| APK format | Single APK with manifest, DEX, resources and native libraries. No required split, split name or uses-split declaration. ZIP CRC checks passed. |
| Signature | apksigner verified v2 and v3, one signer. v1, v3.1, v3.2 and v4 absent. |
| Certificate SHA-256 | 35c16324ab56adbbccb108977c700b9cfa55142cd5fb5360ee066c32a312f026 |
| Native ABIs | arm64-v8a, armeabi-v7a, x86, x86_64 |
| Resources and launch | aapt2 parsed the resource table and identified the Folio label and launcher activity. apkanalyzer decoded the packaged manifest. Debuggable is false, allowBackup is false. |
| Native dependencies | libandroidx.graphics.path.so and libdatastore_shared_counter.so in each ABI. The ELF NEEDED entries reference libm, libdl and libc. |
| 16 KB compatibility | zipalign -c -P 16 4 passed. readelf found 0x4000 alignment on all LOAD segments in all eight native files. Physical 16 KB execution was not tested. |

The archived AAB passed bundletool structure validation. The APK above was independently installed and smoke-tested as a single file on API 26. The local receipts are in build/rc21/install/rc2 and build/artifacts/v0.2.0-rc2/reports/release-smoke. These checks validate the archived file. Compare its SHA-256 with the actual copy on the device if sideloading still fails. [Android 16 KB validation](https://developer.android.com/guide/practices/page-sizes)

## Side-by-side review package

The review build type inherits release optimization, code shrinking, resource shrinking and ProGuard rules. Its ID is dev.folio.notes.review and its launcher label is Folio Review. This creates a distinct Android application sandbox. Its provider authority and internal signature permission use the review ID. Both reminder receivers are explicit component targets. The original dev.folio.notes production/debug identifiers and the production signing setup are preserved. No user data is copied between the packages. [Android application IDs](https://developer.android.com/build/configure-app-module)

Run the following from the repository root with JDK 21 and ANDROID_HOME pointing at the Android SDK. This produces one signed, non-debuggable APK, verifies its certificate, package ID, checksum and 16 KB ZIP alignment, and prints its immutable output path.

```sh
scripts/package-side-by-side-review.sh --offline
```

Each build is stored under build/artifacts/review alongside a SHA256SUMS file and a build manifest with source revision and application build-input digest. AssembleReview alone produces the unsigned intermediate. The package script checks the known public review certificate before signing. An Android device can update a prior dev.folio.notes.review build directly when the signing identity matches and the version code is suitable. Existing dev.folio.notes builds remain accessible through their original launcher entry.

## Key continuity

The existing Folio-only local review identity is persistent. The default private copy is in .review-signing/identity under the local checkout and is excluded from Git. The directory has mode 0700 and its two files have mode 0600. A custodian may restore both the review.p12 file and its password file from an encrypted, access-controlled backup to a private directory outside the checkout, preserve these permissions, and pass that directory in FOLIO_REVIEW_IDENTITY_DIR. The signing script checks the recovered identity against the public SHA-256 above. Availability of an off-device backup was not verified.

RC1's different certificate was ad3d8da0e58811ec2b0df568349db0c14b2672338a88ad1d656cafa96ca97a82. Its temporary private key was removed by the former signing procedure. Its public fingerprint cannot restore signing capability. Preserve any RC1 installation and install Folio Review alongside it for testing.

## Read-only physical follow-up

With an explicitly authorized physical serial, read the device model, SDK, ABI list, page size and free space. Check dev.folio.notes and dev.folio.notes.review for each relevant Android user. Pull only a base APK identified by pm path and compare its apksigner certificate, package name and version with the intended file. Existing note databases are unnecessary for this inspection. If no compatible update is established, preserve the installation and collect the installer error. Record the exact Package Manager result before assigning a cause.
