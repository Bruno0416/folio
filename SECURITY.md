# Security

The current development tree receives fixes. No public release support window has been established. Report a vulnerability privately to a known project maintainer through your existing project contact. Include the affected revision and a synthetic reproduction. Exclude personal notes, notifications, credentials and signing material.

Folio stores Markdown in its application-private Room database and appearance settings in DataStore. Android's application sandbox provides access isolation. Notification delivery uses local inexact alarms and private lock-screen visibility. Android 13 and later require notification permission. Reboot handling restores future schedules.

Private library updates require review of the exact Git revision and its dependency graph. Validation signing and production signing have separate trust boundaries. A debug certificate identifies a development installation. Production keys require explicit authorization and belong outside the repository.
