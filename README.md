# StatusBar Clock Customizer (LSPosed / libxposed)

A polished **modern libxposed** module for LSPosed that customizes the Android status-bar clock.

- Version: **v0.1.0 pre-release** (versionCode 4) — not a stable release; first stable release will be **v1.0.0**
- Target: **SystemUI only** (`com.android.systemui`)
- API: modern `io.github.libxposed:api:102.0.0` (`compileOnly`, `minApiVersion=101`, `targetApiVersion=102`)
- Service helper: `io.github.libxposed:service:102.0.0` for the Settings app
- Tested on: Samsung Galaxy A56 / Android 17 (SDK 37) / One UI, LSPosed 2.2.3 (7982)

> No full reboot is ever needed from the module. It does not change system settings. The Restart System UI button restarts only SystemUI's own process (system_server respawns it).

## Features

- **Show seconds** in the status-bar clock (toggle, applies live).
- **Time format**: `System` / `12-hour` / `24-hour` override.
- **AM/PM marker**: `Auto` (follows One UI) / `Show` / `Hide`; applies to 12-hour time and is disabled in 24-hour mode. Accessibility descriptions keep AM/PM in 12-hour mode.
- Preserves One UI's QuickStar date prefix/suffix around the time.
- **Restart System UI** button with a custom confirmation dialog — reloads SystemUI only (not a device reboot).
- **Animated live preview** that matches the status-bar clock rules.
- Polished dark Settings UI: animated aurora background, glass-style cards, connection status pill, custom animated switch/segmented controls, custom animated dialog, staggered entrance animations, edge-to-edge system bar handling.
- Bundled open-source fonts: **Outfit** (UI) and **JetBrains Mono** (preview clock), SIL Open Font License 1.1. License texts are in `licenses/OFL-Outfit.txt` and `licenses/OFL-JetBrainsMono.txt`.

## Settings storage

Remote preferences group `statusbar_clock`:

| Key | Values | Default |
|---|---|---|
| `show_seconds` | boolean | `true` |
| `time_format` | `system`, `24h`, `12h` | `system` |
| `am_pm` | `auto`, `show`, `hide` | `auto` |
| `restart_systemui` | strictly increasing long timestamp | internal |

## Project structure

- `gradlew`, `gradlew.bat`, `gradle/wrapper/` — Gradle 9.5.1 wrapper
- `gradle/libs.versions.toml` — AGP `9.2.1`, libxposed API/service `102.0.0`
- `app/build.gradle.kts` — `compileSdk 37`, `minSdk 26`, `targetSdk 35`, version 0.1.0 pre-release / code 4
- `app/src/main/java/com/example/statusbarclockcustomizer/MainModule.kt` — module entry point, SystemUI hooks, seconds ticker, prefs refresh, SystemUI restart request handling
- `ClockPrefs.kt`, `ClockFormatter.kt` — shared preference keys and time-format rules used by both SystemUI and Settings preview
- `MainActivity.kt` — Settings screen logic, live preview, animations, restart dialog
- `StatusBarClockApp.kt` — `Application` + `XposedServiceHelper` binding
- `AuroraBackgroundView.kt`, `SegmentedControl.kt`, `ToggleSwitch.kt`, `Fonts.kt` — custom UI components/helpers
- `app/src/main/res/layout/activity_main.xml`, `dialog_restart.xml` — Settings/dialog layouts
- `app/src/main/res/values/` — strings, colors, theme, private view/tag ids
- `app/src/main/res/font/` — bundled Outfit / JetBrains Mono variable TTFs + font-family XML
- `app/src/main/res/drawable/` — glass cards, buttons, badges, icons, segment indicator, top scrim
- `licenses/` — OFL 1.1 license texts for the bundled fonts
- `app/src/main/resources/META-INF/xposed/` — `java_init.list` (entry class), `scope.list` (`com.android.systemui`), `module.prop` (`minApiVersion=101`, `targetApiVersion=102`, `staticScope=true`)
- `AGENTS.md`, `TASKS.md` — handoff notes and canonical task tracker

## Build (debug APK)

Requirements: JDK 17, Android SDK Platform **37** + build-tools. The Gradle wrapper handles Gradle 9.5.1.

**Android Studio:** open the folder > let Gradle sync > **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

**Command line:**
```bash
./gradlew :app:assembleDebug          # Linux/macOS
gradlew.bat :app:assembleDebug        # Windows
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`

