# StatusBar Clock Customizer — Task Tracker & Backup

> Canonical task file. Updated by the AI agent after every meaningful step.
> Mirrored to `/home/steve/.opencode/plan/task.md`.
> Last updated: 2026-12-28

## Safety / operating rules (do not violate)

- Only target package: `com.android.systemui`.
- Do **not** change phone files/settings that affect device behavior (no editing `/data` configs, no system prop changes, no disabling packages, no toggling KernelSU/root settings without asking).
- Installing/updating this module APK via `adb install -r` and testing it is authorized.
- **User policy (2026-12-27, updated): NEVER do a full reboot.** No `adb reboot`, no `reboot`. Soft reboot is allowed ONLY through `adb shell /system/bin/su -c "ksud soft-reboot"` after verifying ADB connectivity and waiting for ADB to reconnect. Never modify KernelSU/root configuration automatically; if the command fails, report the exact error and stop.
- Keep changes focused; log clearly under tag `StatusBarClockCustomizer`.

## Device / environment check (2026-12-27 14:25–14:46)

- ADB: **connected** — `RZGL11Q15PM` (SM-A566B, Android 17, SDK 37).
- Module installed now: `com.example.statusbarclockcustomizer` **v1.1.0 (versionCode 2)**, lastUpdate 14:43:22. Previous v1.0.0/v1.3 hook is still what SystemUI has in memory until the user manually reloads/reboots.
- LSPosed: active — `zygisk_lsposed`; manager `org.lsposed.corepatch` v1.1, framework LSPosed v2.2.3.
- Root findings (deferred; no phone settings changed):
  - `adb shell su` / `/system/bin/su` unavailable; `/data/adb/ksud` permission denied from shell; `adb root` rejected (production build).
  - DirtyFrag reports **Rooted**; KernelSU manager (`me.weishu.kernelsu`, `samsung-v2.2`, LKM/jailbreak mode) is **Working** with root processes.
  - KernelSU sucompat only intercepts `su` for allowed UIDs; shell uid 2000 is not allowed because `allow_shell` is off. Manager has hidden "Always grant Root to Shell"/ADB Root toggles. **Do not change these** unless user asks.

## Implemented this session (Feature A — Settings UI + show-seconds toggle)

- Toolchain upgraded to match official `libxposed/example` because `io.github.libxposed:service:102.0.0` requires compileSdk 37:
  - AGP `8.7.3` → `9.2.1`; Gradle wrapper `8.9` → `9.5.1`; compileSdk/targetSdk? compileSdk 37 (targetSdk still 35); removed separate Kotlin Android plugin (AGP 9 built-in Kotlin).
  - Added `libxposed-service = 102.0.0` (`io.github.libxposed:service`) as `implementation`; `libxposed-api` remains `compileOnly`.
- Added `StatusBarClockApp.kt`: `Application` + `XposedServiceHelper.OnServiceListener`, exposes `service` and listener registration.
- Added `MainActivity.kt` + `res/layout/activity_main.xml`:
  - Launcher Settings screen showing LSPosed connection status and a "Show seconds in status bar clock" `Switch`.
  - Uses remote prefs group `statusbar_clock`, key `show_seconds` (default true) via `XposedService.getRemotePreferences`.
  - Handles service connect/disconnect and preference change listener.
- Manifest: application `android:name=".StatusBarClockApp"`, exported launcher `MainActivity`, merged `io.github.libxposed.service.XposedProvider` (authority `com.example.statusbarclockcustomizer.XposedService`).
- Updated `strings.xml`, ids unchanged; versionCode 2 / versionName 1.1.0.
- Updated `MainModule.kt`:
  - Reads `getRemotePreferences("statusbar_clock").getBoolean("show_seconds", true)` in `onPackageReady`; failure logs warning and defaults to true.
  - Registers `OnSharedPreferenceChangeListener` + refreshes value defensively in hook/tick paths.
  - Weakly tracks live clock `TextView`s. On pref change, posts to main thread: OFF stops ticker and restores no-seconds time preserving One UI date prefix/suffix + AM/PM mode (or plain AOSP time); ON re-applies seconds and reschedules tick.
  - Formatting helper now supports `includeSeconds=false` using `Hm`/`hm` skeletons.

## Verification status

- [x] `./gradlew :app:assembleDebug` → **BUILD SUCCESSFUL** (Gradle 9.5.1, AGP 9.2.1, JDK 17).
- [x] APK `app/build/outputs/apk/debug/app-debug.apk` (1,123,533 bytes) contains `META-INF/xposed/{java_init.list,module.prop,scope.list}`, app manifest with launcher activity + XposedProvider.
- [x] Installed via `adb install -r` → Success; package reports v1.1.0 / versionCode 2.
- [x] Launched `MainActivity` on device:
  - Status shows **"Connected to LSPosed (LSPosed, API 102)"**.
  - Switch enabled & default checked=true.
  - Tapped OFF → checked=false; force-stopped & relaunched → status still connected, checked=false persisted.
  - Tapped back ON → checked=true (restored default state).
