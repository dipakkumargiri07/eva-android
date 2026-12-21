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

class QuantumHudView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var phase = 0f
    private val pGrid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#112238"); strokeWidth = 1f }
    private val pTick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#38BDF8"); strokeCap = Paint.Cap.ROUND }
    private val pRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f }
    private val pCore = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8"); textSize = 26f }
    private val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2A4B6C"); strokeWidth = 2f }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h * 0.52f
        val baseR = minOf(w, h) * 0.30f

        // Subtle tech grid background
        val step = 42f
        var gx = 0f; while (gx < w) { c.drawLine(gx, 0f, gx, h, pGrid); gx += step }
        var gy = 0f; while (gy < h) { c.drawLine(0f, gy, w, gy, pGrid); gy += step }

        // Telemetry callouts matching mockup
        c.drawText("SYS: ACTIVE • 206,900 T", 14f, h * 0.16f, pText)
        c.drawLine(14f, h * 0.19f, w * 0.28f, h * 0.19f, pLine)
        c.drawLine(w * 0.28f, h * 0.19f, cx - baseR * 1.15f, cy - baseR * 0.65f, pLine)

        val lat = "LATENCY: 14ms"
        val lw = pText.measureText(lat)
        c.drawText(lat, w - lw - 14f, h * 0.16f, pText)
        c.drawLine(w - lw - 14f, h * 0.19f, w - 14f, h * 0.19f, pLine)
        c.drawLine(w - lw - 14f, h * 0.19f, cx + baseR * 1.15f, cy - baseR * 0.65f, pLine)

        // Circular radial audio spectrum bars
        val bars = 72
        for (i in 0 until bars) {
            val angle = Math.toRadians((i * 360.0 / bars))
            val wave = (sin(phase + i * 0.45f) * 0.5f + 0.5f)
            val accent = if (i % 18 == 0 || i % 18 == 1 || i % 18 == 17) 1.55f else 0.7f
            val innerR = baseR * 1.18f
            val outerR = innerR + baseR * (0.12f + 0.22f * wave * accent)
            pTick.strokeWidth = if (accent > 1f) 4f else 2.5f
            pTick.alpha = if (accent > 1f) 240 else 140
            c.drawLine(
                cx + (innerR * cos(angle)).toFloat(), cy + (innerR * sin(angle)).toFloat(),
                cx + (outerR * cos(angle)).toFloat(), cy + (outerR * sin(angle)).toFloat(), pTick
            )
        }

        // Glowing holographic core
        pCore.shader = RadialGradient(
            cx, cy, baseR * 1.1f,
            intArrayOf(Color.parseColor("#E0F2FE"), Color.parseColor("#38BDF8"), Color.parseColor("#7C3AED"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.35f, 0.72f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, baseR * 1.05f, pCore)

        // Orbital rings
        val colors = arrayOf("#38BDF8", "#A855F7", "#22D3EE")
        for (i in 0 until 3) {
            c.save()
            c.rotate(phase * 18f * (if (i % 2 == 0) 1 else -1) + i * 60f, cx, cy)
            pRing.color = Color.parseColor(colors[i])
            c.drawOval(RectF(cx - baseR * 0.95f, cy - baseR * 0.42f, cx + baseR * 0.95f, cy + baseR * 0.42f), pRing)
            c.restore()
        }

        phase += 0.06f
        postInvalidateDelayed(35)
    }
}
