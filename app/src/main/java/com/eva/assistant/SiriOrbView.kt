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

    private var state = State.IDLE
    private var phase = 0f
    private var rmsBoost = 0f

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    fun setState(newState: State) {
        state = newState
    }

    fun setRms(rmsDb: Float) {
        val norm = ((rmsDb + 2f) / 12f).coerceIn(0f, 1.2f)
        rmsBoost = rmsBoost * 0.6f + norm * 0.4f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val baseR = minOf(cx, cy) * 0.72f
        if (baseR <= 0f) return

        val speed = when (state) {
            State.IDLE -> 0.04f
            State.LISTENING -> 0.09f
            State.THINKING -> 0.13f
            State.SPEAKING -> 0.11f
        }
        phase = (phase + speed) % (Math.PI.toFloat() * 200f)
        rmsBoost *= 0.92f

        val pulse = 1f + sin(phase * 2.2f) * 0.04f + rmsBoost * 0.08f
        val r = baseR * pulse

        // Outer ambient quantum glow
        fillPaint.shader = RadialGradient(
            cx, cy, r * 1.35f,
            intArrayOf(Color.argb(145, 0, 229, 255), Color.argb(90, 168, 85, 247), Color.TRANSPARENT),
            floatArrayOf(0.15f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 1.35f, fillPaint)

        // Outer translucent sphere shell
        fillPaint.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(Color.argb(40, 0, 229, 255), Color.argb(115, 56, 189, 248), Color.argb(165, 168, 85, 247)),
            floatArrayOf(0.2f, 0.75f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, fillPaint)
        fillPaint.shader = null

        // 4 Tilted 3D Quantum Orbital Rings
        val colors = intArrayOf(
            Color.parseColor("#00E5FF"),
            Color.parseColor("#A855F7"),
            Color.parseColor("#38BDF8"),
            Color.parseColor("#E879F9")
        )
        val angles = floatArrayOf(phase * 28f, phase * 28f + 45f, -phase * 34f + 90f, -phase * 24f + 135f)
        val oval = RectF(cx - r * 0.94f, cy - r * 0.42f, cx + r * 0.94f, cy + r * 0.42f)

        for (i in 0 until 4) {
            canvas.save()
            canvas.rotate(angles[i], cx, cy)
            ringPaint.color = colors[i]
            ringPaint.strokeWidth = r * 0.07f
            ringPaint.alpha = 215
            canvas.drawOval(oval, ringPaint)
            canvas.restore()
        }

        // Orbiting energy sparks
        for (k in 0 until 4) {
            val a = phase * 1.9f + k * 1.57f
            fillPaint.color = if (k % 2 == 0) Color.WHITE else Color.parseColor("#00E5FF")
            canvas.drawCircle(cx + cos(a) * r * 0.75f, cy + sin(a) * r * 0.75f, r * 0.075f, fillPaint)
        }

        // Bright white-cyan quantum core
        fillPaint.shader = RadialGradient(
            cx, cy, r * 0.48f,
            intArrayOf(Color.WHITE, Color.parseColor("#00E5FF"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 0.48f, fillPaint)
        fillPaint.shader = null

        postInvalidateOnAnimation()
    }
}
