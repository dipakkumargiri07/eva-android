package com.eva.assistant

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.sin

object TacticalTheme {
    fun panelBg(d: Float, fill: String = "#CC0D1322", stroke: String = "#6600F0FF", radius: Float = 12f): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(fill))
            setStroke((1.4f * d).toInt(), Color.parseColor(stroke))
            cornerRadius = radius * d
        }
    }

    fun amberBtnBg(d: Float): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor("#8800F0FF"), Color.parseColor("#99A855F7"), Color.parseColor("#88EC4899"))
        ).apply {
            setStroke((1.8f * d).toInt(), Color.parseColor("#00F0FF"))
            cornerRadius = 10f * d
        }
    }
}

class TacticalBgView(context: Context) : View(context) {
    var isAnimating = true
    private var scanY = 0f
    private var pulse = 0f
    private val pGrid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1400F0FF"); strokeWidth = 1.2f }
    private val pScan = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pGlow = Paint(Paint.ANTI_ALIAS_FLAG)

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat()
        c.drawColor(Color.parseColor("#060812"))

        val glowAlpha = (45 + 25 * sin(pulse)).toInt()
        pGlow.shader = RadialGradient(w * 0.5f, h * 0.24f, w * 0.75f, Color.argb(glowAlpha, 0, 240, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawCircle(w * 0.5f, h * 0.24f, w * 0.75f, pGlow)
        pGlow.shader = RadialGradient(w * 0.85f, h * 0.78f, w * 0.65f, Color.argb(glowAlpha, 168, 85, 247), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawCircle(w * 0.85f, h * 0.78f, w * 0.65f, pGlow)

        val step = 64f
        var x = 0f; while (x < w) { c.drawLine(x, 0f, x, h, pGrid); x += step }
        var y = 0f; while (y < h) { c.drawLine(0f, y, w, y, pGrid); y += step }

        pScan.shader = LinearGradient(0f, scanY - 40f, 0f, scanY + 4f, intArrayOf(Color.TRANSPARENT, Color.parseColor("#4400F0FF"), Color.parseColor("#AAEC4899")), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, scanY - 40f, w, scanY + 4f, pScan)

        if (isAnimating) {
            scanY = (scanY + 7f) % (h + 60f)
            pulse += 0.08f
            postInvalidateDelayed(30)
        }
    }
}

class TacticalWaveView(context: Context) : View(context) {
    var isAnimating = true
    private var phase = 0f
    private val path = Path()
    private val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat(); val cy = h / 2f
        val colors = intArrayOf(Color.parseColor("#00F0FF"), Color.parseColor("#A855F7"), Color.parseColor("#EC4899"))
        for (layer in 0..2) {
            path.reset()
            pLine.color = colors[layer]
            pLine.strokeWidth = (3.4f - layer * 0.7f)
            val amp = h * (0.42f - layer * 0.08f)
            var x = 0f
            while (x <= w) {
                val norm = x / w
                val env = sin(norm * Math.PI).toFloat()
                val y = cy + sin(norm * 18f + phase * (1.4f + layer * 0.35f) + layer) * amp * env
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 5f
            }
            c.drawPath(path, pLine)
        }
        if (isAnimating) { phase += 0.16f; postInvalidateDelayed(22) }
    }
}

class TacticalGaugeView(context: Context) : View(context) {
    var isAnimating = true
    private var progress = 99.0f
    private var subText = "OVERDRIVE"
    private var rot = 0f
    private val pRing1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#00F0FF"); strokeWidth = 3.5f }
    private val pRing2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#A855F7"); strokeWidth = 2.5f }
    private val pSegOff = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#221E293B") }
    private val pSegOn = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pTop = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8"); textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE }
    private val pBig = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00F0FF"); textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EC4899"); textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE }

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    fun setSpeed(pct: Float, label: String = "OVERDRIVE") {
        subText = label
        ValueAnimator.ofFloat(progress, pct.coerceIn(10f, 100f)).apply {
            duration = 600; interpolator = DecelerateInterpolator()
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.42f
        val d = resources.displayMetrics.density

        // Aggressive counter-rotating HUD arcs
        val rOut = RectF(cx - r * 1.12f, cy - r * 1.12f, cx + r * 1.12f, cy + r * 1.12f)
        c.drawArc(rOut, rot, 75f, false, pRing1)
        c.drawArc(rOut, rot + 180f, 75f, false, pRing1)
        val rIn = RectF(cx - r * 0.68f, cy - r * 0.68f, cx + r * 0.68f, cy + r * 0.68f)
        c.drawArc(rIn, -rot * 1.6f, 110f, false, pRing2)
        c.drawArc(rIn, -rot * 1.6f + 180f, 110f, false, pRing2)

        val segs = 28
        val activeSegs = ((progress / 100f) * segs).toInt()
        pSegOff.strokeWidth = 7.5f * d; pSegOn.strokeWidth = 7.5f * d
        val rect = RectF(cx - r * 0.90f, cy - r * 0.90f, cx + r * 0.90f, cy + r * 0.90f)
        for (i in 0 until segs) {
            val startAngle = -90f + i * (360f / segs)
            val paint = if (i < activeSegs) {
                pSegOn.color = when {
                    i < segs * 0.4 -> Color.parseColor("#00F0FF")
                    i < segs * 0.75 -> Color.parseColor("#A855F7")
                    else -> Color.parseColor("#EC4899")
                }
                pSegOn
            } else pSegOff
            c.drawArc(rect, startAngle, (360f / segs) - 3.5f, false, paint)
        }

        pTop.textSize = r * 0.16f; pBig.textSize = r * 0.39f; pSub.textSize = r * 0.12f
        c.drawText("CORE_SPEED", cx, cy - r * 0.22f, pTop)
        c.drawText("%.1f%%".format(progress), cx, cy + r * 0.15f, pBig)
        c.drawText(subText, cx, cy + r * 0.36f, pSub)

        if (isAnimating) { rot = (rot + 4.5f) % 360f; postInvalidateDelayed(25) }
    }
}

