package com.eva.assistant

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {

    private val prefsName = "EvaPrefs"
    private val keyPref = "gemini_api_key"
    private val showTranscriptPref = "show_transcript"
    private val floatingActivePref = "eva_floating_active"

    private lateinit var orbView: EvaQuantumOrbView
    private lateinit var statusPillTv: TextView
    private lateinit var scanBannerTv: TextView
    private lateinit var mainLedBar: EvaLedBarView
    private lateinit var floatPillTv: TextView
    private lateinit var apiSubTv: TextView

    private lateinit var cpuTitleTv: TextView; private lateinit var cpuSubTv: TextView; private lateinit var cpuDetailTv: TextView; private lateinit var cpuMiniBar: EvaLedBarView
    private lateinit var ramSubTv: TextView; private lateinit var ramDetailTv: TextView; private lateinit var ramMiniBar: EvaLedBarView
    private lateinit var storageSubTv: TextView; private lateinit var storageDetailTv: TextView; private lateinit var storageSpinner: EvaArcSpinnerView
    private lateinit var thermalSubTv: TextView; private lateinit var thermalDetailTv: TextView
    private lateinit var secSubTv: TextView; private lateinit var secDetailTv: TextView
    private lateinit var behavSubTv: TextView; private lateinit var behavDetailTv: TextView; private lateinit var behavSpinner: EvaArcSpinnerView

    private var lastScan: DeepScanResult? = null
    private var isScanRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EvaWakeWordEngine.stop()
        EvaVoiceBrain.init(this)

        val dp = resources.displayMetrics.density
        fun Int.dp() = (this * dp).toInt()

        val rootFrame = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#050810")) }
        val mainCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(12.dp(), 14.dp(), 12.dp(), 10.dp()) }

        // 1. HEADER
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(4.dp(), 0, 4.dp(), 4.dp()) }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        titleCol.addView(TextView(this).apply { text = "EVA AI"; textSize = 26f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) })
        titleCol.addView(TextView(this).apply { text = "QUANTUM CORE • V7.0"; textSize = 11f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00F0FF")); letterSpacing = 0.06f })
        titleCol.addView(TextView(this).apply { text = "ACTIVE DEEP HARDWARE DIAGNOSTICS"; textSize = 8.5f; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#94A3B8")) })

        val rightBadges = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
        statusPillTv = TextView(this).apply {
            text = "● ALIGNED • 99%"; textSize = 10f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#E0F2FE"))
            setPadding(12.dp(), 5.dp(), 12.dp(), 5.dp()); background = EvaGlassFrame.pill(dp, glowCyan = true, radiusDp = 18f)
            setOnClickListener { startLiveHardwareScan(true) }
        }
        floatPillTv = TextView(this).apply {
            text = "◈ FLOATING ORB: ON"; textSize = 8.8f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00F0FF"))
            setPadding(11.dp(), 4.dp(), 11.dp(), 4.dp()); background = EvaGlassFrame.pill(dp, glowCyan = false, radiusDp = 14f)
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { topMargin = 5.dp() }
            setOnClickListener { toggleFloatingEva() }
        }
        rightBadges.addView(statusPillTv); rightBadges.addView(floatPillTv)
        header.addView(titleCol); header.addView(rightBadges)
        mainCol.addView(header)

        // 2. LIVE PROBING RIBBON
        mainCol.addView(TextView(this).apply {
            text = "PROBING: CPU CLUSTERS • SWEEPING RAM • TESTING THERMALS • AUDITING ADB"
            textSize = 7.6f; typeface = Typeface.MONOSPACE; gravity = Gravity.CENTER; setTextColor(Color.parseColor("#94A3B8")); setPadding(2.dp(), 3.dp(), 2.dp(), 2.dp())
        })

        // 3. 3D VOLUMETRIC QUANTUM ORB HERO
        orbView = EvaQuantumOrbView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 246.dp())
            setOnClickListener { startLiveHardwareScan(true) }
        }
        mainCol.addView(orbView)

        // 4. SEGMENTED LED PROGRESS BAR + CIRCUIT ARMS
        val barRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = (-6).dp(); bottomMargin = 11.dp() }
        }
        barRow.addView(View(this).apply { setBackgroundColor(Color.parseColor("#7700F0FF")); layoutParams = LinearLayout.LayoutParams(0, (1.5f * dp).toInt(), 1f) })
        val scanCapsule = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(13.dp(), 7.dp(), 13.dp(), 8.dp())
            background = EvaGlassFrame.card(dp, isPurpleAccent = false, radiusDp = 11f)
            setOnClickListener { startLiveHardwareScan(true) }
        }
        scanBannerTv = TextView(this).apply { text = "⚡ RUN FULL SYSTEM SCAN • 99% OPTIMAL"; textSize = 9.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); setPadding(0, 0, 0, 5.dp()) }
        mainLedBar = EvaLedBarView(this, 28, "#00F0FF").apply { progress = 0.99f; layoutParams = LinearLayout.LayoutParams(214.dp(), 6.dp()) }
        scanCapsule.addView(scanBannerTv); scanCapsule.addView(mainLedBar)
        barRow.addView(scanCapsule)
        barRow.addView(View(this).apply { setBackgroundColor(Color.parseColor("#7700F0FF")); layoutParams = LinearLayout.LayoutParams(0, (1.5f * dp).toInt(), 1f) })
        mainCol.addView(barRow)
        // 5. 2x3 REAL HARDWARE GLASS BENTO GRID
        val gridRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 9.dp() } }
        val cpuCard = buildHardwareCard(dp, "cpu", false, false, true)
        cpuTitleTv = cpuCard.findViewWithTag("title"); cpuSubTv = cpuCard.findViewWithTag("sub"); cpuDetailTv = cpuCard.findViewWithTag("detail"); cpuMiniBar = cpuCard.findViewWithTag("minibar")
        (cpuCard.layoutParams as LinearLayout.LayoutParams).rightMargin = 4.5f.dp()
        val ramCard = buildHardwareCard(dp, "ram", true, false, true)
        ramCard.findViewWithTag<TextView>("title").text = "RAM & MEMORY BENCHMARK"
        ramSubTv = ramCard.findViewWithTag("sub"); ramDetailTv = ramCard.findViewWithTag("detail"); ramMiniBar = ramCard.findViewWithTag("minibar")
        (ramCard.layoutParams as LinearLayout.LayoutParams).leftMargin = 4.5f.dp()
        gridRow1.addView(cpuCard); gridRow1.addView(ramCard); mainCol.addView(gridRow1)

        val gridRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 9.dp() } }
        val storageCard = buildHardwareCard(dp, "storage", false, true, false)
        storageCard.findViewWithTag<TextView>("title").text = "STORAGE & CACHE MATRIX"
        storageSubTv = storageCard.findViewWithTag("sub"); storageDetailTv = storageCard.findViewWithTag("detail"); storageSpinner = storageCard.findViewWithTag("spinner")
        (storageCard.layoutParams as LinearLayout.LayoutParams).rightMargin = 4.5f.dp()
        val thermalCard = buildHardwareCard(dp, "thermal", true, false, false)
        thermalCard.findViewWithTag<TextView>("title").text = "BATTERY & THERMAL SENSORS"
        thermalSubTv = thermalCard.findViewWithTag("sub"); thermalDetailTv = thermalCard.findViewWithTag("detail")
        (thermalCard.layoutParams as LinearLayout.LayoutParams).leftMargin = 4.5f.dp()
        gridRow2.addView(storageCard); gridRow2.addView(thermalCard); mainCol.addView(gridRow2)

        val gridRow3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 11.dp() } }
        val secCard = buildHardwareCard(dp, "shield", false, false, false)
        secCard.findViewWithTag<TextView>("title").text = "SECURITY & ADB AUDIT"
        secSubTv = secCard.findViewWithTag("sub"); secDetailTv = secCard.findViewWithTag("detail")
        secCard.setOnClickListener { showAutoFixDialog() }
        (secCard.layoutParams as LinearLayout.LayoutParams).rightMargin = 4.5f.dp()
        val behavCard = buildHardwareCard(dp, "behavior", true, true, false)
        behavCard.findViewWithTag<TextView>("title").text = "USER BEHAVIOR ALIGNMENT"
        behavSubTv = behavCard.findViewWithTag("sub"); behavDetailTv = behavCard.findViewWithTag("detail"); behavSpinner = behavCard.findViewWithTag("spinner")
        (behavCard.layoutParams as LinearLayout.LayoutParams).leftMargin = 4.5f.dp()
        gridRow3.addView(secCard); gridRow3.addView(behavCard); mainCol.addView(gridRow3)

        // 6. FROSTED GLASS BOTTOM DOCK
        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(8.dp(), 10.dp(), 8.dp(), 10.dp())
            background = EvaGlassFrame.pill(dp, glowCyan = false, radiusDp = 24f)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
        dock.addView(makeDockItem(dp, "mail", "Gmail", null) { showGmailDialog() })
        dock.addView(makeDockItem(dp, "shield", "Permissions", null) { showPermissionsHub() })
        val apiDock = makeDockItem(dp, "api", "API Gateway", "Gemini 2.5") { showApiKeyDialog() }
        apiSubTv = apiDock.findViewWithTag("sub"); dock.addView(apiDock)
        dock.addView(makeDockItem(dp, "gear", "Settings", null) { showSettingsHub() })
        mainCol.addView(dock)

        // 7. FOOTER
        mainCol.addView(TextView(this).apply {
            text = "Created by: Dipak • 9340680264 • dipakkumargiri07@gmail.com"; textSize = 10f
            typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(Color.parseColor("#94A3B8")); setPadding(0, 9.dp(), 0, 2.dp())
        })

        rootFrame.addView(ScrollView(this).apply { isFillViewport = true; addView(mainCol) })
        setContentView(rootFrame)

        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        if (Settings.canDrawOverlays(this) && prefs.getBoolean(floatingActivePref, true)) {
            ContextCompat.startForegroundService(this, Intent(this, EvaFloatingService::class.java))
            prefs.edit().putBoolean(floatingActivePref, true).apply()
        }
        applyLiveHardwareSnapshot()
        handleLaunchIntent(intent)
    }

    private fun Float.dp(): Int = (this * resources.displayMetrics.density).toInt()

    override fun onNewIntent(intent: Intent?) { super.onNewIntent(intent); if (intent != null) handleLaunchIntent(intent) }

    private fun handleLaunchIntent(intent: Intent) {
        if (intent.getStringExtra("eva_launch_mode") == "vision") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*"))
            }, 9091)
        }
    }

    private fun buildHardwareCard(d: Float, icon: String, purple: Boolean, spin: Boolean, bar: Boolean): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding((10 * d).toInt(), (9 * d).toInt(), (10 * d).toInt(), (9 * d).toInt())
            background = EvaGlassFrame.card(d, isPurpleAccent = purple, radiusDp = 12f)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            val top = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(EvaHudIconView(this@MainActivity, icon, if (purple) "#C084FC" else "#38BDF8").apply {
                layoutParams = LinearLayout.LayoutParams((21 * d).toInt(), (21 * d).toInt()).apply { rightMargin = (7 * d).toInt() }
            })
            val titles = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
            titles.addView(TextView(this@MainActivity).apply { tag = "title"; text = "UNIT"; textSize = 8.4f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); maxLines = 1 })
            titles.addView(TextView(this@MainActivity).apply { tag = "sub"; text = "SCANNING..."; textSize = 7.4f; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#94A3B8")); maxLines = 1 })
            top.addView(titles)
            if (spin) top.addView(EvaArcSpinnerView(this@MainActivity).apply { tag = "spinner"; layoutParams = LinearLayout.LayoutParams((14 * d).toInt(), (14 * d).toInt()) })
            addView(top)
            val bot = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, (7 * d).toInt(), 0, 0) }
            bot.addView(TextView(this@MainActivity).apply { tag = "detail"; text = "STATUS • [READY]"; textSize = 7.3f; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#CBD5E1")); maxLines = 1; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
            if (bar) bot.addView(EvaLedBarView(this@MainActivity, 7, if (purple) "#C084FC" else "#38BDF8").apply { tag = "minibar"; progress = 0.85f; layoutParams = LinearLayout.LayoutParams((38 * d).toInt(), (5 * d).toInt()) })
            addView(bot)
        }

    private fun makeDockItem(d: Float, icon: String, label: String, sub: String?, onClick: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            addView(EvaHudIconView(this@MainActivity, icon, "#E2E8F0").apply { layoutParams = LinearLayout.LayoutParams((20 * d).toInt(), (20 * d).toInt()).apply { bottomMargin = (3 * d).toInt() } })
            addView(TextView(this@MainActivity).apply { text = label; textSize = 9.5f; setTextColor(Color.parseColor("#E2E8F0")); gravity = Gravity.CENTER })
            if (sub != null) addView(TextView(this@MainActivity).apply { tag = "sub"; text = sub; textSize = 7.5f; setTextColor(Color.parseColor("#38BDF8")); gravity = Gravity.CENTER })
            setOnClickListener { onClick() }
        }

    private fun applyLiveHardwareSnapshot() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val s = EvaDeepAnalyzer.getLiveSnapshot(this).also { lastScan = it }
        orbView.isScanning = false; orbView.scanPct = s.score; orbView.statusMain = "HARDWARE HEALTH"; orbView.statusSub = "REAL-TIME DIAGNOSTICS ACTIVE"
        statusPillTv.text = "● ALIGNED • ${s.score}%"; scanBannerTv.text = "⚡ RUN FULL SYSTEM SCAN • ${s.score}% OPTIMAL"; mainLedBar.progress = s.score / 100f
        cpuTitleTv.text = s.cpuTitle; cpuSubTv.text = s.cpuSub; cpuDetailTv.text = s.cpuDetail; cpuMiniBar.progress = s.cpuPct / 100f
        ramSubTv.text = s.ramSub; ramDetailTv.text = s.ramDetail; ramMiniBar.progress = s.ramPct / 100f
        storageSubTv.text = s.storageSub; storageDetailTv.text = s.storageDetail; storageSpinner.isCompleted = true
        thermalSubTv.text = "CHARGE: ${s.batPct}% • SENSORS ACTIVE"; thermalDetailTv.text = "TEMP: %.1f°C [%s]".format(s.tempC, if (s.tempC > 41f) "WARM" else "OPTIMAL")
        secSubTv.text = s.securitySub; secDetailTv.text = s.securityDetail
        behavSubTv.text = s.behaviorSub; behavDetailTv.text = s.behaviorDetail; behavSpinner.isCompleted = true
        val isF = prefs.getBoolean(floatingActivePref, false)
        floatPillTv.text = if (isF) "◈ FLOATING ORB: ON" else "◈ FLOATING ORB: OFF"
        floatPillTv.setTextColor(if (isF) Color.parseColor("#00F0FF") else Color.parseColor("#94A3B8"))
        apiSubTv.text = if (!prefs.getString(keyPref, "").isNullOrBlank()) "Gemini 2.5" else "Key Missing"
    }

    private fun startLiveHardwareScan(showFixDialog: Boolean) {
        if (isScanRunning) return
        isScanRunning = true; orbView.isScanning = true
        storageSpinner.isCompleted = false; storageSpinner.invalidate(); behavSpinner.isCompleted = false; behavSpinner.invalidate()
        var realSnap = EvaDeepAnalyzer.getLiveSnapshot(this)
        CoroutineScope(Dispatchers.Main).launch { realSnap = EvaDeepAnalyzer.runDeepStudy(this@MainActivity); lastScan = realSnap }
        ValueAnimator.ofInt(14, realSnap.score).apply {
            duration = 3200L; interpolator = DecelerateInterpolator()
            addUpdateListener { a ->
                val p = a.animatedValue as Int; val step = ((p * 7) / 100).coerceIn(1, 7)
                orbView.scanPct = p; orbView.statusMain = "SCANNING HARDWARE..."; orbView.statusSub = "STEP $step OF 7 • ANALYZING SYSTEM BLOCKS"
                statusPillTv.text = "● SCANNING • $p%"; scanBannerTv.text = "⚡ SCANNING IN PROGRESS • $p% COMPLETE"; mainLedBar.progress = p / 100f
                cpuDetailTv.text = "ANALYZING CORES • $p% [ACTIVE]"; cpuMiniBar.progress = p / 100f
                storageDetailTv.text = "INDEXING CACHE • [SCANNING...]"; thermalDetailTv.text = "TEMPERATURE: %.1f°C [VERIFYING...]".format(realSnap.tempC)
                secDetailTv.text = "CHECKING SECURITY • [AUDITING...]"; behavDetailTv.text = "BEHAVIOR MODEL • [SYNCING...]"
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { isScanRunning = false; applyLiveHardwareSnapshot(); if (showFixDialog) showAutoFixDialog() }
            })
            start()
        }
    }

    private fun showAutoFixDialog() {
        val s = lastScan ?: EvaDeepAnalyzer.getLiveSnapshot(this); val d = resources.displayMetrics.density
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((18 * d).toInt(), (16 * d).toInt(), (18 * d).toInt(), (16 * d).toInt()); background = EvaGlassFrame.card(d, false, 18f) }
        box.addView(TextView(this).apply { text = "EVA DEEP HARDWARE REPORT (${s.score}%)"; textSize = 15.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00F0FF")); setPadding(0, 0, 0, (10 * d).toInt()) })
        val rep = "• ${s.cpuTitle}: ${s.cpuDetail}\n• RAM: ${s.ramSub}\n• Storage: ${s.storageSub} (${s.storageDetail})\n• Thermal: %.1f°C • Battery ${s.batPct}%%\n• Security: ${s.securityDetail}\n• Behavior: ${s.behaviorSub}".format(s.tempC)
        box.addView(TextView(this).apply { text = rep; textSize = 12.5f; setTextColor(Color.WHITE); setLineSpacing(5f, 1f); setPadding(0, 0, 0, (14 * d).toInt()) })
        val dlg = AlertDialog.Builder(this).setView(box).create(); dlg.window?.setBackgroundDrawableResource(android.R.color.transparent)
        box.addView(TextView(this).apply {
            text = "⚡ APPLY AUTO-FIX & OPTIMIZE"; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(Color.WHITE); setPadding(0, (12 * d).toInt(), 0, (12 * d).toInt())
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.parseColor("#CC00F0FF"), Color.parseColor("#CCA855F7"))).apply { setStroke((1.4f * d).toInt(), Color.parseColor("#00F0FF")); cornerRadius = 20f * d }
            setOnClickListener {
                dlg.dismiss(); showNeonReport("✔ EVA AUTO-FIX APPLIED", EvaDeepAnalyzer.applyUserApprovedFixes(this@MainActivity, s.hasAdbIssue))
                if (s.hasAdbIssue) try { startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) } catch (_: Exception) {}
                applyLiveHardwareSnapshot()
            }
        })
        box.addView(TextView(this).apply { text = "CLOSE"; textSize = 12f; gravity = Gravity.CENTER; setTextColor(Color.parseColor("#94A3B8")); setPadding(0, (10 * d).toInt(), 0, (2 * d).toInt()); setOnClickListener { dlg.dismiss() } })
        dlg.show()
    }

    private fun toggleFloatingEva() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        if (prefs.getBoolean(floatingActivePref, false)) {
            stopService(Intent(this, EvaFloatingService::class.java)); prefs.edit().putBoolean(floatingActivePref, false).apply(); applyLiveHardwareSnapshot()
        } else {
            if (!Settings.canDrawOverlays(this)) { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))); return }
            val perms = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.CAMERA, Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS, Manifest.permission.SEND_SMS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) perms.add(Manifest.permission.POST_NOTIFICATIONS)
            val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
            if (missing.isNotEmpty()) { ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101); return }
            ContextCompat.startForegroundService(this, Intent(this, EvaFloatingService::class.java)); prefs.edit().putBoolean(floatingActivePref, true).apply(); applyLiveHardwareSnapshot()
        }
    }

    override fun onResume() { super.onResume(); orbView.isAnimating = true; applyLiveHardwareSnapshot() }
    override fun onPause() { super.onPause(); orbView.isAnimating = false }
    private fun darkDialog() = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)

    private fun showNeonMenu(title: String, opts: Array<String>, onPick: (Int) -> Unit) {
        val d = resources.displayMetrics.density
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((18 * d).toInt(), (16 * d).toInt(), (18 * d).toInt(), (16 * d).toInt()); background = EvaGlassFrame.card(d, false, 18f) }
        box.addView(TextView(this).apply { text = title; textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00F0FF")); setPadding(0, 0, 0, (12 * d).toInt()) })
        val dlg = AlertDialog.Builder(this).setView(box).create(); dlg.window?.setBackgroundDrawableResource(android.R.color.transparent)
        opts.forEachIndexed { idx, item ->
            box.addView(TextView(this).apply {
                text = "▸  $item"; textSize = 13.5f; setTextColor(Color.WHITE); setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (11 * d).toInt())
                background = EvaGlassFrame.pill(d, false, 10f); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = (8 * d).toInt() }
                setOnClickListener { dlg.dismiss(); onPick(idx) }
            })
        }
        dlg.show()
    }

    private fun showNeonReport(title: String, msg: String) {
        val d = resources.displayMetrics.density
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((20 * d).toInt(), (18 * d).toInt(), (20 * d).toInt(), (16 * d).toInt()); background = EvaGlassFrame.card(d, false, 18f) }
        box.addView(TextView(this).apply { text = title; textSize = 15.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00F0FF")); setPadding(0, 0, 0, (10 * d).toInt()) })
        box.addView(TextView(this).apply { text = msg; textSize = 13f; setTextColor(Color.WHITE); setLineSpacing(6f, 1f); setPadding(0, 0, 0, (14 * d).toInt()) })
        val dlg = AlertDialog.Builder(this).setView(box).create(); dlg.window?.setBackgroundDrawableResource(android.R.color.transparent)
        box.addView(TextView(this).apply { text = "OK"; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(Color.WHITE); setPadding(0, (10 * d).toInt(), 0, (10 * d).toInt()); background = EvaGlassFrame.pill(d, true, 12f); setOnClickListener { dlg.dismiss() } })
        dlg.show()
    }

    private fun showGmailDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(45, 25, 45, 10) }
        val etM = EditText(this).apply { hint = "Your Gmail ID"; setText(EvaGmailHelper.getEmail(this@MainActivity)) }
        val etP = EditText(this).apply { hint = "16-digit Google App Password" }; box.addView(etM); box.addView(etP)
        darkDialog().setTitle("Connect Gmail").setView(box).setPositiveButton("Save") { _, _ -> EvaGmailHelper.saveConfig(this, etM.text.toString(), etP.text.toString()); Toast.makeText(this, "Gmail Connected!", Toast.LENGTH_SHORT).show() }.setNegativeButton("Cancel", null).show()
    }

    private fun showPermissionsHub() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        showNeonMenu("Permissions & Modules", arrayOf("Toggle Floating Eva Orb", "Accessibility (Screen Co-Pilot)", "Notification Access (Watchdog)", "Set Emergency SOS Number", "Save Home GPS", "Save Office GPS")) { w ->
            when (w) {
                0 -> toggleFloatingEva(); 1 -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); 2 -> startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                3 -> { val et = EditText(this).apply { hint = "SOS Number"; setText(prefs.getString("sos_number", "9340680264")) }; darkDialog().setTitle("Emergency SOS").setView(et).setPositiveButton("Save") { _, _ -> prefs.edit().putString("sos_number", et.text.toString().trim()).apply() }.setNegativeButton("Cancel", null).show() }
                4 -> Toast.makeText(this, EvaSmartTools.savePlace(this, "home"), Toast.LENGTH_SHORT).show()
                5 -> Toast.makeText(this, EvaSmartTools.savePlace(this, "office"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showSettingsHub() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE); val tx = prefs.getBoolean(showTranscriptPref, true)
        showNeonMenu("System & Modules", arrayOf("Second Brain (Memory Graph)", "Meeting Vault (Silent Recorder)", "Vision Co-Pilot (Scan PDF / Photo)", "Daily Routines (8 AM & 9 PM)", if (tx) "Transcript Box: ON" else "Transcript Box: OFF", "Configure PC Drop Cloud")) { w ->
            when (w) {
                0 -> EvaBrainDashboard.showDashboard(this); 1 -> EvaRecorderVault.showVaultDialog(this)
                2 -> startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"; putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*")) }, 9091)
                3 -> showNeonReport("Daily Routine Briefing", EvaRoutineScheduler.buildMorningBriefing(this))
                4 -> { prefs.edit().putBoolean(showTranscriptPref, !tx).apply(); Toast.makeText(this, if (!tx) "Transcript ON" else "Transcript OFF", Toast.LENGTH_SHORT).show() }
                5 -> EvaCloudDrop.showConfigDialog(this) { applyLiveHardwareSnapshot() }
            }
        }
    }

    private fun showApiKeyDialog() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val et = EditText(this).apply { hint = "Paste Gemini API Key"; setText(prefs.getString(keyPref, "")) }
        darkDialog().setTitle("Gemini API Key").setView(et).setPositiveButton("Save") { _, _ -> prefs.edit().putString(keyPref, et.text.toString().trim()).apply(); applyLiveHardwareSnapshot() }.setNegativeButton("Cancel", null).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 9091 && resultCode == RESULT_OK && data?.data != null) {
            val uri = data.data!!; val etQ = EditText(this).apply { hint = "Kya poochna hai?" }
            darkDialog().setTitle("Ask Eva about this File").setView(etQ).setPositiveButton("Analyze") { _, _ -> analyzeDocumentUri(uri, etQ.text.toString().ifBlank { "Is document ko Hinglish mein summarize karo." }) }.setNegativeButton("Cancel", null).show()
        }
    }

    private fun analyzeDocumentUri(uri: Uri, question: String) {
        val apiKey = getSharedPreferences(prefsName, MODE_PRIVATE).getString(keyPref, "") ?: ""
        if (apiKey.isBlank()) { Toast.makeText(this, "Pehle Gemini API Key save karein", Toast.LENGTH_SHORT).show(); return }
        Toast.makeText(this, "Eva file analyze kar rahi hai...", Toast.LENGTH_SHORT).show()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val mime = contentResolver.getType(uri) ?: ""
                val bmp: Bitmap? = if (mime.contains("pdf")) contentResolver.openFileDescriptor(uri, "r")?.use { pfd -> PdfRenderer(pfd).use { r -> r.openPage(0).use { p -> val b = Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); b } } }
                else contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                if (bmp == null) return@launch
                val s = (1024f / bmp.width).coerceAtMost(1f); val sm = Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true); bmp.recycle()
                val baos = ByteArrayOutputStream(); sm.compress(Bitmap.CompressFormat.JPEG, 80, baos); sm.recycle()
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                val parts = JSONArray().put(JSONObject().put("text", "Answer in Hinglish: $question")).put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64)))
                val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts))).toString()
                var ans = "Analyze nahi ho paya."
                for (m in listOf("gemini-2.5-flash", "gemini-2.0-flash")) {
                    val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply { requestMethod = "POST"; setRequestProperty("Content-Type", "application/json"); doOutput = true; connectTimeout = 10000; readTimeout = 15000 }
                    OutputStreamWriter(conn.outputStream).use { it.write(body) }
                    if (conn.responseCode in 200..299) { ans = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text", "")?.trim() ?: ans; break }
                }
                withContext(Dispatchers.Main) { showNeonReport("Eva Document Analysis", ans) }
            } catch (_: Exception) { withContext(Dispatchers.Main) { Toast.makeText(this@MainActivity, "File analysis error", Toast.LENGTH_SHORT).show() } }
        }
    }
}
