package com.example.statusbarclockcustomizer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.PathInterpolator
import kotlin.math.PI
import kotlin.math.sin

/**
 * Lightweight Material-style switch with a sliding, gently stretching thumb and
 * an animated gradient track. Fully clickable and accessible as a checkable control.
 */
class ToggleSwitch @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    fun interface OnCheckedChangeListener {
        fun onCheckedChanged(view: ToggleSwitch, isChecked: Boolean)
    }

    private var checked = false
    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var listener: OnCheckedChangeListener? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gradientPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        color = Color.parseColor("#30FFFFFF")
    }
    private val thumbShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#40000000")
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F6F8FF")
    }

    private val trackOffColor = Color.parseColor("#27314F")
    private val trackOnFallback = Color.parseColor("#5F76FF")
    private val trackRect = RectF()

    init {
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        setWillNotDraw(false)
    }

    fun setOnCheckedChangeListener(listener: OnCheckedChangeListener?) {
        this.listener = listener
    }

    fun isChecked(): Boolean = checked

    fun setChecked(newChecked: Boolean, animate: Boolean = true) {
        val changed = checked != newChecked
        checked = newChecked
        val target = if (newChecked) 1f else 0f
        if (!animate) {
            animator?.cancel()
            animator = null
            progress = target
            invalidate()
            if (changed) updateAccessibilityState()
            return
        }
        if (progress == target) {
            invalidate()
            if (changed) updateAccessibilityState()
            return
        }
        animator?.cancel()
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = 240L
            interpolator = PathInterpolator(0.2f, 0.9f, 0.2f, 1f)
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
        if (changed) updateAccessibilityState()
    }

    private fun updateAccessibilityState() {
        sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
    }

    private fun toggleFromUser() {
        if (!isEnabled) return
        setChecked(!checked, true)
        listener?.onCheckedChanged(this, checked)
    }

    override fun performClick(): Boolean {
        super.performClick()
        toggleFromUser()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || !isClickable) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isPressed = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val inside = event.x >= 0 && event.x <= width && event.y >= 0 && event.y <= height
                isPressed = inside
                return true
            }
            MotionEvent.ACTION_UP -> {
                val wasPressed = isPressed
                isPressed = false
                if (wasPressed) performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                isPressed = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        alpha = if (enabled) 1f else 0.42f
        isClickable = enabled
        invalidate()
    }

    @Suppress("DEPRECATION")
    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.Switch"
        info.isCheckable = true
        info.isChecked = checked
    }

    @Suppress("DEPRECATION")
    override fun onInitializeAccessibilityEvent(event: AccessibilityEvent) {
        super.onInitializeAccessibilityEvent(event)
        event.isChecked = checked
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        val p = progress.coerceIn(0f, 1f)
        val radius = height / 2f
        trackRect.set(0f, 0f, width.toFloat(), height.toFloat())

        // Track color interpolates from slate to accent, with a gradient overlay fading in.
        trackPaint.color = blend(trackOffColor, trackOnFallback, p)
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint)

        if (p > 0f) {
            val gradient = LinearGradient(
                0f, 0f, width.toFloat(), 0f,
                Color.parseColor("#6C7BFF"),
                Color.parseColor("#36C9FF"),
                Shader.TileMode.CLAMP
            )
            gradientPaint.shader = gradient
            gradientPaint.alpha = (255f * p).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(trackRect, radius, radius, gradientPaint)
        }
        val inset = strokePaint.strokeWidth / 2f
        trackRect.set(inset, inset, width - inset, height - inset)
        canvas.drawRoundRect(trackRect, radius - inset, radius - inset, strokePaint)

        // Thumb slides between the two ends and stretches slightly mid-travel.
        val pad = dp(4f)
        val baseThumbRadius = height / 2f - pad
        val startX = pad + baseThumbRadius
        val endX = width - pad - baseThumbRadius
        val thumbX = startX + (endX - startX) * p
        val centerY = height / 2f
        val travelBump = dp(1.1f) * sin(p * PI).toFloat()
        val thumbRadius = baseThumbRadius + travelBump

        canvas.drawCircle(thumbX, centerY + dp(1.4f), thumbRadius, thumbShadowPaint)
        val pressScale = if (isPressed) 1.04f else 1f
        canvas.drawCircle(thumbX, centerY, thumbRadius * pressScale, thumbPaint)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    private fun blend(from: Int, to: Int, fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        val a = (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * f).toInt()
        val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * f).toInt()
        val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * f).toInt()
        val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f).toInt()
        return Color.argb(a, r, g, b)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
