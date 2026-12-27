package com.example.statusbarclockcustomizer

import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.app.Activity
import android.app.Dialog
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.TextView
import io.github.libxposed.service.XposedService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Settings screen for the module.
 *
 * Preferences are stored through the LSPosed remote-preferences API so the same
 * values are visible to MainModule inside SystemUI.
 */
class MainActivity : Activity(), StatusBarClockApp.ServiceStateListener {

    private lateinit var root: View
    private lateinit var scrollView: View
    private lateinit var topScrim: View
    private lateinit var headerContent: View
    private lateinit var statusPill: View
    private lateinit var statusDot: View
    private lateinit var statusView: TextView
    private lateinit var statusHint: TextView
    private lateinit var previewCard: View
    private lateinit var liveDot: View
    private lateinit var previewModeBadge: TextView
    private lateinit var previewTime: TextView
    private lateinit var previewDate: TextView
    private lateinit var secondsCard: View
    private lateinit var showSecondsSwitch: ToggleSwitch
    private lateinit var formatCard: View
    private lateinit var timeFormatControl: SegmentedControl
    private lateinit var ampmCard: View
    private lateinit var amPmControl: SegmentedControl
    private lateinit var amPmHint: TextView
    private lateinit var restartCard: View
    private lateinit var restartButton: TextView
    private lateinit var actionStatus: TextView
    private lateinit var footerText: View

    private var currentPrefs: SharedPreferences? = null
    private var syncing = false
    private var entrancePlayed = false
    private var lastPreviewSignature = ""
    private var liveDotAnimator: ObjectAnimator? = null

    private val handler = Handler(Looper.getMainLooper())

    private val tickRunnable = object : Runnable {
        override fun run() {
            refreshPreview(animate = false)
            val now = System.currentTimeMillis()
            handler.postDelayed(this, 1000L - (now % 1000L) + 20L)
        }
    }

