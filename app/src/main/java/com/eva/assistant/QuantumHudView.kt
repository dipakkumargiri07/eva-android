package com.eva.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
    private var pulse = 0f
    private var audioBoost = 0.3f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        textSize = 22f
        typeface = Typeface.MONOSPACE
    }

    fun setAudioBoost(level: Float) {
        audioBoost = level.coerceIn(0.15f, 1.9f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val cy = h * 0.42f
        val coreR = minOf(w, h) * 0.19f

        phase = (phase + 0.052f) % (Math.PI.toFloat() * 200f)
        pulse = (pulse + 0.02f) % 1f
        audioBoost += (0.3f - audioBoost) * 0.06f

        canvas.drawText("TELEMETRY", w * 0.06f, h * 0.14f, textPaint)
        canvas.drawText("373.0 Tmm", w * 0.06f, h * 0.20f, textPaint)
        canvas.drawText("TELEMETRY", w * 0.72f, h * 0.14f, textPaint)
        canvas.drawText("206.900", w * 0.72f, h * 0.20f, textPaint)

        val waveR = coreR * (1.22f + pulse * 1.15f)
        strokePaint.color = Color.argb(((1f - pulse) * 140).toInt().coerceIn(0, 140), 0, 229, 255)
        strokePaint.strokeWidth = 3f
        canvas.drawCircle(cx, cy, waveR, strokePaint)

        strokePaint.color = Color.argb(115, 0, 229, 255)
        strokePaint.strokeWidth = 2f
        for (i in 0 until 48) {
            val ang = Math.toRadians((i * 7.5) + phase * 10.0)
            val r1 = coreR * 1.85f
            val r2 = coreR * if (i % 4 == 0) 2.05f else 1.94f
            canvas.drawLine(
                cx + (cos(ang) * r1).toFloat(),
                cy + (sin(ang) * r1).toFloat(),
                cx + (cos(ang) * r2).toFloat(),
                cy + (sin(ang) * r2).toFloat(),
                strokePaint
            )
        }

        val oval1 = RectF(cx - coreR * 1.55f, cy - coreR * 1.55f, cx + coreR * 1.55f, cy + coreR * 1.55f)
        strokePaint.strokeWidth = 4.5f
        strokePaint.color = Color.parseColor("#00E5FF")
        canvas.drawArc(oval1, phase * 38f, 118f, false, strokePaint)
        canvas.drawArc(oval1, phase * 38f + 180f, 95f, false, strokePaint)

        val oval2 = RectF(cx - coreR * 1.28f, cy - coreR * 1.28f, cx + coreR * 1.28f, cy + coreR * 1.28f)
        strokePaint.strokeWidth = 3.5f
        strokePaint.color = Color.parseColor("#A855F7")
        canvas.drawArc(oval2, -phase * 50f, 132f, false, strokePaint)
        canvas.drawArc(oval2, -phase * 50f + 190f, 82f, false, strokePaint)

        for (k in 0 until 3) {
            val a = phase * 1.5f + k * 2.094f
            val r = coreR * 1.42f
            paint.color = if (k % 2 == 0) Color.parseColor("#38BDF8") else Color.parseColor("#E879F9")
            canvas.drawCircle(cx + cos(a) * r, cy + sin(a) * r, 7.5f, paint)
        }

        val breathR = coreR * (0.96f + sin(phase * 2.2f) * 0.055f * audioBoost)
        paint.shader = RadialGradient(
            cx, cy, breathR * 1.72f,
            intArrayOf(Color.argb(160, 0, 229, 255), Color.argb(85, 168, 85, 247), Color.TRANSPARENT),
            floatArrayOf(0.2f, 0.6f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, breathR * 1.72f, paint)

        paint.shader = RadialGradient(
            cx - breathR * 0.2f, cy - breathR * 0.2f, breathR * 1.15f,
            intArrayOf(Color.WHITE, Color.parseColor("#00E5FF"), Color.parseColor("#7C3AED"), Color.parseColor("#0F172A")),
            floatArrayOf(0f, 0.35f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, breathR, paint)
        paint.shader = null

        val specTop = h * 0.78f
        val specBottom = h * 0.96f
        val specMid = (specTop + specBottom) / 2f
        val barCount = 36
        val padX = w * 0.06f
        val step = (w - padX * 2) / barCount

        strokePaint.color = Color.argb(65, 56, 189, 248)
        strokePaint.strokeWidth = 2f
        canvas.drawRect(padX, specTop, w - padX, specBottom, strokePaint)

        for (i in 0 until barCount) {
            val x = padX + i * step + step * 0.5f
            val wave = abs(sin(phase * 3.0f + i * 0.45f) * cos(phase * 1.4f + i * 0.22f))
            val barH = (specBottom - specTop) * 0.44f * (0.16f + wave * 0.84f * audioBoost).coerceAtMost(0.95f)
            paint.color = if (i < barCount / 2) Color.parseColor("#A855F7") else Color.parseColor("#00E5FF")
            paint.strokeWidth = step * 0.5f
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(x, specMid - barH, x, specMid + barH, paint)
        }

        postInvalidateOnAnimation()
    }
}
