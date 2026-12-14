<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/banners/repository/folio-banner-dark.webp">
    <source media="(prefers-color-scheme: light)" srcset="assets/banners/repository/folio-banner-light.webp">
    <img src="assets/banners/repository/folio-banner-light.png" alt="Folio, a Markdown notebook for Android" width="100%">
  </picture>
</p>

# Folio

Folio is a Markdown notebook for Android that keeps your notes on your device. Write, make checklists, organize notes into folders and set reminders, all offline, without an account.

<p>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0 or later">
  <img src="https://img.shields.io/badge/version-1.0.0-FF817B" alt="Version 1.0.0">
</p>

## Download

<!-- release-links: activate at publication -->
Folio 1.0.0 is distributed as an APK through GitHub Releases. When the release is published, it will be listed at [github.com/Bruno0416/folio/releases/latest](https://github.com/Bruno0416/folio/releases/latest) with these files:

| File | Contents |
| --- | --- |
| `folio-1.0.0.apk` | The app, ready to install on Android 8.0 or later |
| `SHA256SUMS` | SHA-256 checksums for verifying the download |
| `manifest.json` | Package, version, source commit, checksums and signing certificate fingerprint |

Folio is not currently distributed through Google Play or F-Droid. See [Installation](#installation) for step-by-step instructions.

## Screenshots

<table>
  <tr>
    <td align="center" width="25%"><a href="assets/screenshots/en/01-home.png"><img src="assets/screenshots/en/01-home.webp" alt="The library with pinned notes, favorites and checklists" width="100%"></a><br><sub>Library</sub></td>
    <td align="center" width="25%"><a href="assets/screenshots/en/02-writing.png"><img src="assets/screenshots/en/02-writing.webp" alt="Writing a note with the Markdown formatting bar" width="100%"></a><br><sub>Writing</sub></td>
    <td align="center" width="25%"><a href="assets/screenshots/en/03-checklists.png"><img src="assets/screenshots/en/03-checklists.webp" alt="A checklist with completed and open tasks" width="100%"></a><br><sub>Checklists</sub></td>
    <td align="center" width="25%"><a href="assets/screenshots/en/04-organize.png"><img src="assets/screenshots/en/04-organize.webp" alt="Folders, favorites, archive and trash in the navigation drawer" width="100%"></a><br><sub>Organize</sub></td>
  </tr>
  <tr>
    <td align="center" width="25%"><a href="assets/screenshots/en/05-reminders.png"><img src="assets/screenshots/en/05-reminders.webp" alt="Setting a reminder with an early notification" width="100%"></a><br><sub>Reminders</sub></td>
    <td align="center" width="25%"><a href="assets/screenshots/en/06-private.png"><img src="assets/screenshots/en/06-private.webp" alt="The PIN screen of the Locked notebook" width="100%"></a><br><sub>Private notes</sub></td>
    <td align="center" width="25%"><a href="assets/screenshots/en/07-personalize.png"><img src="assets/screenshots/en/07-personalize.webp" alt="Appearance and accessibility settings" width="100%"></a><br><sub>Personalize</sub></td>
    <td align="center" width="25%"><a href="assets/screenshots/en/08-day-and-night.png"><img src="assets/screenshots/en/08-day-and-night.webp" alt="Folio in light and dark themes" width="100%"></a><br><sub>Day and night</sub></td>
  </tr>
</table>

Select a screenshot to open it at full resolution. All screenshots show synthetic notes.

## Features

**Writing**

- Notes are plain Markdown. The first line becomes the title, and you edit the title and body together in one field. Notes save as you type.
- The formatting bar adds headings, bulleted and numbered lists, checklists, quotes, bold, italic, strikethrough and inline code. Undo and redo treat each formatting command as one step.
- Lists, checklists and quotes continue when you press Enter. An empty item ends the list.

**Checklists**

- Select a few lines and turn them into a checklist in one tap. Tick items directly in the note.
- A new item after a completed task starts unchecked. Cards in the library show how many tasks are done.

**Organization**

- Folders, favorites and pinned notes keep what you need close.
- Archive notes you want to keep out of the main list. Deleted notes go to the trash, where you can restore them or delete them permanently.
- Search matches partial words in titles, note text and folder names, and ignores accents.
- Switch the library between a grid and a list.

**Reminders**

- Set a reminder on any note, with an optional early notification minutes, hours or a day before, or at a custom interval.
- Reminders are scheduled on the device and restored after a restart or a time change. Android may deliver them a little late to save battery.

**Private notes**

- The Locked notebook keeps private notes behind a PIN of four to six digits, with optional strong biometric unlock (fingerprint or face, where Android supports it).
- Private notes are encrypted with AES-256-GCM. They have their own search and trash, and their screens are protected from screenshots and screen recording.

**Appearance and accessibility**

- Light, dark or system theme in Folio's coral palette, or Material You colors on Android 12 and later.
- An AMOLED option uses true black backgrounds in dark mode.
- Choose the layout, density, editor text size and font. Folio also follows Android's font size.
- Reduce motion and turn haptic feedback on or off in Settings › Accessibility. Folio also respects Android's own touch-feedback setting.
- Controls have screen reader labels, and layouts adapt to large text and right-to-left languages.

**Languages**

- 20 languages, chosen in Settings › Language or following your device. See [Languages](#languages).

## Privacy

Folio works offline and has no account. The app does not request internet access, contains no analytics, advertising or crash reporting, and the developer receives none of your notes or settings.

- Your notes stay in Folio's private storage on your device. Ordinary notes are protected by Android's app sandbox and your device's own encryption. Folio encrypts only the notes in the Locked notebook.
- Folio has no cloud sync, no export and no backup of its own. Android backup and device-to-device transfer are turned off for Folio's data, so a new phone or a reinstall starts empty.
- There is no recovery service. If you forget your PIN and biometric unlock is not available, private notes cannot be recovered.

Read the full [privacy policy](PRIVACY.md) and the [security policy](SECURITY.md). The privacy policy is also available inside the app under About Folio.

## Installation

### Requirements

- Android 8.0 (API 26) or later.
- Permission to install apps from the browser or file manager you use to open the APK.

### Install from GitHub

1. Open the latest release page on GitHub from your phone and download `folio-1.0.0.apk`.
2. Optionally, download `SHA256SUMS` and verify the file (see below).
3. Open the downloaded APK. If Android asks, allow your browser or file manager to install unknown apps, then return and tap **Install**.
4. You can turn the "install unknown apps" permission off again afterwards.

On Android 13 or later, a new installation asks once for permission to show notifications. If you decline, you can keep writing and saving reminders; Folio asks again through Android when you set a reminder, or points you to the notification settings once Android will no longer ask.

### Update

Download the newer APK from the release page and install it over the existing app. Your notes, folders, reminders, private notes and settings are kept. An update must be signed with the same key as the installed app; Android refuses an update signed differently, and Folio's data is untouched when that happens.

> [!WARNING]
> Uninstalling Folio deletes all of its notes, including private notes. Folio has no backup or export, so there is no way to bring them back. Do not uninstall to fix an installation problem.

### Verify the download

`SHA256SUMS` lists the expected SHA-256 checksum of `folio-1.0.0.apk`. Put both files in the same folder and run one of the following.

Linux:

```sh
sha256sum --check --ignore-missing SHA256SUMS
```

macOS:

```sh
shasum -a 256 --check --ignore-missing SHA256SUMS
```

Windows (PowerShell):

```powershell
(Get-FileHash .\folio-1.0.0.apk -Algorithm SHA256).Hash.ToLower()
Select-String -Path .\SHA256SUMS -Pattern 'folio-1.0.0.apk'
```

On Linux and macOS the command prints `folio-1.0.0.apk: OK`. On Windows, compare the two values by eye; they must match exactly. If they differ, delete the file and download it again.

### Production and internal review builds

Folio's public releases use the package name `dev.folio.notes`. During development, internal review builds were installed as `dev.folio.notes.review`. The two are separate apps on the device:

- They can be installed side by side and appear as two Folio icons.
- Neither can update the other, and they do not share data. Notes written in a review build do not move to the public release.

If you tested a review build, keep it installed until you have copied anything you need into the public app by hand. Uninstalling the review build deletes the notes it holds.

## Compatibility

| Feature | Requirement |
| --- | --- |
| Minimum Android version | 8.0 (API 26) |
| Target Android version | 16 (API 36) |
| Material You colors | Android 12 and later |
| Notification permission prompt | Android 13 and later |
| Biometric unlock | Devices with a strong (Class 3) fingerprint or face sensor |

## Languages

Folio is available in 20 languages: Arabic, Bengali, Chinese (Simplified), Chinese (Traditional), Dutch, English, French, German, Hindi, Indonesian, Italian, Japanese, Korean, Polish, Portuguese (Brazil), Russian, Spanish, Thai, Turkish and Vietnamese.

Folio follows your device language, or you can choose one in Settings › Language. Arabic uses a right-to-left layout.

## Development

Folio is written in Kotlin with Jetpack Compose and Room. Building it needs JDK 21, Android SDK 37 and two companion Compose libraries that are fetched by `scripts/setup-libraries.sh`. Those libraries are not yet publicly reachable, so building from a fresh clone currently requires read access to them.

```sh
./scripts/setup-libraries.sh
./gradlew :app:assembleDebug
```

Start with the [development setup](docs/development/setup.md). Further guides:

- [Architecture](docs/architecture/overview.md)
- [Design system](docs/design/design-system.md), [motion](docs/design/motion.md), [haptics](docs/design/haptics.md), [localization](docs/design/localization.md) and [accessibility](docs/design/accessibility.md)
- [Brand guidelines](docs/design/brand-guidelines.md)
- [Private notes threat model](docs/security/private-notes.md)
- [Release process](docs/release/release-process.md)

## Contributing

Bug reports, translation fixes and focused pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) first. Please use synthetic notes in reports and screenshots, never your own.

## Security

Report vulnerabilities privately as described in [SECURITY.md](SECURITY.md). Do not open a public issue for a security problem.

## License

The license for Folio's source code has not been chosen yet and will be announced before or with the public release. Until a license file is added to this repository, no license is granted. Third-party components keep their own licenses, listed in the app under About Folio › Open-source licenses.

## Credits

- Design and development by [Bruno0416](https://github.com/Bruno0416).
- Icons from [Fluent UI System Icons](https://github.com/microsoft/fluentui-system-icons) by Microsoft, MIT License.
- Built with Android Jetpack, Jetpack Compose and Material 3 by Google, Apache License 2.0.
- Kotlin and kotlinx.coroutines by JetBrains, Apache License 2.0.
