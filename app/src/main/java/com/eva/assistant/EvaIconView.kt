package com.eva.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class EvaIconView(context: Context, private val iconType: String, private val colorHex: String) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(colorHex)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(colorHex)
        style = Paint.Style.FILL
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.36f
        paint.strokeWidth = maxOf(2.2f, minOf(w, h) * 0.08f)

        when (iconType) {
            "power" -> {
                c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), -60f, 300f, false, paint)
                c.drawLine(cx, cy - r * 1.15f, cx, cy - r * 0.1f, paint)
            }
            "brain" -> {
                c.drawArc(RectF(cx - r, cy - r * 0.9f, cx, cy + r * 0.9f), 90f, 180f, false, paint)
                c.drawArc(RectF(cx, cy - r * 0.9f, cx + r, cy + r * 0.9f), -90f, 180f, false, paint)
                c.drawLine(cx, cy - r * 0.8f, cx, cy + r * 0.8f, paint)
                c.drawCircle(cx - r * 0.45f, cy - r * 0.25f, r * 0.16f, fillPaint)
                c.drawCircle(cx + r * 0.45f, cy + r * 0.25f, r * 0.16f, fillPaint)
            }
            "vault" -> {
                c.drawRoundRect(RectF(cx - r, cy - r * 0.72f, cx + r, cy + r * 0.72f), r * 0.25f, r * 0.25f, paint)
                c.drawCircle(cx - r * 0.42f, cy, r * 0.22f, paint)
                c.drawCircle(cx + r * 0.42f, cy, r * 0.22f, paint)
                c.drawLine(cx - r * 0.42f, cy + r * 0.22f, cx + r * 0.42f, cy + r * 0.22f, paint)
            }
            "vision" -> {
                c.drawRoundRect(RectF(cx - r, cy - r * 0.7f, cx + r, cy + r * 0.7f), r * 0.28f, r * 0.28f, paint)
                c.drawCircle(cx, cy, r * 0.34f, paint)
                c.drawCircle(cx + r * 0.6f, cy - r * 0.35f, r * 0.1f, fillPaint)
            }
            "clock" -> {
                c.drawCircle(cx, cy, r, paint)
                c.drawLine(cx, cy, cx, cy - r * 0.55f, paint)
                c.drawLine(cx, cy, cx + r * 0.45f, cy + r * 0.25f, paint)
            }
            "todo" -> {
                c.drawRoundRect(RectF(cx - r * 0.85f, cy - r, cx + r * 0.85f, cy + r), r * 0.22f, r * 0.22f, paint)
                c.drawLine(cx - r * 0.4f, cy - r * 0.35f, cx + r * 0.45f, cy - r * 0.35f, paint)
                c.drawLine(cx - r * 0.4f, cy + r * 0.05f, cx + r * 0.45f, cy + r * 0.05f, paint)
                c.drawLine(cx - r * 0.4f, cy + r * 0.45f, cx + r * 0.2f, cy + r * 0.45f, paint)
            }
            "api" -> {
                c.drawCircle(cx, cy, r * 0.26f, fillPaint)
                for (i in 0 until 5) {
                    val a = Math.toRadians((i * 72 - 90).toDouble())
                    val nx = cx + (r * 0.92f * cos(a)).toFloat()
                    val ny = cy + (r * 0.92f * sin(a)).toFloat()
                    c.drawLine(cx, cy, nx, ny, paint)
                    c.drawCircle(nx, ny, r * 0.18f, fillPaint)
                }
            }
            "mic" -> {
                c.drawRoundRect(RectF(cx - r * 0.35f, cy - r * 0.9f, cx + r * 0.35f, cy + r * 0.2f), r * 0.35f, r * 0.35f, paint)
                c.drawArc(RectF(cx - r * 0.65f, cy - r * 0.3f, cx + r * 0.65f, cy + r * 0.6f), 0f, 180f, false, paint)
                c.drawLine(cx, cy + r * 0.6f, cx, cy + r, paint)
            }
            "overlay" -> {
                c.drawRoundRect(RectF(cx - r, cy - r * 0.75f, cx + r, cy + r * 0.75f), r * 0.22f, r * 0.22f, paint)
                c.drawLine(cx - r, cy - r * 0.25f, cx + r, cy - r * 0.25f, paint)
            }
            "wave" -> {
                val heights = floatArrayOf(0.35f, 0.85f, 0.55f, 1.0f, 0.45f)
                val step = (r * 1.9f) / (heights.size - 1)
                heights.forEachIndexed { i, hf ->
                    val x = cx - r * 0.95f + i * step
                    c.drawLine(x, cy - r * hf, x, cy + r * hf, paint)
                }
            }
            "mail" -> {
                c.drawRoundRect(RectF(cx - r, cy - r * 0.7f, cx + r, cy + r * 0.7f), r * 0.2f, r * 0.2f, paint)
                c.drawLine(cx - r * 0.9f, cy - r * 0.55f, cx, cy + r * 0.1f, paint)
                c.drawLine(cx + r * 0.9f, cy - r * 0.55f, cx, cy + r * 0.1f, paint)
            }
            "shield" -> {
                c.drawArc(RectF(cx - r * 0.85f, cy - r * 0.9f, cx + r * 0.85f, cy + r * 0.9f), 0f, 180f, false, paint)
                c.drawLine(cx - r * 0.85f, cy, cx - r * 0.85f, cy - r * 0.65f, paint)
                c.drawLine(cx + r * 0.85f, cy, cx + r * 0.85f, cy - r * 0.65f, paint)
                c.drawLine(cx - r * 0.85f, cy - r * 0.65f, cx + r * 0.85f, cy - r * 0.65f, paint)
            }
            "gear" -> {
                c.drawCircle(cx, cy, r * 0.45f, paint)
                for (i in 0 until 8) {
                    val a = Math.toRadians((i * 45).toDouble())
                    c.drawLine(
                        cx + (r * 0.65f * cos(a)).toFloat(), cy + (r * 0.65f * sin(a)).toFloat(),
                        cx + (r * 1.0f * cos(a)).toFloat(), cy + (r * 1.0f * sin(a)).toFloat(), paint
                    )
                }
            }
        }
    }
}

class EvaToggleSwitch(context: Context) : View(context) {
    var isOn: Boolean = false
        set(value) { field = value; invalidate() }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = h / 2f
        trackPaint.color = if (isOn) Color.parseColor("#38BDF8") else Color.parseColor("#1E293B")
        c.drawRoundRect(RectF(0f, 0f, w, h), r, r, trackPaint)
        val thumbR = r * 0.76f
        val thumbCx = if (isOn) w - r else r
        c.drawCircle(thumbCx, r, thumbR, thumbPaint)
    }
}
