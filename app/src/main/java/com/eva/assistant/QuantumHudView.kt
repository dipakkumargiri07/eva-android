package com.eva.assistant

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class QuantumHudView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var phase = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        textSize = 22f
        typeface = Typeface.MONOSPACE
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val cy = h * 0.42f
        val coreR = minOf(w, h) * 0.19f
        phase = (phase + 0.035f) % (Math.PI.toFloat() * 200f)

        // Subtle side telemetry text
        canvas.drawText("TELEMETRY", w * 0.06f, h * 0.14f, textPaint)
        canvas.drawText("373.0 Tmm", w * 0.06f, h * 0.20f, textPaint)
        canvas.drawText("TELEMETRY", w * 0.72f, h * 0.14f, textPaint)
        canvas.drawText("206.900", w * 0.72f, h * 0.20f, textPaint)

        // Outer HUD ticks
        strokePaint.color = Color.argb(90, 0, 229, 255)
        strokePaint.strokeWidth = 2f
        for (i in 0 until 48) {
            val ang = Math.toRadians((i * 7.5).toDouble() + phase * 8.0)
            val r1 = coreR * 1.85f
            val r2 = coreR * if (i % 4 == 0) 2.02f else 1.94f
            canvas.drawLine(
                cx + (cos(ang) * r1).toFloat(), cy + (sin(ang) * r1).toFloat(),
                cx + (cos(ang) * r2).toFloat(), cy + (sin(ang) * r2).toFloat(),
                strokePaint
            )
        }

        // Rotating HUD arcs
        val oval1 = RectF(cx - coreR * 1.55f, cy - coreR * 1.55f, cx + coreR * 1.55f, cy + coreR * 1.55f)
        strokePaint.strokeWidth = 4f
        strokePaint.color = Color.parseColor("#00E5FF")
        canvas.drawArc(oval1, phase * 30f, 110f, false, strokePaint)
        canvas.drawArc(oval1, phase * 30f + 180f, 95f, false, strokePaint)

        val oval2 = RectF(cx - coreR * 1.28f, cy - coreR * 1.28f, cx + coreR * 1.28f, cy + coreR * 1.28f)
        strokePaint.strokeWidth = 3f
        strokePaint.color = Color.parseColor("#A855F7")
        canvas.drawArc(oval2, -phase * 42f, 130f, false, strokePaint)
        canvas.drawArc(oval2, -phase * 42f + 190f, 80f, false, strokePaint)

        // Quantum Core glow
        paint.shader = RadialGradient(
            cx, cy, coreR * 1.6f,
            intArrayOf(Color.argb(140, 0, 229, 255), Color.argb(70, 168, 85, 247), Color.TRANSPARENT),
            floatArrayOf(0.2f, 0.6f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreR * 1.6f, paint)

        // Inner Plasma Orb
        paint.shader = RadialGradient(
            cx - coreR * 0.2f, cy - coreR * 0.2f, coreR * 1.15f,
            intArrayOf(Color.WHITE, Color.parseColor("#00E5FF"), Color.parseColor("#7C3AED"), Color.parseColor("#0F172A")),
            floatArrayOf(0f, 0.35f, 0.72f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreR, paint)
        paint.shader = null

        // Audio Spectrum Detector box
        val specTop = h * 0.78f
        val specBottom = h * 0.96f
        val specMid = (specTop + specBottom) / 2f
        val barCount = 36
        val padX = w * 0.06f
        val step = (w - padX * 2) / barCount

        strokePaint.color = Color.argb(55, 56, 189, 248)
        strokePaint.strokeWidth = 2f
        canvas.drawRect(padX, specTop, w - padX, specBottom, strokePaint)

        for (i in 0 until barCount) {
            val x = padX + i * step + step * 0.5f
            val wave = abs(sin(phase * 2.2f + i * 0.45f) * cos(phase + i * 0.2f))
            val barH = (specBottom - specTop) * 0.44f * (0.18f + wave * 0.82f)
            paint.color = if (i < barCount / 2) Color.parseColor("#A855F7") else Color.parseColor("#00E5FF")
            paint.strokeWidth = step * 0.48f
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(x, specMid - barH, x, specMid + barH, paint)
        }

        postInvalidateOnAnimation()
    }
}
