package com.eva.assistant

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class EvaFloatingOrbView(context: Context) : View(context) {
    private var t = 0f
    private val pGrad = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pOrbital = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val pDeg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B3E2E8F0"); typeface = Typeface.MONOSPACE; textAlign = Paint.Align.CENTER
    }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat(); val d = resources.displayMetrics.density
        val cx = w / 2f; val cy = h / 2f
        val rOrb = minOf(w, h) * 0.245f

        // 1. Expanding Sonar Ripple Waves
        for (i in 0..2) {
            val phase = ((t * 0.32f + i * 0.333f) % 1f)
            val rWave = rOrb * (1.12f + phase * 0.85f)
            val alpha = ((1f - phase) * 145).toInt().coerceIn(0, 255)
            pStroke.strokeWidth = 1.4f * d
            pStroke.color = if (i % 2 == 0) Color.argb(alpha, 0, 240, 255) else Color.argb(alpha, 168, 85, 247)
            c.drawCircle(cx, cy, rWave, pStroke)
        }

        // 2. Ambient Volumetric Aura
        pGrad.shader = RadialGradient(cx, cy, rOrb * 1.65f,
            intArrayOf(Color.parseColor("#6600F0FF"), Color.parseColor("#33A855F7"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rOrb * 1.65f, pGrad)

        // 3. Compass Degree Ring (0° - 330°) & Micro-Ticks
        val rDial = rOrb * 1.32f
        pStroke.strokeWidth = 1.1f * d; pStroke.color = Color.parseColor("#6638BDF8")
        c.drawCircle(cx, cy, rDial, pStroke)
        pDeg.textSize = 6f * d
        for (deg in 0 until 360 step 30) {
            val rad = Math.toRadians((deg - 90).toDouble())
            c.drawText("${deg}°", cx + (rDial * 1.16f * cos(rad)).toFloat(), cy + (rDial * 1.16f * sin(rad)).toFloat() + 2f * d, pDeg)
        }
        for (i in 0 until 72) {
            val rad = Math.toRadians(i * 5.0 + t * 14.0)
            val maj = i % 6 == 0
            pStroke.strokeWidth = if (maj) 1.2f * d else 0.7f * d
            pStroke.color = if (maj) Color.parseColor("#CC00F0FF") else Color.parseColor("#4438BDF8")
            val rIn = rDial * (if (maj) 0.89f else 0.94f)
            c.drawLine(cx + (rIn * cos(rad)).toFloat(), cy + (rIn * sin(rad)).toFloat(),
                cx + (rDial * cos(rad)).toFloat(), cy + (rDial * sin(rad)).toFloat(), pStroke)
        }

        // 4. 3D Iridescent Glass Sphere + Galactic Core + Orbital Energy Rings
        pGrad.shader = RadialGradient(cx - rOrb * 0.25f, cy - rOrb * 0.25f, rOrb * 1.35f,
            intArrayOf(Color.parseColor("#CC38BDF8"), Color.parseColor("#997C3AED"), Color.parseColor("#EE080D1A")),
            floatArrayOf(0f, 0.56f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rOrb, pGrad)

        c.save()
        c.clipPath(Path().apply { addCircle(cx, cy, rOrb * 0.96f, Path.Direction.CW) })
        for (k in 0..2) {
            c.save()
            c.rotate(t * (38f + k * 18f) * (if (k % 2 == 0) 1 else -1) + k * 55f, cx, cy)
            pOrbital.strokeWidth = (2.1f - k * 0.35f) * d
            pOrbital.color = when (k) {
                0 -> Color.parseColor("#CC00F0FF")
                1 -> Color.parseColor("#BBE879F9")
                else -> Color.parseColor("#AA38BDF8")
            }
            c.drawOval(RectF(cx - rOrb * 0.92f, cy - rOrb * 0.34f, cx + rOrb * 0.92f, cy + rOrb * 0.34f), pOrbital)
            c.restore()
        }
        // Bright Galactic Center Core & Specular Highlight
        pGrad.shader = RadialGradient(cx, cy, rOrb * 0.42f,
            intArrayOf(Color.WHITE, Color.parseColor("#CC00F0FF"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rOrb * 0.42f, pGrad)
        c.restore()

        pStroke.strokeWidth = 1.6f * d; pStroke.color = Color.parseColor("#99BAE6FD")
        c.drawCircle(cx, cy, rOrb, pStroke)

        t += 0.028f
        postInvalidateDelayed(25)
    }
}
