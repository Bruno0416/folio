# Security

## Supported versions

Only the latest Folio release and the current development tree (branch main) receive security fixes. No long-term support window has been established, and no response or fix times are promised.

## Reporting a vulnerability

Report vulnerabilities privately through GitHub Security Advisories: open the [Security tab of the Folio repository](https://github.com/Bruno0416/folio/security) and choose "Report a vulnerability" ([direct link](https://github.com/Bruno0416/folio/security/advisories/new)). If the feature is not available, contact the maintainer privately through the GitHub profile https://github.com/Bruno0416 and do not post details publicly. Include the affected version or revision, the Android version and a synthetic reproduction. Do not include real notes, notification content, credentials, PINs or signing material.

## Responsible disclosure

Please give the maintainer reasonable opportunity to investigate and fix an issue before discussing it publicly, and avoid accessing or modifying data that is not yours. Testing should use your own device and synthetic notes. Good-faith research that follows these guidelines is welcome.

## Architecture overview

Folio is a local-first Android application with no INTERNET permission, no accounts, no analytics and no crash reporting. It keeps data in an application-private Room database and appearance settings in DataStore and SharedPreferences. Only the launcher activity is exported; reminder receivers are not. The manifest disables Auto Backup, and cloud-backup and device-transfer rules exclude all domains. Validation signing and production signing have separate trust boundaries; a debug certificate identifies a development installation, and production keys belong outside the repository. Companion library updates require review of the exact Git revision and its dependency graph.

## Local storage

Public notes are stored as plaintext Markdown in the Room database and rely on Android's application sandbox and device encryption. Reminders use local inexact alarms. Reminder notifications are private on the lock screen with a generic public version; reminders for locked notes never show their title or text. Android 13 and later require notification permission. Reboot, time and application-update events restore future schedules.

## Private notes

The Locked notebook uses a random 256-bit master key and AES-256-GCM with per-record associated data for content and organization. A four to six digit PIN is stretched with PBKDF2-HMAC-SHA256 (600,000 iterations, random salt), and the resulting envelope is encrypted again with a non-extractable Android Keystore key. Optional strong biometrics unlock a separate Keystore-wrapped copy through a BiometricPrompt CryptoObject; enrolling new biometrics invalidates only that key. Wrong-PIN attempts are throttled from the fifth failure, from one second up to fifteen minutes. Legacy notebooks keep their passphrase until a verified, atomic migration. Authentication state and plaintext private drafts are excluded from Android state restoration, private surfaces request FLAG_SECURE, and clipboard entries from private editors are marked sensitive. Consult the [threat model and storage format](docs/security/private-notes.md) before handling sensitive material.

## Known limitations

- A compromised OS, malicious keyboard or accessibility service, memory inspection during use and shoulder surfing are outside the boundary. Displayed content is visible to whoever uses an unlocked device.
- A 4 to 6 digit PIN has a small search space. A copied database alone cannot be used to test PINs because it lacks the Keystore key, but code running under Folio's Android identity can invoke that key, and the app-level retry limit does not stop it. Rollback or clock manipulation can also affect the retry limit.
- Restoring an older copy of the whole database cannot be detected.
- Notes first written as public text may leave plaintext traces in freed database space, snapshots or earlier copies after being moved to Locked. Do not rely on physical erasure.
- Sensitive arrays are cleared where practical, but Java strings and Compose text state cannot be reliably zeroed.
- Android may keep notification history. Public notes are not encrypted by Folio and public screens can appear in screenshots and the recents list.
- Public notes and reminder schedules, including those of locked notes (trigger time and delivery state), are not encrypted.

## Recovery limits

There is no account, server or recovery service. A forgotten PIN cannot be reset using an existing session or biometrics alone. If the PIN and every biometric route are lost, or the device key is lost, locked notes cannot be decrypted. Android backup and device transfer exclude the database, so a new device starts empty.

## User recommendations

- Choose a PIN that is not guessable and not used elsewhere; keep the device screen lock enabled.
- Keep Android and Folio up to date, and install Folio only from a source you trust.
- Do not store passwords or secrets in public notes.
- Keep your own backup of anything important; Folio's data is not backed up automatically.
- Leave notification content on the lock screen hidden.
- Avoid third-party keyboards and accessibility services you do not trust when writing locked notes.
