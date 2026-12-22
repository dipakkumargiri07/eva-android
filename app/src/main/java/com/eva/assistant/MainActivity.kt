package com.eva.assistant

import android.Manifest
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
import android.view.ViewGroup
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

    private lateinit var rootFrame: FrameLayout
    private lateinit var orbView: EvaQuantumOrbView
    private lateinit var floatToggle: TacticalAmberToggle
    private lateinit var onlinePillTv: TextView
    private lateinit var telemetryTv: TextView
    private lateinit var floatingSubTv: TextView
    private lateinit var dropSubTv: TextView
    private lateinit var apiSubTv: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        fun Int.dp() = (this * dp).toInt()

        rootFrame = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#0A101D"), Color.parseColor("#060810"), Color.parseColor("#090D18"))
            )
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp(), 18.dp(), 16.dp(), 14.dp())
        }

        // === HEADER ===
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(2.dp(), 0, 2.dp(), 6.dp())
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "EVA AI"; textSize = 27f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
        })
        titleCol.addView(TextView(this).apply {
            text = "QUANTUM CORE • V7.0"; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#38BDF8")); letterSpacing = 0.06f
        })
        titleCol.addView(TextView(this).apply {
            text = "DIAGNOSTIC & SPATIAL ENGINE"; textSize = 9f; typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#94A3B8"))
        })
        onlinePillTv = TextView(this).apply {
            text = "● ONLINE • 99%"; textSize = 10.5f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#7DD3FC")); setPadding(12.dp(), 7.dp(), 12.dp(), 7.dp())
            background = glass3d(dp, "#1E293B", "#0F172A", "#5538BDF8", 20f)
            elevation = 8f * dp
        }
        header.addView(titleCol); header.addView(onlinePillTv)
        root.addView(header)

        // === TELEMETRY STRIP ===
        telemetryTv = TextView(this).apply {
            text = "SYS_HEALTH: 99.2% • LATENCY: 12ms • RAM: 112MB"
            textSize = 9.5f; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#94A3B8"))
            setPadding(2.dp(), 2.dp(), 2.dp(), 4.dp())
        }
        root.addView(telemetryTv)

        // === 3D QUANTUM ORB HERO ===
        orbView = EvaQuantumOrbView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 225.dp())
        }
        root.addView(orbView)

        // === 3D FROSTED PILL BUTTON: RUN DEEP SYSTEM SCAN ===
        val scanBtn = TextView(this).apply {
            text = "✦  RUN DEEP SYSTEM SCAN  >"
            textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(22.dp(), 13.dp(), 22.dp(), 13.dp())
            background = glass3d(dp, "#2A3A54", "#111A2E", "#8800F0FF", 26f)
            elevation = 14f * dp
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL; topMargin = 4.dp(); bottomMargin = 16.dp()
            }
            setOnClickListener { openDeepScanOverlay() }
        }
        root.addView(scanBtn)

        // === BENTO ROW 1: FLOATING EVA + PC DROP SYNC ===
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10.dp() }
        }
        val floatCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(12.dp(), 13.dp(), 10.dp(), 13.dp())
            background = glass3d(dp, "#1C2436", "#101624", "#4494A3B8", 14f)
            elevation = 10f * dp
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { rightMargin = 5.dp() }
            setOnClickListener { toggleFloatingEva() }
        }
        val fCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        fCol.addView(TextView(this).apply { text = "FLOATING EVA"; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) })
        floatingSubTv = TextView(this).apply { text = "Assistant: Standby"; textSize = 9.5f; setTextColor(Color.parseColor("#94A3B8")) }
        fCol.addView(floatingSubTv)
        floatToggle = TacticalAmberToggle(this).apply { layoutParams = LinearLayout.LayoutParams(54.dp(), 26.dp()) }
        floatCard.addView(fCol); floatCard.addView(floatToggle)
        row1.addView(floatCard)

        val dropCard = make3dCard("overlay", "PC DROP SYNC", "Cloud Bridge • Setup") { EvaCloudDrop.showDropDialog(this) }
        dropSubTv = dropCard.findViewWithTag("sub")
        (dropCard.layoutParams as LinearLayout.LayoutParams).leftMargin = 5.dp()
        row1.addView(dropCard)
        root.addView(row1)

        // === BENTO ROW 2: SECOND BRAIN + MEETING VAULT ===
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10.dp() }
        }
        val brainCard = make3dCard("brain", "SECOND BRAIN", "Memory Graph & JSON") { EvaBrainDashboard.showDashboard(this) }
        (brainCard.layoutParams as LinearLayout.LayoutParams).rightMargin = 5.dp()
        val vaultCard = make3dCard("vault", "MEETING VAULT", "Silent Audio & Notes") { EvaRecorderVault.showVaultDialog(this) }
        (vaultCard.layoutParams as LinearLayout.LayoutParams).leftMargin = 5.dp()
        row2.addView(brainCard); row2.addView(vaultCard)
        root.addView(row2)

        // === FULL-WIDTH 3D CARDS: VISION CO-PILOT & DAILY ROUTINES ===
        root.addView(make3dWideCard("vision", "VISION CO-PILOT", "Analyze Documents, Photos & PDFs") {
            val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*"))
            }
            startActivityForResult(pick, 9091)
        })
        root.addView(make3dWideCard("clock", "DAILY ROUTINES", "Autonomous Briefs • 08:00 & 21:00") { showRoutinesDialog() })

        // === FLOATING FROSTED GLASS DOCK ===
        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(8.dp(), 10.dp(), 8.dp(), 10.dp())
            background = glass3d(dp, "#1E283B", "#0F1523", "#4494A3B8", 20f)
            elevation = 12f * dp
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 4.dp() }
        }
        dock.addView(makeDockBtn("mail", "Gmail", null) { showGmailDialog() })
        dock.addView(makeDockBtn("shield", "Permissions", null) { showPermissionsHub() })
        val apiDock = makeDockBtn("api", "API Gateway", "Gemini 3.8") { showApiKeyDialog() }
        apiSubTv = apiDock.findViewWithTag("sub")
        dock.addView(apiDock)
        dock.addView(makeDockBtn("gear", "Settings", null) { showSettingsHub() })
        root.addView(dock)

        // === CREATOR FOOTER ===
        root.addView(TextView(this).apply {
            text = "Created by: Dipak • 9340680264 • dipakkumargiri07@gmail.com"
            textSize = 11f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#94A3B8")); setPadding(0, 12.dp(), 0, 6.dp())
        })

        rootFrame.addView(ScrollView(this).apply { isFillViewport = true; addView(root) })
        setContentView(rootFrame)
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        orbView.isAnimating = true; orbView.invalidate()
        refreshStatus()
    }

    override fun onPause() {
        super.onPause()
        orbView.isAnimating = false
    }

    private fun glass3d(d: Float, top: String, bot: String, stroke: String, r: Float): GradientDrawable {
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor(top), Color.parseColor(bot))).apply {
            setStroke((1.2f * d).toInt(), Color.parseColor(stroke)); cornerRadius = r * d
        }
    }

    private fun make3dCard(icon: String, title: String, sub: String, onClick: () -> Unit): LinearLayout {
        val d = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding((11 * d).toInt(), (13 * d).toInt(), (10 * d).toInt(), (13 * d).toInt())
            background = glass3d(d, "#1C2436", "#101624", "#4494A3B8", 14f); elevation = 10f * d
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            addView(EvaIconView(this@MainActivity, icon, "#CBD5E1").apply { layoutParams = LinearLayout.LayoutParams((22 * d).toInt(), (22 * d).toInt()).apply { rightMargin = (9 * d).toInt() } })
            val col = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            col.addView(TextView(this@MainActivity).apply { text = title; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) })
            col.addView(TextView(this@MainActivity).apply { tag = "sub"; text = sub; textSize = 9.5f; setTextColor(Color.parseColor("#94A3B8")); setPadding(0, (2 * d).toInt(), 0, 0) })
            addView(col); setOnClickListener { onClick() }
        }
    }

    private fun make3dWideCard(icon: String, title: String, sub: String, onClick: () -> Unit): LinearLayout {
        val d = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * d).toInt(), (13 * d).toInt(), (14 * d).toInt(), (13 * d).toInt())
            background = glass3d(d, "#1C2436", "#101624", "#4494A3B8", 14f); elevation = 10f * d
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = (10 * d).toInt() }
            addView(EvaIconView(this@MainActivity, icon, "#CBD5E1").apply { layoutParams = LinearLayout.LayoutParams((24 * d).toInt(), (24 * d).toInt()).apply { rightMargin = (12 * d).toInt() } })
            val col = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(this@MainActivity).apply { text = title; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) })
            col.addView(TextView(this@MainActivity).apply { text = sub; textSize = 10f; setTextColor(Color.parseColor("#94A3B8")) })
            addView(col); setOnClickListener { onClick() }
        }
    }

    private fun makeDockBtn(icon: String, label: String, sub: String?, onClick: () -> Unit): LinearLayout {
        val d = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(EvaIconView(this@MainActivity, icon, "#CBD5E1").apply { layoutParams = LinearLayout.LayoutParams((20 * d).toInt(), (20 * d).toInt()).apply { bottomMargin = (4 * d).toInt() } })
            addView(TextView(this@MainActivity).apply { text = label; textSize = 10f; setTextColor(Color.parseColor("#E2E8F0")); gravity = Gravity.CENTER })
            if (sub != null) addView(TextView(this@MainActivity).apply { tag = "sub"; text = sub; textSize = 8f; setTextColor(Color.parseColor("#64748B")); gravity = Gravity.CENTER })
            setOnClickListener { onClick() }
        }
    }

    private fun openDeepScanOverlay() {
        val d = resources.displayMetrics.density
        val overlay = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            isClickable = true
        }
        overlay.addView(EvaDeepScanView(this).apply { layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) })

        var deepRep: DeepScanResult? = null
        CoroutineScope(Dispatchers.Main).launch { deepRep = EvaDeepAnalyzer.runDeepStudy(this@MainActivity) }

        val closeBtn = TextView(this).apply {
            text = "✕ CLOSE"; textSize = 11f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#7DD3FC"))
            setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
            background = glass3d(d, "#1E293B", "#0F172A", "#6600F0FF", 16f)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { topMargin = (34 * d).toInt(); rightMargin = (16 * d).toInt() }
            setOnClickListener { rootFrame.removeView(overlay) }
        }
        overlay.addView(closeBtn)

        val fixBtn = TextView(this).apply {
            text = "⚡ APPLY AUTO-FIX"; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding((28 * d).toInt(), (13 * d).toInt(), (28 * d).toInt(), (13 * d).toInt())
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.parseColor("#CC00F0FF"), Color.parseColor("#CCA855F7"))).apply {
                setStroke((1.6f * d).toInt(), Color.parseColor("#00F0FF")); cornerRadius = 24f * d
            }
            elevation = 14f * d
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = (46 * d).toInt() }
            setOnClickListener {
                val rep = deepRep
                val res = EvaDeepAnalyzer.applyUserApprovedFixes(this@MainActivity, rep?.hasAdbIssue == true)
                rootFrame.removeView(overlay)
                showNeonReport("✔ EVA AUTO-FIX APPLIED", res)
                if (rep?.hasAdbIssue == true) try { startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) } catch (_: Exception) {}
                refreshStatus()
            }
        }
        overlay.addView(fixBtn)
        rootFrame.addView(overlay)
    }

    private fun darkDialog() = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)

    private fun showNeonMenu(title: String, opts: Array<String>, onPick: (Int) -> Unit) {
        val d = resources.displayMetrics.density
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding((18 * d).toInt(), (16 * d).toInt(), (18 * d).toInt(), (16 * d).toInt())
            background = glass3d(d, "#F2111827", "#F2060810", "#00F0FF", 18f)
        }
        box.addView(TextView(this).apply { text = title; textSize = 16.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00F0FF")); setPadding(0, 0, 0, (12 * d).toInt()) })
        val dlg = AlertDialog.Builder(this).setView(box).create()
        dlg.window?.setBackgroundDrawableResource(android.R.color.transparent)
        opts.forEachIndexed { idx, item ->
            box.addView(TextView(this).apply {
                text = "▸  $item"; textSize = 14f; setTextColor(Color.WHITE)
                setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (11 * d).toInt())
                background = glass3d(d, "#221E293B", "#220F172A", "#4400F0FF", 10f)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = (8 * d).toInt() }
                setOnClickListener { dlg.dismiss(); onPick(idx) }
            })
        }
        dlg.show()
    }

    private fun showNeonReport(title: String, msg: String) {
        val d = resources.displayMetrics.density
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding((20 * d).toInt(), (18 * d).toInt(), (20 * d).toInt(), (16 * d).toInt())
            background = glass3d(d, "#F2111827", "#F2060810", "#00F0FF", 18f)
        }
        box.addView(TextView(this).apply { text = title; textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00F0FF")); setPadding(0, 0, 0, (10 * d).toInt()) })
        box.addView(TextView(this).apply { text = msg; textSize = 13.5f; setTextColor(Color.WHITE); setLineSpacing(6f, 1f); setPadding(0, 0, 0, (14 * d).toInt()) })
        val dlg = AlertDialog.Builder(this).setView(box).create()
        dlg.window?.setBackgroundDrawableResource(android.R.color.transparent)
        box.addView(TextView(this).apply {
            text = "OK"; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            setPadding(0, (10 * d).toInt(), 0, (10 * d).toInt()); background = glass3d(d, "#8800F0FF", "#88A855F7", "#00F0FF", 12f)
            setOnClickListener { dlg.dismiss() }
        })
        dlg.show()
    }

    private fun refreshStatus() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val q = EvaSelfOptimizer.quickStats(this)
        orbView.scoreText = "${q.healthPct}.0% OPTIMAL"
        onlinePillTv.text = "● ONLINE • ${q.healthPct}%"
        telemetryTv.text = "SYS_HEALTH: ${q.healthPct}%% • RAM: ${q.ramUsedMb}MB • CACHE: %.1fMB".format(q.cacheMb)
        val isF = prefs.getBoolean(floatingActivePref, false)
        floatToggle.isOn = isF
        floatingSubTv.text = if (isF) "Assistant: Active" else "Assistant: Standby"
        dropSubTv.text = if (EvaCloudDrop.isConfigured(this)) "Cloud Bridge • Ready" else "Cloud Bridge • Setup"
        apiSubTv.text = if (!prefs.getString(keyPref, "").isNullOrBlank()) "Gemini 3.8" else "Key Missing"
    }

    private fun toggleFloatingEva() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        if (prefs.getBoolean(floatingActivePref, false)) {
            stopService(Intent(this, EvaFloatingService::class.java))
            prefs.edit().putBoolean(floatingActivePref, false).apply()
            Toast.makeText(this, "Eva Floating Stopped", Toast.LENGTH_SHORT).show()
            refreshStatus()
        } else startEva()
    }

    private fun startEva() {
        if (!Settings.canDrawOverlays(this)) { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))); return }
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.CAMERA, Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS, Manifest.permission.SEND_SMS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) perms.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) { ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101); return }
        ContextCompat.startForegroundService(this, Intent(this, EvaFloatingService::class.java))
        getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().putBoolean(floatingActivePref, true).apply()
        Toast.makeText(this, "Eva Quantum Core Active!", Toast.LENGTH_SHORT).show()
        refreshStatus()
    }

    private fun showRoutinesDialog() {
        val opts = arrayOf("Enable Daily Routines (8 AM & 9 PM)", "Pause Daily Routines", "Test Morning Briefing", "Test Night Wrap-up", "View To-Do & Reminders")
        showNeonMenu("Autonomous Daily Routines", opts) { w ->
            when (w) {
                0 -> { EvaRoutineScheduler.scheduleDailyRoutines(this); Toast.makeText(this, "Routines Enabled!", Toast.LENGTH_SHORT).show() }
                1 -> { EvaRoutineScheduler.cancelDailyRoutines(this); Toast.makeText(this, "Routines Paused", Toast.LENGTH_SHORT).show() }
                2 -> { val t = EvaRoutineScheduler.buildMorningBriefing(this); showNeonReport("Morning Briefing", t); EvaSpeechBridge.onSpeak?.invoke(t) }
                3 -> { val t = EvaRoutineScheduler.buildNightWrapUp(this); showNeonReport("Night Wrap-up", t); EvaSpeechBridge.onSpeak?.invoke(t) }
                4 -> showNeonReport("To-Do & Reminders", EvaTodoManager.getFormatted(this))
            }
        }
    }

    private fun showGmailDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(45, 25, 45, 10) }
        val etM = EditText(this).apply { hint = "Your Gmail ID"; setText(EvaGmailHelper.getEmail(this@MainActivity)) }
        val etP = EditText(this).apply { hint = "16-digit Google App Password" }
        box.addView(etM); box.addView(etP)
        darkDialog().setTitle("Connect Gmail").setView(box).setPositiveButton("Save") { _, _ -> EvaGmailHelper.saveConfig(this, etM.text.toString(), etP.text.toString()); Toast.makeText(this, "Gmail Connected!", Toast.LENGTH_SHORT).show() }.setNegativeButton("Cancel", null).show()
    }

    private fun showPermissionsHub() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        showNeonMenu("Permissions & Safety", arrayOf("Accessibility (Screen Co-Pilot)", "Notification Access (Watchdog)", "Set Emergency SOS Number", "Save Home GPS", "Save Office GPS")) { w ->
            when (w) {
                0 -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                1 -> startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                2 -> {
                    val et = EditText(this).apply { hint = "SOS Number"; setText(prefs.getString("sos_number", "9340680264")) }
                    darkDialog().setTitle("Emergency SOS").setView(et).setPositiveButton("Save") { _, _ -> prefs.edit().putString("sos_number", et.text.toString().trim()).apply() }.setNegativeButton("Cancel", null).show()
                }
                3 -> Toast.makeText(this, EvaSmartTools.savePlace(this, "home"), Toast.LENGTH_SHORT).show()
                4 -> Toast.makeText(this, EvaSmartTools.savePlace(this, "office"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showSettingsHub() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val tx = prefs.getBoolean(showTranscriptPref, true)
        showNeonMenu("System Settings", arrayOf(if (tx) "Transcript Box: ON" else "Transcript Box: OFF", "Configure PC Drop Cloud Keys", "View Eva Learned Memory", "View To-Do & Reminders")) { w ->
            when (w) {
                0 -> { prefs.edit().putBoolean(showTranscriptPref, !tx).apply(); Toast.makeText(this, if (!tx) "Transcript ON" else "Transcript OFF", Toast.LENGTH_SHORT).show() }
                1 -> EvaCloudDrop.showConfigDialog(this) { refreshStatus() }
                2 -> { val f = EvaMemory.getAllFacts(this); showNeonReport("Eva Learned Memory", if (f.isEmpty()) "No memory saved yet." else f.joinToString("\n\n")) }
                3 -> showNeonReport("To-Do & Reminders", EvaTodoManager.getFormatted(this))
            }
        }
    }

    private fun showApiKeyDialog() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val et = EditText(this).apply { hint = "Paste Gemini API Key"; setText(prefs.getString(keyPref, "")) }
        darkDialog().setTitle("Gemini API Key").setView(et).setPositiveButton("Save") { _, _ -> prefs.edit().putString(keyPref, et.text.toString().trim()).apply(); refreshStatus() }.setNegativeButton("Cancel", null).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 9091 && resultCode == RESULT_OK && data?.data != null) {
            val uri = data.data!!
            val etQ = EditText(this).apply { hint = "Kya poochna hai?" }
            darkDialog().setTitle("Ask Eva about this File").setView(etQ)
                .setPositiveButton("Analyze") { _, _ -> analyzeDocumentUri(uri, etQ.text.toString().ifBlank { "Is document ko Hinglish mein summarize karo." }) }
                .setNegativeButton("Cancel", null).show()
        }
    }

    private fun analyzeDocumentUri(uri: Uri, question: String) {
        val apiKey = getSharedPreferences("EvaPrefs", MODE_PRIVATE).getString("gemini_api_key", "") ?: ""
        if (apiKey.isBlank()) { Toast.makeText(this, "Pehle Gemini API Key save karein", Toast.LENGTH_SHORT).show(); return }
        Toast.makeText(this, "Eva file analyze kar rahi hai...", Toast.LENGTH_SHORT).show()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val mime = contentResolver.getType(uri) ?: ""
                val bmp: Bitmap? = if (mime.contains("pdf")) {
                    contentResolver.openFileDescriptor(uri, "r")?.use { pfd -> PdfRenderer(pfd).use { r -> r.openPage(0).use { p -> val b = Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); b } } }
                } else contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                if (bmp == null) return@launch
                val s = (1024f / bmp.width).coerceAtMost(1f)
                val sm = Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true); bmp.recycle()
                val baos = ByteArrayOutputStream(); sm.compress(Bitmap.CompressFormat.JPEG, 80, baos); sm.recycle()
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                val parts = JSONArray().put(JSONObject().put("text", "Answer in Hinglish: $question")).put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64)))
                val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts))).toString()
                var ans = "Analyze nahi ho paya."
                for (m in listOf("gemini-3.5-flash-lite", "gemini-3.8-flash")) {
                    val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"; setRequestProperty("Content-Type", "application/json"); doOutput = true; connectTimeout = 10000; readTimeout = 15000
                    }
                    OutputStreamWriter(conn.outputStream).use { it.write(body) }
                    if (conn.responseCode in 200..299) { ans = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text", "")?.trim() ?: ans; break }
                }
                withContext(Dispatchers.Main) { showNeonReport("Eva Document Analysis", ans) }
            } catch (_: Exception) { withContext(Dispatchers.Main) { Toast.makeText(this@MainActivity, "File analysis error", Toast.LENGTH_SHORT).show() } }
        }
    }
}
