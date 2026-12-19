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
    private var currentAmp = 0f
    private var targetAmp = 0f

    private val paint1 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paint2 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paint3 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        paint1.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
        paint2.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
        paint3.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun setState(newState: State) {
        state = newState
        if (state == State.IDLE) targetAmp = 0f
    }

    fun setRms(rmsDb: Float) {
        if (state == State.LISTENING) {
            val normalized = ((rmsDb + 2f) / 12f).coerceIn(0f, 1.2f)
            targetAmp = normalized
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val baseRadius = (minOf(width, height) / 2.8f)

        val speed = when (state) {
            State.IDLE -> 0.03f
            State.LISTENING -> 0.08f
            State.THINKING -> 0.15f
            State.SPEAKING -> 0.11f
        }
        phase += speed

        if (state == State.SPEAKING) {
            targetAmp = 0.4f + 0.3f * sin(phase * 2.2f)
        } else if (state == State.THINKING) {
            targetAmp = 0.35f
        } else if (state == State.IDLE) {
            targetAmp = 0.07f * sin(phase)
        }

        currentAmp += (targetAmp - currentAmp) * 0.18f
        val dynamicR = baseRadius * (1f + currentAmp * 0.35f)
        val offset = baseRadius * (0.12f + currentAmp * 0.12f)

        // Cyan Blob
        val x1 = cx + cos(phase) * offset
        val y1 = cy + sin(phase) * offset
        paint1.shader = RadialGradient(
            x1, y1, dynamicR * 1.15f,
            intArrayOf(Color.argb(210, 0, 229, 255), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(x1, y1, dynamicR * 1.15f, paint1)

        // Purple/Magenta Blob
        val x2 = cx + cos(phase + 2.1f) * offset
        val y2 = cy + sin(phase + 2.1f) * offset
        paint2.shader = RadialGradient(
            x2, y2, dynamicR * 1.15f,
            intArrayOf(Color.argb(200, 180, 0, 255), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(x2, y2, dynamicR * 1.15f, paint2)

        // Electric Blue Blob
        val x3 = cx + cos(phase + 4.2f) * offset
        val y3 = cy + sin(phase + 4.2f) * offset
        paint3.shader = RadialGradient(
            x3, y3, dynamicR * 1.1f,
            intArrayOf(Color.argb(200, 0, 110, 255), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(x3, y3, dynamicR * 1.1f, paint3)

        // Bright Core
        corePaint.shader = RadialGradient(
            cx, cy, dynamicR * 0.65f,
            intArrayOf(Color.argb(230, 255, 255, 255), Color.argb(90, 0, 229, 255), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, dynamicR * 0.65f, corePaint)

        postInvalidateOnAnimation()
    }
}
