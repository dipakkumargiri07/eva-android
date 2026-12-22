package com.eva.assistant

import android.content.Context
import android.graphics.*
import android.view.View

class EvaLedBarView(
    context: Context,
    private val segments: Int = 28,
    private val activeColor: String = "#00F0FF"
) : View(context) {
    var progress: Float = 0.73f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }

    private val pOn = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pOff = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.parseColor("#2238BDF8") }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat(); val d = resources.displayMetrics.density
        val gap = 2.2f * d
        val segW = ((w - gap * (segments - 1)) / segments).coerceAtLeast(2f)
        val litCount = (segments * progress).toInt()
        pOn.color = Color.parseColor(activeColor)
        pOn.setShadowLayer(6f, 0f, 0f, Color.parseColor(activeColor))

        for (i in 0 until segments) {
            val l = i * (segW + gap)
            val r = l + segW
            val rect = RectF(l, 0f, r, h)
            c.drawRoundRect(rect, 1.5f * d, 1.5f * d, if (i < litCount) pOn else pOff)
        }
    }
}

class EvaArcSpinnerView(context: Context) : View(context) {
    var isSpinning = true
    var isCompleted = false
    private var angle = 0f

    private val pTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#2894A3B8") }
    private val pArc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = Color.parseColor("#00F0FF") }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val d = resources.displayMetrics.density
        val pad = 2.5f * d
        val rect = RectF(pad, pad, width - pad, height - pad)
        pTrack.strokeWidth = 2.2f * d
        pArc.strokeWidth = 2.4f * d
        c.drawOval(rect, pTrack)

        if (isCompleted) {
            c.drawArc(rect, 0f, 360f, false, pArc)
        } else if (isSpinning) {
            c.drawArc(rect, angle, 240f, false, pArc)
            angle = (angle + 9f) % 360f
            postInvalidateDelayed(28)
        }
    }
}