## Releases and nightly builds

### Stable releases

Stable releases are published on the GitHub **Releases** page as regular (non-pre-release) releases and marked **Latest**:

https://github.com/gr34steve/StatusBarClockCustomizer/releases

Current versioning policy:
- **Pre-release / development versions** use `v0.x.y`; the current version is **v0.1.0** and it is **not** a stable release.
- The **first stable release** will be **v1.0.0**.
- After that, stable release tags follow `vMAJOR.MINOR.PATCH` and match `versionName` / `versionCode` in `app/build.gradle.kts`.

Stable releases are created manually only after build and tests pass and the release is approved. Nightly builds never replace or become stable releases.

> No stable release has been published yet. The existing `v0.1.0` release is an early pre-release.

### Nightly builds

Nightly builds are automated **experimental pre-releases** built from the latest `main` branch every night at **02:00 UTC** by the `.github/workflows/nightly.yml` workflow.

- They appear on the GitHub **Releases** page clearly marked **Pre-release**, with tags like `nightly-20261228`.
- They are **experimental debug builds for testing only** — not production or stable releases. They are debug-signed, may contain unfinished changes, and come with no stability guarantee.
- Each nightly release includes a debug APK named like `StatusBarClockCustomizer-nightly-YYYYMMDD-<shortsha>-debug.apk`, plus release notes containing the build date, full commit SHA, branch, module version and APK SHA-256.
- A new nightly pre-release is created only if the build and available tests succeed.
- Duplicate protection: rerunning on the same day (existing `nightly-YYYYMMDD` tag) or for a commit that already has a nightly release skips publishing a duplicate release.

### Manually trigger a nightly build

1. Open the repository on GitHub.
2. Go to **Actions** → **Nightly Release**.
3. Click **Run workflow**.
4. Select the `main` branch and click **Run workflow**.

The workflow checks out the latest code, sets up Java 17 and Android SDK Platform 37, runs `./gradlew :app:assembleDebug :app:testDebugUnitTest`, and publishes a **pre-release** with the APK only if the build and tests pass.

## How to use (on your phone)

1. Install `app-debug.apk`.
2. Open **LSPosed Manager** > Modules > enable **StatusBar Clock Customizer**.
3. Ensure scope includes **System UI** (`com.android.systemui`) only.
4. Reload SystemUI once after installing a module update (soft reboot or SystemUI restart) so the framework loads the new module code.
5. Open **StatusBar Clock Customizer** from the launcher:
   - Toggle **Show seconds**.
   - Pick **Time format** (`System` / `12-hour` / `24-hour`) and **AM/PM marker** (`Auto` / `Show` / `Hide`).
   - Changes are written to remote preferences and applied live to the status bar.
   - Use **Restart System UI** after module updates; it asks for confirmation and reloads only SystemUI.

### Note about updating the module APK

After `adb install -r` / updating the APK while SystemUI is already running, the existing SystemUI process can keep using its old remote-preferences connection and stop receiving new writes until it is restarted. If toggles appear to stop reaching the status bar right after an app update, reload SystemUI once (the Restart System UI button works normally once the fresh SystemUI process has connected).

## Debugging

In LSPosed logs (or `adb logcat -s LSPosedFramework`), lines from this module are tagged `StatusBarClockCustomizer`:

- `loaded in process=...` / `SystemUI ready ...` = module ran
- `preferences ready: show_seconds=... time_format=... am_pm=... restart_request=...` = remote prefs connected
- `hooked ...QSClockIndicatorView#notifyTimeChanged...` / `hooked ...Clock#updateClock()...` = hook installed
- `prefs updated: ...` = live preference change received in SystemUI
- `seconds applied (first successful tick) via ...` = hook working
- `screen off: pausing seconds tick` = ticker paused while screen is off
- `restart requested from settings (id=...)` = SystemUI restart requested
- `failed to hook ...` = clock class/method differs on this ROM; diagnose before changing targets

## Safety notes

- Hooks **only** `com.android.systemui`.
- `ExceptionMode.PROTECTIVE` + explicit try/catch avoid crashing SystemUI from hook errors.
- No system settings are modified.
- Restart System UI kills only SystemUI's own process (`Process.killProcess(Process.myPid())`) after a new strictly-increasing request; its own startup value is recorded so stale requests can never loop.
- Screen-off pauses the seconds ticker; One UI re-notifies the clock on screen-on.
