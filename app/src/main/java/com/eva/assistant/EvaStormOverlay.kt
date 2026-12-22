package com.eva.assistant

import android.content.Context
import android.graphics.*
import android.view.View
import android.view.ViewGroup
import kotlin.random.Random

class EvaStormOverlay(context: Context, private val onFinish: () -> Unit) : View(context) {

    private val chars = "01アイウエオカキクケコEVA98X7Z"
    private var cols = 0
    private var drops = IntArray(0)
    private var frame = 0
    private val maxFrames = 140 // ~4.2 sec full hardware scan

    private val stages = listOf(
        "SCANNING RAM & MEMORY SECTORS...",
        "SCANNING PROCESSOR CORES & ABI...",
        "SCANNING STORAGE & CACHE BLOCKS...",
        "SCANNING BATTERY & THERMAL SENSORS...",
        "RUNNING SECURITY & ADB AUDIT...",
        "STUDYING USER BEHAVIOR PATTERNS...",
        "ALIGNING EVA CORE WITH DEVICE..."
    )

    private val pTrail = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00F0FF"); typeface = Typeface.MONOSPACE }
    private val pHead = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = Typeface.MONOSPACE; isFakeBoldText = true }
    private val pBox = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E6060B16") }
    private val pBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = Color.parseColor("#00F0FF") }
    private val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00F0FF"); textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE; isFakeBoldText = true }
    private val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE }
    private val pBarBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#3300F0FF") }
    private val pBarFg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00F0FF") }

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat()
        val fontSize = 34f
        if (cols == 0) {
            cols = (w / fontSize).toInt().coerceAtLeast(10)
            drops = IntArray(cols) { Random.nextInt(-25, 0) }
        }

        c.drawColor(Color.parseColor("#E8030712"))
        pTrail.textSize = fontSize; pHead.textSize = fontSize

        // Matrix Digital Rain
        for (i in 0 until cols) {
            val x = i * fontSize
            val y = drops[i] * fontSize
            for (k in 0..5) {
                val cy = y - k * fontSize
                if (cy in 0f..h) {
                    val ch = chars[Random.nextInt(chars.length)].toString()
                    if (k == 0) c.drawText(ch, x, cy, pHead)
                    else {
                        pTrail.alpha = (210 - k * 35).coerceAtLeast(30)
                        c.drawText(ch, x, cy, pTrail)
                    }
                }
            }
            drops[i]++
            if (drops[i] * fontSize > h + 220f && Random.nextFloat() > 0.92f) {
                drops[i] = Random.nextInt(-15, 0)
            }
        }

        // Center Hardware Scanning HUD Box
        val pct = ((frame * 100) / maxFrames).coerceIn(1, 100)
        val stageIdx = ((frame * stages.size) / maxFrames).coerceIn(0, stages.lastIndex)
        val boxRect = RectF(w * 0.08f, h * 0.36f, w * 0.92f, h * 0.64f)
        c.drawRoundRect(boxRect, 28f, 28f, pBox)
        c.drawRoundRect(boxRect, 28f, 28f, pBorder)

        pTitle.textSize = 40f
        c.drawText("EVA MATRIX DEEP SCAN", w / 2f, boxRect.top + 80f, pTitle)

        pSub.textSize = 28f
        c.drawText(stages[stageIdx], w / 2f, boxRect.centerY() - 10f, pSub)

        // Progress Bar
        val barL = boxRect.left + 50f; val barR = boxRect.right - 50f
        val barT = boxRect.centerY() + 35f; val barB = barT + 26f
        c.drawRoundRect(RectF(barL, barT, barR, barB), 13f, 13f, pBarBg)
        c.drawRoundRect(RectF(barL, barT, barL + (barR - barL) * (pct / 100f), barB), 13f, 13f, pBarFg)

        pTitle.textSize = 32f
        c.drawText("$pct% ALIGNING HARDWARE & BEHAVIOR", w / 2f, barB + 65f, pTitle)

        frame++
        if (frame < maxFrames) {
            postInvalidateDelayed(30)
        } else {
            (parent as? ViewGroup)?.removeView(this)
            onFinish()
        }
    }
}