class EvaHudIconView(
    context: Context,
    private val kind: String,
    private val tintHex: String = "#38BDF8"
) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat(); val d = resources.displayMetrics.density
        p.color = Color.parseColor(tintHex)
        p.strokeWidth = 1.7f * d

        when (kind) {
            "cpu" -> {
                c.drawRoundRect(RectF(w * 0.26f, h * 0.26f, w * 0.74f, h * 0.74f), 3f * d, 3f * d, p)
                c.drawRect(RectF(w * 0.39f, h * 0.39f, w * 0.61f, h * 0.61f), p)
                for (f in listOf(0.36f, 0.50f, 0.64f)) {
                    c.drawLine(w * f, h * 0.12f, w * f, h * 0.26f, p)
                    c.drawLine(w * f, h * 0.74f, w * f, h * 0.88f, p)
                    c.drawLine(w * 0.12f, h * f, w * 0.26f, h * f, p)
                    c.drawLine(w * 0.74f, h * f, w * 0.88f, h * f, p)
                }
            }
            "ram" -> {
                c.drawRoundRect(RectF(w * 0.14f, h * 0.30f, w * 0.86f, h * 0.68f), 2.5f * d, 2.5f * d, p)
                for (f in listOf(0.28f, 0.44f, 0.60f, 0.74f)) {
                    c.drawLine(w * f, h * 0.42f, w * f, h * 0.56f, p)
                    c.drawLine(w * f, h * 0.68f, w * f, h * 0.78f, p)
                }
            }
            "storage" -> {
                c.drawOval(RectF(w * 0.22f, h * 0.18f, w * 0.78f, h * 0.36f), p)
                c.drawLine(w * 0.22f, h * 0.27f, w * 0.22f, h * 0.72f, p)
                c.drawLine(w * 0.78f, h * 0.27f, w * 0.78f, h * 0.72f, p)
                c.drawArc(RectF(w * 0.22f, h * 0.40f, w * 0.78f, h * 0.56f), 0f, 180f, false, p)
                c.drawArc(RectF(w * 0.22f, h * 0.62f, w * 0.78f, h * 0.80f), 0f, 180f, false, p)
            }
            "thermal" -> {
                c.drawRoundRect(RectF(w * 0.41f, h * 0.16f, w * 0.59f, h * 0.64f), 5f * d, 5f * d, p)
                c.drawCircle(w * 0.50f, h * 0.72f, w * 0.15f, p)
                c.drawLine(w * 0.50f, h * 0.36f, w * 0.50f, h * 0.66f, p)
            }
            "shield" -> {
                val path = Path().apply {
                    moveTo(w * 0.50f, h * 0.15f)
                    lineTo(w * 0.80f, h * 0.28f)
                    lineTo(w * 0.80f, h * 0.54f)
                    quadTo(w * 0.80f, h * 0.76f, w * 0.50f, h * 0.86f)
                    quadTo(w * 0.20f, h * 0.76f, w * 0.20f, h * 0.54f)
                    lineTo(w * 0.20f, h * 0.28f)
                    close()
                }
                c.drawPath(path, p)
                c.drawCircle(w * 0.50f, h * 0.50f, w * 0.12f, p)
            }
            "behavior" -> {
                c.drawCircle(w * 0.46f, h * 0.34f, w * 0.13f, p)
                c.drawArc(RectF(w * 0.22f, h * 0.52f, w * 0.70f, h * 0.84f), 180f, 180f, false, p)
                c.drawCircle(w * 0.74f, h * 0.68f, w * 0.11f, p)
            }
            "mic" -> {
                c.drawRoundRect(RectF(w * 0.38f, h * 0.16f, w * 0.62f, h * 0.56f), 6f * d, 6f * d, p)
                c.drawArc(RectF(w * 0.26f, h * 0.32f, w * 0.74f, h * 0.70f), 0f, 180f, false, p)
                c.drawLine(w * 0.50f, h * 0.70f, w * 0.50f, h * 0.85f, p)
                c.drawLine(w * 0.36f, h * 0.85f, w * 0.64f, h * 0.85f, p)
            }
            "vision" -> {
                val b = 0.20f; val e = 0.80f; val l = 0.16f
                c.drawLine(w * b, h * b, w * (b + l), h * b, p); c.drawLine(w * b, h * b, w * b, h * (b + l), p)
                c.drawLine(w * e, h * b, w * (e - l), h * b, p); c.drawLine(w * e, h * b, w * e, h * (b + l), p)
                c.drawLine(w * b, h * e, w * (b + l), h * e, p); c.drawLine(w * b, h * e, w * b, h * (e - l), p)
                c.drawLine(w * e, h * e, w * (e - l), h * e, p); c.drawLine(w * e, h * e, w * e, h * (e - l), p)
                c.drawCircle(w * 0.50f, h * 0.50f, w * 0.14f, p)
            }
            "gear" -> {
                c.drawCircle(w * 0.50f, h * 0.50f, w * 0.16f, p)
                c.drawCircle(w * 0.50f, h * 0.50f, w * 0.29f, p)
                for (deg in 0 until 360 step 45) {
                    val rad = Math.toRadians(deg.toDouble())
                    c.drawLine(
                        w * 0.50f + (w * 0.29f * Math.cos(rad)).toFloat(),
                        h * 0.50f + (h * 0.29f * Math.sin(rad)).toFloat(),
                        w * 0.50f + (w * 0.39f * Math.cos(rad)).toFloat(),
                        h * 0.50f + (h * 0.39f * Math.sin(rad)).toFloat(), p
                    )
                }
            }
            "mail" -> {
                c.drawRoundRect(RectF(w * 0.16f, h * 0.26f, w * 0.84f, h * 0.74f), 3f * d, 3f * d, p)
                c.drawLine(w * 0.18f, h * 0.30f, w * 0.50f, h * 0.54f, p)
                c.drawLine(w * 0.82f, h * 0.30f, w * 0.50f, h * 0.54f, p)
            }
            "api" -> {
                c.drawCircle(w * 0.50f, h * 0.50f, w * 0.10f, p)
                val pts = listOf(0.24f to 0.26f, 0.76f to 0.26f, 0.24f to 0.74f, 0.76f to 0.74f)
                for ((px, py) in pts) {
                    c.drawLine(w * 0.50f, h * 0.50f, w * px, h * py, p)
                    c.drawCircle(w * px, h * py, w * 0.08f, p)
                }
            }
        }
    }
}
