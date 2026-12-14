# Folio Privacy Policy

> Draft — pending owner approval. This text describes Folio 0.4.2 as audited on 2026-12-13 and is not yet an approved or published policy.

## Overview

Folio is a local-first Markdown notebook for Android. It works offline, requires no account and contains no network code: the application does not request the Android INTERNET permission. The developer does not receive your notes, settings or usage data.

## Information stored by Folio

Folio stores the following on your device only:

- The notes you write, including titles and Markdown text, and the way you organize them (folders, pins, favorites, trash state, dates).
- Reminder schedules you create: trigger time, time zone, optional early alert and delivery state.
- Locked notebook data: the encrypted private notes and the cryptographic configuration needed to open them (see Private notes).
- Appearance and accessibility preferences: theme, dynamic color, AMOLED mode, density, editor text size, typeface, layout mode, reduced motion and haptic feedback.
- Your chosen language, the last window background color used to avoid a color flash at startup, and whether the first notification permission prompt has been answered.

## Local data storage

Notes and reminders live in an application-private Room (SQLite) database. Preferences live in application-private DataStore and SharedPreferences files. Android's application sandbox isolates these files from other applications. Public (non-locked) notes are stored as plain text inside that database; they are protected by the sandbox and by your device's own storage encryption, not by an additional Folio encryption layer. Folio does not write notes to shared storage and has no export or sharing feature in this version.

## Private notes

The Locked notebook encrypts note content and organization with AES-256-GCM using a random master key. The master key is protected by a PIN of four to six digits (stretched with PBKDF2-HMAC-SHA256) and an Android Keystore key bound to the device. Optionally, strong biometric authentication can unlock the master key through a separate Keystore key. Folio never stores your PIN or a verifier for it. There is no account and no recovery service: if you forget your PIN and lose every other access method, locked notes cannot be recovered. Private screens request that Android blocks screenshots and screen recording of their content. Full details and limits are in [SECURITY.md](SECURITY.md) and docs/security/private-notes.md.

## Permissions

- Notifications (POST_NOTIFICATIONS, Android 13 and later): to show reminders. You can decline and keep using the app.
- Receive boot completed (RECEIVE_BOOT_COMPLETED): to restore reminder schedules after a restart, time change or application update.
- Biometrics (USE_BIOMETRIC, USE_FINGERPRINT): declared by the AndroidX biometric library, used only to unlock the Locked notebook if you enable it. Folio never receives your fingerprint or face data; Android performs the check.

Folio does not request access to contacts, location, camera, microphone, photos, files or the network.

## Notifications and reminders

Reminders use local, inexact Android alarms; Android may deliver them late to save battery. Reminder notifications are marked private on the lock screen: while the device is locked, Android shows a generic version. For notes in the public library, the unlocked notification shows the note title and a fixed message, never the note body. For locked notes, the notification shows only a generic title and message. Android may keep notification history on the device outside Folio's control.

## Data collection

Folio does not collect, transmit or sell personal data. No account, advertising identifier, device identifier or location is read for any purpose. Crash reports are not sent anywhere.

## Analytics and tracking

Folio contains no analytics, advertising, attribution or crash-reporting software, and performs no tracking. The only diagnostic log in the code is a haptic trace compiled into debug builds, which records no note content.

## Third-party components

Folio uses open-source libraries (AndroidX, Jetpack Compose, Room, DataStore, Kotlin and kotlinx.coroutines, among others) and Fluent UI System Icons geometry from Microsoft. They run inside the app, do not add network access and are listed with their licenses under Open-source licenses in the application and in docs/legal. None of them communicates with a remote service from Folio.

## Backup and device transfer

Folio disables Android Auto Backup (allowBackup is false) and excludes all of its data from cloud backup and from device-to-device transfer. Reinstalling the app or moving to a new phone does not carry notes over. Back up anything you need to keep by another means you control.

## Data retention

Folio keeps your data on the device until you remove it. Notes sent to the trash stay there until you restore or permanently delete them. Moving a note from the public library to Locked writes the note as ciphertext, but earlier plaintext copies may remain in unused database space, file-system snapshots or backups you made yourself until the storage is overwritten.

## Data deletion

You can delete individual notes in the app, empty the trash, or delete locked notes from the Locked notebook. Clearing the app's storage in Android settings or uninstalling Folio removes its database, preferences and encryption configuration. The Keystore keys Folio created become unusable once the application data is gone.

## Security limitations

Folio cannot protect notes from a compromised or rooted device, a malicious keyboard or accessibility service, someone who can see the screen while a note is open, or an attacker who can run code with Folio's permissions. A short PIN offers limited resistance in that situation. Restoring an older copy of the whole database can roll notes back undetected. See [SECURITY.md](SECURITY.md).

## Contact

Open an issue or contact the maintainer through the GitHub profile https://github.com/Bruno0416. Do not include personal notes or credentials in a report.

## Last updated

2026-12-13
