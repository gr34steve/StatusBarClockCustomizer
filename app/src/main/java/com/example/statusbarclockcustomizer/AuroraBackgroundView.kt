package com.example.statusbarclockcustomizer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Slow-moving aurora glow behind the Settings UI. Drawn on a hardware layer with
 * three reused radial shaders positioned through local matrices, so animating it
 * does not allocate shaders per frame.
 */
class AuroraBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaints = Array(GLOW_COUNT) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val glowShaders = arrayOfNulls<RadialGradient>(GLOW_COUNT)
    private val glowMatrices = Array(GLOW_COUNT) { Matrix() }
    private val glowX = FloatArray(GLOW_COUNT)
    private val glowY = FloatArray(GLOW_COUNT)
    private val glowRadius = FloatArray(GLOW_COUNT)
    private val glowColors = intArrayOf(
        Color.argb(112, 92, 108, 255),
        Color.argb(78, 48, 198, 255),
        Color.argb(86, 150, 102, 255)
    )

    private var widthF = 1f
    private var heightF = 1f
    private var phase = 0f
    private var shadersReady = false

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 24000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
        isClickable = false
        isFocusable = false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        widthF = w.toFloat()
        heightF = h.toFloat()
        basePaint.shader = LinearGradient(
            0f, 0f, 0f, heightF,
            intArrayOf(
                Color.parseColor("#070A14"),
                Color.parseColor("#0B1026"),
                Color.parseColor("#05070F")
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        for (i in 0 until GLOW_COUNT) {
            glowShaders[i] = RadialGradient(
                0f, 0f, 1f,
                intArrayOf(glowColors[i], Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            ).also { glowPaints[i].shader = it }
        }
        shadersReady = true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!shadersReady) return

        canvas.drawRect(0f, 0f, widthF, heightF, basePaint)

        val t = phase * TWO_PI
        val maxDim = max(widthF, heightF)

        glowX[0] = widthF * (0.12f + 0.08f * sin(t))
        glowY[0] = heightF * (0.10f + 0.04f * cos(t * 1.1f))
        glowRadius[0] = maxDim * 0.64f

        glowX[1] = widthF * (0.94f + 0.07f * cos(t * 0.9f + 0.6f))
        glowY[1] = heightF * (0.32f + 0.06f * sin(t * 1.2f))
        glowRadius[1] = maxDim * 0.58f

        glowX[2] = widthF * (0.48f + 0.14f * sin(t * 0.8f + 1.4f))
        glowY[2] = heightF * (0.88f + 0.05f * cos(t * 1.1f + 0.7f))
        glowRadius[2] = maxDim * 0.62f

        for (i in 0 until GLOW_COUNT) {
            val shader = glowShaders[i] ?: continue
            glowMatrices[i].reset()
            glowMatrices[i].setScale(glowRadius[i], glowRadius[i])
            glowMatrices[i].postTranslate(glowX[i], glowY[i])
            shader.setLocalMatrix(glowMatrices[i])
            canvas.drawCircle(glowX[i], glowY[i], glowRadius[i], glowPaints[i])
        }
    }

    private companion object {
        const val GLOW_COUNT = 3
        const val TWO_PI = 6.2831855f
    }
}
