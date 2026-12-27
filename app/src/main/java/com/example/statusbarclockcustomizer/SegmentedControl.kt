package com.example.statusbarclockcustomizer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.TextView

/**
 * Three-or-more option selector with an animated sliding gradient pill.
 */
class SegmentedControl @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ViewGroup(context, attrs) {

    fun interface OnSelectionChangedListener {
        fun onSelectionChanged(index: Int)
    }

    private val indicator = View(context)
    private val labels = ArrayList<TextView>()
    private val containerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#12FFFFFF")
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        color = Color.parseColor("#24FFFFFF")
    }
    private val containerRect = RectF()

    private var selectedIndex = 0
    private var listener: OnSelectionChangedListener? = null
    private var itemWidth = 0f
    private var indicatorOffset = 0f
    private var indicatorAnimator: ValueAnimator? = null
    private var laidOutOnce = false

    private val pad = dp(4f)
    private val cornerRadius = dp(18f)

    init {
        setWillNotDraw(false)
        indicator.background = context.getDrawable(R.drawable.bg_segment_indicator)
        addView(indicator)
    }

    fun setOptions(options: List<String>, selected: Int = 0) {
        while (childCount > 1) {
            removeViewAt(childCount - 1)
        }
        labels.clear()
        for ((index, label) in options.withIndex()) {
            val view = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                maxLines = 1
                includeFontPadding = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                isClickable = true
                isFocusable = true
                setOnClickListener { selectFromUser(index) }
            }
            labels.add(view)
            addView(view)
        }
        selectedIndex = selected.coerceIn(0, maxOf(0, options.size - 1))
        indicatorOffset = selectedIndex * itemWidth
        updateLabelStyles(false)
        requestLayout()
    }

    fun setOnSelectionChangedListener(listener: OnSelectionChangedListener?) {
        this.listener = listener
    }

    fun getSelectedIndex(): Int = selectedIndex

    fun setSelectedIndex(index: Int, animate: Boolean = true) {
        val clamped = index.coerceIn(0, maxOf(0, labels.size - 1))
        val oldOffset = indicatorOffset
        val changed = clamped != selectedIndex
        selectedIndex = clamped
        val targetOffset = selectedIndex * itemWidth
        when {
            !changed -> {
                if (!animate || itemWidth <= 0f) {
                    indicatorAnimator?.cancel()
                    indicatorAnimator = null
                    indicatorOffset = targetOffset
                    indicator.translationX = indicatorOffset
                }
            }
            animate && itemWidth > 0f -> animateIndicator(oldOffset, targetOffset)
            else -> {
                indicatorAnimator?.cancel()
                indicatorAnimator = null
                indicatorOffset = targetOffset
                indicator.translationX = indicatorOffset
            }
        }
        updateLabelStyles(animate && changed)
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            child.isEnabled = enabled
            if (child !== indicator) {
                child.isClickable = enabled
            }
        }
    }

    private fun selectFromUser(index: Int) {
        if (!isEnabled || index == selectedIndex) return
        val oldOffset = indicatorOffset
        selectedIndex = index
        animateIndicator(oldOffset, index * itemWidth)
        updateLabelStyles(true)
        listener?.onSelectionChanged(index)
    }

    private fun animateIndicator(from: Float, to: Float) {
        indicatorAnimator?.cancel()
        indicatorAnimator = ValueAnimator.ofFloat(from, to).apply {
            duration = 280L
            interpolator = PathInterpolator(0.22f, 0.9f, 0.25f, 1f)
            addUpdateListener {
                indicatorOffset = it.animatedValue as Float
                indicator.translationX = indicatorOffset
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (indicatorAnimator === animation) {
                        indicatorAnimator = null
                    }
                }
            })
            start()
        }
    }

    private fun updateLabelStyles(animated: Boolean) {
        val selectedColor = context.getColor(R.color.segment_selected_text)
        val normalColor = context.getColor(R.color.segment_text)
        for ((index, view) in labels.withIndex()) {
            val selected = index == selectedIndex
            view.isSelected = selected
            view.typeface = Fonts.outfit(context, if (selected) 600 else 500)
            view.setTextColor(if (selected) selectedColor else normalColor)
            if (animated) {
                view.animate().cancel()
                if (selected) {
                    view.scaleX = 0.92f
                    view.scaleY = 0.92f
                    view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(260L)
                        .setInterpolator(PathInterpolator(0.2f, 0.9f, 0.25f, 1f))
                        .start()
                } else {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(180L).start()
                }
            } else {
                view.scaleX = 1f
                view.scaleY = 1f
            }
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val widthMode = MeasureSpec.getMode(widthMeasureSpec)
        val widthSize = MeasureSpec.getSize(widthMeasureSpec)
        val desiredWidth = dp(300f).toInt()
        val width = when (widthMode) {
            MeasureSpec.EXACTLY -> widthSize
            MeasureSpec.AT_MOST -> minOf(desiredWidth, widthSize)
            else -> desiredWidth
        }
        val height = resolveSize(dp(52f).toInt(), heightMeasureSpec)
        setMeasuredDimension(width, height)

        val innerWidth = width - pad * 2f
        val innerHeight = (height - pad * 2f).toInt().coerceAtLeast(0)
        val count = maxOf(1, labels.size)
        itemWidth = innerWidth / count
        val childWidth = itemWidth.toInt().coerceAtLeast(0)
        val widthSpec = MeasureSpec.makeMeasureSpec(childWidth, MeasureSpec.EXACTLY)
        val heightSpec = MeasureSpec.makeMeasureSpec(innerHeight, MeasureSpec.EXACTLY)
        for (i in 0 until childCount) {
            getChildAt(i).measure(widthSpec, heightSpec)
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val top = pad.toInt()
        val childWidth = itemWidth.toInt()
        val childHeight = ((b - t) - pad * 2f).toInt()
        indicator.layout(pad.toInt(), top, pad.toInt() + childWidth, top + childHeight)
        for (i in labels.indices) {
            val left = (pad + i * itemWidth).toInt()
            labels[i].layout(left, top, left + childWidth, top + childHeight)
        }
        if (!laidOutOnce || indicatorAnimator == null) {
            laidOutOnce = true
            indicatorOffset = selectedIndex * itemWidth
            indicator.translationX = indicatorOffset
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        containerRect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(containerRect, cornerRadius, cornerRadius, containerPaint)
        val inset = strokePaint.strokeWidth / 2f
        containerRect.set(inset, inset, width - inset, height - inset)
        canvas.drawRoundRect(containerRect, cornerRadius, cornerRadius, strokePaint)
    }

    override fun onDetachedFromWindow() {
        indicatorAnimator?.cancel()
        indicatorAnimator = null
        super.onDetachedFromWindow()
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
