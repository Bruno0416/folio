# Working on Folio

Folio is a local-first Android Markdown notebook. Preserve quick capture, offline editing and existing user data. Keep cloud services, branding work and unrelated product expansion outside this release.

## Ownership and architecture

The Android application lives in app. The app package owns navigation and constructor injection. Feature packages own screens, immutable state and ViewModels. Core models and repository contracts may depend on plain Kotlin and coroutines. Keep Android, Compose, Room, JNI and concrete repositories outside domain logic. Data adapters implement contracts. Keep Room entities inside persistence. Introduce abstractions only for actual boundaries or shared behavior.

## Implementation conventions

Use four spaces for Kotlin and Gradle Kotlin DSL, two for YAML, descriptive PascalCase types and lowerCamelCase members. Prefer small functions, minimal visibility and structured, cancellable coroutines. Use parameterized SQL and explicit projections. Use English for permanent documentation, KDoc and commits. Write strings in Android resources. Share design tokens and prefer Material 3 Expressive components, semantic Fluent filled icons and reduced-motion-aware transitions. Test compact width, large text, RTL, keyboard access, screen reader labels and touch targets.

Markdown source is authoritative. Preserve directional selection, IME composition and unrelated text. Group each structural command into one undo transaction. Keep storage changes explicit and additive where possible. Export every Room schema and test migrations from the MVP with populated synthetic data. No destructive migrations, application ID changes, deleted user data or production placeholders. Save content independently from note organization.

## Interface rules

These rules are permanent. Each one has a shared implementation in the design package. See docs/design for details.

1. Clip every pressable surface's feedback to its visible shape. Use shapedClickable or a Surface click overload, never a clickable outside the clip.
2. Keep radii concentric. The outer radius equals the inner radius plus the padding. Settings and sheet rows use SettingsGeometry with equal padding on all four sides.
3. Render notes only through NoteCard, in both the public and the Locked libraries.
4. Use FolioTextField (Filled for search, Outlined for forms) for every text input except the Markdown editor and the PIN keypad.
5. Use FolioAlertDialog for dialogs. Apply the confirmed action first, then let the exit animation play.
6. Read motion only from LocalMotionMode and rememberFolioMotion. Reduced and Disabled modes keep the state change and land it at once, without slide, scale, overshoot or decorative fades.
7. Fire haptics only through LocalFolioHaptics with a semantic AppHaptic. Never call the Vibrator or performHapticFeedback directly.
8. PIN feedback must reveal nothing about the credential. Use identical pulses for every key and Reject only after a complete attempt.
9. Respect both Folio's haptic setting and Android's touch-feedback setting. Accessibility preferences survive the appearance reset.
10. Add every string to all 20 locales, with positional placeholders and complete CLDR plurals. Run scripts/check-translations.py.
11. Lay out with start and end, use auto-mirrored directional icons and check each changed screen in Arabic.
12. Keep private queries, decrypted content and search state out of logs and persistence. Clear private search on lock and keep FLAG_SECURE.

## Validation and delivery

Use the wrapper with JDK 21 and SDK 37. Run ./gradlew testDebugUnitTest lintDebug assembleDebug before review. Use ./gradlew connectedDebugAndroidTest only on a disposable emulator. Review resolved dependencies and update fixed catalog versions deliberately. No alpha, dynamic or silent upgrades. Keep credentials, notes, signing material and device captures containing personal information out of Git.

Work on feature/* or fix/* and integrate through candidate. Promote the validated tree to main and derive release artifacts from a reviewed revision. Preserve approved artifact hashes. Never change production signing, activate Actions, publish or push without explicit authorization. Record commands, failures, skipped checks and artifact provenance before claiming completion.

Assign disjoint files to parallel agents and coordinate shared contracts before edits. The integrating engineer reviews diffs and repeats integrated checks. Preserve existing work and avoid destructive Git operations.

When the user invokes /graphify, read ~/.Codex/skills/graphify/SKILL.md first. Follow the environment's RTK.md guidance when available.

## Repository map and toolchain

Use app/src/main/java/dev/folio/notes/app for the composition root, design for shared tokens and components, data/db for the Room schema, and feature for product logic and presentation. Keep receiver entry points stable across upgrades. The gradle directory owns the wrapper and version catalog. Scripts implement local CI, signing verification and benchmarks. Documentation under docs records architecture, migrations, decisions, testing and release evidence.

Use JDK 21 to run Gradle. Android bytecode targets Java 17. The app supports API 26 and later. Fetch the public companion composite builds using scripts/setup-libraries.sh and the pinned revisions it specifies. Keep their source outside Folio history. Review dependency and byte-size changes when updating either library. Use localized experimental opt-ins for Material components and keep product glyphs behind the semantic AppIcons interface.

## Before review

Run scripts/check.sh from the root and inspect the dependency and lint reports. Use synthetic notes and a named disposable AVD for migration and Compose tests. Exercise forward and reverse selection, empty blocks, paste, hardware input and active composition when changing Markdown. Compare the same device, data and build type when assessing speed. Preserve baseline measurements alongside regression evidence.

Regenerate Room schema JSON for a version increase. Upgrade a populated fixture via the real database builder. Verify identifiers, organization, reminder schedules and preferences. For UI work inspect the current Figma component and screen states and capture the app in light, dark and large-text configurations. Each change should preserve the Markdown text, accessibility semantics and current user preferences.

Use scripts/build-release.sh for ephemeral local signing. Candidate verification binds the tree, hashes, version and source commit. Signs of completion are reproducible tests, reviewed differences, documented exceptions and traceable artifacts. Require a separate authorization for production signing and publishing. Preserve review receipts and report outstanding device or visual gaps explicitly.
