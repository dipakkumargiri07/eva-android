package com.eva.assistant

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.sin

class SpatialAuroraView(context: Context) : View(context) {
    private val pBlob = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        c.drawColor(Color.parseColor("#0B0F17"))
        drawBlob(c, w * 0.78f, h * 0.24f, w * 0.65f, "#55EA580C")
        drawBlob(c, w * 0.22f, h * 0.72f, w * 0.60f, "#44D97706")
        drawBlob(c, w * 0.85f, h * 0.78f, w * 0.55f, "#442563EB")
        drawBlob(c, w * 0.25f, h * 0.16f, w * 0.50f, "#3338BDF8")
    }
    private fun drawBlob(c: Canvas, cx: Float, cy: Float, r: Float, hex: String) {
        pBlob.shader = RadialGradient(cx, cy, r, intArrayOf(Color.parseColor(hex), Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, pBlob)
    }
}

class LiquidRibbonWaveView(context: Context) : View(context) {
    var isAnimating = true
    private var phase = 0f
    private val path = Path()
    private val pRibbon = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val cy = h / 2f
        val layers = listOf(
            Triple(0.0f, "#8838BDF8", 5f),
            Triple(1.1f, "#99F59E0B", 4f),
            Triple(2.2f, "#AAFB7185", 3.5f),
            Triple(0.55f, "#EEFFFFFF", 2.5f)
        )
        for ((offset, hex, strokeW) in layers) {
            path.reset()
            val amp = h * (0.28f + 0.05f * sin(phase + offset))
            var x = 0f
            while (x <= w) {
                val norm = x / w
                val env = sin(norm * Math.PI).toFloat()
                val y = cy + (sin(norm * 10.5f + phase + offset) * amp * env) +
                        (cos(norm * 5.2f - phase * 0.7f + offset) * amp * 0.35f * env)
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 12f
            }
            pRibbon.color = Color.parseColor(hex)
            pRibbon.strokeWidth = strokeW * resources.displayMetrics.density * 0.6f
            c.drawPath(path, pRibbon)
        }
        pFill.shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(Color.TRANSPARENT, Color.parseColor("#22FFFFFF"), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, cy - 2f, w, cy + 2f, pFill)

        if (isAnimating) {
            phase += 0.055f
            postInvalidateDelayed(25)
        }
    }
}

class SpatialSpeedGaugeView(context: Context) : View(context) {
    private var progress = 96f
    private var statusLabel = "OPTIMAL"
    private var latencyText = "Checking..."
    private val pTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = Color.parseColor("#33FFFFFF") }
    private val pArc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val pTick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#55FFFFFF"); strokeWidth = 2f }
    private val pBig = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CBD5E1"); textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val pLat = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8"); textAlign = Paint.Align.CENTER }

    fun setStats(pct: Int, status: String, latency: String) {
        statusLabel = status
        latencyText = latency
        ValueAnimator.ofFloat(progress, pct.coerceIn(10, 100).toFloat()).apply {
            duration = 700
            interpolator = DecelerateInterpolator()
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f
        val r = minOf(w, h) * 0.42f
        val d = resources.displayMetrics.density
        pTrack.strokeWidth = 7f * d
        pArc.strokeWidth = 7f * d

        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
        c.drawArc(rect, 135f, 270f, false, pTrack)

        pArc.shader = LinearGradient(cx - r, cy, cx + r, cy, Color.parseColor("#F8FAFC"), Color.parseColor("#FDBA74"), Shader.TileMode.CLAMP)
        c.drawArc(rect, 135f, 270f * (progress / 100f), false, pArc)

        for (i in 0..24) {
            val a = Math.toRadians(135.0 + i * (270.0 / 24.0))
            val r1 = r - 11f * d; val r2 = r - 16f * d
            c.drawLine(cx + (r1 * cos(a)).toFloat(), cy + (r1 * sin(a)).toFloat(), cx + (r2 * cos(a)).toFloat(), cy + (r2 * sin(a)).toFloat(), pTick)
        }

        pBig.textSize = r * 0.48f
        pSub.textSize = r * 0.16f
        pLat.textSize = r * 0.14f
        c.drawText("${progress.toInt()}%", cx, cy + r * 0.08f, pBig)
        c.drawText(statusLabel, cx, cy + r * 0.30f, pSub)
        c.drawText(latencyText, cx, cy + r * 0.48f, pLat)
    }
}

class SpatialGlassToggle(context: Context) : View(context) {
    var isOn = false
        set(value) { field = value; invalidate() }
    private val pTrack = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#66FFFFFF"); strokeWidth = 2.5f }
    private val pThumb = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = h / 2f
        pTrack.color = if (isOn) Color.parseColor("#DDE2E8F0") else Color.parseColor("#33FFFFFF")
        c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), r, r, pTrack)
        c.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), r, r, pStroke)

        val thumbCx = if (isOn) w - r else r
        pThumb.shader = RadialGradient(thumbCx, r, r * 0.85f, Color.WHITE, Color.parseColor("#FED7AA"), Shader.TileMode.CLAMP)
        c.drawCircle(thumbCx, r, r * 0.78f, pThumb)

        pTxt.textSize = h * 0.36f
        pTxt.color = if (isOn) Color.parseColor("#0F172A") else Color.parseColor("#CBD5E1")
        val tx = if (isOn) w * 0.32f else w * 0.68f
        c.drawText(if (isOn) "ON" else "OFF", tx, r + pTxt.textSize * 0.35f, pTxt)
    }
}