class TacticalGraphView(context: Context) : View(context) {
    var isAnimating = true
    private var tick = 0f
    private val pGrid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2200F0FF"); strokeWidth = 1f }
    private val pCurve = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#00F0FF"); strokeWidth = 3.8f; strokeCap = Paint.Cap.ROUND }
    private val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pDot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EC4899") }
    private val path = Path()
    private val fillPath = Path()

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat()
        for (i in 1..4) {
            c.drawLine(0f, h * i / 5f, w, h * i / 5f, pGrid)
            c.drawLine(w * i / 5f, 0f, w * i / 5f, h, pGrid)
        }
        path.reset(); fillPath.reset()
        var lx = 0f; var ly = h * 0.5f
        for (i in 0..22) {
            val x = w * (i / 22f)
            val y = h * 0.52f - sin(i * 0.75f + tick) * (h * 0.28f) - cos(i * 0.35f - tick * 0.6f) * (h * 0.12f)
            if (i == 0) { path.moveTo(x, y); fillPath.moveTo(x, h); fillPath.lineTo(x, y) }
            else { path.lineTo(x, y); fillPath.lineTo(x, y) }
            lx = x; ly = y
        }
        fillPath.lineTo(w, h); fillPath.close()
        pFill.shader = LinearGradient(0f, 0f, 0f, h, Color.parseColor("#55A855F7"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawPath(fillPath, pFill)
        c.drawPath(path, pCurve)
        c.drawCircle(lx, ly, 6f, pDot)
        if (isAnimating) { tick += 0.18f; postInvalidateDelayed(30) }
    }
}

class TacticalAmberToggle(context: Context) : View(context) {
    var isOn = false
        set(value) { field = value; invalidate() }
    private val pBg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3.2f }
    private val pThumb = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat(); val r = h / 2f
        pBg.color = if (isOn) Color.parseColor("#3300F0FF") else Color.parseColor("#111420")
        pStroke.color = if (isOn) Color.parseColor("#00F0FF") else Color.parseColor("#475569")
        c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), r, r, pBg)
        c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), r, r, pStroke)

        val thumbCx = if (isOn) w - r else r
        pThumb.shader = if (isOn) RadialGradient(thumbCx, r, r * 0.9f, Color.parseColor("#FFFFFF"), Color.parseColor("#A855F7"), Shader.TileMode.CLAMP)
        else RadialGradient(thumbCx, r, r * 0.9f, Color.parseColor("#94A3B8"), Color.parseColor("#334155"), Shader.TileMode.CLAMP)
        c.drawCircle(thumbCx, r, r * 0.76f, pThumb)

        pTxt.textSize = h * 0.36f
        pTxt.color = if (isOn) Color.parseColor("#00F0FF") else Color.parseColor("#94A3B8")
        c.drawText(if (isOn) "ON" else "OFF", if (isOn) w * 0.33f else w * 0.67f, r + pTxt.textSize * 0.35f, pTxt)
    }
}
