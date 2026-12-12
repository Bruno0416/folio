# Folio

Capture a thought, turn a shopping list into checkboxes, or leave yourself a reminder. Folio keeps your Markdown notes on your Android device and works offline.

## Your notebook

Tap the pencil to start writing. Notes save as you type. Pin something you need today, collect related notes in folders, or use favorites to keep frequently used notes close. Switch between a grid and a compact list. Search matches partial text in titles, bodies and folder names, including words typed without accents.

Select a few lines and tap the checkbox tool to make a checklist. Enter continues a task with an unchecked box, even after a completed item. An empty item ends the list. The formatting bar also supports headings, quotes, numbered lists and inline styles. Undo restores a structural edit in one step.

Use the bell in the editor to schedule a reminder and optionally receive an earlier alert. Android may delay delivery to save battery. Notification permission and channel settings affect delivery.

Follow your device's light or dark mode, use Android's system colors on Android 12 and later, or choose indigo, green, rose or amber. Your manual palette is remembered.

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

The review APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Android 8.0 or later is required.

## Project guides

- [Contributing](CONTRIBUTING.md)
- [Development and private dependencies](docs/development/setup.md)
- [Architecture](docs/architecture/overview.md)
- [Editor measurements and runtime decision](docs/decisions/0001-editor-runtime.md)
- [MVP baseline](docs/engineering/baseline.md)
- [Security](SECURITY.md)
- [Android validation and visual comparison](docs/testing/device-validation.md)
- [Release verification](docs/release/validation.md)
