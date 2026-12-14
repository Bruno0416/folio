# Changelog

## 1.0.0 — First public release

Folio 1.0.0 (version code 12) is the first public release. It brings together the work of the earlier review builds into one local-first Markdown notebook for Android 8.0 and later.

- **Writing:** notes are plain Markdown, edited as one continuous text with the first line as the title, and saved as you type. The formatting bar covers headings, lists, checklists, quotes and inline styles, and undo treats each formatting command as one step. Lists, checklists and quotes continue when you press Enter, and keys typed quickly right after Enter keep the new list marker.
- **Organization:** folders, favorites, pinned notes, an archive and a trash with restore. Search matches partial words in titles, text and folder names, and ignores accents. The library shows notes in a grid or a list.
- **Reminders:** a reminder on any note, with an optional early notification. Schedules stay on the device and are restored after a restart or time change.
- **Security:** only Folio's own reminder notifications can open a specific note. Requests from other apps open the library at most, and private notes always ask for the PIN or biometrics first.
- **Private notes:** the Locked notebook encrypts its notes with AES-256-GCM behind a PIN of four to six digits, with optional strong biometric unlock, its own search and trash, and protection from screenshots.
- **Appearance and accessibility:** Folio Coral or Material You colors, light, dark and AMOLED black, layout, density, editor text size and font, Reduce motion and Haptic feedback settings.
- **Languages:** 20 languages, selectable in the app.
- **About Folio:** version, privacy and permission explanations, the privacy policy, open-source licenses, credits, Folio's own license and a link to the project repository.
- **License:** Folio is free software under the GNU General Public License, version 3 only (`GPL-3.0-only`). The full text ships in the app under About Folio › License and works offline. The companion libraries fluent-icons-compose and expressive-motion-compose are public under the Apache License 2.0 (the Fluent icon path data stays MIT, © Microsoft Corporation) and appear in the open-source licenses. `TRADEMARKS.md` explains how the name and logo identify official builds without restricting the GPL.
- **Privacy:** no internet permission, no account, no analytics. Android backup and device transfer are excluded. The privacy policy (`PRIVACY.md`) and security policy (`SECURITY.md`) are final for this release.

The public app uses the package name `dev.folio.notes`. Internal review builds (`dev.folio.notes.review`) are a separate app; their notes do not carry over to the public release.

## 0.4.2 — Final UX polish (review)

- **Logo:** the colour mark no longer has a gap between the coral page and the pale fold. The fold sits directly on the page and the two read by tone alone. One-colour marks, including the themed launcher icon, keep the crease so they still read.
- **Notifications:** when you set a reminder and Android can still show its own permission dialog, Folio asks through that dialog and keeps the chosen date and time. Folio's explanation, with an "Open settings" button, appears only once Android will no longer ask. A dismissed dialog no longer counts as a denial. Updates are never prompted at launch.
- **Locked:**
  - When biometrics are on and available, the gate opens on a biometric view with a "Use PIN" action, and Android's prompt appears once.
  - A cancelled or failed prompt falls back to the keypad. Retrying is manual, through the fingerprint key.
  - A late prompt result after switching to the PIN can no longer unlock.
- **PIN:**
  - The security shape and icon are larger, and the spacing is tighter and continuous.
  - The delete key uses the Fluent Backspace glyph, auto-mirrored, and is disabled while the PIN is empty.
  - New expressive indicators: tonal dots that grow into primary capsules, with an error tint and shake. All of this is still under Reduce motion.
- **Snackbars:**
  - The editor's messages no longer draw under the status bar or a display cutout.
  - The host now applies its caller's alignment and insets on its outer node, and keeps horizontal safe-drawing padding.
  - Colours follow the theme, and AMOLED adds a subtle outline.

- **Reset appearance:** the dialog now uses an expressive error-toned shape, lists exactly what is reset, and pairs a neutral Cancel with a filled red **Reset**.
- **Locked setup:** the intro illustration now uses the same 104 dp shape and 44 dp icon as the empty states.
- **About Folio:** a new screen, reached from the drawer under Application, with:
  - the version;
  - privacy and storage explanations;
  - private-note security;
  - live notification permission status;
  - the bundled privacy policy;
  - open-source licences;
  - credits.
  Repository links and the project licence stay hidden until they are public and approved.
- Draft `PRIVACY.md`, an updated `SECURITY.md`, a licence recommendation and a third-party licence inventory with `scripts/check-licenses.py`.

## 0.4.1 — Final visual identity (review)

- Folio's official colour is now **Folio Coral `#FF817B`**. The logo keeps its approved geometry and is recoloured: coral page, light coral fold, deep coral lines, on a warm off-white launcher tile.
- The official theme is rebuilt from the coral seed with every Material 3 role, including fixed roles, for light and dark. Surfaces are near-neutral warm greys and warm graphites; cards stay subtle.
- Errors and destructive actions use a crimson clearly separate from the brand coral. Warnings use amber; success and information colours are defined for future use.
- **AMOLED is now its own switch** under Appearance. The Theme choice offers System, Light and Dark only. AMOLED is kept while the app is light and applies whenever the theme resolves to dark, with Folio's colours or Material You.
- Upgrades keep every preference: a 0.3.x AMOLED theme becomes Dark with the AMOLED switch on; an old manual palette shows Folio Coral.

