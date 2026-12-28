# AGENTS.md — Handoff for an AI coding agent on the user's PC

## Goal
Continue development of **StatusBar Clock Customizer**, a beginner-friendly **LSPosed module** using the **modern libxposed API** (not legacy XposedBridge).

Current version: **v0.1.0 pre-release (versionCode 4)** — SystemUI-only clock customizer with a polished Settings app. This is **not** a stable release; the first stable release will be **v1.0.0**.

## User's device / framework
- Samsung Galaxy A56 (SM-A566B), Android 17 / One UI, SDK 37
- LSPosed **2.2.3 (7982)** (JingMatrix line) — modern libxposed API 102
- Target package: **SystemUI only** (`com.android.systemui`)
- Device serial: `RZGL11Q15PM`

## Hard constraints (from the user)
1. **NEVER do a full device reboot.** No `adb reboot`, no `reboot` command.
2. Soft reboot is allowed ONLY with the exact command `adb shell /system/bin/su -c "ksud soft-reboot"` after checking `adb devices`; then wait for ADB reconnect and verify with `adb devices`.
3. Never automatically modify KernelSU/root configuration or permissions. If the soft-reboot command fails, report the exact error and stop; no alternative reboot methods.
4. Installing/updating this module APK via `adb install -r` and testing it is authorized (user policy updated 2026-12-27, see `TASKS.md`).
5. Do not change phone/system settings. Keep scope limited to `com.android.systemui`.
6. Never claim something works without testing it. Update `TASKS.md` and mirror `/home/steve/.opencode/plan/task.md` after meaningful steps.
7. Android 17 / One UI exact SystemUI clock internals are verified only for the current device/ROM; do not invent Samsung-specific class/method names. Use log tag `StatusBarClockCustomizer` to diagnose.

## Current state (v0.1.0 pre-release, versionCode 4)
Project root: `StatusBarClockCustomizer/` (Android Studio / Gradle Kotlin DSL).

### Features
- SystemUI hook (modern libxposed API) in `MainModule.kt`:
  - Primary One UI hook: `com.android.systemui.statusbar.policy.QSClockIndicatorView#notifyTimeChanged(QSClockBellSound)`.
  - AOSP fallback hook: `com.android.systemui.statusbar.policy.Clock#updateClock()`.
  - Optional **show seconds**; **time format** (`system` / `24h` / `12h`); **AM/PM marker** (`auto` / `show` / `hide`, ignored in 24h). Preserves One UI QuickStar date prefix/suffix around the time portion, updates accessibility description (keeps AM/PM in 12h descriptions), pauses ticking when screen is off, applies live pref changes to tracked clock views.
  - **Restart System UI** request: Settings writes a strictly increasing `restart_systemui` long timestamp to remote prefs; MainModule records the initial value at startup (prevents loops) and, on a strictly greater positive value, kills only its own SystemUI process after 400 ms (`Process.killProcess(Process.myPid())`); `system_server` respawns SystemUI. No full reboot, no root changes.
- Settings app (`MainActivity.kt`) using `io.github.libxposed:service`:
  - Remote prefs group `statusbar_clock`: `show_seconds` (bool, default true), `time_format` (`system`/`24h`/`12h`), `am_pm` (`auto`/`show`/`hide`), `restart_systemui` (long).
  - Connection status pill, live ticking preview using shared `ClockFormatter`, custom `ToggleSwitch`, custom `SegmentedControl`s, custom animated Restart dialog, "Restart requested" status message.
  - Polished dark UI: animated `AuroraBackgroundView`, glass cards, edge-to-edge system bar insets with top scrim, staggered entrance animations, preview change animation, press feedback.
  - Bundled variable fonts: **Outfit** (UI) and **JetBrains Mono** (preview clock), OFL 1.1. License texts in project `licenses/` (`OFL-Outfit.txt`, `OFL-JetBrainsMono.txt`). `Fonts.kt` loads weights programmatically for custom views; `res/font/outfit.xml` + `res/font/jetbrains_mono.xml` declare weights for XML TextViews.

### Key files
- `app/src/main/java/com/example/statusbarclockcustomizer/MainModule.kt` — SystemUI hooks, prefs refresh, ticking, restart request logic.
- `app/src/main/java/com/example/statusbarclockcustomizer/ClockPrefs.kt` — shared pref keys/values/normalizers.
- `app/src/main/java/com/example/statusbarclockcustomizer/ClockFormatter.kt` — shared time formatting for SystemUI hook + Settings preview.
- `app/src/main/java/com/example/statusbarclockcustomizer/MainActivity.kt` — Settings screen controller/animations/dialog.
- `app/src/main/java/com/example/statusbarclockcustomizer/StatusBarClockApp.kt` — `Application` + `XposedServiceHelper` binding.
- `app/src/main/java/com/example/statusbarclockcustomizer/AuroraBackgroundView.kt`, `SegmentedControl.kt`, `ToggleSwitch.kt`, `Fonts.kt` — custom UI components/helpers.
- `app/src/main/res/layout/activity_main.xml`, `res/layout/dialog_restart.xml` — layouts.
- `app/src/main/res/values/{strings,colors,themes,ids}.xml`; `res/drawable/*` — UI polish resources.
- `app/src/main/res/font/` — bundled Outfit/JetBrains Mono variable TTFs + font-family XML.
- `app/src/main/resources/META-INF/xposed/`:
  - `java_init.list` → `com.example.statusbarclockcustomizer.MainModule`
  - `scope.list` → `com.android.systemui`
  - `module.prop` → `minApiVersion=101`, `targetApiVersion=102`, `staticScope=true`
