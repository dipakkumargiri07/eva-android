package com.eva.assistant

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class SiriOrbView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class State { IDLE, LISTENING, THINKING, SPEAKING }

    private var state = State.IDLE
    private var phase = 0f
    private var ringRotation = 0f
    private var rippleProgress = 0f
    private var currentAmp = 0f
    private var targetAmp = 0f

    private val blobPaint1 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobPaint2 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobPaint3 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blobPaint4 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val ringRect = RectF()

    init {
        val addMode = PorterDuffXfermode(PorterDuff.Mode.ADD)
        blobPaint1.xfermode = addMode
        blobPaint2.xfermode = addMode
        blobPaint3.xfermode = addMode
        blobPaint4.xfermode = addMode
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun setState(newState: State) {
        state = newState
        if (state == State.IDLE) targetAmp = 0f
    }

    fun setRms(rmsDb: Float) {
        if (state == State.LISTENING) {
            val normalized = ((rmsDb + 2f) / 10f).coerceIn(0f, 1.35f)
            targetAmp = normalized
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val minDim = minOf(width, height).toFloat()
        val baseRadius = minDim / 3.2f

        val phaseSpeed = when (state) {
            State.IDLE -> 0.025f
            State.LISTENING -> 0.08f
            State.THINKING -> 0.16f
            State.SPEAKING -> 0.11f
        }
        val rotSpeed = when (state) {
            State.IDLE -> 0.8f
            State.LISTENING -> 2.5f
            State.THINKING -> 6.5f
            State.SPEAKING -> 3.5f
        }

        phase += phaseSpeed
        ringRotation = (ringRotation + rotSpeed) % 360f

        when (state) {
            State.IDLE -> targetAmp = 0.08f + 0.06f * sin(phase)
            State.THINKING -> targetAmp = 0.35f + 0.12f * sin(phase * 1.8f)
            State.SPEAKING -> targetAmp = 0.45f + 0.38f * sin(phase * 2.6f) * cos(phase * 1.1f)
            State.LISTENING -> {}
        }

        currentAmp += (targetAmp - currentAmp) * 0.2f
        val dynamicR = baseRadius * (1f + currentAmp * 0.32f)
        val orbitOffset = baseRadius * (0.14f + currentAmp * 0.14f)

        if (state == State.LISTENING || state == State.SPEAKING) {
            rippleProgress = (rippleProgress + 0.025f) % 1f
            drawRipple(canvas, cx, cy, dynamicR, rippleProgress)
            drawRipple(canvas, cx, cy, dynamicR, (rippleProgress + 0.5f) % 1f)
        }

        drawPlasmaBlob(canvas, blobPaint1, cx + cos(phase) * orbitOffset, cy + sin(phase) * orbitOffset, dynamicR * 1.18f, Color.argb(215, 0, 229, 255))
        drawPlasmaBlob(canvas, blobPaint2, cx + cos(phase * 1.15f + 2.09f) * orbitOffset, cy + sin(phase * 1.15f + 2.09f) * orbitOffset, dynamicR * 1.15f, Color.argb(205, 195, 0, 255))
        drawPlasmaBlob(canvas, blobPaint3, cx + cos(phase * 0.85f + 4.18f) * orbitOffset, cy + sin(phase * 0.85f + 4.18f) * orbitOffset, dynamicR * 1.12f, Color.argb(205, 0, 102, 255))
        drawPlasmaBlob(canvas, blobPaint4, cx + sin(phase * 1.3f) * (orbitOffset * 0.8f), cy + cos(phase * 1.3f) * (orbitOffset * 0.8f), dynamicR * 0.95f, Color.argb(170, 0, 255, 195))

        val ringRadius = dynamicR * 0.92f
        ringRect.set(cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius)
        ringPaint.strokeWidth = (minDim * 0.032f).coerceAtLeast(2.5f)
        ringPaint.shader = SweepGradient(
            cx, cy,
            intArrayOf(Color.TRANSPARENT, Color.argb(220, 0, 229, 255), Color.argb(230, 255, 255, 255), Color.argb(200, 180, 0, 255), Color.TRANSPARENT),
            floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        )

        canvas.save()
        canvas.rotate(ringRotation, cx, cy)
        canvas.drawArc(ringRect, 0f, 130f, false, ringPaint)
        canvas.drawArc(ringRect, 180f, 110f, false, ringPaint)
        canvas.restore()

        val innerR = dynamicR * 0.72f
        ringRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
        ringPaint.strokeWidth = (minDim * 0.02f).coerceAtLeast(1.8f)
        canvas.save()
        canvas.rotate(-ringRotation * 1.4f, cx, cy)
        canvas.drawArc(ringRect, 45f, 150f, false, ringPaint)
        canvas.restore()

        corePaint.shader = RadialGradient(
            cx, cy, dynamicR * 0.62f,
            intArrayOf(Color.argb(245, 255, 255, 255), Color.argb(140, 0, 229, 255), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, dynamicR * 0.62f, corePaint)

        postInvalidateOnAnimation()
    }

    private fun drawPlasmaBlob(canvas: Canvas, paint: Paint, x: Float, y: Float, radius: Float, centerColor: Int) {
        paint.shader = RadialGradient(x, y, radius, intArrayOf(centerColor, Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, radius, paint)
    }

    private fun drawRipple(canvas: Canvas, cx: Float, cy: Float, baseR: Float, progress: Float) {
        val maxExpand = baseR * 0.65f
        val r = baseR * 0.9f + (maxExpand * progress)
        val alpha = ((1f - progress) * 140).toInt().coerceIn(0, 255)
        ripplePaint.color = if (state == State.SPEAKING) Color.argb(alpha, 195, 0, 255) else Color.argb(alpha, 0, 229, 255)
        ripplePaint.strokeWidth = (3.5f * (1f - progress)).coerceAtLeast(1f)
        canvas.drawCircle(cx, cy, r, ripplePaint)
    }
}