## 0.4.0 — Brand identity round 1 (proposal, pending approval)

- Folio has an official aqua theme built from the brand colour `#27F5CC`, with complete light, dark and AMOLED colour roles.
- Material You stays available as a switch under Appearance. It is off for new installs, and an explicit earlier choice is kept.
- The indigo, green, rose and amber palettes were removed. A previously chosen palette now shows the official theme. Brightness, AMOLED and the other preferences are kept.
- New launcher icon with a themed (monochrome) layer.

## 0.3.3 — Local review

- **Reduce motion** now makes a clear difference, and it applies at once without restarting Folio:
  - screen changes, dialogs, sheets, the drawer, menus, view and search changes, text fields, checklist boxes, item placement and PIN steps land in their final state immediately;
  - gestures, scrolling, predictive back and haptics keep working.
- Android's **Remove animations** setting is respected the same way.
- Haptic feedback now covers creating and opening notes, card actions, the drawer, search, view and folder choices, editor formatting and undo, reminders, Settings choices and Locked controls. Each action plays one pulse.
- The pulses are stronger. Folio no longer uses the platform's faintest effects (`TOGGLE_OFF`, `CLOCK_TICK`).
- Locked moved to the end of the Library group in the drawer, below Trash, with the same look as the other destinations.

## 0.3.2 — Local review

- Pressed cards, rows and checklist boxes now show feedback inside their rounded shapes instead of a rectangle. Adjacent checklist targets no longer overlap.
- Settings rows use equal padding and concentric corners. Settings adds an Accessibility section with **Reduce motion** and **Haptic feedback**, and a **Language** choice with 20 languages.
- Added an AMOLED theme with true black surfaces that works with system and manual colours. The cold start no longer flashes.
- Search, folder names, reminder intervals and the legacy password field share one expressive text field.
- Dialogs, sheets, the snackbar and library state changes animate consistently, and reduce their motion when requested.
- Locked notes use the same cards as the library and have search in the top bar. The search clears on lock. Locked notes also gain a new empty state, and their security settings are grouped with biometric explanations.
- The editor's more-options menu moves to the top bar, and pin and favorite indicators share the card header with the actions button.
- Semantic haptics confirm toggles, selections, confirmations and errors without revealing PIN input.

## 0.3.1 — Local review

- Edit the title and body in one continuous Markdown surface, including across the first line.
- Create a device-bound PIN, migrate an existing password voluntarily and authenticate before moving a public note into Locked.
- Open enrolled strong biometrics on entry, with manual retry after cancellation.
- Choose the Android system typeface independently of appearance and editor size. Settings, folder choices and note actions use grouped expressive rows.

## 0.3.0 — Local review

- Added a password-protected notebook with encrypted content, private search and trash, plus optional strong biometric unlocking.
- Added one-time notification permission onboarding and contextual reminder settings.
- Updated search transitions, grouped menus, drawer selection icons and section spacing.
- Added an additive Room migration. Kotlin and Room remain the production implementation. The experimental native code has no production dependency.

## 0.2.0 — Completed MVP (unpublished)

### RC2 review build

- Reminder intervals use connected rows and a selected checkmark. Date, time, custom interval and removal dialogs open over the note. Settings values have room to wrap at large font sizes.
- The editor builds styled Markdown in a single forward pass and draws visible paragraphs in large notes. Selection, composing input and touch interactions retain Compose text-field handling.
- Editor drafts retain their Markdown in the ViewModel and Room while Android saves compact UI state during activity recreation.
- Content saves prepare their derived fields outside the SQLite writer and fetch fewer columns after an update.
- Local review APKs use versionCode 3 and a dedicated persistent review certificate. Install this candidate on a separate device or emulator if the original RC1 release APK is already installed.

### Added

- Set an optional early alert for a reminder and choose a custom interval in minutes, hours or days.
- Apply block formatting to all selected lines, preserve completed tasks in mixed selections and undo a toolbar action in one step.
- Dismiss a themed snackbar by swiping or by using its close button.

### Changed

- Product icons use the independent Fluent Compose catalog. Appearance settings and library navigation use grouped controls.
- Selected system colors update the interface while the last manual palette remains available.
- Search includes literal partial matches in normalized folder names.

### Fixed

- Splitting an existing task continues it with an unchecked box.
- Gboard composition and rapid physical keyboard input survive saving, navigating back and reopening the editor.
- Trashing an edited note waits for its content save. Replaced early notifications cannot consume a pending primary reminder.

### Performance

- Markdown analysis reuses parsed ranges after edits. The library reads summary projections and uses an index for active note ordering.
- Release shrinking removes unused code and resources. Device and host measurements are recorded in the engineering guides.

### Security

- Candidate archives have source and artifact manifests. APK and AAB verification covers signatures, version, identity and tampering.
- Repository-level Actions suspension and job guards are in place.

### Internal

- Feature-owned adapters use shared Kotlin contracts. The Room migration preserves existing notes, identifiers, folders and reminders.
- Private Compose dependencies use pinned revisions. Scripts implement local checks and the candidate promotion workflow.

## 0.1.0 — MVP baseline

Local notes, folder organization, favorites, pins, archive, trash, literal search, Markdown shortcuts, list and grid layouts, appearance preferences and single reminders.