- [x] **Soft-reboot workflow tested (2026-12-27 14:47):** preflight `adb devices` showed `RZGL11Q15PM device`; ran exact command `adb shell /system/bin/su -c "ksud soft-reboot"` (exit 0); ADB briefly disconnected; waited and verified reconnect; final `adb devices` shows `RZGL11Q15PM device`. Kernel uptime stayed 3423s while zygote/system_server/SurfaceFlinger/SystemUI got new PIDs (userspace soft reload, not a full reboot).
- [x] **v1.1 verified live after soft reboot (2026-12-27 14:48–14:50):** v1.1 module loaded in SystemUI; logs show prefs loaded, both clock hooks installed, live pref updates (`show_seconds changed to true/false/true`), `seconds applied (first successful tick)`, and `screen off: pausing seconds tick`. Live toggle path confirmed working in SystemUI logs.

## UPDATE v1.2 PLAN (user-approved 2026-12-27)

User requested: execute this update plan, test everything on device, then polish the app UI with nice animations, nice fonts, and a nice UI. Also record the plan in this file.

### v1.2 Step 1 — Verify current v1.1
- [x] Confirm v1.1 loaded after soft reboot and live toggle works via SystemUI logs (done, see above).

### v1.2 Step 2 — “Restart System UI” button — DONE & TESTED
- [x] Settings UI: Restart System UI button + confirmation dialog; disabled when LSPosed service disconnected.
- [x] On confirm: writes increasing timestamp to remote pref `statusbar_clock/restart_systemui` (long).
- [x] MainModule: records initial value at startup (no loop), triggers only on strictly greater positive value, logs and kills only SystemUI (`Process.killProcess(Process.myPid())`) after 400 ms; system_server respawns it.
- [x] Device test 15:01:53: SystemUI PID `19557` → `9155` (~1 s), new process loaded prefs with `restart_request=1798376513058` and stayed stable (no loop), kernel uptime naturally advanced 4266→4295 s (no reboot), ADB stayed connected, status bar returned with configured format.

### v1.2 Step 3 — Clock format customization (Feature B) — DONE & TESTED
- [x] Settings options (defaults preserve original behavior):
  - Time format: `System default` / `24-hour` / `12-hour` → pref `time_format` = `system` / `24h` / `12h`.
  - AM/PM marker: `Auto` / `Show` / `Hide` → pref `am_pm` = `auto` / `show` / `hide` (disabled/dimmed in 24-hour mode).
- [x] Shared `ClockPrefs` + `ClockFormatter`; MainModule applies chosen format to clock text + accessibility description, preserves One UI QuickStar date prefix/suffix, keeps no-seconds path consistent, applies changes live to tracked clocks.
- [x] Device tests (screenshots inspected):
  - System 24h + seconds on → `15:00:50` with `time_format=24h`, AM/PM controls disabled.
  - 12h + Auto + seconds → `3:00:22` (status bar changed live from 24h).
  - 12h + Always show → `3:00:36 PM`.
  - 12h + Never show → `3:03:00`.
  - Show seconds off (24h) → `15:01`; show seconds off + 12h + Always show → `3:01 PM`; show seconds back on → `3:01:xx PM`. All via live pref updates logged as `prefs updated: ...` in SystemUI.
  - Preferences persisted across SystemUI process restart (new PID loaded `show_seconds=true time_format=12h am_pm=show`).

