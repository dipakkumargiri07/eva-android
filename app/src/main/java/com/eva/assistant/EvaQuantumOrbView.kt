package com.eva.assistant

import android.content.Context
import android.graphics.*
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import kotlin.math.cos
import kotlin.math.sin

class EvaQuantumOrbView(context: Context) : FrameLayout(context) {

    private val glRenderer = EvaGLRenderer(isFloatingMode = false)
    private val textureView = TextureView(context).apply {
        isOpaque = true
        surfaceTextureListener = glRenderer
    }
    private val hudOverlay = HudDialOverlay(context)

    var isAnimating: Boolean
        get() = glRenderer.isRunning
        set(v) { hudOverlay.isAnim = v; if (v) hudOverlay.invalidate() }

    var isScanning: Boolean
        get() = glRenderer.isScanning
        set(v) { glRenderer.isScanning = v; hudOverlay.invalidate() }

    var scanPct: Int = 99
        set(v) { field = v; glRenderer.scanProgress = v / 100f; hudOverlay.invalidate() }

    var statusMain: String = "HARDWARE HEALTH"
        set(v) { field = v; hudOverlay.invalidate() }

    var statusSub: String = "REAL-TIME DIAGNOSTICS ACTIVE"
        set(v) { field = v; hudOverlay.invalidate() }

    init {
        addView(textureView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(hudOverlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private inner class HudDialOverlay(ctx: Context) : View(ctx) {
        var isAnim = true
        private var rot = 0f

        private val pTick = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pDeg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B3CBD5E1"); typeface = Typeface.MONOSPACE; textAlign = Paint.Align.CENTER
        }
        private val pWing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = Color.parseColor("#5538BDF8")
        }
        private val pBig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
        }
        private val pCyan = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00F0FF"); textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
        }
        private val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1"); textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE
        }

        override fun onDraw(c: Canvas) {
            if (width <= 0 || height <= 0) return
            val w = width.toFloat(); val h = height.toFloat(); val d = resources.displayMetrics.density
            val cx = w / 2f; val cy = h / 2f
            val rOrb = minOf(w, h) * 0.265f
            val rOuter = rOrb * 1.56f

            // 1. Compass Degree Labels (0° to 330°)
            pDeg.textSize = 8.5f * d
            for (deg in 0 until 360 step 30) {
                val rad = Math.toRadians((deg - 90).toDouble())
                val tx = cx + (rOuter * 1.13f * cos(rad)).toFloat()
                val ty = cy + (rOuter * 1.13f * sin(rad)).toFloat() + 3f * d
                c.drawText("${deg}°", tx, ty, pDeg)
            }

            // 2. Radial Micro-Ticks around Compass Ring
            for (i in 0 until 120) {
                val rad = Math.toRadians(i * 3.0 - rot)
                val maj = i % 10 == 0
                val r1 = rOuter * (if (maj) 0.90f else 0.94f)
                pTick.strokeWidth = if (maj) 1.5f * d else 0.9f * d
                pTick.color = if (maj) Color.parseColor("#CC00F0FF") else Color.parseColor("#5538BDF8")
                c.drawLine(
                    cx + (r1 * cos(rad)).toFloat(), cy + (r1 * sin(rad)).toFloat(),
                    cx + (rOuter * cos(rad)).toFloat(), cy + (rOuter * sin(rad)).toFloat(), pTick
                )
            }

            // 3. Four Diagonal Radar Wing Brackets (Matching Reference 54177_2)
            pWing.strokeWidth = 1.2f * d
            val rWing = rOuter * 1.19f
            val wingRect = RectF(cx - rWing, cy - rWing, cx + rWing, cy + rWing)
            for (startDeg in listOf(-62f, 28f, 118f, 208f)) {
                c.drawArc(wingRect, startDeg, 34f, false, pWing)
            }

            // 4. Center Crisp Telemetry Typography
            pBig.textSize = 36f * d
            pBig.setShadowLayer(14f, 0f, 0f, Color.parseColor("#CC000000"))
            c.drawText("$scanPct%", cx, cy + 5f * d, pBig)

            pCyan.textSize = 10f * d
            pCyan.letterSpacing = 0.05f
            c.drawText(statusMain, cx, cy + 21f * d, pCyan)

            pSub.textSize = 7.5f * d
            c.drawText(statusSub, cx, cy + 32f * d, pSub)

            if (isAnim) {
                rot = (rot + (if (isScanning) 0.8f else 0.25f)) % 360f
                postInvalidateDelayed(30)
            }
        }
    }
}
