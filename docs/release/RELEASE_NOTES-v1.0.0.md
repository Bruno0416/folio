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
| `folio-1.0.0.apk` | The app. Package `dev.folio.notes`, version 1.0.0 (12). |
| `SHA256SUMS` | SHA-256 checksums of the release files. |
| `manifest.json` | Package, version, source commit, file checksums and the SHA-256 fingerprint of the signing certificate. |

## Installation

1. Download `folio-1.0.0.apk` on your phone.
2. Open it. If Android asks, allow your browser or file manager to install unknown apps.
3. Tap **Install**.

To update later, install the newer APK over this one. Your notes and settings are kept.

**Do not uninstall Folio to solve an installation problem.** Uninstalling deletes every note, including private notes, and Folio has no backup to restore them from.

If you used an internal review build (`dev.folio.notes.review`), it stays a separate app. It cannot be updated to this release, and its notes do not move over. Keep it until you have copied what you need.

## Verify the download

Put `folio-1.0.0.apk` and `SHA256SUMS` in the same folder, then run:

```sh
# Linux
sha256sum --check --ignore-missing SHA256SUMS

# macOS
shasum -a 256 --check --ignore-missing SHA256SUMS
```

On Windows (PowerShell), compare the two values by eye:

```powershell
(Get-FileHash .\folio-1.0.0.apk -Algorithm SHA256).Hash.ToLower()
Select-String -Path .\SHA256SUMS -Pattern 'folio-1.0.0.apk'
```

If the checksum does not match, delete the file and download it again.

With the Android SDK build tools installed, `apksigner verify --print-certs folio-1.0.0.apk` shows the certificate's SHA-256 digest, which should equal `certificateSha256` in `manifest.json`.

## Known limitations

- **No sync, export or backup.** Notes stay on the device where you wrote them. A new phone or a reinstall starts empty. Copy anything important somewhere you control.
- **Forgotten PIN.** There is no recovery service. If you forget your PIN and biometric unlock is not set up or no longer works, private notes cannot be recovered.
- **Biometric changes.** Enrolling a new fingerprint or face turns off biometric unlock for Folio. Unlock with your PIN and enable it again.
- **Reminders need notifications.** On Android 13 and later, reminders are only shown if you allow notifications. Android may deliver reminders a little late to save battery.
- **Ordinary notes are not encrypted by Folio.** Keep sensitive text in the Locked notebook.
- **Notification history.** Android may keep a copy of reminder notifications in its own history.
- **Distribution.** Folio 1.0.0 is available as an APK from GitHub only, not from Google Play or F-Droid.
