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
    fun panelBg(d: Float, fill: String = "#161A20", stroke: String = "#374151", radius: Float = 10f): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(fill))
            setStroke((1.3f * d).toInt(), Color.parseColor(stroke))
            cornerRadius = radius * d
        }
    }

    fun amberBtnBg(d: Float): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#66F59E0B"), Color.parseColor("#33EA580C"))
        ).apply {
            setStroke((1.6f * d).toInt(), Color.parseColor("#F59E0B"))
            cornerRadius = 8f * d
        }
    }
}

class TacticalWaveView(context: Context) : View(context) {
    var isAnimating = true
    private var phase = 0f
    private val path = Path()
    private val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f }

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    override fun onDraw(c: Canvas) { if (width <= 0 || height <= 0) return;
        val w = width.toFloat(); val h = height.toFloat(); val cy = h / 2f
        val alphas = intArrayOf(220, 140, 80)
        for (layer in 0..2) {
            path.reset()
            pLine.color = Color.argb(alphas[layer], 245, 158, 11)
            val amp = h * (0.34f - layer * 0.08f)
            var x = 0f
            while (x <= w) {
                val norm = x / w
                val env = sin(norm * Math.PI).toFloat()
                val y = cy + sin(norm * 14f + phase + layer * 0.8f) * amp * env
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 6f
            }
            c.drawPath(path, pLine)
        }
        if (isAnimating) { phase += 0.08f; postInvalidateDelayed(35) }
    }
}

class TacticalGaugeView(context: Context) : View(context) {
    private var progress = 98.4f
    private var subText = "LATENCY_CORRECTED"
    private val pOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#4B5563"); strokeWidth = 4f }
    private val pSegOff = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#2A2F38") }
    private val pSegOn = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pTop = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#9CA3AF"); textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE }
    private val pBig = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F59E0B"); textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#9CA3AF"); textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE }

    fun setSpeed(pct: Float, label: String = "LATENCY_CORRECTED") {
        subText = label
        ValueAnimator.ofFloat(progress, pct.coerceIn(10f, 100f)).apply {
            duration = 650; interpolator = DecelerateInterpolator()
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(c: Canvas) { if (width <= 0 || height <= 0) return;
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.43f
        val d = resources.displayMetrics.density
        c.drawCircle(cx, cy, r * 1.08f, pOuter)

        val segs = 28
        val activeSegs = ((progress / 100f) * segs).toInt()
        pSegOff.strokeWidth = 7f * d; pSegOn.strokeWidth = 7f * d
        val rect = RectF(cx - r * 0.88f, cy - r * 0.88f, cx + r * 0.88f, cy + r * 0.88f)
        for (i in 0 until segs) {
            val startAngle = -90f + i * (360f / segs)
            val paint = if (i < activeSegs) {
                pSegOn.color = if (i > segs * 0.65) Color.parseColor("#EA580C") else Color.parseColor("#F59E0B")
                pSegOn
            } else pSegOff
            c.drawArc(rect, startAngle, (360f / segs) - 3.5f, false, paint)
        }

        pTop.textSize = r * 0.16f
        pBig.textSize = r * 0.40f
        pSub.textSize = r * 0.11f
        c.drawText("SYS_SPEED:", cx, cy - r * 0.22f, pTop)
        c.drawText("%.1f%%".format(progress), cx, cy + r * 0.15f, pBig)
        c.drawText(subText, cx, cy + r * 0.36f, pSub)
    }
}

class TacticalGraphView(context: Context) : View(context) {
    var isAnimating = true
    private var tick = 0f
    private val pGrid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1F2937"); strokeWidth = 1.2f }
    private val pCurve = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#F59E0B"); strokeWidth = 3.5f; strokeCap = Paint.Cap.ROUND }
    private val pDot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FDE68A") }
    private val path = Path()

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    override fun onDraw(c: Canvas) { if (width <= 0 || height <= 0) return;
        val w = width.toFloat(); val h = height.toFloat()
        for (i in 1..4) {
            c.drawLine(0f, h * i / 5f, w, h * i / 5f, pGrid)
            c.drawLine(w * i / 5f, 0f, w * i / 5f, h, pGrid)
        }
        path.reset()
        var lx = 0f; var ly = h * 0.5f
        for (i in 0..20) {
            val x = w * (i / 20f)
            val y = h * 0.55f - sin(i * 0.65f + tick) * (h * 0.22f) - (i / 20f) * (h * 0.15f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            lx = x; ly = y
        }
        c.drawPath(path, pCurve)
        c.drawCircle(lx, ly, 5.5f, pDot)
        if (isAnimating) { tick += 0.10f; postInvalidateDelayed(60) }
    }
}

class TacticalAmberToggle(context: Context) : View(context) {
    var isOn = false
        set(value) { field = value; invalidate() }
    private val pBg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f }
    private val pThumb = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }

    override fun onDraw(c: Canvas) { if (width <= 0 || height <= 0) return;
        val w = width.toFloat(); val h = height.toFloat(); val r = h / 2f
        pBg.color = Color.parseColor("#111419")
        pStroke.color = if (isOn) Color.parseColor("#F59E0B") else Color.parseColor("#4B5563")
        c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), r, r, pBg)
        c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), r, r, pStroke)

        val thumbCx = if (isOn) w - r else r
        pThumb.shader = if (isOn) RadialGradient(thumbCx, r, r * 0.85f, Color.parseColor("#FEF3C7"), Color.parseColor("#EA580C"), Shader.TileMode.CLAMP)
        else RadialGradient(thumbCx, r, r * 0.85f, Color.parseColor("#9CA3AF"), Color.parseColor("#4B5563"), Shader.TileMode.CLAMP)
        c.drawCircle(thumbCx, r, r * 0.74f, pThumb)

        pTxt.textSize = h * 0.36f
        pTxt.color = if (isOn) Color.parseColor("#F59E0B") else Color.parseColor("#9CA3AF")
        c.drawText(if (isOn) "ON" else "OFF", if (isOn) w * 0.33f else w * 0.67f, r + pTxt.textSize * 0.35f, pTxt)
    }
}
