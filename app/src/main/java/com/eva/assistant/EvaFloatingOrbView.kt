package com.eva.assistant

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class EvaFloatingOrbView(context: Context) : View(context) {
    private var t = 0f
    private val pAdd = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val pNorm = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pOrbital = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
    private val pDeg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B3E2E8F0"); typeface = Typeface.MONOSPACE; textAlign = Paint.Align.CENTER
    }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat(); val d = resources.displayMetrics.density
        val cx = w / 2f; val cy = h / 2f
        val rOrb = minOf(w, h) * 0.242f

        // 1. Expanding Sonar Ripples
        for (i in 0..2) {
            val ph = ((t * 0.28f + i * 0.333f) % 1f)
            val rW = rOrb * (1.16f + ph * 0.92f)
            val al = ((1f - ph) * 145).toInt().coerceIn(0, 255)
            pStroke.strokeWidth = 1.35f * d
            pStroke.color = if (i % 2 == 0) Color.argb(al, 0, 240, 255) else Color.argb(al, 168, 85, 247)
            c.drawCircle(cx, cy, rW, pStroke)
        }

        // 2. Ambient Volumetric Backlight Halo
        pAdd.shader = RadialGradient(cx, cy, rOrb * 1.72f,
            intArrayOf(Color.parseColor("#6600F0FF"), Color.parseColor("#33A855F7"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rOrb * 1.72f, pAdd)
        pAdd.shader = null

        // 3. Compass Degree Dial & Micro-Ticks
        val rDial = rOrb * 1.31f
        pStroke.strokeWidth = 1.15f * d; pStroke.color = Color.parseColor("#7738BDF8")
        c.drawCircle(cx, cy, rDial, pStroke)
        pDeg.textSize = 6f * d
        for (deg in 0 until 360 step 30) {
            val rad = Math.toRadians((deg - 90).toDouble())
            c.drawText("${deg}°", cx + (rDial * 1.17f * cos(rad)).toFloat(), cy + (rDial * 1.17f * sin(rad)).toFloat() + 2f * d, pDeg)
        }
        for (i in 0 until 72) {
            val rad = Math.toRadians(i * 5.0 + t * 14.0)
            val maj = i % 6 == 0
            pStroke.strokeWidth = if (maj) 1.25f * d else 0.7f * d
            pStroke.color = if (maj) Color.parseColor("#CC00F0FF") else Color.parseColor("#4438BDF8")
            val rIn = rDial * (if (maj) 0.89f else 0.94f)
            c.drawLine(cx + (rIn * cos(rad)).toFloat(), cy + (rIn * sin(rad)).toFloat(), cx + (rDial * cos(rad)).toFloat(), cy + (rDial * sin(rad)).toFloat(), pStroke)
        }

        // 4. Deep 3D Glass Sphere + Multi-Layer Plasma + Galactic Core
        pNorm.shader = RadialGradient(cx - rOrb * 0.25f, cy - rOrb * 0.25f, rOrb * 1.38f,
            intArrayOf(Color.parseColor("#1B4575"), Color.parseColor("#2A1652"), Color.parseColor("#070B16")),
            floatArrayOf(0f, 0.56f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rOrb, pNorm)

        c.save()
        c.clipPath(Path().apply { addCircle(cx, cy, rOrb * 0.97f, Path.Direction.CW) })
        for (k in 0..3) {
            c.save()
            c.rotate(t * (32f + k * 15f) * (if (k % 2 == 0) 1 else -1) + k * 46f, cx, cy)
            pOrbital.strokeWidth = (2.3f - k * 0.35f) * d
            pOrbital.color = when (k) {
                0 -> Color.parseColor("#DD00F0FF")
                1 -> Color.parseColor("#CCE879F9")
                2 -> Color.parseColor("#BB38BDF8")
                else -> Color.parseColor("#99F472B6")
            }
            c.drawOval(RectF(cx - rOrb * 0.93f, cy - rOrb * (0.28f + k * 0.08f), cx + rOrb * 0.93f, cy + rOrb * (0.28f + k * 0.08f)), pOrbital)
            c.restore()
        }
        for (s in 0 until 24) {
            val ang = Math.toRadians(s * 137.5 + t * 26.0)
            val dist = rOrb * (0.20f + (s % 8) * 0.09f)
            val sx = cx + (dist * cos(ang)).toFloat()
            val sy = cy + (dist * sin(ang) * 0.84f).toFloat()
            pAdd.color = if (s % 2 == 0) Color.parseColor("#DD7DD3FC") else Color.parseColor("#DDF0ABFC")
            c.drawCircle(sx, sy, (1.0f + (s % 3) * 0.45f) * d, pAdd)
        }
        pAdd.shader = RadialGradient(cx, cy, rOrb * 0.44f,
            intArrayOf(Color.WHITE, Color.parseColor("#DD00F0FF"), Color.parseColor("#77A855F7"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.38f, 0.72f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rOrb * 0.44f, pAdd)
        pAdd.shader = RadialGradient(cx - rOrb * 0.36f, cy - rOrb * 0.36f, rOrb * 0.52f,
            Color.parseColor("#AAFFFFFF"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawCircle(cx - rOrb * 0.32f, cy - rOrb * 0.32f, rOrb * 0.44f, pAdd)
        pAdd.shader = null
        c.restore()

        pStroke.strokeWidth = 1.7f * d
        pStroke.shader = SweepGradient(cx, cy, intArrayOf(Color.parseColor("#BB00F0FF"), Color.parseColor("#BBA855F7"), Color.parseColor("#BB00F0FF")), null)
        c.drawCircle(cx, cy, rOrb, pStroke)
        pStroke.shader = null

        t += 0.028f
        postInvalidateDelayed(25)
    }
}
