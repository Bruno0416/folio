# Working on Folio

Folio is a local-first Android Markdown notebook. Preserve quick capture, offline editing and existing user data. Keep cloud services, branding work and unrelated product expansion outside this release.

## Ownership and architecture

The Android application lives in app. The app package owns navigation and constructor injection. Feature packages own screens, immutable state and ViewModels. Core models and repository contracts may depend on plain Kotlin and coroutines. Keep Android, Compose, Room, JNI and concrete repositories outside domain logic. Data adapters implement contracts. Keep Room entities inside persistence. Introduce abstractions only for actual boundaries or shared behavior.

## Implementation conventions

Use four spaces for Kotlin and Gradle Kotlin DSL, two for YAML, descriptive PascalCase types and lowerCamelCase members. Prefer small functions, minimal visibility and structured, cancellable coroutines. Use parameterized SQL and explicit projections. Use English for permanent documentation, KDoc and commits. Write strings in Android resources. Share design tokens and prefer Material 3 Expressive components, semantic Fluent filled icons and reduced-motion-aware transitions. Test compact width, large text, RTL, keyboard access, screen reader labels and touch targets.

Markdown source is authoritative. Preserve directional selection, IME composition and unrelated text. Group each structural command into one undo transaction. Keep storage changes explicit and additive where possible. Export every Room schema and test migrations from the MVP with populated synthetic data. No destructive migrations, application ID changes, deleted user data or production placeholders. Save content independently from note organization.

## Validation and delivery

Use the wrapper with JDK 21 and SDK 37. Run ./gradlew testDebugUnitTest lintDebug assembleDebug before review. Use ./gradlew connectedDebugAndroidTest only on a disposable emulator. Review resolved dependencies and update fixed catalog versions deliberately. No alpha, dynamic or silent upgrades. Keep credentials, notes, signing material and device captures containing personal information out of Git.

Work on feature/* or fix/* and integrate through candidate. Promote the validated tree to main and derive release artifacts from a reviewed revision. Preserve approved artifact hashes. Never change production signing, activate Actions, publish or push without explicit authorization. Record commands, failures, skipped checks and artifact provenance before claiming completion.

Assign disjoint files to parallel agents and coordinate shared contracts before edits. The integrating engineer reviews diffs and repeats integrated checks. Preserve existing work and avoid destructive Git operations.

When the user invokes /graphify, read ~/.Codex/skills/graphify/SKILL.md first. Follow the environment's RTK.md guidance when available.

## Repository map and toolchain

Use app/src/main/java/dev/folio/notes/app for the composition root, design for shared tokens and components, data/db for the Room schema, and feature for product logic and presentation. Keep receiver entry points stable across upgrades. The gradle directory owns the wrapper and version catalog. Scripts implement local CI, signing verification and benchmarks. Documentation under docs records architecture, migrations, decisions, testing and release evidence.

Use JDK 21 to run Gradle. Android bytecode targets Java 17. The app supports API 26 and later. Fetch the private composite builds using scripts/setup-libraries.sh and the pinned revisions it specifies. Keep their source outside Folio history. Review dependency and byte-size changes when updating either library. Use localized experimental opt-ins for Material components and keep product glyphs behind the semantic AppIcons interface.

## Before review

Run scripts/check.sh from the root and inspect the dependency and lint reports. Use synthetic notes and a named disposable AVD for migration and Compose tests. Exercise forward and reverse selection, empty blocks, paste, hardware input and active composition when changing Markdown. Compare the same device, data and build type when assessing speed. Preserve baseline measurements alongside regression evidence.

Regenerate Room schema JSON for a version increase. Upgrade a populated fixture via the real database builder. Verify identifiers, organization, reminder schedules and preferences. For UI work inspect the current Figma component and screen states and capture the app in light, dark and large-text configurations. Each change should preserve the Markdown text, accessibility semantics and current user preferences.

Use scripts/build-release.sh for ephemeral local signing. Candidate verification binds the tree, hashes, version and source commit. Signs of completion are reproducible tests, reviewed differences, documented exceptions and traceable artifacts. Require a separate authorization for production signing and publishing. Preserve review receipts and report outstanding device or visual gaps explicitly.
