# Contributing

Set up JDK 21 and Android SDK 37 using the development guide. Start a feature/* or fix/* branch. Use imperative English commit subjects and keep each change independently reviewable. Target candidate for integration. Main receives the verified candidate tree.

Run scripts/check.sh with private dependencies available. Use a disposable Android emulator for database, notification and UI tests. Describe the device, test results and skipped checks in the pull request. Include synthetic screenshots for visual changes and reference the approved Figma frame.

Keep source Markdown compatible. Feature ViewModels depend on domain contracts. Connect adapters in AppContainer. Export Room schemas and test populated upgrades before changing persistent data. Update the appropriate guide alongside behavior or tooling changes.
