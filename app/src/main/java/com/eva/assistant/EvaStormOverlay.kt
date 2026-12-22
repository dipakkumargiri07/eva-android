package com.eva.assistant

import android.content.Context
import android.graphics.*
import android.view.View
import android.view.ViewGroup
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class EvaStormOverlay(context: Context, private val onFinish: () -> Unit) : View(context) {

    private data class Wave(var x: Float, var y: Float, var r: Float, var alpha: Int)
    private val waves = mutableListOf<Wave>()
    private val trail = mutableListOf<PointF>()
    private var t = 0f
    private var frameCount = 0
    private val maxFrames = 110 // ~3.3 seconds full storm

    private val pFlash = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pBoltGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 12f; color = Color.parseColor("#6600F0FF"); strokeCap = Paint.Cap.ROUND
    }
    private val pBoltCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 4f; color = Color.WHITE; strokeCap = Paint.Cap.ROUND
    }
    private val pBoltPurple = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 6f; color = Color.parseColor("#CCA855F7"); strokeCap = Paint.Cap.ROUND
    }
    private val pWave = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4.5f }
    private val pOrbGlow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pOrbRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 5f; color = Color.parseColor("#00F0FF")
    }
    private val pTrail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 8f; strokeCap = Paint.Cap.ROUND; color = Color.parseColor("#8800F0FF")
    }
    private val pTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
    }

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat()

        // Dark storm backdrop + random thunder flash
        val flash = if (frameCount % 9 == 0 || frameCount % 13 == 0) 55 else 0
        c.drawColor(Color.argb(175, 4 + flash, 8 + flash, 22 + flash))

        // Roaming Eva Orb path across the whole screen
        val orbX = w * 0.5f + (w * 0.38f) * sin(t * 1.7f)
        val orbY = h * 0.5f + (h * 0.36f) * cos(t * 1.15f)

        trail.add(PointF(orbX, orbY))
        if (trail.size > 18) trail.removeAt(0)

        // Emit electric shockwave every 4 frames
        if (frameCount % 4 == 0) {
            waves.add(Wave(orbX, orbY, 35f, 230))
        }

        // Draw expanding electric waves
        val it = waves.iterator()
        while (it.hasNext()) {
            val wv = it.next()
            pWave.color = Color.argb(wv.alpha, 0, 240, 255)
            c.drawCircle(wv.x, wv.y, wv.r, pWave)
            pWave.color = Color.argb((wv.alpha * 0.6f).toInt(), 168, 85, 247)
            c.drawCircle(wv.x, wv.y, wv.r * 0.78f, pWave)
            wv.r += 24f
            wv.alpha -= 14
            if (wv.alpha <= 0) it.remove()
        }

        // Draw electric trail behind orb
        if (trail.size > 2) {
            val tp = Path()
            tp.moveTo(trail[0].x, trail[0].y)
            for (i in 1 until trail.size) tp.lineTo(trail[i].x, trail[i].y)
            c.drawPath(tp, pTrail)
        }

        // Draw 3 jagged storm lightning bolts from Orb to random screen edges
        for (b in 0..2) {
            val tx = if (b == 0) Random.nextFloat() * w else if (b == 1) 0f else w
            val ty = if (b == 0) (if (Random.nextBoolean()) 0f else h) else Random.nextFloat() * h
            drawLightning(c, orbX, orbY, tx, ty, b == 2)
        }

        // Glowing Eva Floating Orb
        val rGlow = 115f + 22f * sin(t * 6f)
        pOrbGlow.shader = RadialGradient(
            orbX, orbY, rGlow,
            intArrayOf(Color.WHITE, Color.parseColor("#DD00F0FF"), Color.parseColor("#88A855F7"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.28f, 0.62f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(orbX, orbY, rGlow, pOrbGlow)
        c.drawCircle(orbX, orbY, 44f, pOrbRing)

        pTxt.textSize = 26f
        c.drawText("EVA", orbX, orbY + 9f, pTxt)

        // Top HUD storm status
        pTxt.textSize = 36f
        pTxt.color = Color.parseColor("#00F0FF")
        c.drawText("⚡ SYSTEM OVERDRIVE SCAN ⚡", w / 2f, h * 0.12f, pTxt)
        pTxt.color = Color.WHITE

        frameCount++
        t += 0.11f
        if (frameCount < maxFrames) {
            postInvalidateDelayed(28)
        } else {
            (parent as? ViewGroup)?.removeView(this)
            onFinish()
        }
    }

    private fun drawLightning(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, purple: Boolean) {
        val path = Path()
        path.moveTo(x1, y1)
        val steps = 8
        for (i in 1 until steps) {
            val frac = i / steps.toFloat()
            val px = x1 + (x2 - x1) * frac + (Random.nextFloat() - 0.5f) * 95f
            val py = y1 + (y2 - y1) * frac + (Random.nextFloat() - 0.5f) * 95f
            path.lineTo(px, py)
        }
        path.lineTo(x2, y2)
        c.drawPath(path, if (purple) pBoltPurple else pBoltGlow)
        c.drawPath(path, pBoltCore)
    }
}
