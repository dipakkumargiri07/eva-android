package com.eva.assistant

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class EvaDeepScanView(context: Context) : View(context) {

    private val chars = "01アイウエオカキクケコEVA9876543210"
    private var cols = 0
    private var drops = IntArray(0)
    private var scanProgress = 0f
    private var rotAngle = 0f
    private var isScanning = true

    // Paints
    private val pBg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pMatrix = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE }
    private val pMatrixHead = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE; isFakeBoldText = true }
    private val pGlass = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.parseColor("#E60D1322") }
    private val pBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3.5f }
    private val pGaugeTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#1A00F0FF") }
    private val pGaugeArc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val pTicks = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#4400F0FF") }
    private val pTextDegree = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#6688A855"); typeface = Typeface.MONOSPACE; textAlign = Paint.Align.CENTER }
    private val pTextBig = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val pTextCyan = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00E5FF"); textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE }
    private val pTextMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8"); textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE }
    private val pIcon = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3.5f }

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
        ValueAnimator.ofFloat(0f, 84f).apply {
            duration = 3200
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                scanProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        val d = resources.displayMetrics.density

        // 1. Deep Obsidian Background
        c.drawColor(Color.parseColor("#060810"))

        // 2. Low-Opacity Matrix Cascading Digital Rain
        val fontSize = 28f
        if (cols == 0) {
            cols = (w / fontSize).toInt().coerceAtLeast(10)
            drops = IntArray(cols) { Random.nextInt(-25, 0) }
        }
        pMatrix.textSize = fontSize; pMatrixHead.textSize = fontSize
        for (i in 0 until cols) {
            val x = i * fontSize
            val y = drops[i] * fontSize
            for (k in 0..6) {
                val cy = y - k * fontSize
                if (cy in 0f..h) {
                    val ch = chars[Random.nextInt(chars.length)].toString()
                    if (k == 0) {
                        pMatrixHead.color = Color.parseColor("#B300F0FF")
                        c.drawText(ch, x, cy, pMatrixHead)
                    } else {
                        val alpha = (120 - k * 18).coerceIn(12, 110)
                        pMatrix.color = Color.argb(alpha, 0, 240, 255)
                        c.drawText(ch, x, cy, pMatrix)
                    }
                }
            }
            drops[i]++
            if (drops[i] * fontSize > h + 180f && Random.nextFloat() > 0.94f) {
                drops[i] = Random.nextInt(-15, 0)
            }
        }

        // 3. Central Frosted Glass Diagnostic HUD Card
        val cardL = w * 0.08f
        val cardR = w * 0.92f
        val cardT = h * 0.17f
        val cardB = h * 0.91f
        val cardRect = RectF(cardL, cardT, cardR, cardB)

        // Glass background
        c.drawRoundRect(cardRect, 22f * d, 22f * d, pGlass)

        // Specular cyan-violet gradient border
        pBorder.shader = LinearGradient(cardL, cardT, cardR, cardB,
            intArrayOf(Color.parseColor("#7700F0FF"), Color.parseColor("#44A855F7"), Color.parseColor("#6600F0FF")),
            null, Shader.TileMode.CLAMP
        )
        c.drawRoundRect(cardRect, 22f * d, 22f * d, pBorder)

        // 4. Header inside Card: "EVA DEEP SYSTEM SCAN"
        pTextBig.textSize = 17f * d
        pTextBig.letterSpacing = 0.06f
        c.drawText("EVA DEEP SYSTEM SCAN", w / 2f, cardT + 38f * d, pTextBig)

        // 5. Holographic Circular HUD Gauge
        val gaugeCx = w / 2f
        val gaugeCy = cardT + 145f * d
        val rGauge = 78f * d

        // Outer degree markings (0, 30, 60, ..., 330)
        pTextDegree.textSize = 8f * d
        val degrees = listOf(0 to "0", 30 to "30", 60 to "60", 90 to "90", 130 to "130", 150 to "150", 180 to "180", 210 to "210", 240 to "240", 270 to "270", 300 to "300", 330 to "330")
        for ((deg, str) in degrees) {
            val rad = Math.toRadians((deg - 90).toDouble())
            val tx = gaugeCx + (rGauge * 1.25f * cos(rad)).toFloat()
            val ty = gaugeCy + (rGauge * 1.25f * sin(rad)).toFloat() + 3f * d
            c.drawText(str, tx, ty, pTextDegree)
        }

        // Outer graduated tick marks
        for (i in 0 until 120) {
            val rad = Math.toRadians(i * 3.0)
            val r1 = rGauge * 1.05f
            val r2 = rGauge * (if (i % 10 == 0) 1.13f else 1.09f)
            pTicks.strokeWidth = if (i % 10 == 0) 1.8f else 1f
            pTicks.color = if (i % 10 == 0) Color.parseColor("#8800F0FF") else Color.parseColor("#3300F0FF")
            c.drawLine(
                gaugeCx + (r1 * cos(rad)).toFloat(), gaugeCy + (r1 * sin(rad)).toFloat(),
                gaugeCx + (r2 * cos(rad)).toFloat(), gaugeCy + (r2 * sin(rad)).toFloat(), pTicks
            )
        }

        // Animated inner gradient progress arc
        val rectGauge = RectF(gaugeCx - rGauge, gaugeCy - rGauge, gaugeCx + rGauge, gaugeCy + rGauge)
        pGaugeTrack.strokeWidth = 6f * d
        c.drawArc(rectGauge, -90f, 360f, false, pGaugeTrack)

        pGaugeArc.strokeWidth = 8f * d; pGaugeArc.setShadowLayer(16f, 0f, 0f, Color.parseColor("#00F0FF"))
        pGaugeArc.shader = SweepGradient(gaugeCx, gaugeCy,
            intArrayOf(Color.parseColor("#00F0FF"), Color.parseColor("#A855F7"), Color.parseColor("#EC4899"), Color.parseColor("#00F0FF")), null
        )
        c.drawArc(rectGauge, -90f, 360f * (scanProgress / 100f), false, pGaugeArc)

        // Center typography (84%, ALIGNING CORE, etc.)
        pTextBig.textSize = 42f * d
        c.drawText("${scanProgress.toInt()}%", gaugeCx, gaugeCy + 6f * d, pTextBig)

        pTextCyan.textSize = 11.5f * d
        pTextCyan.letterSpacing = 0.08f
        c.drawText("ALIGNING CORE", gaugeCx, gaugeCy + 25f * d, pTextCyan)

        pTextMuted.textSize = 8.2f * d
        c.drawText("STEP 6 OF 7 • OVERDRIVE PROTOCOL", gaugeCx, gaugeCy + 38f * d, pTextMuted)
        c.drawText("TIME ELAPSED: 00:04:12", gaugeCx, gaugeCy + 49f * d, pTextMuted)

        // 6. Live Hardware Scan Checklist Rows
        val listStartY = gaugeCy + rGauge * 1.48f
        val rowHeight = 36f * d
        val items = listOf(
            Triple("RAM SECTORS", "98% OPTIMAL", true),
            Triple("PROCESSOR CORES", "ALIGNED", true),
            Triple("STORAGE & CACHE", "SCANNING...", false),
            Triple("BATTERY THERMAL", "32°C SAFE", true),
            Triple("SECURITY & ADB AUDIT", "VERIFIED", true),
            Triple("USER BEHAVIOR PROFILE", "SYNCING", false)
        )

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 11.5f * d; typeface = Typeface.DEFAULT_BOLD }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f * d; typeface = Typeface.MONOSPACE; textAlign = Paint.Align.RIGHT }
        val pRowBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.8f * d; color = Color.parseColor("#1AFFFFFF") }

        for (i in items.indices) {
            val (label, status, done) = items[i]
            val ry = listStartY + i * rowHeight

            // Divider line
            if (i > 0) {
                c.drawLine(cardL + 22f * d, ry - 7f * d, cardR - 22f * d, ry - 7f * d, pRowBorder)
            }

            // Custom minimal vector icons
            val iconX = cardL + 24f * d
            val iconY = ry + 4f * d
            pIcon.color = Color.parseColor("#00F0FF")
            c.drawRect(RectF(iconX - 6f * d, iconY - 5f * d, iconX + 6f * d, iconY + 5f * d), pIcon)

            // Label
            c.drawText(label, iconX + 14f * d, ry + 8f * d, textPaint)

            // Status + indicator
            if (done) {
                valPaint.color = Color.parseColor("#00F0FF")
                c.drawText("$status ● ✓", cardR - 26f * d, ry + 8f * d, valPaint)
            } else {
                valPaint.color = if (status == "SYNCING") Color.parseColor("#A855F7") else Color.parseColor("#94A3B8")
                c.drawText("$status ⟳", cardR - 26f * d, ry + 8f * d, valPaint)
            }
        }

        // Rotating animation step
        if (isScanning) {
            rotAngle = (rotAngle + 2.5f) % 360f
            postInvalidateDelayed(25)
        }
    }
}
