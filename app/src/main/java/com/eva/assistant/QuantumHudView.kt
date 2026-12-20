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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class QuantumHudView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var phase = 0f
    private var audioBoost = 0.45f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val wavePath = Path()
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7DD3FC")
        textSize = 20f
        typeface = Typeface.MONOSPACE
    }

    fun setAudioBoost(level: Float) {
        audioBoost = level.coerceIn(0.2f, 1.8f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val cy = h * 0.42f
        val coreR = minOf(w, h) * 0.21f

        phase = (phase + 0.055f) % (Math.PI.toFloat() * 200f)
        audioBoost += (0.45f - audioBoost) * 0.05f

        // Flowing Cyan & Purple Energy Waves across HUD
        drawEnergyWave(canvas, w, cy, coreR * 0.55f, phase, Color.argb(140, 0, 229, 255), 3f)
        drawEnergyWave(canvas, w, cy, coreR * 0.42f, -phase * 1.2f + 1.5f, Color.argb(135, 168, 85, 247), 2.8f)
        drawEnergyWave(canvas, w, cy, coreR * 0.30f, phase * 0.8f + 3.1f, Color.argb(110, 56, 189, 248), 2f)

        // Telemetry labels
        canvas.drawText("TELEMETRY", w * 0.05f, h * 0.12f, textPaint)
        canvas.drawText("375.0 Tmm", w * 0.05f, h * 0.18f, textPaint)
        canvas.drawText("TELEMETRY", w * 0.72f, h * 0.12f, textPaint)
        canvas.drawText("206,900", w * 0.72f, h * 0.18f, textPaint)

        // Outer HUD tick ring
        strokePaint.color = Color.argb(130, 56, 189, 248)
        strokePaint.strokeWidth = 2f
        for (i in 0 until 60) {
            val ang = Math.toRadians((i * 6.0) + phase * 8.0)
            val r1 = coreR * 1.72f
            val r2 = coreR * if (i % 5 == 0) 1.92f else 1.82f
            canvas.drawLine(
                cx + (cos(ang) * r1).toFloat(), cy + (sin(ang) * r1).toFloat(),
                cx + (cos(ang) * r2).toFloat(), cy + (sin(ang) * r2).toFloat(), strokePaint
            )
        }

        // Segmented HUD Radar Arcs
        val hudRect = RectF(cx - coreR * 1.52f, cy - coreR * 1.52f, cx + coreR * 1.52f, cy + coreR * 1.52f)
        strokePaint.strokeWidth = 5f
        strokePaint.color = Color.parseColor("#00E5FF")
        canvas.drawArc(hudRect, phase * 32f, 110f, false, strokePaint)
        canvas.drawArc(hudRect, phase * 32f + 180f, 95f, false, strokePaint)

        // Central Quantum Orbital Sphere
        paint.shader = RadialGradient(
            cx, cy, coreR * 1.45f,
            intArrayOf(Color.argb(150, 0, 229, 255), Color.argb(95, 168, 85, 247), Color.TRANSPARENT),
            floatArrayOf(0.2f, 0.6f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreR * 1.45f, paint)
        paint.shader = null

        val oval = RectF(cx - coreR * 0.98f, cy - coreR * 0.44f, cx + coreR * 0.98f, cy + coreR * 0.44f)
        val ringColors = intArrayOf(Color.parseColor("#00E5FF"), Color.parseColor("#A855F7"), Color.parseColor("#E879F9"), Color.parseColor("#38BDF8"))
        for (i in 0 until 4) {
            canvas.save()
            canvas.rotate(phase * 35f + i * 45f, cx, cy)
            strokePaint.color = ringColors[i]
            strokePaint.strokeWidth = 3.5f
            canvas.drawOval(oval, strokePaint)
            canvas.restore()
        }

        paint.shader = RadialGradient(
            cx, cy, coreR * 0.55f,
            intArrayOf(Color.WHITE, Color.parseColor("#00E5FF"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreR * 0.55f, paint)
        paint.shader = null

        // Gridded Bottom Audio Spectrum Detector
        val specTop = h * 0.78f
        val specBottom = h * 0.96f
        val specMid = (specTop + specBottom) / 2f
        val padX = w * 0.05f
        val barCount = 42
        val step = (w - padX * 2) / barCount

        strokePaint.color = Color.argb(60, 56, 189, 248)
        strokePaint.strokeWidth = 1.5f
        canvas.drawRect(padX, specTop, w - padX, specBottom, strokePaint)
        canvas.drawLine(padX, specMid, w - padX, specMid, strokePaint)

        for (i in 0 until barCount) {
            val x = padX + i * step + step * 0.5f
            val wave = abs(sin(phase * 3.1f + i * 0.42f) * cos(phase * 1.3f + i * 0.25f))
            val barH = (specBottom - specTop) * 0.45f * (0.14f + wave * 0.86f * audioBoost).coerceAtMost(0.96f)
            paint.color = if (i < barCount / 2) Color.parseColor("#A855F7") else Color.parseColor("#00E5FF")
            paint.strokeWidth = step * 0.48f
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(x, specMid - barH, x, specMid + barH, paint)
        }

        postInvalidateOnAnimation()
    }

    private fun drawEnergyWave(canvas: Canvas, w: Float, cy: Float, amp: Float, offset: Float, color: Int, widthPx: Float) {
        wavePath.reset()
        val steps = 36
        for (i in 0..steps) {
            val x = (w / steps) * i
            val y = cy + sin(i * 0.38f + offset) * amp * cos(i * 0.15f - offset * 0.5f)
            if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
        }
        strokePaint.color = color
        strokePaint.strokeWidth = widthPx
        canvas.drawPath(wavePath, strokePaint)
    }
}
