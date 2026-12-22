package com.eva.assistant

import android.content.Context
import android.graphics.*
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import kotlin.math.cos
import kotlin.math.sin

class EvaQuantumOrbView(context: Context) : FrameLayout(context) {
    private val glRenderer = EvaGLRenderer(false)
    private val textureView = TextureView(context).apply { isOpaque = true; surfaceTextureListener = glRenderer }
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
        addView(textureView, LayoutParams(-1, -1))
        addView(hudOverlay, LayoutParams(-1, -1))
    }

    private inner class HudDialOverlay(ctx: Context) : View(ctx) {
        var isAnim = true
        private var rot = 0f
        private val bits = "101100101011100101"
        private val pTick = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pBit = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE; textAlign = Paint.Align.CENTER }
        private val pDeg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#B3CBD5E1"); typeface = Typeface.MONOSPACE; textAlign = Paint.Align.CENTER }
        private val pWing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#5538BDF8") }
        private val pBig = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
        private val pCyan = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00F0FF"); textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
        private val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CBD5E1"); textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE }

        override fun onDraw(c: Canvas) {
            if (width <= 0 || height <= 0) return
            val w = width.toFloat(); val h = height.toFloat(); val d = resources.displayMetrics.density
            val cx = w / 2f; val cy = h / 2f
            val rOrb = minOf(w, h) * 0.268f
            val rOuter = rOrb * 1.56f

            // Crisp Vertical Matrix 0/1 Columns on Far Left & Right Edges
            pBit.textSize = 8.5f * d
            val edgeXs = listOf(8f * d, 20f * d, 32f * d, w - 32f * d, w - 20f * d, w - 8f * d)
            for ((idx, bx) in edgeXs.withIndex()) {
                val edgeAlpha = if (idx == 0 || idx == 5) 95 else if (idx == 1 || idx == 4) 55 else 28
                for (r in 0..17) {
                    val by = (r * 14f * d + rot * (12f + idx * 3f)) % h
                    pBit.color = Color.argb(edgeAlpha, 0, 240, 255)
                    c.drawText(bits[(r + idx) % bits.length].toString(), bx, by, pBit)
                }
            }

            // Compass Degree Labels & Radial Micro-Ticks
            pDeg.textSize = 8.5f * d
            for (deg in 0 until 360 step 30) {
                val rad = Math.toRadians((deg - 90).toDouble())
                c.drawText("${deg}°", cx + (rOuter * 1.13f * cos(rad)).toFloat(), cy + (rOuter * 1.13f * sin(rad)).toFloat() + 3f * d, pDeg)
            }
            for (i in 0 until 120) {
                val rad = Math.toRadians(i * 3.0 - rot)
                val maj = i % 10 == 0
                val r1 = rOuter * (if (maj) 0.90f else 0.94f)
                pTick.strokeWidth = if (maj) 1.5f * d else 0.9f * d
                pTick.color = if (maj) Color.parseColor("#CC00F0FF") else Color.parseColor("#5538BDF8")
                c.drawLine(cx + (r1 * cos(rad)).toFloat(), cy + (r1 * sin(rad)).toFloat(), cx + (rOuter * cos(rad)).toFloat(), cy + (rOuter * sin(rad)).toFloat(), pTick)
            }

            // 4 Diagonal Radar Wing Brackets
            pWing.strokeWidth = 1.2f * d
            val rWing = rOuter * 1.19f
            val wingRect = RectF(cx - rWing, cy - rWing, cx + rWing, cy + rWing)
            for (startDeg in listOf(-62f, 28f, 118f, 208f)) c.drawArc(wingRect, startDeg, 34f, false, pWing)

            // Crisp Center Telemetry Typography
            pBig.textSize = 37f * d
            pBig.setShadowLayer(16f, 0f, 0f, Color.BLACK)
            c.drawText("$scanPct%", cx, cy + 5f * d, pBig)

            pCyan.textSize = 10f * d; pCyan.letterSpacing = 0.05f
            pCyan.setShadowLayer(10f, 0f, 0f, Color.BLACK)
            c.drawText(statusMain, cx, cy + 21f * d, pCyan)

            pSub.textSize = 7.4f * d
            pSub.setShadowLayer(8f, 0f, 0f, Color.BLACK)
            c.drawText(statusSub, cx, cy + 32f * d, pSub)

            if (isAnim) { rot = (rot + (if (isScanning) 0.8f else 0.25f)) % 360f; postInvalidateDelayed(30) }
        }
    }
}
