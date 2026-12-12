# Security

The current development tree receives fixes. No public release support window has been established. Report a vulnerability privately to a known project maintainer through your existing project contact. Include the affected revision and a synthetic reproduction. Exclude personal notes, notifications, credentials and signing material.

Folio stores Markdown in its application-private Room database and appearance settings in DataStore. Android's application sandbox provides access isolation. Notification delivery uses local inexact alarms and private lock-screen visibility. Android 13 and later require notification permission. Reboot handling restores future schedules.

Private library updates require review of the exact Git revision and its dependency graph. Validation signing and production signing have separate trust boundaries. A debug certificate identifies a development installation. Production keys require explicit authorization and belong outside the repository.

## Locked notes

Public Markdown remains in the ordinary Room tables. The Locked notebook uses a separately wrapped master key and authenticated encryption for its content and organization. Explicitly moving a note back makes it publicly searchable again. Authentication state and plaintext private drafts are excluded from Android state restoration. Private surfaces request capture protection; authorized access still exposes displayed content to the person using the device. The keyboard and accessibility services on a compromised device fall outside this boundary.

The local PIN remains the fallback after biometric enrollment changes when its device-bound wrapping key is available. Legacy notebooks retain their passphrase until a verified, atomic migration. A copied database alone lacks the Android Keystore key required to test a PIN. App-managed retry limits do not protect against a compromised Android process. Losing both access paths makes decryption unavailable. Android backup and device transfer exclude the application database. Consult the [threat model and storage format](docs/security/private-notes.md) before handling sensitive material.
