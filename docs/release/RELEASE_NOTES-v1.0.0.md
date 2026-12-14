<!--
Banner: assets/banners/releases/release-v1.0.0.png.
The relative path below renders inside the repository. When pasting these notes into a
GitHub Release, replace it with the raw URL of the published tag, for example
https://raw.githubusercontent.com/Bruno0416/folio/v1.0.0/assets/banners/releases/release-v1.0.0.png
-->
![Folio 1.0.0](../../assets/banners/releases/release-v1.0.0.png)

# Folio 1.0.0

This is the first public release of Folio, a Markdown notebook for Android that keeps your notes on your device. Folio works offline, needs no account and does not connect to the internet.

## What Folio does

- **Write in Markdown.** The first line becomes the title, and the title and body are edited together. Notes save as you type. The formatting bar adds headings, lists, checklists, quotes, bold, italic, strikethrough and inline code, and undo reverses each formatting command in one step.
- **Checklists.** Turn selected lines into a checklist, tick items in place and keep going with Enter. An empty item ends the list.
- **Organize.** Folders, favorites, pinned notes, an archive and a trash you can restore from. Search finds partial words in titles, text and folder names, with or without accents. View the library as a grid or a list.
- **Reminders.** Set a reminder on a note, with an optional early notification before it.
- **Private notes.** The Locked notebook keeps notes behind a PIN of four to six digits, with optional fingerprint or face unlock. Private notes are encrypted with AES-256-GCM and have their own search and trash.
- **Make it yours.** Light, dark or system theme, Folio Coral or Material You colors (Android 12 and later), true black AMOLED mode, layout, density, editor text size and font.
- **Accessibility.** Reduce motion, haptic feedback on or off, screen reader labels, large text and right-to-left layouts.
- **20 languages:** Arabic, Bengali, Chinese (Simplified), Chinese (Traditional), Dutch, English, French, German, Hindi, Indonesian, Italian, Japanese, Korean, Polish, Portuguese (Brazil), Russian, Spanish, Thai, Turkish and Vietnamese.

## Privacy

- No internet permission, no account, no analytics, no advertising and no crash reporting.
- Notes are stored in Folio's private storage on your device. Ordinary notes rely on Android's app sandbox and your device's encryption; Folio itself encrypts only private notes.
- Android backup and device-to-device transfer are turned off for Folio's data.

Read the [privacy policy](https://github.com/Bruno0416/folio/blob/main/PRIVACY.md) and the [security policy](https://github.com/Bruno0416/folio/blob/main/SECURITY.md).

## Compatibility

- Android 8.0 (API 26) or later. Built for Android 16 (API 36).
- Material You colors need Android 12 or later.
- Biometric unlock needs a strong fingerprint or face sensor recognized by Android.

## Files

| File | Description |
| --- | --- |
| `Folio.apk` | The app. Package `dev.folio.notes`, version 1.0.0 (12). |
| `SHA256SUMS` | SHA-256 checksums of every other release file. |
| `manifest.json` | Package, version, source commit, file checksums and the SHA-256 fingerprint of the signing certificate. |
| `folio-release.pem` | The public certificate that signs official Folio builds. |
| `Folio-1.0.0-source.tar.gz` | The complete corresponding source, including fluent-icons-compose and expressive-motion-compose at their pinned revisions. |
| `RELEASE_NOTES.md` | These release notes. |
| `release-v1.0.0.png` | The release banner. |

GitHub's automatic "Source code" archives contain only the Folio repository, not the two companion libraries. Use `Folio-1.0.0-source.tar.gz`, or clone the repository and run `scripts/setup-libraries.sh`.

## Installation

1. Download [`Folio.apk`](https://github.com/Bruno0416/folio/releases/latest/download/Folio.apk) on your phone.
2. Open it. If Android asks, allow your browser or file manager to install unknown apps.
3. Tap **Install**.

To update later, install the newer APK over this one. Your notes and settings are kept.

**Do not uninstall Folio to solve an installation problem.** Uninstalling deletes every note, including private notes, and Folio has no backup to restore them from.

If you used an internal review build (`dev.folio.notes.review`), it stays a separate app. It cannot be updated to this release, and its notes do not move over. Keep it until you have copied what you need.

## Verify the download

Put `Folio.apk` and `SHA256SUMS` in the same folder, then run:

```sh
# Linux
sha256sum --ignore-missing -c SHA256SUMS

# macOS
shasum -a 256 --ignore-missing -c SHA256SUMS
```

On Windows (PowerShell), compare the two values by eye:

```powershell
(Get-FileHash .\Folio.apk -Algorithm SHA256).Hash.ToLower()
Select-String -Path .\SHA256SUMS -Pattern 'Folio.apk'
```

If the checksum does not match, delete the file and download it again.

Official builds are signed with the certificate whose SHA-256 fingerprint is:

```text
A1:B2:A7:07:3F:67:D8:50:BB:42:91:9E:05:B4:25:1B:84:82:8D:25:A7:D7:80:E6:B3:76:01:8F:FA:32:12:C6
```

With the Android SDK build tools installed, run `apksigner verify --print-certs Folio.apk`. The `Signer #1 certificate SHA-256 digest` line must read `a1b2a7073f67d850bb42919e05b4251b84828d25a7d780e6b376018ffa3212c6`, the same value without colons. It also equals `certificateSha256` in `manifest.json` and the fingerprint of `folio-release.pem` (`openssl x509 -in folio-release.pem -noout -fingerprint -sha256`).

## License and source

- Folio is free software under the GNU General Public License, version 3 only (`GPL-3.0-only`). Copyright (C) 2026 Bruno0416. The license text is in the [LICENSE](https://github.com/Bruno0416/folio/blob/v1.0.0/LICENSE) file and in the app under About Folio › License.
- Source code: [github.com/Bruno0416/folio](https://github.com/Bruno0416/folio) at tag `v1.0.0`, or `Folio-1.0.0-source.tar.gz` above.
- Companion libraries, Apache License 2.0: [fluent-icons-compose](https://github.com/Bruno0416/fluent-icons-compose) (Fluent icon path data: MIT, Copyright (c) Microsoft Corporation) and [expressive-motion-compose](https://github.com/Bruno0416/expressive-motion-compose).
- The name and logo identify official builds; see [TRADEMARKS.md](https://github.com/Bruno0416/folio/blob/v1.0.0/TRADEMARKS.md).

## Known limitations

- **No sync, export or backup.** Notes stay on the device where you wrote them. A new phone or a reinstall starts empty. Copy anything important somewhere you control.
- **Forgotten PIN.** There is no recovery service. If you forget your PIN and biometric unlock is not set up or no longer works, private notes cannot be recovered.
- **Biometric changes.** Enrolling a new fingerprint or face turns off biometric unlock for Folio. Unlock with your PIN and enable it again.
- **Reminders need notifications.** On Android 13 and later, reminders are only shown if you allow notifications. Android may deliver reminders a little late to save battery.
- **Ordinary notes are not encrypted by Folio.** Keep sensitive text in the Locked notebook.
- **Notification history.** Android may keep a copy of reminder notifications in its own history.
- **Distribution.** Folio 1.0.0 is available as an APK from GitHub only, not from Google Play or F-Droid.