### v1.3.0 Step 4 — UI polish — DONE & TESTED (versionCode 4 / versionName 1.3.0)
- [x] Modern themed Settings UI: animated `AuroraBackgroundView`, glass-style cards, live ticking preview with mode badge, connection status pill, edge-to-edge insets + top scrim.
- [x] Custom animated controls: `ToggleSwitch` with sliding/stretching thumb + gradient track, `SegmentedControl` with sliding gradient pill and label bounce, animated Restart System UI button + custom animated confirmation dialog (`dialog_restart.xml`) with dimmed backdrop, press feedback.
- [x] Typography: bundled variable fonts Outfit (UI) + JetBrains Mono (preview clock) under `res/font/`; weights via `Fonts.kt` and font-family XML; OFL license texts copied to project `licenses/`.
- [x] Motion: staggered entrance animations, selection animations, preview change animation, dialog enter/exit animations, status message fade; preview fixed at 42sp to avoid auto-size resize glitch.
- [x] Rebuilt, installed (`adb install -r` Success, versionCode 4 / versionName 1.3.0), tested on device:
  - Screenshots inspected: header, status pill "Connected · LSPosed API 102", preview card, toggle, segmented selectors, custom dialog, footer; fonts/colors/glass cards render correctly.
  - Dialog cancel/Restart verified; `Restart System UI` retested after fresh SystemUI: PID `4684` → `22779` (~5 s), new process loaded prefs with `restart_request=1798377426940`, no restart loop, kernel uptime advanced naturally, ADB stayed connected.
  - Live UI test: `12-hour` + `Show` updated preview and status bar to `3:16:35 PM` (prefs log `time_format=12h am_pm=show`); later live logs in final build (PID 31881, 15:28:38–49) showed all combinations applied live: `show_seconds=false/true`, `time_format=24h/12h/system`, `am_pm=auto/show/hide`, ending restored at defaults `show_seconds=true time_format=system am_pm=auto`.
  - Soft reboot (approved exact command) loaded final v1.3.0: SystemUI logs show `preferences ready`, both hooks installed, `seconds applied (first successful tick)`. Kernel uptime continued (no full reboot).
  - Note: soft reboot took ~98 s to settle this time under heavy load; shortly after boot an `ANR in com.android.systemui` for `[Gesture Monitor] edge-swipe` occurred (load avg ~68); user closed it and SystemUI respawned as PID 31881, module loaded normally and live prefs kept working.
  - Known LSPosed behavior observed twice: after replacing the module APK, the already-running SystemUI process's remote-prefs connection went stale until SystemUI restarted (button request itself didn't propagate until soft reboot). Fresh SystemUI reconnects and live updates work; documented in README/AGENTS.

### v1.2 Step 5 — Docs, tracker & final report — DONE
- [x] Update `AGENTS.md`, `README.md`, this file + mirror `/home/steve/.opencode/plan/task.md`.
- [x] Final `./gradlew :app:assembleDebug` → BUILD SUCCESSFUL; APK `app/build/outputs/apk/debug/app-debug.apk` (1,377,569 bytes), versionCode 4 / versionName 1.3.0, contains `META-INF/xposed/*` and bundled font resources.

### Deferred
- Feature C (QS/lockscreen/AOD extra clock surfaces) remains research-gated.
- Full device reboot never used; only approved KernelSU soft reboot command when needed.

## Phase history

- [x] Phase 0 — Task tracker + safety rules recorded.
- [x] Phase 1 — Device connection/root diagnosis (deferred; never reboot).
- [x] Phase 2 — Build & verify original v1.3 APK locally.
- [x] Phase 3 — Implement Feature A (Settings UI + toggle) and build.
- [x] Phase 4 — Install updated APK (no reboot) + verify Settings UI/service binding/pref persistence.
- [x] Phase 5 — On-device hook verification (seconds toggle live behavior) via approved KernelSU soft reboot.
- [x] Phase 6 — v1.2/v1.3 features (restart button, clock formats, UI polish, docs/report) implemented and verified on device.
- [ ] Future (optional) — Feature C (QS/lockscreen/AOD) research-gated; hot reload; license assets inside APK.

## New feature plan

### Feature A — Settings UI + toggles — IMPLEMENTED (pending live hook test)
- [x] Service dependency + toolchain upgrade.
- [x] App service binding + Settings activity/layout.
- [x] Remote prefs read/write + live preference listener in module.
- [x] Build, install (no reboot), verify UI/service/pref persistence.
- [ ] Verify live toggle in status-bar clock after user manually restarts SystemUI/reboots.
- [ ] Future toggle ideas: AM/PM display mode, date format, etc. (see Feature B).

### Feature B — Clock format customization — DONE
- [x] Options: `System` / `24-hour` / `12-hour` + AM/PM `Auto` / `Show` / `Hide` (disabled in 24h).
- [x] Implemented in `ClockFormatter` + `MainModule` for clock text, accessibility description, QuickStar prefix/suffix, and no-seconds path.
- [x] Remote pref keys added and tested live in 12h/24h + AM/PM combinations.

### Feature C — Extra clock surfaces (research-gated)
Goal: optionally show seconds in QS header, lockscreen, AOD.
- [ ] Inspect actual One UI Android 17 SystemUI classes/methods on-device before writing hooks.
- [ ] Implement only verified stable hooks; `ExceptionMode.PROTECTIVE` + guards.
- [ ] Test each surface independently for crashes/battery/refresh behavior.

### Feature D — Robustness / lifecycle / docs
- [ ] Add libxposed hot-reload support (`onHotReloading`/`onHotReloaded`, `autoHotReload=true` in module.prop if appropriate); confirm API 102 behavior first.
- [ ] Update `AGENTS.md` + `README.md` to current v1.1.0 code/toolchain/settings behavior.
- [ ] Final `./gradlew :app:assembleDebug` + APK metadata check.

## GitHub publishing & nightly releases — CONFIGURED, PUSHED & ACTIVE (2026-12-28)