- `app/src/main/AndroidManifest.xml` — application `StatusBarClockApp`, exported launcher `MainActivity` with `Theme.StatusBarClock`, merged `XposedProvider`.

### Toolchain / build
- `gradle/libs.versions.toml`: AGP `9.2.1`, `io.github.libxposed:api:102.0.0` (`compileOnly`), `io.github.libxposed:service:102.0.0` (`implementation`).
- Gradle wrapper `9.5.1` (`gradle-wrapper.properties`), Java/Kotlin 17 toolchain (AGP 9 built-in Kotlin).
- `app/build.gradle.kts`: `compileSdk = 37` (required by `libxposed:service:102.0.0`), `minSdk = 26`, `targetSdk = 35`, `versionCode = 4`, `versionName = "0.1.0"`, `packaging.resources.merges += "META-INF/xposed/*"`.
- Build: `./gradlew :app:assembleDebug` → `BUILD SUCCESSFUL`; APK at `app/build/outputs/apk/debug/app-debug.apk`, contains `META-INF/xposed/{java_init.list,module.prop,scope.list}` and bundled font resources.

## Critical API fact (do not regress)
The earlier draft used **API 100** annotations (`@XposedHooker`, `@AfterInvocation`, `hook(method, HookerClass)`, `log(String)`). Those **do not exist in libxposed API 101/102** and were removed. Current code matches the official `libxposed/example`:
- In 101/102: `XposedModule()` has no constructor args; override `onModuleLoaded(ModuleLoadedParam)`, `onPackageReady(PackageReadyParam)`; install hooks with `hook(Executable).setExceptionMode(...).intercept { chain -> chain.proceed(); ... }`; `Chain.getThisObject()` / `getArgs()`; `log(int priority, String tag, String msg)`.
- `minApiVersion=101` with `api:102.0.0` compile dependency is intentional: compatible with both 101 and 102 hosts.
- Never switch `io.github.libxposed:api` to `implementation`; it must stay `compileOnly`.

## Verification status (2026-12-27)
- v1.2 core verified on device: live `show_seconds`, `time_format`, `am_pm` updates; screenshots/logs; Restart System UI changed SystemUI PID (`19557`→`9155`, later `4684`→`22779`), kernel uptime continued, no reboot/loop, prefs persisted across process restart.
- v0.1.0 pre-release (previously labeled 1.3.0 before the version-naming update) polished UI built, installed and verified:
  - Screenshots inspected: header/glass cards/live preview/segmented selectors/custom toggle/custom dialog/footer; fonts render correctly.
  - Soft reboot loaded final polished build into SystemUI (prefs loaded, both hooks installed, seconds tick applied). Live pref updates observed in SystemUI logs for all format/marker/toggle combinations; defaults restored: `show_seconds=true time_format=system am_pm=auto`.
  - After updating the module APK, the already-running SystemUI process can stop seeing remote-pref writes until SystemUI restarts (observed twice). `Restart System UI` button itself needs the pref write to arrive; if the stale connection blocks it, run the approved soft-reboot command (or reload SystemUI) once. Fresh SystemUI process reconnects to remote prefs and the button works normally.
  - Note: shortly after the final soft reboot, under very high post-boot load (load avg ~68), an `ANR in com.android.systemui` occurred for `[Gesture Monitor] edge-swipe`; the user closed it, SystemUI respawned (PID 31881), module loaded normally and live prefs continued working. Keep this in mind if `adb devices`/focus looks odd right after soft reboot; wait for boot_completed=1 and SystemUI to settle.

## Device testing notes
- Full `adb logcat -d` can hang in this environment; use bounded `adb logcat -d -t N` or tag filters (`-s LSPosedFramework`) with a `timeout`.
- Screen timeout is short; wake/unlock (`input keyevent KEYCODE_WAKEUP`, swipe up) before taps/screenshots. `screencap` can be black if the screen turned off.
- Use `uiautomator dump` to get exact bounds for controls; screenshots are 1080×2340.
- Expected module log lines: `loaded in process=...`, `SystemUI ready ...`, `preferences ready: ...`, `hooked ...QSClockIndicatorView#notifyTimeChanged...`, `prefs updated: ...`, `seconds applied (first successful tick)`, `screen off: pausing seconds tick`, `restart requested from settings (id=...)`.

## Optional future work
- Include license files inside APK assets (currently in project `licenses/`).
- Additional clocks (QS header/lockscreen/AOD) — research-gated on device before any hook.
- libxposed hot-reload lifecycle (`onHotReloaded`) / `autoHotReload` if requested.
- Shared module version/help UI, preview AM/PM auto matching One UI's internal `amPmMode` if observable.
