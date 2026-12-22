package com.eva.assistant

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.sin

class EvaFloatingOrbView(context: Context) : View(context) {

    var isAnimating = true
    private var rotationAngle = 0f
    private var rippleRadius = 0f
    private var rippleAlpha = 255

    private val pGlow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pTicks = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pTextDegree = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#7700F0FF"); typeface = Typeface.MONOSPACE; textAlign = Paint.Align.CENTER }
    private val pSphere = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pSpec = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pRipple = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f }
    private val pCore = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)

        // Smooth wave ripple animator
        ValueAnimator.ofFloat(0.9f, 1.6f).apply {
            duration = 2400
            repeatCount = ValueAnimator.INFINITE
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                val f = animator.animatedValue as Float
                rippleRadius = f
                rippleAlpha = ((1f - (f - 0.9f) / 0.7f) * 160).toInt().coerceIn(0, 255)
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
        val cx = w / 2f
        val cy = h / 2f
        val rBase = minOf(w, h) * 0.28f

        // 1. Outer Translucent Ripple Waves (Expanding shockwave rings)
        pRipple.color = Color.argb((rippleAlpha * 0.7f).toInt(), 0, 240, 255)
        c.drawCircle(cx, cy, rBase * rippleRadius, pRipple)
        pRipple.color = Color.argb((rippleAlpha * 0.35f).toInt(), 168, 85, 247)
        c.drawCircle(cx, cy, rBase * (rippleRadius * 0.85f), pRipple)

        // 2. 3D Ambient Backlight Aura
        pGlow.shader = RadialGradient(cx, cy, rBase * 1.8f,
            intArrayOf(Color.parseColor("#4400F0FF"), Color.parseColor("#22A855F7"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, rBase * 1.8f, pGlow)

        // 3. Concentric Holographic Degree & Telemetry Ring
        val rRing = rBase * 1.34f
        pRing.strokeWidth = 1.2f * d
        pRing.color = Color.parseColor("#3300F0FF")
        c.drawCircle(cx, cy, rRing, pRing)

        pTextDegree.textSize = 6.2f * d
        val degrees = listOf(0 to "0°", 30 to "30°", 60 to "60°", 90 to "90°", 120 to "120°", 150 to "150°", 180 to "180°", 210 to "210°", 240 to "240°", 270 to "270°", 300 to "300°", 330 to "330°")
        for ((deg, str) in degrees) {
            val rad = Math.toRadians((deg - 90 + rotationAngle * 0.4).toDouble())
            val tx = cx + (rRing * 1.15f * cos(rad)).toFloat()
            val ty = cy + (rRing * 1.15f * sin(rad)).toFloat() + 2.2f * d
            c.drawText(str, tx, ty, pTextDegree)
        }

        // Orbital micro-ticks
        for (i in 0 until 60) {
            val rad = Math.toRadians(i * 6.0 - rotationAngle * 0.5)
            val len = if (i % 5 == 0) 5.5f * d else 2.5f * d
            pTicks.strokeWidth = if (i % 5 == 0) 1.4f * d else 0.8f * d
            pTicks.color = if (i % 5 == 0) Color.parseColor("#8800F0FF") else Color.parseColor("#2238BDF8")
            c.drawLine(
                cx + (rRing * cos(rad)).toFloat(), cy + (rRing * sin(rad)).toFloat(),
                cx + ((rRing + len) * cos(rad)).toFloat(), cy + ((rRing + len) * sin(rad)).toFloat(), pTicks
            )
        }

        // 4. Multi-Layer 3D Iridescent Liquid-Glass Sphere
        pSphere.shader = RadialGradient(cx - rBase * 0.28f, cy - rBase * 0.28f, rBase * 1.4f,
            intArrayOf(Color.parseColor("#E093C5FD"), Color.parseColor("#AA00F0FF"), Color.parseColor("#99A855F7"), Color.parseColor("#F20B1120")),
            floatArrayOf(0f, 0.35f, 0.75f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, rBase, pSphere)

        // Counter-rotating internal plasma threads
        c.save()
        c.clipPath(Path().apply { addCircle(cx, cy, rBase * 0.95f, Path.Direction.CW) })
        for (k in 0..2) {
            c.save()
            c.rotate(rotationAngle * (22f + k * 12f) * (if (k % 2 == 0) 1 else -1), cx, cy)
            pCore.strokeWidth = (2.6f - k * 0.6f) * d
            pCore.color = when (k) {
                0 -> Color.parseColor("#9900F0FF")
                1 -> Color.parseColor("#88C084FC")
                else -> Color.parseColor("#77F472B6")
            }
            val ov = RectF(cx - rBase * 0.9f, cy - rBase * (0.35f + k * 0.12f), cx + rBase * 0.9f, cy + rBase * (0.35f + k * 0.12f))
            c.drawOval(ov, pCore)
            c.restore()
        }
        c.restore()

        // 3D Glass Surface Specular Highlight & Rim
        pSpec.shader = RadialGradient(cx - rBase * 0.35f, cy - rBase * 0.35f, rBase * 0.52f,
            Color.parseColor("#C8FFFFFF"), Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
        c.drawCircle(cx - rBase * 0.32f, cy - rBase * 0.32f, rBase * 0.42f, pSpec)

        pRing.strokeWidth = 1.8f * d
        pRing.color = Color.parseColor("#66E0F2FE")
        c.drawCircle(cx, cy, rBase, pRing)

        if (isAnimating) {
            rotationAngle = (rotationAngle + 1.6f) % 360f
            postInvalidateDelayed(25)
        }
    }
}
