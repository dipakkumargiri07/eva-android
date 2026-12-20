package com.eva.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class MatrixHudView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var angleOuter = 0f
    private var angleInner = 0f
    private var pulsePhase = 0f
    private var wavePhase = 0f
    private var isActive = true

    private val rainDrops = IntArray(28) { Random.nextInt(0, 40) }
    private val rainSpeed = IntArray(28) { Random.nextInt(1, 3) }
    private var frameCount = 0

    private val neonGreen = Color.parseColor("#00FF9D")
    private val neonCyan = Color.parseColor("#00F0FF")
    private val dimGreen = Color.parseColor("#2600FF9D")

    private val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3300FF9D")
        textSize = 26f
        typeface = Typeface.MONOSPACE
    }

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        strokeCap = Paint.Cap.ROUND
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9900FF9D")
        textSize = 24f
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
    }

    private val oval = RectF()
    private val wavePath = Path()

    fun setSystemActive(active: Boolean) {
        isActive = active
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        frameCount++
        val speedMul = if (isActive) 1.0f else 0.35f
        angleOuter = (angleOuter + 0.7f * speedMul) % 360f
        angleInner = (angleInner - 1.3f * speedMul) % 360f
        pulsePhase += 0.08f * speedMul
        wavePhase += 0.14f * speedMul

        // 1. Subtle Matrix Binary Rain Background
        val colW = w / rainDrops.size
        for (i in rainDrops.indices) {
            val x = i * colW + 8f
            val y = rainDrops[i] * 28f
            rainPaint.color = Color.parseColor("#1F00FF9D")
            canvas.drawText(if ((i + frameCount) % 2 == 0) "1" else "0", x, y - 28f, rainPaint)
            rainPaint.color = Color.parseColor("#4400F0FF")
            canvas.drawText(if ((i + frameCount) % 3 == 0) "0" else "1", x, y, rainPaint)
            if (frameCount % 3 == 0) {
                rainDrops[i] += rainSpeed[i]
                if (rainDrops[i] * 28f > h) rainDrops[i] = Random.nextInt(-8, 0)
            }
        }

        val cx = w / 2f
        val cy = h * 0.41f
        val baseR = minOf(w, h) * 0.31f

        // 2. Circuit Side Traces
        linePaint.color = dimGreen
        for (offset in listOf(-40f, 0f, 40f)) {
            canvas.drawLine(24f, cy + offset, cx - baseR - 16f, cy + offset, linePaint)
            canvas.drawLine(cx + baseR + 16f, cy + offset, w - 24f, cy + offset, linePaint)
        }

        // 3. Concentric Rotating HUD Rings
        oval.set(cx - baseR, cy - baseR, cx + baseR, cy + baseR)
        arcPaint.color = Color.parseColor("#5500F0FF")
        arcPaint.strokeWidth = 3f
        canvas.drawCircle(cx, cy, baseR, arcPaint)

        arcPaint.color = neonCyan
        arcPaint.strokeWidth = 7f
        canvas.drawArc(oval, angleOuter, 75f, false, arcPaint)
        canvas.drawArc(oval, angleOuter + 180f, 65f, false, arcPaint)

        val r2 = baseR * 0.80f
        oval.set(cx - r2, cy - r2, cx + r2, cy + r2)
        arcPaint.color = neonGreen
        arcPaint.strokeWidth = 5f
        canvas.drawArc(oval, angleInner, 110f, false, arcPaint)
        canvas.drawArc(oval, angleInner + 190f, 80f, false, arcPaint)

        // Tick marks around radar
        linePaint.color = Color.parseColor("#8800FF9D")
        for (deg in 0 until 360 step 10) {
            val rad = Math.toRadians((deg + angleOuter * 0.5).toDouble())
            val innerTick = baseR * 0.88f
            val outerTick = if (deg % 30 == 0) baseR * 0.98f else baseR * 0.93f
            canvas.drawLine(
                cx + (cos(rad) * innerTick).toFloat(),
                cy + (sin(rad) * innerTick).toFloat(),
                cx + (cos(rad) * outerTick).toFloat(),
                cy + (sin(rad) * outerTick).toFloat(),
                linePaint
            )
        }

        // Crosshair
        linePaint.color = Color.parseColor("#4400F0FF")
        canvas.drawLine(cx - baseR * 1.12f, cy, cx + baseR * 1.12f, cy, linePaint)
        canvas.drawLine(cx, cy - baseR * 1.12f, cx, cy + baseR * 1.12f, linePaint)

        // 4. Glowing Emerald Energy Core
        val coreR = baseR * (0.28f + 0.04f * sin(pulsePhase))
        glowPaint.shader = RadialGradient(
            cx, cy, coreR * 1.7f,
            intArrayOf(Color.WHITE, neonGreen, Color.parseColor("#4400F0FF"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.25f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreR * 1.7f, glowPaint)

        // 5. Telemetry Label + Dual Audio Frequency Waveform
        val labelY = h * 0.80f
        canvas.drawText(
            if (isActive) "TELEMETRY SIGNAL INTERCEPTOR // TAP CORE TO TOGGLE EVA"
            else "SYSTEM STANDBY // TAP CORE TO ACTIVATE EVA",
            cx, labelY, labelPaint
        )

        val waveY = h * 0.91f
        val barCount = 26
        val leftStart = w * 0.07f
        val leftSpan = w * 0.40f
        val step = leftSpan / barCount
        wavePaint.color = neonGreen
        wavePaint.strokeWidth = 5f
        for (i in 0 until barCount) {
            val x = leftStart + i * step
            val amp = (sin(wavePhase + i * 0.45f) * cos(wavePhase * 0.5f + i * 0.2f))
            val bh = (if (isActive) 26f else 8f) * kotlin.math.abs(amp) + 4f
            canvas.drawLine(x, waveY - bh, x, waveY + bh, wavePaint)
        }

        // Right Sine Wave
        val rightStart = w * 0.52f
        val rightEnd = w * 0.93f
        wavePath.reset()
        wavePaint.color = neonCyan
        wavePaint.strokeWidth = 3f
        var x = rightStart
        while (x <= rightEnd) {
            val norm = (x - rightStart) / (rightEnd - rightStart)
            val env = sin(norm * Math.PI).toFloat()
            val y = waveY + sin(norm * 14f - wavePhase * 1.5f) * env * (if (isActive) 26f else 8f)
            if (x == rightStart) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
            x += 5f
        }
        canvas.drawPath(wavePath, wavePaint)

        if (isAttachedToWindow) postInvalidateOnAnimation()
    }
}
