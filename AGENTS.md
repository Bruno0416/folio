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
