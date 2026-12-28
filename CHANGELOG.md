# Changelog

All notable changes to StatusBar Clock Customizer are documented here.
The project uses Semantic Versioning for version numbers and a
Keep a Changelog-style format.

## [1.3.0] - 2026-12-27

Module version 1.3.0 (versionCode 4). Not yet published as a stable GitHub release.

### Added

- Show/hide **seconds** in the SystemUI status-bar clock, applied live.
- Clock **time format** selection: System / 12-hour / 24-hour.
- **AM/PM marker** selection: Auto / Show / Hide (disabled in 24-hour mode).
- **Restart System UI** button with confirmation dialog; restarts only SystemUI's own process.
- Animated live clock preview and connection status pill in Settings.
- Polished dark Settings UI with animated aurora background, glass cards, custom animated toggle, segmented controls and dialog.
- Bundled Outfit and JetBrains Mono fonts with SIL Open Font License 1.1 texts in `licenses/`.

### Changed

- Rebuilt Settings UI with edge-to-edge insets, top scrim, staggered entrance animations and press feedback.
- Added automated GitHub nightly pre-release workflow and publishing documentation.
- Added local JVM unit tests for preference normalization and AM/PM pattern stripping (`./gradlew :app:testDebugUnitTest`).

### Fixed

- Preserves One UI QuickStar date prefix/suffix around the formatted time.
- Keeps AM/PM in 12-hour accessibility descriptions while allowing it to be hidden from the visible clock.
- Pauses the seconds ticker while the screen is off.

## [0.1.0] - 2026-12-27 (pre-release)

- Initial GitHub repository upload.
- Early experimental pre-release with a debug APK (`app-debug.apk`) attached.
