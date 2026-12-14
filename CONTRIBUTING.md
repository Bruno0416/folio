# Contributing to Folio

Thank you for helping. Folio is a local-first Markdown notebook, so every change has to preserve existing notes, offline use and the user's preferences. Read [AGENTS.md](AGENTS.md) for the full engineering and interface rules; this page covers the essentials.

## Before you start

- For anything larger than a small fix, open an issue first so the scope can be agreed.
- Use synthetic notes in issues, screenshots and test data. Never attach real notes, PINs, notification content or device captures that show personal information.
- Report security problems privately, as described in [SECURITY.md](SECURITY.md).
- Cloud services, accounts, sync and unrelated product expansion are outside the current scope.

## Building

Follow the [development setup](docs/development/setup.md): JDK 21, Android SDK 37 and the two companion Compose libraries fetched by `scripts/setup-libraries.sh`. Both libraries are public ([fluent-icons-compose](https://github.com/Bruno0416/fluent-icons-compose) and [expressive-motion-compose](https://github.com/Bruno0416/expressive-motion-compose), Apache License 2.0), and the script clones them over HTTPS without credentials.

## Branches

| Branch | Purpose |
| --- | --- |
| `feature/<topic>` | New behavior or larger changes |
| `fix/<topic>` | Bug fixes |
| `candidate` | Integration. Pull requests target this branch. |
| `main` | Receives only a verified candidate tree, promoted by the maintainer |

Releases are prepared from `main` as described in the [release process](docs/release/release-process.md). Write commit subjects in imperative English and keep each change reviewable on its own.

## Checks

Run the full local check from the repository root before asking for review:

```sh
./scripts/check.sh
```

It verifies the Gradle wrapper checksum and the pinned library revisions, runs the source and dependency checks, unit tests and Android Lint, and builds the debug and release outputs. Inspect the dependency and lint reports it writes under `app/build/reports`.

Also:

- Run instrumentation tests (`./gradlew connectedDebugAndroidTest`) only on a disposable emulator with synthetic data.
- For database changes, export the Room schema and test the migration with a populated database. Migrations must be additive and must never delete user data.
- For Markdown editor changes, exercise forward and reverse selection, empty blocks, paste, hardware keyboards and active IME composition.
- For UI changes, check compact width, large text, dark mode, a screen reader and Arabic (right to left), and attach synthetic screenshots in light and dark.

In the pull request, describe the device or emulator, the test results and any check you skipped.

## Translations

Folio ships 20 languages. Every new or changed string must be added to all 20 locales, with positional placeholders (`%1$s`) and complete plural forms for each language. Check the result with:

```sh
python3 scripts/check-translations.py
```

Translation fixes from native speakers are especially welcome. See the [localization guide](docs/design/localization.md).

## Interface rules

Use the shared components and tokens in the design package rather than one-off implementations: `NoteCard` for notes, `FolioTextField` for text inputs, `FolioAlertDialog` for dialogs, `LocalMotionMode` for motion and `LocalFolioHaptics` for haptics. Lay out with start and end, never left and right. The rules and their reasons are in [AGENTS.md](AGENTS.md) and under [docs/design](docs/design).

## Dependencies

Do not add alpha or dynamic versions, and do not upgrade dependencies silently. Version changes go through the catalog in `gradle/libs.versions.toml` and the checksums in `gradle/verification-metadata.xml`, and need a short justification in the pull request.

## License

Folio is licensed under the GNU General Public License, version 3 only (`GPL-3.0-only`, see [LICENSE](LICENSE)). Contributions are accepted under the same terms (inbound = outbound): by submitting a pull request, you agree that your contribution is licensed under GPL-3.0-only, and you confirm that you have the right to submit it under that licence. Do not submit code copied from sources whose licence is incompatible with GPL-3.0-only.

You keep the copyright of your contribution. Changes to the companion libraries go to their own repositories, which use the Apache License 2.0.

The name and logo are covered by [TRADEMARKS.md](TRADEMARKS.md); it does not restrict any right the licence grants.
