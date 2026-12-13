# Folio

Capture a thought, turn a shopping list into checkboxes, or leave yourself a reminder. Folio keeps your Markdown notes on your Android device and works offline.

## Your notebook

Tap the pencil to start writing. The first line becomes the title. Select and edit across the whole note, including the title, in one Markdown field. Notes save as you type. Pin something you need today, collect related notes in folders, or use favorites to keep frequently used notes close. Switch between a grid and a compact list. Search matches partial text in titles, bodies and folder names, including words typed without accents.

Select a few lines and tap the checkbox tool to make a checklist. Enter continues a task with an unchecked box, even after a completed item. An empty item ends the list. The formatting bar also supports headings, quotes, numbered lists and inline styles. Undo restores a structural edit in one step.

Use the bell in the editor to schedule a reminder and optionally receive an earlier alert. Android may delay delivery to save battery. On a new installation running Android 13 or later, Folio asks for notification permission once. You can keep writing and save local reminders if you decline. Open the reminder settings to enable delivery later.

Follow your device's light or dark mode in Folio's own coral theme, or switch on Material You to use Android's system colors on Android 12 and later. Under Appearance, a separate AMOLED switch gives dark mode true black backgrounds, and you can choose the Android system typeface. Settings › Accessibility lets you reduce motion and turn haptic feedback off. Settings › Language offers 20 languages, or follows your device.

## Locked notes

Open **Locked** to create a local PIN of four to six digits. Existing password-protected notebooks keep their password until you choose to switch. Create a private note directly or authenticate to move an existing note. Locked notes have their own search and trash. You can change your PIN and enable strong biometrics in Settings. Folio asks for your enrolled biometrics when you enter. Keep your PIN safe. Folio has no recovery service.

## Screenshots

| Markdown editor | Early reminder | Appearance |
| --- | --- | --- |
| ![Editing a synthetic checklist](docs/screenshots/0.2.0/editor.png) | ![Configuring an early alert](docs/screenshots/0.2.0/early-summary.png) | ![Appearance settings](docs/screenshots/0.2.0/settings.png) |

## Privacy

Notes live in the local application database. Folio works without an account or a remote service. Removing the application can remove its data.

## Building from source

Use JDK 21, Android SDK 37 and an account with read access to both private Kotlin libraries. Point ANDROID_HOME to your Android SDK before running the wrapper.

```sh
./scripts/setup-libraries.sh
./gradlew :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Android 8.0 or later is required.

## Project guides

- [Contributing](CONTRIBUTING.md)
- [Development and private dependencies](docs/development/setup.md)
- [Architecture](docs/architecture/overview.md)
- [Editor measurements and runtime decision](docs/decisions/0001-editor-runtime.md)
- [MVP baseline](docs/engineering/baseline.md)
- [Design system](docs/design/design-system.md), [motion](docs/design/motion.md), [haptics](docs/design/haptics.md), [localization](docs/design/localization.md) and [accessibility](docs/design/accessibility.md)
- [Security](SECURITY.md)
- [Android validation and visual comparison](docs/testing/device-validation.md)
- [Release verification](docs/release/validation.md)
- [0.3.2 review evidence](docs/testing/v032-qa.md)
