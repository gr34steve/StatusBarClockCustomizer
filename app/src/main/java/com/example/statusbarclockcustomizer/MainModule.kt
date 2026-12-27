package com.example.statusbarclockcustomizer

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.util.Log
import android.widget.TextView
import io.github.libxposed.api.XposedInterface.ExceptionMode
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * StatusBar Clock Customizer
 *
 * Features in SystemUI:
 *  - Show seconds in the status-bar clock (optional, live toggle).
 *  - Choose 12-hour / 24-hour / system time format and AM/PM marker mode.
 *  - Restart the SystemUI process on request from the Settings app (no full reboot).
 *
 * Modern libxposed API (101/102) entry point: no-arg constructor + onModuleLoaded().
 * The class name is listed in META-INF/xposed/java_init.list.
 *
 * Targets:
 *  - Samsung One UI (Android 17): QSClockIndicatorView#notifyTimeChanged(QSClockBellSound)
 *    (the status-bar clock defined in status_bar.xml on One UI).
 *  - AOSP fallback: Clock#updateClock().
 *
 * Hardening:
 *  - Preserves One UI's QuickStar date prefix/separator and AM/PM clock mode by only
 *    replacing the time portion inside the text One UI produced.
 *  - Ticks only while the screen is interactive; when the screen turns on, One UI's
 *    QSClockBellTower re-notifies the view and ticking resumes automatically.
 *  - Skips updating the clock while the view is not shown (e.g. hidden status bar).
 */
class MainModule : XposedModule() {

    /** Current settings; defaults preserve the original "show seconds" behavior. */
    @Volatile
    private var showSeconds = true

    @Volatile
    private var timeFormat = ClockPrefs.FORMAT_SYSTEM

    @Volatile
    private var amPmPref = ClockPrefs.AM_PM_AUTO

    /** Remote preferences from the Settings UI; null if unavailable (defaults stay active). */
    private var remotePrefs: SharedPreferences? = null

