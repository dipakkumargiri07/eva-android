package com.eva.assistant

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class EvaQuantumOrbView(context: Context) : View(context) {
    var isAnimating = true
    var scoreText = "99.2% OPTIMAL"
    private var t = 0f

    private val pGlow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pTick = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pSphere = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pRibbon = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val pSpec = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8"); textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE }

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat(); val d = resources.displayMetrics.density
        val cx = w / 2f; val cy = h * 0.44f
        val rOrb = minOf(w, h) * 0.25f

        // 1. 3D Atmospheric Backlight
        pGlow.shader = RadialGradient(cx, cy, rOrb * 2.1f,
            intArrayOf(Color.parseColor("#5500F0FF"), Color.parseColor("#33A855F7"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rOrb * 2.1f, pGlow)

        // 2. Precision Telemetry Rings & Micro-Ticks
        val rTick = rOrb * 1.48f
        for (i in 0 until 90) {
            val rad = Math.toRadians(i * 4.0 + t * 8.0)
            val len = if (i % 9 == 0) 9f * d else 4f * d
            pTick.color = if (i % 9 == 0) Color.parseColor("#8800F0FF") else Color.parseColor("#3394A3B8")
            pTick.strokeWidth = if (i % 9 == 0) 1.6f * d else 1f * d
            c.drawLine(cx + (rTick * cos(rad)).toFloat(), cy + (rTick * sin(rad)).toFloat(),
                cx + ((rTick + len) * cos(rad)).toFloat(), cy + ((rTick + len) * sin(rad)).toFloat(), pTick)
        }
        pRing.strokeWidth = 1.2f * d; pRing.color = Color.parseColor("#4400F0FF")
        c.drawCircle(cx, cy, rOrb * 1.32f, pRing)
        c.drawCircle(cx, cy, rOrb * 1.62f, pRing)

        // 3. 3D Iridescent Liquid-Glass Sphere
        pSphere.shader = RadialGradient(cx - rOrb * 0.3f, cy - rOrb * 0.3f, rOrb * 1.45f,
            intArrayOf(Color.parseColor("#CC7DD3FC"), Color.parseColor("#8800F0FF"), Color.parseColor("#AA7C3AED"), Color.parseColor("#EE0B1120")),
            floatArrayOf(0f, 0.32f, 0.72f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rOrb, pSphere)

        // 4. Internal Rotating 3D Plasma Ribbons
        c.save()
        c.clipPath(Path().apply { addCircle(cx, cy, rOrb * 0.96f, Path.Direction.CW) })
        for (k in 0..2) {
            c.save()
            c.rotate(t * (26f + k * 14f) * (if (k % 2 == 0) 1 else -1), cx, cy)
            pRibbon.strokeWidth = (3.5f - k * 0.7f) * d
            pRibbon.color = when (k) {
                0 -> Color.parseColor("#AA00F0FF")
                1 -> Color.parseColor("#99C084FC")
                else -> Color.parseColor("#88F472B6")
            }
            val ov = RectF(cx - rOrb * 0.92f, cy - rOrb * (0.42f + k * 0.14f), cx + rOrb * 0.92f, cy + rOrb * (0.42f + k * 0.14f))
            c.drawOval(ov, pRibbon)
            c.restore()
        }
        c.restore()

        // 5. 3D Top-Left Specular Glass Highlight & Rim
        pSpec.shader = RadialGradient(cx - rOrb * 0.38f, cy - rOrb * 0.38f, rOrb * 0.55f,
            Color.parseColor("#BBFFFFFF"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawCircle(cx - rOrb * 0.32f, cy - rOrb * 0.32f, rOrb * 0.45f, pSpec)
        pRing.strokeWidth = 2f * d; pRing.color = Color.parseColor("#88E0F2FE")
        c.drawCircle(cx, cy, rOrb, pRing)

        // 6. Readout Below Orb
        pTxt.textSize = 18f * d
        c.drawText(scoreText, cx, cy + rOrb * 1.88f, pTxt)
        pSub.textSize = 9.5f * d
        c.drawText("SYS_SPEED & INTEGRITY", cx, cy + rOrb * 2.12f, pSub)

        if (isAnimating) { t += 0.035f; postInvalidateDelayed(28) }
    }
}
