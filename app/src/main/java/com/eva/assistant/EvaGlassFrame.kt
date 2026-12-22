package com.eva.assistant

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable

object EvaGlassFrame {
    fun card(d: Float, isPurpleAccent: Boolean = false, radiusDp: Float = 13f): Drawable {
        val rimColors = if (isPurpleAccent) {
            intArrayOf(Color.parseColor("#88A855F7"), Color.parseColor("#5538BDF8"))
        } else {
            intArrayOf(Color.parseColor("#8800F0FF"), Color.parseColor("#55A855F7"))
        }
        val outerRim = GradientDrawable(GradientDrawable.Orientation.TL_BR, rimColors).apply {
            cornerRadius = radiusDp * d
        }
        val innerGlass = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#EB131D31"), Color.parseColor("#EB090E1A"))
        ).apply {
            cornerRadius = (radiusDp - 1f) * d
        }
        val topSheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#24FFFFFF"), Color.TRANSPARENT)
        ).apply {
            cornerRadius = (radiusDp - 1f) * d
        }
        val inset = (1.25f * d).toInt().coerceAtLeast(1)
        return LayerDrawable(arrayOf(outerRim, innerGlass, topSheen)).apply {
            setLayerInset(1, inset, inset, inset, inset)
            setLayerInset(2, inset, inset, inset, (18f * d).toInt())
        }
    }

    fun pill(d: Float, glowCyan: Boolean = true, radiusDp: Float = 20f): Drawable {
        val stroke = if (glowCyan) "#8800F0FF" else "#6694A3B8"
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#E61A263B"), Color.parseColor("#E60B111E"))
        ).apply {
            setStroke((1.2f * d).toInt().coerceAtLeast(1), Color.parseColor(stroke))
            cornerRadius = radiusDp * d
        }
    }
}
