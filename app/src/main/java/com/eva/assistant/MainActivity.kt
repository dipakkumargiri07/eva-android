package com.eva.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        fun Int.dp() = (this * dp).toInt()

        val rootFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#060810"))
        }

        // 1. Exact Custom DeepScan & Matrix View
        val deepScanView = EvaDeepScanView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        rootFrame.addView(deepScanView)

        // 2. Foreground UI Overlay Layout
        val overlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp(), 12.dp(), 16.dp(), 14.dp())
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }

        // TOP STATUS BAR SPACE
        overlay.addView(Space(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 26.dp())
        })

        // TOP HEADER: "EVA AI" & Status Pill
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(6.dp(), 0, 6.dp(), 2.dp())
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "EVA AI"; textSize = 28f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
        })
        titleCol.addView(TextView(this).apply {
            text = "v6.5 TACTICAL CORE • DEEP SYSTEM SCAN"; textSize = 10.5f; typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#00E5FF")); setPadding(0, 1.dp(), 0, 0)
        })
        val pill = TextView(this).apply {
            text = "● DEEP SCAN IN PROGRESS • 84%"
            textSize = 9.2f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00E5FF"))
            setPadding(10.dp(), 6.dp(), 10.dp(), 6.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1A00F0FF"))
                setStroke((1.2f * dp).toInt(), Color.parseColor("#4400F0FF"))
                cornerRadius = 14f * dp
            }
        }
        topRow.addView(titleCol); topRow.addView(pill)
        overlay.addView(topRow)

        // TELEMETRY RIBBON
        val telemetryTv = TextView(this).apply {
            text = "SYS_HEALTH: 84% • CPU: 4.2% • RAM: 138MB • CACHE: 0.1MB • LATENCY: 14ms"
            textSize = 8.5f; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#94A3B8"))
            setPadding(6.dp(), 6.dp(), 6.dp(), 4.dp())
        }
        overlay.addView(telemetryTv)

        // MIDDLE SPACE FOR THE FLOATING CARD (rendered by custom view)
        val spaceMid = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        overlay.addView(spaceMid)

        // 3. GLOWING "⚡ APPLY AUTO-FIX" BUTTON
        val btnContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(18.dp(), 0, 18.dp(), 10.dp())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 14.dp()
            }
        }
        val fixBtn = TextView(this).apply {
            text = "⚡ APPLY AUTO-FIX"; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(0, 14.dp(), 0, 14.dp())
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#CC00F0FF"), Color.parseColor("#CCA855F7"))
            ).apply {
                setStroke((1.8f * dp).toInt(), Color.parseColor("#00F0FF"))
                cornerRadius = 22f * dp
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            setOnClickListener { applyAutoFix() }
        }
        btnContainer.addView(fixBtn)
        overlay.addView(btnContainer)

        // 4. METADATA FOOTER
        val footerTv = TextView(this).apply {
            text = "Created by: Dipak • 9340680264 • dipakkumargiri07@gmail.com"
            textSize = 10.5f; typeface = Typeface.MONOSPACE; gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, 0, 0, 6.dp())
        }
        overlay.addView(footerTv)

        // ANDROID NAV PILL GESTURE SPACE
        overlay.addView(Space(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 12.dp())
        })

        rootFrame.addView(overlay)
        setContentView(rootFrame)
    }

    private fun applyAutoFix() {
        Toast.makeText(this, "Applying Auto-Fix & Core Alignment...", Toast.LENGTH_SHORT).show()
        CoroutineScope(Dispatchers.Main).launch {
            val res = EvaDeepAnalyzer.applyUserApprovedFixes(this@MainActivity, false)
            AlertDialog.Builder(this@MainActivity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("✔ EVA AUTO-FIX APPLIED")
                .setMessage("System Alignment Completed:\n\n$res\n\nAll hardware sectors 100% optimal.")
                .setPositiveButton("OK", null)
                .show()
        }
    }
}