    /** Last handled SystemUI restart request id; prevents restart loops after respawn. */
    @Volatile
    private var lastRestartRequest = 0L

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    /** Live clock views, held weakly so SystemUI views can be collected normally. */
    private val trackedClocks = HashSet<WeakReference<TextView>>()

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null ||
            key == ClockPrefs.KEY_SHOW_SECONDS ||
            key == ClockPrefs.KEY_TIME_FORMAT ||
            key == ClockPrefs.KEY_AM_PM ||
            key == ClockPrefs.KEY_RESTART_SYSTEM_UI
        ) {
            refreshPreferences()
        }
    }

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        log(
            Log.INFO, TAG,
            "loaded in process=${param.processName}, framework=$frameworkName($frameworkVersionCode), api=$apiVersion"
        )
    }

    override fun onPackageReady(param: PackageReadyParam) {
        // Safety guard: only act inside System UI (also declared in scope.list).
        if (param.packageName != SYSTEM_UI_PACKAGE) return

        log(Log.INFO, TAG, "SystemUI ready (isFirstPackage=${param.isFirstPackage})")
        initializePreferences()
        installOneUiClockHook(param.classLoader)
        installAospClockHook(param.classLoader)
    }

    /**
     * Connect to the remote preferences shared with MainActivity (Settings UI).
     * Failure is non-fatal: defaults keep the original "show seconds" behavior.
     */
    @Synchronized
    private fun initializePreferences() {
        try {
            val prefs = getRemotePreferences(ClockPrefs.GROUP)
            remotePrefs = prefs
            showSeconds = readBooleanPref(prefs, ClockPrefs.KEY_SHOW_SECONDS, true)
            timeFormat = ClockPrefs.normalizeFormat(
                readStringPref(prefs, ClockPrefs.KEY_TIME_FORMAT, ClockPrefs.FORMAT_SYSTEM)
            )
            amPmPref = ClockPrefs.normalizeAmPm(
                readStringPref(prefs, ClockPrefs.KEY_AM_PM, ClockPrefs.AM_PM_AUTO)
            )
            // An old request from a previous session must never trigger another restart.
            lastRestartRequest = readLongPref(prefs, ClockPrefs.KEY_RESTART_SYSTEM_UI, 0L)
            try {
                prefs.registerOnSharedPreferenceChangeListener(prefsListener)
            } catch (t: Throwable) {
                log(
                    Log.WARN, TAG,
                    "remote preferences listener unavailable: ${t.javaClass.name}: ${t.message}"
                )
            }
            log(
                Log.INFO, TAG,
                "preferences ready: show_seconds=$showSeconds time_format=$timeFormat " +
                    "am_pm=$amPmPref restart_request=$lastRestartRequest"
            )
        } catch (t: Throwable) {
            log(
                Log.WARN, TAG,
                "remote preferences unavailable; using defaults: " +
                    "${t.javaClass.name}: ${t.message}"
            )
        }
    }

    /**
     * Re-read all module preferences and apply any change. Called from the preference
     * listener and defensively from the hook/tick paths in case a framework misses a callback.
     */
    @Synchronized
    private fun refreshPreferences() {
        val prefs = remotePrefs ?: return
        val newShowSeconds = readBooleanPref(prefs, ClockPrefs.KEY_SHOW_SECONDS, true)
        val newTimeFormat = ClockPrefs.normalizeFormat(
            readStringPref(prefs, ClockPrefs.KEY_TIME_FORMAT, ClockPrefs.FORMAT_SYSTEM)
        )
        val newAmPmPref = ClockPrefs.normalizeAmPm(
            readStringPref(prefs, ClockPrefs.KEY_AM_PM, ClockPrefs.AM_PM_AUTO)
        )
        val newRestartRequest = readLongPref(prefs, ClockPrefs.KEY_RESTART_SYSTEM_UI, 0L)

        var visualChanged = false
        var restartRequested = false

        if (newShowSeconds != showSeconds) {
            showSeconds = newShowSeconds
            visualChanged = true
        }
        if (newTimeFormat != timeFormat) {
            timeFormat = newTimeFormat
            visualChanged = true
        }
        if (newAmPmPref != amPmPref) {
            amPmPref = newAmPmPref
            visualChanged = true
        }
        // Only a new, strictly increasing positive request triggers a restart. This ignores
        // stale values delivered on startup and can never cause a restart loop.
        if (newRestartRequest > lastRestartRequest) {
            lastRestartRequest = newRestartRequest
            restartRequested = true
        }

        if (visualChanged) {
            log(
                Log.INFO, TAG,
                "prefs updated: show_seconds=$showSeconds time_format=$timeFormat am_pm=$amPmPref"
            )
            applyCurrentSettingsToLiveClocks()
        }
        if (restartRequested) {
            requestSystemUiRestart()
        }
    }

    /**
     * Restart only the SystemUI process. system_server respawns SystemUI because it is a
     * persistent system service; this is not a device reboot and needs no root changes.
     */
    private fun requestSystemUiRestart() {
        log(
            Log.INFO, TAG,
            "restart requested from settings (id=$lastRestartRequest); restarting SystemUI process"
        )
        mainHandler.postDelayed({
            try {
                Process.killProcess(Process.myPid())
            } catch (t: Throwable) {
                log(Log.ERROR, TAG, "failed to restart SystemUI process", t)
            }
        }, RESTART_DELAY_MS)
    }

    private fun hasFormatOverride(): Boolean {
        return timeFormat != ClockPrefs.FORMAT_SYSTEM || amPmPref != ClockPrefs.AM_PM_AUTO
    }

    private fun applyCurrentSettingsToLiveClocks() {
        for (clock in liveClocks()) {
            clock.post {
                try {
                    applySettingsToClock(clock)
                } catch (t: Throwable) {
                    if (hookErrorLogged.compareAndSet(false, true)) {
                        log(Log.ERROR, TAG, "applying updated settings failed", t)
                    }
                }
            }
        }
    }

    /** Apply the current show-seconds + format settings to a tracked clock on the main thread. */
    private fun applySettingsToClock(clock: TextView) {
        if (!clock.isAttachedToWindow) return
        val state = clock.getTag(R.id.clock_display_state) as? ClockDisplayState
        if (state != null) {
            applyOneUiState(clock, state, includeSeconds = showSeconds)
        } else {
            applySeconds(clock, includeSeconds = showSeconds)
        }
        if (showSeconds) {
            scheduleNextTick(clock)
        } else {
            stopTicking(clock)
        }
    }

    private fun trackClock(clock: TextView) {
        synchronized(trackedClocks) {
            val iterator = trackedClocks.iterator()
            while (iterator.hasNext()) {
                val existing = iterator.next().get()
                if (existing == null) {
                    iterator.remove()
                } else if (existing === clock) {
                    return
                }
            }
            trackedClocks.add(WeakReference(clock))
        }
    }

    private fun liveClocks(): List<TextView> {
        val result = ArrayList<TextView>()
        synchronized(trackedClocks) {
            val iterator = trackedClocks.iterator()
            while (iterator.hasNext()) {
                val clock = iterator.next().get()
                if (clock == null) {
                    iterator.remove()
                } else {
                    result.add(clock)
                }
            }
        }
        return result
    }

    /**
     * Samsung One UI status-bar clock.
     * In One UI Android 17 status_bar.xml uses QSClockIndicatorView (a TextView subclass);
     * QSClockBellTower pushes updates to it via notifyTimeChanged(QSClockBellSound).
     */
    private fun installOneUiClockHook(classLoader: ClassLoader) {
        val clockClassName = "com.android.systemui.statusbar.policy.QSClockIndicatorView"
        val bellSoundClassName = "com.android.systemui.statusbar.policy.QSClockBellSound"
        val label = "$clockClassName#notifyTimeChanged"
        try {
            val clockClass = Class.forName(clockClassName, false, classLoader)
            val bellSoundClass = Class.forName(bellSoundClassName, false, classLoader)
            val notifyTimeChanged = clockClass.getDeclaredMethod("notifyTimeChanged", bellSoundClass)
            installOneUiMethodHook(label, notifyTimeChanged)
        } catch (t: ClassNotFoundException) {
            // Expected on AOSP-based ROMs; the AOSP fallback below will be used instead.
            log(Log.INFO, TAG, "One UI clock hook skipped (class not found): ${t.message}")
        } catch (t: Throwable) {
            // Never crash SystemUI. Log the reason so we can adapt if One UI changes.
            log(Log.ERROR, TAG, "failed to hook One UI $label: ${t.javaClass.name}: ${t.message}", t)
        }
    }

    /** AOSP status-bar clock view (fallback for non-One UI builds). */
    private fun installAospClockHook(classLoader: ClassLoader) {
        val clockClassName = "com.android.systemui.statusbar.policy.Clock"
        val label = "$clockClassName#updateClock"
        try {
            val clockClass = Class.forName(clockClassName, false, classLoader)
            val updateClock = clockClass.getDeclaredMethod("updateClock")
            installAospMethodHook(label, updateClock)
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "failed to hook AOSP $label: ${t.javaClass.name}: ${t.message}", t)
        }
    }

    private fun installOneUiMethodHook(label: String, method: Method) {
        try {
            hook(method)
                .setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val callIndex = clockMethodCalls.incrementAndGet()
                    if (callIndex <= 5) {
                        log(
                            Log.INFO, TAG,
                            "$label call #$callIndex this=${chain.thisObject?.javaClass?.name}"
                        )
                    }
                    try {
                        chain.proceed()
                    } catch (t: Throwable) {
                        log(Log.ERROR, TAG, "$label proceed() threw", t)
                        throw t
                    }
                    onOneUiClockUpdated(label, chain.thisObject, callIndex)
                    null // void method: return value is ignored
                }

            log(
                Log.INFO, TAG,
                "hooked $label(${method.parameterTypes.joinToString { it.simpleName }}) " +
                    "(declaringClass=${method.declaringClass.name}, modifiers=${method.modifiers}, " +
                    "paramCount=${method.parameterCount})"
            )
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "failed to hook $label: ${t.javaClass.name}: ${t.message}", t)
        }
    }

    private fun installAospMethodHook(label: String, method: Method) {
        try {
            hook(method)
                .setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val callIndex = clockMethodCalls.incrementAndGet()
                    if (callIndex <= 5) {
                        log(
                            Log.INFO, TAG,
                            "$label call #$callIndex this=${chain.thisObject?.javaClass?.name}"
                        )
                    }
                    try {
                        chain.proceed()
                    } catch (t: Throwable) {
                        log(Log.ERROR, TAG, "$label proceed() threw", t)
                        throw t
                    }
                    onAospClockUpdated(label, chain.thisObject, callIndex)
                    null // void method: return value is ignored
                }

            log(
                Log.INFO, TAG,
                "hooked $label(${method.parameterTypes.joinToString { it.simpleName }}) " +
                    "(declaringClass=${method.declaringClass.name}, modifiers=${method.modifiers}, " +
                    "paramCount=${method.parameterCount})"
            )
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "failed to hook $label: ${t.javaClass.name}: ${t.message}", t)
        }
    }

    /**
     * Called right after One UI's notifyTimeChanged() has set the final text, which may be
     * "date + separator + time" (QuickStar date) and may use the AM/PM variant.
     * We keep that composition and only swap in our formatted time string.
     */
    private fun onOneUiClockUpdated(label: String, target: Any?, callIndex: Int) {
        val clock = target as? TextView
        if (clock == null) {
            if (callIndex <= 5) {
                log(
                    Log.WARN, TAG,
                    "$label thisObject is not a TextView: ${target?.javaClass?.name}"
                )
            }
            return
        }
        try {
            refreshPreferences()
            trackClock(clock)

            val rawTextBefore = clock.text?.toString()
            val state = buildOneUiDisplayState(clock)
            clock.setTag(R.id.clock_display_state, state)

            if (!showSeconds && !hasFormatOverride()) {
                // Leave One UI's normal no-seconds text untouched and stop our ticker.
                stopTicking(clock)
                return
            }

            if (state != null) {
                applyOneUiState(clock, state, includeSeconds = showSeconds)
            } else {
                // Fallback: couldn't identify the time portion; use the whole-text formatter.
                applySeconds(clock, includeSeconds = showSeconds)
                if (stateFallbackLogged.compareAndSet(false, true)) {
                    log(
                        Log.WARN, TAG,
                        "$label could not locate time portion; using full-text fallback"
                    )
                }
            }
            if (firstUpdateDetailsLogged.compareAndSet(false, true)) {
                log(
                    Log.INFO, TAG,
                    "$label before='$rawTextBefore' after='${clock.text}' " +
                        "desc='${clock.contentDescription}' amPmMode=${state?.amPmMode} " +
                        "showSeconds=$showSeconds timeFormat=$timeFormat amPm=$amPmPref"
                )
            }
            if (showSeconds) {
                scheduleNextTick(clock)
                if (loggedFirstSuccess.compareAndSet(false, true)) {
                    log(Log.INFO, TAG, "seconds applied (first successful tick) via $label")
                }
            } else {
                stopTicking(clock)
            }
        } catch (t: Throwable) {
            if (hookErrorLogged.compareAndSet(false, true)) {
                log(Log.ERROR, TAG, "$label apply/schedule failed", t)
            }
        }
    }

    /**
     * Extract the date prefix/suffix around the time from the text One UI just set.
     * Returns null if the current time string cannot be matched (then caller falls back).
     */
    private fun buildOneUiDisplayState(clock: TextView): ClockDisplayState? {
        val rawText = clock.text?.toString().orEmpty()
        if (rawText.isEmpty()) return null

        val bellSound = readField(clock, "lastQSClockBellSound") ?: return null
        val timeText = readStringField(bellSound, "TimeText").orEmpty()
        val timeContentDesc = readStringField(bellSound, "TimeContentDescription").orEmpty()

        // Try the longer candidate first: when AM/PM clock mode is on, One UI displays
        // TimeContentDescription (e.g. "1:23 PM") instead of TimeText ("1:23").
        val candidates = listOf(timeContentDesc, timeText)
            .filter { it.isNotEmpty() }
            .sortedByDescending { it.length }

        val matched = candidates.firstOrNull { rawText.contains(it) } ?: return null
        val amPmMode = timeContentDesc.isNotEmpty() &&
            timeContentDesc != timeText &&
            matched == timeContentDesc
        val matchIndex = rawText.indexOf(matched)
        val textPrefix = rawText.substring(0, matchIndex)
        val textSuffix = rawText.substring(matchIndex + matched.length)

        var descPrefix: String? = null
        var descSuffix: String? = null
        val rawDesc = clock.contentDescription?.toString().orEmpty()
        if (rawDesc.isNotEmpty()) {
            val descCandidates = listOf(timeContentDesc, timeText)
                .filter { it.isNotEmpty() }
                .sortedByDescending { it.length }
            val descMatched = descCandidates.firstOrNull { rawDesc.contains(it) }
            if (descMatched != null) {
                val i = rawDesc.indexOf(descMatched)
                descPrefix = rawDesc.substring(0, i)
                descSuffix = rawDesc.substring(i + descMatched.length)
            }
        }

        return ClockDisplayState(
            textPrefix = textPrefix,
            textSuffix = textSuffix,
            descPrefix = descPrefix,
            descSuffix = descSuffix,
            amPmMode = amPmMode
        )
    }

    private fun applyOneUiState(clock: TextView, state: ClockDisplayState, includeSeconds: Boolean) {
        val displayTime = ClockFormatter.formatTime(
            context = clock.context,
            timeFormat = timeFormat,
            amPmPref = amPmPref,
            includeSeconds = includeSeconds,
            oneUiAmPmMode = state.amPmMode,
            forAccessibility = false
        )
        val newText = state.textPrefix + displayTime + state.textSuffix
        if (clock.text?.toString() != newText) {
            clock.text = newText
        }

        val descPrefix = state.descPrefix
        val descSuffix = state.descSuffix
        if (descPrefix != null && descSuffix != null) {
            // Content description keeps a clear AM/PM form for accessibility in 12-hour mode.
            val descTime = ClockFormatter.formatTime(
                context = clock.context,
                timeFormat = timeFormat,
                amPmPref = amPmPref,
                includeSeconds = includeSeconds,
                oneUiAmPmMode = true,
                forAccessibility = true
            )
            val newDesc = descPrefix + descTime + descSuffix
            if (clock.contentDescription?.toString() != newDesc) {
                clock.contentDescription = newDesc
            }
        }
    }

    private fun stopTicking(clock: TextView) {
        val existing = clock.getTag(R.id.seconds_tick_runnable) as? Runnable
        if (existing != null) {
            clock.removeCallbacks(existing)
        }
    }

    private fun onAospClockUpdated(label: String, target: Any?, callIndex: Int) {
        val clock = target as? TextView
        if (clock == null) {
            if (callIndex <= 5) {
                log(
                    Log.WARN, TAG,
                    "$label thisObject is not a TextView: ${target?.javaClass?.name}"
                )
            }
            return
        }
        try {
            refreshPreferences()
            trackClock(clock)
            clock.setTag(R.id.clock_display_state, null)
            if (!showSeconds && !hasFormatOverride()) {
                stopTicking(clock)
                return
            }
            applySeconds(clock, includeSeconds = showSeconds)
            if (showSeconds) {
                scheduleNextTick(clock)
                if (loggedFirstSuccess.compareAndSet(false, true)) {
                    log(Log.INFO, TAG, "seconds applied (first successful tick) via $label")
                }
            } else {
                stopTicking(clock)
            }
        } catch (t: Throwable) {
            if (hookErrorLogged.compareAndSet(false, true)) {
                log(Log.ERROR, TAG, "$label apply/schedule failed", t)
            }
        }
    }

    private fun applySeconds(clock: TextView, includeSeconds: Boolean) {
        val formatted = ClockFormatter.formatTime(
            context = clock.context,
            timeFormat = timeFormat,
            amPmPref = amPmPref,
            includeSeconds = includeSeconds,
            oneUiAmPmMode = true,
            forAccessibility = false
        )
        if (clock.text?.toString() != formatted) {
            clock.text = formatted
        }
        val description = ClockFormatter.formatTime(
            context = clock.context,
            timeFormat = timeFormat,
            amPmPref = amPmPref,
            includeSeconds = includeSeconds,
            oneUiAmPmMode = true,
            forAccessibility = true
        )
        if (clock.contentDescription?.toString() != description) {
            clock.contentDescription = description
        }
    }

    private fun scheduleNextTick(clock: TextView) {
        if (!clock.isAttachedToWindow) return
        if (!showSeconds) {
            stopTicking(clock)
            return
        }

        val existing = clock.getTag(R.id.seconds_tick_runnable) as? Runnable
        val tick = existing ?: object : Runnable {
            override fun run() {
                if (!clock.isAttachedToWindow) return
                refreshPreferences()
                if (!showSeconds) {
                    // Preference listener normally handles this; restore defensively.
                    try {
                        applySettingsToClock(clock)
                    } catch (_: Throwable) {
                    }
                    return
                }
                if (!isScreenInteractive(clock)) {
                    // Screen is off: stop ticking. One UI's QSClockBellTower re-notifies on
                    // screen-on (via ScreenLifecycle), which calls scheduleNextTick again.
                    if (screenPauseLogged.compareAndSet(false, true)) {
                        log(Log.INFO, TAG, "screen off: pausing seconds tick")
                    }
                    return
                }
                if (clock.isShown) {
                    try {
                        val state = clock.getTag(R.id.clock_display_state) as? ClockDisplayState
                        if (state != null) {
                            applyOneUiState(clock, state, includeSeconds = true)
                        } else {
                            applySeconds(clock, includeSeconds = true)
                        }
                    } catch (t: Throwable) {
                        if (hookErrorLogged.compareAndSet(false, true)) {
                            log(Log.ERROR, TAG, "seconds tick failed", t)
                        }
                    }
                }
                // Align to the next whole second so the seconds digit changes crisply.
                val delay = 1000L - (System.currentTimeMillis() % 1000L)
                clock.postDelayed(this, delay.coerceIn(100L, 1000L))
            }
        }.also { clock.setTag(R.id.seconds_tick_runnable, it) }

        // Avoid piling up runnables when the clock update method is called more than once.
        clock.removeCallbacks(tick)
        if (!isScreenInteractive(clock)) return
        val delay = 1000L - (System.currentTimeMillis() % 1000L)
        clock.postDelayed(tick, delay.coerceIn(100L, 1000L))
    }

    private fun isScreenInteractive(clock: TextView): Boolean {
        val pm = clock.context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return true
        return pm.isInteractive
    }

    private fun readBooleanPref(prefs: SharedPreferences, key: String, def: Boolean): Boolean {
        return try {
            prefs.getBoolean(key, def)
        } catch (_: Throwable) {
            val value = try {
                prefs.all[key]
            } catch (_: Throwable) {
                null
            }
            when (value) {
                is Boolean -> value
                is String -> value.toBooleanStrictOrNull() ?: def
                else -> def
            }
        }
    }

    private fun readStringPref(prefs: SharedPreferences, key: String, def: String): String {
        return try {
            prefs.getString(key, def) ?: def
        } catch (_: Throwable) {
            try {
                prefs.all[key] as? String ?: def
            } catch (_: Throwable) {
                def
            }
        }
    }

    private fun readLongPref(prefs: SharedPreferences, key: String, def: Long): Long {
        return try {
            prefs.getLong(key, def)
        } catch (_: Throwable) {
            val value = try {
                prefs.all[key]
            } catch (_: Throwable) {
                null
            }
            when (value) {
                is Number -> value.toLong()
                is String -> value.toLongOrNull() ?: def
                else -> def
            }
        }
    }

    private fun readField(obj: Any, name: String): Any? {
        return try {
            obj.javaClass.getField(name).get(obj)
        } catch (_: Throwable) {
            null
        }
    }

    private fun readStringField(obj: Any, name: String): String? {
        return readField(obj, name) as? String
    }

    /** Date prefix/suffix captured from One UI's current composition around the time text. */
    private class ClockDisplayState(
        val textPrefix: String,
        val textSuffix: String,
        val descPrefix: String?,
        val descSuffix: String?,
        val amPmMode: Boolean
    )

    companion object {
        private const val TAG = "StatusBarClockCustomizer"
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private const val RESTART_DELAY_MS = 400L
        private val loggedFirstSuccess = AtomicBoolean(false)
        private val clockMethodCalls = AtomicInteger(0)
        private val hookErrorLogged = AtomicBoolean(false)
        private val stateFallbackLogged = AtomicBoolean(false)
        private val firstUpdateDetailsLogged = AtomicBoolean(false)
        private val screenPauseLogged = AtomicBoolean(false)
    }
}