- [x] Inspected existing repo/release state: `gr34steve/StatusBarClockCustomizer` is public; one commit `54f8c3f`; remote tag `v0.1.0`; one existing **pre-release** `StatusBarClockCustomizer v0.1.0` with debug APK; no workflows, no CHANGELOG, no stable releases.
- [x] Removed stray untracked file `BarClockCustomizer project` (ANSI `git show --stat` capture) with user approval.
- [x] Added `.github/workflows/nightly.yml`:
  - Triggers: daily `schedule` at `02:00 UTC` + `workflow_dispatch`.
  - `build` job: read-only `contents`, checkout pinned SHA, Temurin Java 17, Android SDK platform `android-37.0` + build-tools `36.0.0`, runs `./gradlew :app:assembleDebug :app:testDebugUnitTest`, verifies `META-INF/xposed/module.prop`, stages renamed APK + experimental release notes, uploads artifact.
  - `release` job: `needs: build`, `contents: write` only, duplicate guards (existing `nightly-YYYYMMDD` tag or existing nightly tag for same commit -> skip), creates pre-release `nightly-YYYYMMDD` via `gh release create --prerelease --target <sha>` with debug APK asset and notes (experimental warning, UTC date, commit, branch, version, SHA-256, run link).
  - Actions pinned to full commit SHAs; no signing keys/secrets used.
- [x] Added `CHANGELOG.md` (current 1.3.0 work + historical 0.1.0 pre-release).
- [x] Updated `README.md` with stable releases, nightly builds explanation, and manual trigger instructions.
- [x] Local verification: workflow YAML parsed/schema-checked with Python (triggers, permissions, pinned SHAs, `needs`, prerelease flag); all run blocks passed `bash -n`; APK verified at `app/build/outputs/apk/debug/app-debug.apk` (1,321,100 bytes, SHA-256 `c531711c97f57b5da93e8eaaa6e43beb21fafaf85ee156506550ba07a91dc07f`); metadata extraction and APK staging logic tested.
- [x] Added local JVM unit tests (JUnit 4.13.2, test-only): `app/src/test/java/com/example/statusbarclockcustomizer/ClockPrefsTest.kt` (4 tests) and `ClockFormatterTest.kt` (4 tests). `./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon --console=plain` -> `BUILD SUCCESSFUL`, 8 tests passed, 0 failures/skips; APK hash unchanged.
- [x] Changed repository default Actions workflow permissions from `write` to `read` (verified via GitHub API; new workflow explicitly requests `contents: write` only in release job).
- [x] User approved commit/push and adding tests (2026-12-28). Manual workflow trigger remains untriggered to avoid publishing during initial configuration.
- [x] Committed and pushed to `origin/main` as `7db4153`; verified **Nightly Release** workflow listed active (workflow ID `471387298`); no workflow runs triggered; only existing release remains `v0.1.0` pre-release.
- [x] Post-push verification: repository Actions default workflow permissions = `read`; `git status` clean and `main` matches `origin/main`.

## Version naming update — v0.1.0 pre-release; first stable release v1.0.0 (2026-12-28)

- [x] User policy confirmed: current version is **v0.1.0** and is **not** a stable release; the first stable release will be named **v1.0.0**.
- [x] Updated `app/build.gradle.kts`: `versionName` `"1.3.0"` -> `"0.1.0"`; kept `versionCode = 4` (monotonic, preserves update path over installed versionCode 4).
- [x] Updated `README.md`: current version shown as v0.1.0 pre-release; versioning policy added (`v0.x.y` pre-releases, first stable `v1.0.0`, then SemVer).
- [x] Updated `CHANGELOG.md`: consolidated former internal `1.3.0` entries under `[0.1.0]` pre-release; post-release workflow/test/version-naming changes under `[Unreleased]`.
- [x] Updated `AGENTS.md` current version/state/toolchain and historical verification wording to v0.1.0 pre-release.
- [x] Verification: `./gradlew :app:assembleDebug :app:testDebugUnitTest --no-daemon --console=plain` -> `BUILD SUCCESSFUL`; `aapt2 dump badging` confirms `versionCode='4' versionName='0.1.0'`; 8 unit tests passing; APK `app/build/outputs/apk/debug/app-debug.apk` 1,321,100 bytes, SHA-256 `bf2741707e8bb9158be4adbd0b35bc678edf84337f4777cd8b261736430df133`.
- [x] Existing GitHub release/tag `v0.1.0` left unchanged; no stable release created; no remote changes made.
- [ ] Pending user approval: commit and push version naming updates.

## Immediate next step
- Await approval to commit/push the version naming updates (`0.1.0` pre-release, first stable `1.0.0`); nightly workflow remains active and will use the new `versionName` on its next build. Keep never doing a full reboot.
