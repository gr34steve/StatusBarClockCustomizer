# Changelog

All notable changes to StatusBar Clock Customizer are documented here.
The project uses Semantic Versioning for version numbers and a
Keep a Changelog-style format.

## [Unreleased]

### Added

- Automated GitHub nightly pre-release workflow and publishing documentation.
- Local JVM unit tests for preference normalization and AM/PM pattern stripping (`./gradlew :app:testDebugUnitTest`).

### Changed

- Version naming: current version is **0.1.0** (pre-release, not a stable release); the first stable release will be **1.0.0**. The earlier internal `1.3.0` label was never a published stable release.
- Updated README, AGENTS and repository docs to match the pre-release version naming.

## [0.1.0] - 2026-12-27 (pre-release)

Module version 0.1.0 (versionCode 4). Pre-release, not a stable release.

### Added

- Show/hide **seconds** in the SystemUI status-bar clock, applied live.
- Clock **time format** selection: System / 12-hour / 24-hour.
- **AM/PM marker** selection: Auto / Show / Hide (disabled in 24-hour mode).
- **Restart System UI** button with confirmation dialog; restarts only SystemUI's own process.
- Animated live clock preview and connection status pill in Settings.
- Polished dark Settings UI with animated aurora background, glass cards, custom animated toggle, segmented controls and dialog.
- Bundled Outfit and JetBrains Mono fonts with SIL Open Font License 1.1 texts in `licenses/`.
- Initial GitHub repository upload with a debug APK pre-release.

### Changed

- Rebuilt Settings UI with edge-to-edge insets, top scrim, staggered entrance animations and press feedback.

### Fixed

- Preserves One UI QuickStar date prefix/suffix around the formatted time.
- Keeps AM/PM in 12-hour accessibility descriptions while allowing it to be hidden from the visible clock.
- Pauses the seconds ticker while the screen is off.
