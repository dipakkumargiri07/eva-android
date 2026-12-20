package com.eva.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class SiriOrbView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class State { IDLE, LISTENING, THINKING, SPEAKING }

    private var state: State = State.IDLE
    private var rotOuter = 0f
    private var rotInner = 0f
    private var pulse = 0f
    private var ampLevel = 0f

    private val neonGreen = Color.parseColor("#00FF9D")
    private val neonCyan = Color.parseColor("#00F0FF")
    private val alertAmber = Color.parseColor("#FFB800")

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D9041418")
        style = Paint.Style.FILL
    }

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val oval = RectF()

    fun setState(newState: State) {
        state = newState
        invalidate()
    }

    fun setAudioLevel(level: Float) {
        ampLevel = level.coerceIn(0f, 1f)
    }

    fun setAmplitude(level: Float) {
        ampLevel = level.coerceIn(0f, 1f)
    }

    fun setRms(rmsdB: Float) {
        ampLevel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(cx, cy) * 0.92f
        if (r <= 0f) return

        val speed = when (state) {
            State.IDLE -> 0.8f
            State.LISTENING -> 2.4f
            State.THINKING -> 4.2f
            State.SPEAKING -> 3.0f
        }
        rotOuter = (rotOuter + speed) % 360f
        rotInner = (rotInner - speed * 1.5f) % 360f
        pulse += 0.09f * speed

        val primaryColor = when (state) {
            State.THINKING -> alertAmber
            State.LISTENING -> neonCyan
            else -> neonGreen
        }

        // Dark Translucent Emblem Base
        canvas.drawCircle(cx, cy, r, bgPaint)

        // Outer Frame Border
        ringPaint.color = Color.parseColor("#6600F0FF")
        ringPaint.strokeWidth = r * 0.045f
        canvas.drawCircle(cx, cy, r * 0.96f, ringPaint)

        // Counter-Rotating Cyan Outer HUD Arcs
        val rOuter = r * 0.82f
        oval.set(cx - rOuter, cy - rOuter, cx + rOuter, cy + rOuter)
        ringPaint.color = neonCyan
        ringPaint.strokeWidth = r * 0.065f
        canvas.drawArc(oval, rotOuter, 85f, false, ringPaint)
        canvas.drawArc(oval, rotOuter + 180f, 70f, false, ringPaint)

        // Rotating Neon Green Inner Radar Arcs
        val rInner = r * 0.62f
        oval.set(cx - rInner, cy - rInner, cx + rInner, cy + rInner)
        ringPaint.color = primaryColor
        ringPaint.strokeWidth = r * 0.055f
        canvas.drawArc(oval, rotInner, 110f, false, ringPaint)
        canvas.drawArc(oval, rotInner + 195f, 80f, false, ringPaint)

        // Precision Micro-Ticks
        tickPaint.color = Color.parseColor("#9900FF9D")
        for (deg in 0 until 360 step 15) {
            val rad = Math.toRadians((deg + rotOuter * 0.5).toDouble())
            val t1 = r * 0.70f
            val t2 = if (deg % 45 == 0) r * 0.78f else r * 0.74f
            canvas.drawLine(
                cx + (cos(rad) * t1).toFloat(),
                cy + (sin(rad) * t1).toFloat(),
                cx + (cos(rad) * t2).toFloat(),
                cy + (sin(rad) * t2).toFloat(),
                tickPaint
            )
        }

        // Tactical Crosshair
        tickPaint.color = Color.parseColor("#5500F0FF")
        canvas.drawLine(cx - r * 0.9f, cy, cx + r * 0.9f, cy, tickPaint)
        canvas.drawLine(cx, cy - r * 0.9f, cx, cy + r * 0.9f, tickPaint)

        // Glowing Emerald Energy Core
        val coreScale = 0.34f + 0.07f * sin(pulse) + (ampLevel * 0.12f)
        val coreR = r * coreScale
        corePaint.shader = RadialGradient(
            cx, cy, coreR * 1.5f,
            intArrayOf(Color.WHITE, primaryColor, Color.parseColor("#5500F0FF"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.3f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreR * 1.5f, corePaint)

        if (isAttachedToWindow) postInvalidateOnAnimation()
    }
}
