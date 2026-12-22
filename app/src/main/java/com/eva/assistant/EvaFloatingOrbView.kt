package com.eva.assistant

import android.content.Context
import android.graphics.*
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import kotlin.math.cos
import kotlin.math.sin

class EvaFloatingOrbView(context: Context) : FrameLayout(context) {

    private val glRenderer = EvaGLRenderer(isFloatingMode = true)
    private val textureView = TextureView(context).apply {
        isOpaque = false
        surfaceTextureListener = glRenderer
    }
    private val dialView = MiniCompassView(context)

    init {
        addView(textureView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(dialView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private class MiniCompassView(ctx: Context) : View(ctx) {
        private var rot = 0f
        private val pTick = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pDeg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B3E2E8F0"); typeface = Typeface.MONOSPACE; textAlign = Paint.Align.CENTER
        }

        override fun onDraw(c: Canvas) {
            if (width <= 0 || height <= 0) return
            val w = width.toFloat(); val h = height.toFloat(); val d = resources.displayMetrics.density
            val cx = w / 2f; val cy = h / 2f
            val rOrb = minOf(w, h) * 0.245f
            val rRing = rOrb * 1.32f

            pDeg.textSize = 6.2f * d
            for (deg in 0 until 360 step 30) {
                val rad = Math.toRadians((deg - 90).toDouble())
                val tx = cx + (rRing * 1.15f * cos(rad)).toFloat()
                val ty = cy + (rRing * 1.15f * sin(rad)).toFloat() + 2.2f * d
                c.drawText("${deg}°", tx, ty, pDeg)
            }

            for (i in 0 until 72) {
                val rad = Math.toRadians(i * 5.0 + rot)
                val maj = i % 6 == 0
                val r1 = rRing * (if (maj) 0.89f else 0.94f)
                pTick.strokeWidth = if (maj) 1.2f * d else 0.7f * d
                pTick.color = if (maj) Color.parseColor("#CC00F0FF") else Color.parseColor("#5538BDF8")
                c.drawLine(
                    cx + (r1 * cos(rad)).toFloat(), cy + (r1 * sin(rad)).toFloat(),
                    cx + (rRing * cos(rad)).toFloat(), cy + (rRing * sin(rad)).toFloat(), pTick
                )
            }
            rot = (rot + 0.4f) % 360f
            postInvalidateDelayed(32)
        }
    }
}