    private val prefsListener =
        SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == null ||
                key == ClockPrefs.KEY_SHOW_SECONDS ||
                key == ClockPrefs.KEY_TIME_FORMAT ||
                key == ClockPrefs.KEY_AM_PM
            ) {
                runOnUiThread {
                    if (!isDestroyed && prefs === currentPrefs) {
                        syncControlsFromPrefs(prefs)
                    }
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        entrancePlayed = savedInstanceState?.getBoolean(KEY_ENTRANCE_PLAYED, false) ?: false

        root = findViewById(android.R.id.content)
        scrollView = findViewById(R.id.scroll_view)
        topScrim = findViewById(R.id.top_scrim)
        headerContent = findViewById(R.id.header_content)
        statusPill = findViewById(R.id.status_pill)
        statusDot = findViewById(R.id.status_dot)
        statusView = findViewById(R.id.service_status)
        statusHint = findViewById(R.id.status_hint)
        previewCard = findViewById(R.id.preview_card)
        liveDot = findViewById(R.id.live_dot)
        previewModeBadge = findViewById(R.id.preview_mode_badge)
        previewTime = findViewById(R.id.preview_time)
        previewDate = findViewById(R.id.preview_date)
        secondsCard = findViewById(R.id.seconds_card)
        showSecondsSwitch = findViewById(R.id.show_seconds_switch)
        formatCard = findViewById(R.id.format_card)
        timeFormatControl = findViewById(R.id.time_format_control)
        ampmCard = findViewById(R.id.ampm_card)
        amPmControl = findViewById(R.id.am_pm_control)
        amPmHint = findViewById(R.id.am_pm_hint)
        restartCard = findViewById(R.id.restart_card)
        restartButton = findViewById(R.id.restart_systemui_button)
        actionStatus = findViewById(R.id.action_status)
        footerText = findViewById(R.id.footer_text)

        setupEdgeToEdge()
        setupControls()
        setupPreviewDot()
        prepareEntrance()
        refreshPreview(animate = false)
    }

    override fun onStart() {
        super.onStart()
        StatusBarClockApp.addServiceStateListener(this, true)
        handler.removeCallbacks(tickRunnable)
        handler.post(tickRunnable)
        liveDotAnimator?.start()
    }

    override fun onStop() {
        handler.removeCallbacks(tickRunnable)
        liveDotAnimator?.cancel()
        StatusBarClockApp.removeServiceStateListener(this)
        detachService()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_ENTRANCE_PLAYED, entrancePlayed)
    }

    override fun onServiceStateChanged(service: XposedService?) {
        runOnUiThread {
            if (isDestroyed) return@runOnUiThread
            attachService(service)
        }
    }

    // ---------------------------------------------------------------- layout

    @Suppress("DEPRECATION")
    private fun setupEdgeToEdge() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        root.setOnApplyWindowInsetsListener { _, insets ->
            val left: Int
            val top: Int
            val right: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                left = bars.left
                top = bars.top
                right = bars.right
                bottom = bars.bottom
            } else {
                left = insets.systemWindowInsetLeft
                top = insets.systemWindowInsetTop
                right = insets.systemWindowInsetRight
                bottom = insets.systemWindowInsetBottom
            }
            scrollView.setPadding(left, top, right, bottom)
            val scrimHeight = top + dp(12f).toInt()
            if (topScrim.layoutParams.height != scrimHeight) {
                topScrim.layoutParams = topScrim.layoutParams.apply {
                    height = scrimHeight
                }
            }
            insets
        }
        root.requestApplyInsets()
    }

    private fun prepareEntrance() {
        if (entrancePlayed) return
        val views = listOf(
            headerContent, statusPill, previewCard, secondsCard,
            formatCard, ampmCard, restartCard, footerText
        )
        for (view in views) {
            view.alpha = 0f
            view.translationY = dp(26f)
        }
        root.post { playEntrance(views) }
    }

    private fun playEntrance(views: List<View>) {
        if (entrancePlayed || isFinishing) return
        entrancePlayed = true
        val interpolator = PathInterpolator(0.2f, 0.85f, 0.25f, 1f)
        views.forEachIndexed { index, view ->
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(70L + index * 65L)
                .setDuration(520L)
                .setInterpolator(interpolator)
                .start()
        }
    }

    private fun setupControls() {
        showSecondsSwitch.setOnCheckedChangeListener { _, checked ->
            if (!syncing) {
                writeBoolean(ClockPrefs.KEY_SHOW_SECONDS, checked)
                refreshPreview(animate = true)
            }
        }

        timeFormatControl.setOptions(
            listOf(
                getString(R.string.time_format_system),
                getString(R.string.time_format_12h),
                getString(R.string.time_format_24h)
            ),
            selected = 0
        )
        timeFormatControl.setOnSelectionChangedListener { index ->
            if (!syncing) {
                val format = formatForIndex(index)
                writeString(ClockPrefs.KEY_TIME_FORMAT, format)
                updateAmPmEnabled(format, animate = true)
                refreshPreview(animate = true)
            }
        }

        amPmControl.setOptions(
            listOf(
                getString(R.string.am_pm_auto),
                getString(R.string.am_pm_show),
                getString(R.string.am_pm_hide)
            ),
            selected = 0
        )
        amPmControl.setOnSelectionChangedListener { index ->
            if (!syncing) {
                writeString(ClockPrefs.KEY_AM_PM, amPmForIndex(index))
                refreshPreview(animate = true)
            }
        }

        restartButton.addPressFeedback()
        restartButton.setOnClickListener {
            confirmRestartSystemUi()
        }
    }

    private fun setupPreviewDot() {
        liveDotAnimator = ObjectAnimator.ofFloat(liveDot, View.ALPHA, 1f, 0.3f).apply {
            duration = 900L
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
    }

    // ---------------------------------------------------------------- service

    private fun attachService(service: XposedService?) {
        detachPrefsListener()
        currentPrefs = null

        if (service == null) {
            statusView.text = getString(R.string.service_disconnected)
            statusDot.backgroundTintList = ColorStateList.valueOf(getColor(R.color.text_tertiary))
            statusHint.text = getString(R.string.service_disconnected_hint)
            statusHint.setTextColor(getColor(R.color.error))
            statusHint.visibility = View.VISIBLE
            setControlsEnabled(false)
            showSecondsSwitch.setChecked(true, animate = false)
            timeFormatControl.setSelectedIndex(FORMAT_INDEX_SYSTEM, animate = false)
            amPmControl.setSelectedIndex(AM_PM_INDEX_AUTO, animate = false)
            updateAmPmEnabled(ClockPrefs.FORMAT_SYSTEM, animate = true)
            refreshPreview(animate = true)
            return
        }

        try {
            statusView.text = getString(
                R.string.service_connected,
                service.frameworkName,
                service.apiVersion
            )
            statusDot.backgroundTintList = ColorStateList.valueOf(getColor(R.color.success))
            statusHint.visibility = View.GONE
            val prefs = service.getRemotePreferences(ClockPrefs.GROUP)
            currentPrefs = prefs
            prefs.registerOnSharedPreferenceChangeListener(prefsListener)
            setControlsEnabled(true)
            syncControlsFromPrefs(prefs)
        } catch (t: Throwable) {
            statusView.text = getString(
                R.string.prefs_read_error,
                t.javaClass.simpleName + ": " + (t.message ?: "")
            )
            statusDot.backgroundTintList = ColorStateList.valueOf(getColor(R.color.error))
            statusHint.visibility = View.GONE
            setControlsEnabled(false)
        }
    }

    private fun detachService() {
        detachPrefsListener()
        currentPrefs = null
    }

    private fun detachPrefsListener() {
        val prefs = currentPrefs ?: return
        try {
            prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        } catch (_: Throwable) {
            // Ignore: the service may already be gone.
        }
    }

    private fun setControlsEnabled(enabled: Boolean) {
        showSecondsSwitch.isEnabled = enabled
        timeFormatControl.isEnabled = enabled
        restartButton.isEnabled = enabled
        restartButton.isClickable = enabled
        restartButton.alpha = if (enabled) 1f else 0.4f
        updateAmPmEnabled(if (enabled) currentTimeFormat() else ClockPrefs.FORMAT_24H, animate = false)
    }

    private fun updateAmPmEnabled(format: String, animate: Boolean) {
        val enabled = currentPrefs != null && !ClockFormatter.is24Hour(this, format)
        amPmControl.isEnabled = enabled
        val targetAlpha = if (enabled) 1f else 0.42f
        val hintAlpha = if (enabled) 1f else 0.55f
        if (amPmControl.alpha == targetAlpha && amPmHint.alpha == hintAlpha) return
        if (animate) {
            amPmControl.animate().cancel()
            amPmControl.animate().alpha(targetAlpha).setDuration(220L).start()
            amPmHint.animate().cancel()
            amPmHint.animate().alpha(hintAlpha).setDuration(220L).start()
        } else {
            amPmControl.animate().cancel()
            amPmControl.alpha = targetAlpha
            amPmHint.animate().cancel()
            amPmHint.alpha = hintAlpha
        }
    }

    private fun syncControlsFromPrefs(prefs: SharedPreferences) {
        syncing = true
        try {
            showSecondsSwitch.setChecked(
                readBoolean(prefs, ClockPrefs.KEY_SHOW_SECONDS, true),
                animate = true
            )
            val format = ClockPrefs.normalizeFormat(
                readString(prefs, ClockPrefs.KEY_TIME_FORMAT, ClockPrefs.FORMAT_SYSTEM)
            )
            timeFormatControl.setSelectedIndex(formatIndex(format), animate = true)
            val amPm = ClockPrefs.normalizeAmPm(
                readString(prefs, ClockPrefs.KEY_AM_PM, ClockPrefs.AM_PM_AUTO)
            )
            amPmControl.setSelectedIndex(amPmIndex(amPm), animate = true)
            updateAmPmEnabled(format, animate = true)
        } finally {
            syncing = false
        }
        refreshPreview(animate = true)
    }

    // ---------------------------------------------------------------- prefs

    private fun currentTimeFormat(): String {
        val prefs = currentPrefs ?: return ClockPrefs.FORMAT_SYSTEM
        return ClockPrefs.normalizeFormat(
            readString(prefs, ClockPrefs.KEY_TIME_FORMAT, ClockPrefs.FORMAT_SYSTEM)
        )
    }

    private fun currentAmPmPref(): String {
        val prefs = currentPrefs ?: return ClockPrefs.AM_PM_AUTO
        return ClockPrefs.normalizeAmPm(
            readString(prefs, ClockPrefs.KEY_AM_PM, ClockPrefs.AM_PM_AUTO)
        )
    }

    private fun writeBoolean(key: String, value: Boolean) {
        val prefs = currentPrefs ?: return
        try {
            prefs.edit().putBoolean(key, value).apply()
            clearActionStatus()
        } catch (t: Throwable) {
            showWriteError(t)
        }
    }

    private fun writeString(key: String, value: String) {
        val prefs = currentPrefs ?: return
        try {
            prefs.edit().putString(key, value).apply()
            clearActionStatus()
        } catch (t: Throwable) {
            showWriteError(t)
        }
    }

    // ---------------------------------------------------------------- preview

    private fun refreshPreview(animate: Boolean) {
        val showSeconds = currentPrefs?.let {
            readBoolean(it, ClockPrefs.KEY_SHOW_SECONDS, true)
        } ?: true
        val format = currentTimeFormat()
        val amPm = currentAmPmPref()
        val is24 = ClockFormatter.is24Hour(this, format)

        // One UI's own AM/PM visibility ("auto") is not observable from this app,
        // so the preview follows the default hidden marker while still matching
        // every explicit Show/Hide/24-hour combination exactly.
        val timeText = ClockFormatter.formatTime(
            context = this,
            timeFormat = format,
            amPmPref = amPm,
            includeSeconds = showSeconds,
            oneUiAmPmMode = false
        )
        previewTime.text = timeText

        val locale: Locale = resources.configuration.locales.let {
            if (!it.isEmpty) it[0] else Locale.getDefault()
        }
        val datePattern = DateFormat.getBestDateTimePattern(locale, "EEEdMMM")
        previewDate.text = SimpleDateFormat(datePattern, locale).format(Date())

        val signature = "$format|$amPm|$showSeconds"
        if (signature != lastPreviewSignature) {
            lastPreviewSignature = signature
            val formatLabel = if (is24) "24H" else "12H"
            val secondsLabel = if (showSeconds) "SEC" else "NO SEC"
            previewModeBadge.text = "$formatLabel · $secondsLabel"
            liveDot.backgroundTintList = ColorStateList.valueOf(
                getColor(if (showSeconds) R.color.accent_cyan else R.color.text_tertiary)
            )
            if (animate) animatePreviewChange()
        }
    }

    private fun animatePreviewChange() {
        previewTime.animate().cancel()
        previewTime.alpha = 0.35f
        previewTime.scaleX = 0.96f
        previewTime.scaleY = 0.96f
        previewTime.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(280L)
            .setInterpolator(PathInterpolator(0.2f, 0.9f, 0.25f, 1f))
            .start()
        previewModeBadge.animate().cancel()
        previewModeBadge.alpha = 0.2f
        previewModeBadge.animate().alpha(1f).setDuration(260L).start()
    }

    // ---------------------------------------------------------------- restart

    private fun confirmRestartSystemUi() {
        if (currentPrefs == null) return

        val dialog = Dialog(this, R.style.Theme_StatusBarClock_Dialog)
        dialog.setContentView(R.layout.dialog_restart)
        dialog.setCanceledOnTouchOutside(true)
        val window = dialog.window
        if (window != null) {
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0.66f)
        }

        val card = dialog.findViewById<View>(R.id.dialog_card)
        val iconBadge = dialog.findViewById<View>(R.id.dialog_icon_badge)
        val cancel = dialog.findViewById<TextView>(R.id.dialog_cancel)
        val confirm = dialog.findViewById<TextView>(R.id.dialog_confirm)

        cancel.addPressFeedback()
        confirm.addPressFeedback()

        var action: (() -> Unit)? = null
        var closing = false

        fun closeDialog() {
            if (closing) return
            closing = true
            val interpolator = PathInterpolator(0.4f, 0f, 0.8f, 0.4f)
            card.animate()
                .alpha(0f)
                .scaleX(0.94f)
                .scaleY(0.94f)
                .translationY(dp(14f))
                .setDuration(150L)
                .setInterpolator(interpolator)
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        card.animate().setListener(null)
                        if (!isFinishing) dialog.dismiss()
                        action?.invoke()
                    }
                })
                .start()
        }

        cancel.setOnClickListener { closeDialog() }
        confirm.setOnClickListener {
            action = { requestRestartSystemUi() }
            closeDialog()
        }
        dialog.setOnCancelListener { closeDialog() }

        dialog.setOnShowListener {
            val w = dialog.window ?: return@setOnShowListener
            w.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT
            )
            card.alpha = 0f
            card.scaleX = 0.9f
            card.scaleY = 0.9f
            card.translationY = dp(26f)
            iconBadge.rotation = -35f
            card.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(360L)
                .setInterpolator(PathInterpolator(0.18f, 0.9f, 0.25f, 1f))
                .start()
            iconBadge.animate()
                .rotation(0f)
                .setDuration(560L)
                .setInterpolator(OvershootInterpolator(1.6f))
                .start()
        }

        dialog.show()
    }

    private fun requestRestartSystemUi() {
        val prefs = currentPrefs ?: return
        try {
            val previous = readLong(prefs, ClockPrefs.KEY_RESTART_SYSTEM_UI, 0L)
            val requestId = maxOf(System.currentTimeMillis(), previous + 1L)
            prefs.edit().putLong(ClockPrefs.KEY_RESTART_SYSTEM_UI, requestId).apply()
            showActionStatus(getString(R.string.restart_requested), success = true)
        } catch (t: Throwable) {
            showWriteError(t)
        }
    }

    private fun clearActionStatus() {
        if (actionStatus.visibility == View.VISIBLE) {
            actionStatus.animate().cancel()
            actionStatus.animate()
                .alpha(0f)
                .setDuration(160L)
                .withEndAction {
                    actionStatus.visibility = View.GONE
                }
                .start()
        }
    }

    private fun showActionStatus(message: String, success: Boolean) {
        actionStatus.animate().cancel()
        actionStatus.text = message
        actionStatus.setTextColor(getColor(if (success) R.color.success else R.color.error))
        actionStatus.visibility = View.VISIBLE
        actionStatus.alpha = 0f
        actionStatus.translationY = dp(6f)
        actionStatus.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(260L)
            .setInterpolator(PathInterpolator(0.2f, 0.9f, 0.25f, 1f))
            .start()
    }

    private fun showWriteError(t: Throwable) {
        showActionStatus(
            getString(
                R.string.prefs_write_error,
                t.javaClass.simpleName + ": " + (t.message ?: "")
            ),
            success = false
        )
    }

    // ---------------------------------------------------------------- helpers

    private fun formatForIndex(index: Int): String = when (index) {
        FORMAT_INDEX_12H -> ClockPrefs.FORMAT_12H
        FORMAT_INDEX_24H -> ClockPrefs.FORMAT_24H
        else -> ClockPrefs.FORMAT_SYSTEM
    }

    private fun formatIndex(format: String): Int = when (format) {
        ClockPrefs.FORMAT_12H -> FORMAT_INDEX_12H
        ClockPrefs.FORMAT_24H -> FORMAT_INDEX_24H
        else -> FORMAT_INDEX_SYSTEM
    }

    private fun amPmForIndex(index: Int): String = when (index) {
        AM_PM_INDEX_SHOW -> ClockPrefs.AM_PM_SHOW
        AM_PM_INDEX_HIDE -> ClockPrefs.AM_PM_HIDE
        else -> ClockPrefs.AM_PM_AUTO
    }

    private fun amPmIndex(amPm: String): Int = when (amPm) {
        ClockPrefs.AM_PM_SHOW -> AM_PM_INDEX_SHOW
        ClockPrefs.AM_PM_HIDE -> AM_PM_INDEX_HIDE
        else -> AM_PM_INDEX_AUTO
    }

    private fun View.addPressFeedback() {
        setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.animate().cancel()
                    view.animate()
                        .scaleX(0.96f)
                        .scaleY(0.96f)
                        .setDuration(90L)
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.animate().cancel()
                    view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(180L)
                        .setInterpolator(PathInterpolator(0.2f, 0.9f, 0.25f, 1f))
                        .start()
                }
            }
            false
        }
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    private fun readBoolean(prefs: SharedPreferences, key: String, def: Boolean): Boolean {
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

    private fun readString(prefs: SharedPreferences, key: String, def: String): String {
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

    private fun readLong(prefs: SharedPreferences, key: String, def: Long): Long {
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

    private companion object {
        const val KEY_ENTRANCE_PLAYED = "entrance_played"
        const val FORMAT_INDEX_SYSTEM = 0
        const val FORMAT_INDEX_12H = 1
        const val FORMAT_INDEX_24H = 2
        const val AM_PM_INDEX_AUTO = 0
        const val AM_PM_INDEX_SHOW = 1
        const val AM_PM_INDEX_HIDE = 2
    }
}
