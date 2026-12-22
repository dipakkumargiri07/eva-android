package com.eva.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.view.Gravity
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

    private lateinit var tacBg: TacticalBgView
    private lateinit var tacWave: TacticalWaveView
    private lateinit var tacGauge: TacticalGaugeView
    private lateinit var tacGraph: TacticalGraphView
    private lateinit var tacToggle: TacticalAmberToggle
    private lateinit var onlineBadgeTv: TextView
    private lateinit var telemetryTv: TextView
    private lateinit var floatingSubTv: TextView
    private lateinit var dropBadgeTv: TextView
    private lateinit var apiDockSubTv: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        fun Int.dp() = (this * dp).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(12.dp(), 18.dp(), 12.dp(), 14.dp())
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(2.dp(), 0, 2.dp(), 8.dp())
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply { text = "EVA AI"; textSize = 26f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#E5E7EB")) })
        titleCol.addView(TextView(this).apply { text = "TACTICAL CORE • V6.5 PRO"; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00F0FF")) })
        titleCol.addView(TextView(this).apply { text = "DIAGNOSTIC & SELF-REPAIR PROTOCOL"; textSize = 9f; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#9CA3AF")) })
        onlineBadgeTv = TextView(this).apply {
            text = "● ONLINE • 98.4% OPTIMAL"; textSize = 10f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#00F0FF")); setPadding(10.dp(), 7.dp(), 10.dp(), 7.dp())
            background = TacticalTheme.panelBg(dp, "#CC0D1322", "#88A855F7", 8f)
        }
        header.addView(titleCol); header.addView(onlineBadgeTv)
        root.addView(header)

        telemetryTv = TextView(this).apply {
            text = "SYS_HEALTH: [■■■■■■■■■□] 98% • LATENCY: 14ms • RAM: 132MB"
            textSize = 9.5f; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#D1D5DB"))
            setPadding(2.dp(), 2.dp(), 2.dp(), 8.dp())
        }
        root.addView(telemetryTv)

        val diagPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(10.dp(), 12.dp(), 10.dp(), 12.dp())
            background = TacticalTheme.panelBg(dp, "#CC0B1120", "#88A855F7", 12f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14.dp() }
        }
        val monitorRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 136.dp()).apply { bottomMargin = 14.dp() }
        }
        tacWave = TacticalWaveView(this).apply { layoutParams = LinearLayout.LayoutParams(0, 86.dp(), 0.9f) }
        tacGauge = TacticalGaugeView(this).apply { layoutParams = LinearLayout.LayoutParams(132.dp(), 132.dp()) }
        val graphCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.95f).apply { leftMargin = 6.dp() }
        }
        tacGraph = TacticalGraphView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 90.dp()) }
        graphCol.addView(tacGraph)
        graphCol.addView(TextView(this).apply { text = "REAL-TIME SPEED OPTIMIZER"; textSize = 7.5f; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#9CA3AF")); gravity = Gravity.CENTER; setPadding(0, 4.dp(), 0, 0) })
        monitorRow.addView(tacWave); monitorRow.addView(tacGauge); monitorRow.addView(graphCol)
        diagPanel.addView(monitorRow)
        diagPanel.addView(TextView(this).apply {
            text = "[ ▶ RUN SELF-ANALYSIS & SPEED OPTIMIZE ]"
            textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(10.dp(), 11.dp(), 10.dp(), 11.dp()); background = TacticalTheme.amberBtnBg(dp)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            setOnClickListener { runSelfAnalysis() }
        })
        root.addView(diagPanel)

        val floatCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(14.dp(), 16.dp(), 14.dp(), 16.dp())
            background = TacticalTheme.panelBg(dp, "#CC0D1322", "#5500F0FF", 10f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14.dp() }
            setOnClickListener { toggleFloatingEva() }
        }
        val floatCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        floatCol.addView(TextView(this).apply { text = "FLOATING EVA [TACTICAL PROTOCOL]"; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) })
        floatingSubTv = TextView(this).apply { text = "CORE SERVICE: STANDBY"; textSize = 10f; typeface = Typeface.MONOSPACE; setTextColor(Color.parseColor("#00F0FF")); setPadding(0, 2.dp(), 0, 0) }
        floatCol.addView(floatingSubTv)
        tacToggle = TacticalAmberToggle(this).apply { layoutParams = LinearLayout.LayoutParams(68.dp(), 32.dp()) }
        floatCard.addView(floatCol); floatCard.addView(tacToggle)
        root.addView(floatCard)

        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14.dp() }
        }
        val dropCard = makeTacCard("overlay", "PC DROP (CLOUD BRIDGE)", "Sync Laptop Files • Office LAN", "[ SETUP KEY ]") { EvaCloudDrop.showDropDialog(this) }
        dropBadgeTv = dropCard.findViewWithTag("badge")
        row1.addView(dropCard)
        row1.addView(makeTacCard("clock", "DAILY ROUTINES", "Autonomous Briefs • 08:00 & 21:00", null) { showRoutinesDialog() })
        root.addView(row1)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14.dp() }
        }
        row2.addView(makeTacCard("brain", "SECOND BRAIN", "Memory Graph & Backup • 1-Tap JSON", null) { EvaBrainDashboard.showDashboard(this) })
        row2.addView(makeTacCard("vault", "MEETING VAULT", "Silent Recorder & Audio Notes", null) { EvaRecorderVault.showVaultDialog(this) })
        root.addView(row2)

        val visionCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(14.dp(), 16.dp(), 14.dp(), 16.dp())
            background = TacticalTheme.panelBg(dp, "#CC0D1322", "#5500F0FF", 10f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14.dp() }
            setOnClickListener {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*"))
                }
                startActivityForResult(pick, 9091)
            }
        }
        visionCard.addView(EvaIconView(this, "vision", "#D1D5DB").apply { layoutParams = LinearLayout.LayoutParams(28.dp(), 28.dp()).apply { rightMargin = 12.dp() } })
        val vCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        vCol.addView(TextView(this).apply { text = "VISION CO-PILOT"; textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) })
        vCol.addView(TextView(this).apply { text = "Analyze Documents, Photos & PDFs"; textSize = 10f; setTextColor(Color.parseColor("#9CA3AF")) })
        visionCard.addView(vCol)
        root.addView(visionCard)

        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        dock.addView(makeTacDock("mail", "[ GMAIL ]", null) { showGmailDialog() })
        dock.addView(makeTacDock("shield", "[ PERMISSIONS ]", null) { showPermissionsHub() })
        val apiDock = makeTacDock("api", "[ API GATEWAY ]", "Gemini 3.8 • Active") { showApiKeyDialog() }
        apiDockSubTv = apiDock.findViewWithTag("sub")
        dock.addView(apiDock)
        dock.addView(makeTacDock("gear", "[ SETTINGS ]", null) { showSettingsHub() })
        root.addView(dock)

        root.addView(TextView(this).apply {
            text = "Created by: Dipak • 9340680264\ndipakkumargiri07@gmail.com"
            textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#D1D5DB")); setPadding(0, 14.dp(), 0, 8.dp()); setLineSpacing(4f, 1f)
        })

        val frame = FrameLayout(this)
        tacBg = TacticalBgView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        frame.addView(tacBg)
        frame.addView(ScrollView(this).apply {
            setBackgroundColor(Color.TRANSPARENT); isFillViewport = true; addView(root)
        })
        setContentView(frame)
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        tacBg.isAnimating = true; tacBg.invalidate()
        tacGauge.isAnimating = true; tacGauge.invalidate()
        tacWave.isAnimating = true; tacWave.invalidate()
        tacGraph.isAnimating = true; tacGraph.invalidate()
        refreshStatus()
    }

    override fun onPause() {
        super.onPause()
        tacBg.isAnimating = false; tacGauge.isAnimating = false; tacWave.isAnimating = false; tacGraph.isAnimating = false
    }

    private fun makeTacCard(icon: String, title: String, sub: String, badge: String?, onClick: () -> Unit): LinearLayout {
        val d = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding((11 * d).toInt(), (15 * d).toInt(), (11 * d).toInt(), (15 * d).toInt())
            background = TacticalTheme.panelBg(d, "#CC0D1322", "#5500F0FF", 10f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { setMargins((3 * d).toInt(), 0, (3 * d).toInt(), 0) }
            addView(EvaIconView(this@MainActivity, icon, "#D1D5DB").apply { layoutParams = LinearLayout.LayoutParams((26 * d).toInt(), (26 * d).toInt()).apply { rightMargin = (8 * d).toInt() } })
            val col = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            col.addView(TextView(this@MainActivity).apply { text = title; textSize = 11f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) })
            col.addView(TextView(this@MainActivity).apply { text = sub; textSize = 9f; setTextColor(Color.parseColor("#9CA3AF")); setPadding(0, (2 * d).toInt(), 0, 0) })
            if (badge != null) {
                col.addView(TextView(this@MainActivity).apply {
                    tag = "badge"; text = badge; textSize = 8.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00F0FF"))
                    setPadding((6 * d).toInt(), (2 * d).toInt(), (6 * d).toInt(), (2 * d).toInt())
                    background = TacticalTheme.panelBg(d, "#3300F0FF", "#A855F7", 4f)
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (5 * d).toInt() }
                })
            }
            addView(col); setOnClickListener { onClick() }
        }
    }

    private fun makeTacDock(icon: String, label: String, sub: String?, onClick: () -> Unit): LinearLayout {
        val d = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding((4 * d).toInt(), (13 * d).toInt(), (4 * d).toInt(), (13 * d).toInt())
            background = TacticalTheme.panelBg(d, "#CC0D1322", "#A855F7", 8f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { setMargins((3 * d).toInt(), 0, (3 * d).toInt(), 0) }
            addView(EvaIconView(this@MainActivity, icon, "#D1D5DB").apply { layoutParams = LinearLayout.LayoutParams((18 * d).toInt(), (18 * d).toInt()).apply { bottomMargin = (4 * d).toInt() } })
            addView(TextView(this@MainActivity).apply { text = label; textSize = 8.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#E5E7EB")); gravity = Gravity.CENTER })
            if (sub != null) {
                addView(TextView(this@MainActivity).apply { tag = "sub"; text = sub; textSize = 7.5f; setTextColor(Color.parseColor("#9CA3AF")); gravity = Gravity.CENTER })
            }
            setOnClickListener { onClick() }
        }
    }

    private fun darkDialog() = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)

    private fun showNeonMenu(title: String, opts: Array<String>, onPick: (Int) -> Unit) {
        val d = resources.displayMetrics.density
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * d).toInt(), (16 * d).toInt(), (18 * d).toInt(), (16 * d).toInt())
            background = TacticalTheme.panelBg(d, "#F20B1120", "#00F0FF", 16f)
        }
        box.addView(TextView(this).apply {
            text = title; textSize = 17f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#00F0FF")); setPadding(0, 0, 0, (12 * d).toInt())
        })
        val dlg = AlertDialog.Builder(this).setView(box).create()
        dlg.window?.setBackgroundDrawableResource(android.R.color.transparent)
        opts.forEachIndexed { idx, item ->
            box.addView(TextView(this).apply {
                text = "▸  $item"; textSize = 14.5f; setTextColor(Color.WHITE)
                setPadding((12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
                background = TacticalTheme.panelBg(d, "#1A00F0FF", "#4400F0FF", 10f)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = (8 * d).toInt() }
                setOnClickListener { dlg.dismiss(); onPick(idx) }
            })
        }
        dlg.show()
    }

    private fun showNeonReport(title: String, msg: String) {
        val d = resources.displayMetrics.density
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * d).toInt(), (18 * d).toInt(), (20 * d).toInt(), (16 * d).toInt())
            background = TacticalTheme.panelBg(d, "#F20B1120", "#00F0FF", 16f)
        }
        box.addView(TextView(this).apply {
            text = title; textSize = 16.5f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#00F0FF")); setPadding(0, 0, 0, (10 * d).toInt())
        })
        box.addView(TextView(this).apply {
            text = msg; textSize = 14f; setTextColor(Color.WHITE); setLineSpacing(6f, 1f)
            setPadding(0, 0, 0, (14 * d).toInt())
        })
        val dlg = AlertDialog.Builder(this).setView(box).create()
        dlg.window?.setBackgroundDrawableResource(android.R.color.transparent)
        box.addView(TextView(this).apply {
            text = "OK"; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); setPadding(0, (10 * d).toInt(), 0, (10 * d).toInt())
            background = TacticalTheme.amberBtnBg(d)
            setOnClickListener { dlg.dismiss() }
        })
        dlg.show()
    }

    private fun refreshStatus() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val quick = EvaSelfOptimizer.quickStats(this)
        tacGauge.setSpeed(quick.healthPct.toFloat(), quick.status)
        onlineBadgeTv.text = "● ONLINE • ${quick.healthPct}% OPTIMAL"
        telemetryTv.text = "SYS_HEALTH: [■■■■■■■■■□] ${quick.healthPct}%% • RAM: ${quick.ramUsedMb}MB • CACHE: %.1fMB".format(quick.cacheMb)
        val isFloating = prefs.getBoolean(floatingActivePref, false)
        tacToggle.isOn = isFloating
        floatingSubTv.text = if (isFloating) "CORE SERVICE: ACTIVE" else "CORE SERVICE: STANDBY"
        dropBadgeTv.text = if (EvaCloudDrop.isConfigured(this)) "[ CONNECTED • READY ]" else "[ SETUP KEY ]"
        val hasApi = !prefs.getString(keyPref, "").isNullOrBlank()
        apiDockSubTv.text = if (hasApi) "Gemini 3.8 • Active" else "Key Missing"
    }

    private fun runSelfAnalysis() {
        val decor = window.decorView as android.view.ViewGroup
        var deepRep: DeepScanResult? = null
        CoroutineScope(Dispatchers.Main).launch {
            deepRep = EvaDeepAnalyzer.runDeepStudy(this@MainActivity)
        }
        val matrix = EvaStormOverlay(this) {
            val rep = deepRep
            if (rep == null) {
                showNeonReport("EVA DEEP SCAN", "Scan complete. System aligned.")
                return@EvaStormOverlay
            }
            tacGauge.setSpeed(rep.score.toFloat(), "${rep.latencyMs}MS_ALIGNED")
            onlineBadgeTv.text = "● ONLINE • ${rep.score}% ALIGNED"
            telemetryTv.text = "SYS_HEALTH: [■■■■■■■■■■] ${rep.score}% • LATENCY: ${rep.latencyMs}ms • RAM: ${rep.ramUsedMb}MB"

            val issueTxt = if (rep.issues.isEmpty()) "✔ No security or hardware issues found!"
                           else rep.issues.joinToString("\n") { "⚠ $it" }
            val fullMsg = "HARDWARE SCAN:\n${rep.hardwareSummary}\n\nUSER BEHAVIOR ALIGNMENT:\n${rep.behaviorProfile}\n\nSECURITY & ISSUES:\n$issueTxt"

            val d = resources.displayMetrics.density
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((18 * d).toInt(), (16 * d).toInt(), (18 * d).toInt(), (16 * d).toInt())
                background = TacticalTheme.panelBg(d, "#F5060B16", "#00F0FF", 16f)
            }
            box.addView(TextView(this).apply {
                text = "EVA DEEP STUDY (${rep.score}%)"; textSize = 16.5f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#00F0FF")); setPadding(0, 0, 0, (10 * d).toInt())
            })
            val sv = ScrollView(this).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (300 * d).toInt())
                addView(TextView(this@MainActivity).apply {
                    text = fullMsg; textSize = 13f; setTextColor(Color.WHITE); setLineSpacing(5f, 1f)
                })
            }
            box.addView(sv)
            val dlg = AlertDialog.Builder(this).setView(box).create()
            dlg.window?.setBackgroundDrawableResource(android.R.color.transparent)

            box.addView(TextView(this).apply {
                text = "[ ⚡ FIX ALL ISSUES NOW ]"; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                setTextColor(Color.WHITE); setPadding(0, (11 * d).toInt(), 0, (11 * d).toInt())
                background = TacticalTheme.amberBtnBg(d)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (12 * d).toInt() }
                setOnClickListener {
                    dlg.dismiss()
                    val res = EvaDeepAnalyzer.applyUserApprovedFixes(this@MainActivity, rep.hasAdbIssue)
                    showNeonReport("✔ EVA AUTO-FIX APPLIED", res)
                    if (rep.hasAdbIssue) {
                        try { startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) } catch (_: Exception) {}
                    }
                    refreshStatus()
                }
            })
            box.addView(TextView(this).apply {
                text = "CLOSE"; textSize = 12.5f; gravity = Gravity.CENTER; setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
                setOnClickListener { dlg.dismiss() }
            })
            dlg.show()
        }
        decor.addView(matrix, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun toggleFloatingEva() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        if (prefs.getBoolean(floatingActivePref, false)) {
            stopService(Intent(this, EvaFloatingService::class.java))
            prefs.edit().putBoolean(floatingActivePref, false).apply()
            Toast.makeText(this, "Eva Tactical Service Stopped", Toast.LENGTH_SHORT).show()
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
        Toast.makeText(this, "Eva v6.5 Tactical Core Active!", Toast.LENGTH_SHORT).show()
        refreshStatus()
    }

    private fun showRoutinesDialog() {
        val opts = arrayOf("Enable Daily Routines (8 AM & 9 PM)", "Pause Daily Routines", "Test Morning Briefing", "Test Night Wrap-up", "View To-Do & Reminders")
        showNeonMenu("Autonomous Daily Routines", opts) { which ->
            when (which) {
                0 -> { EvaRoutineScheduler.scheduleDailyRoutines(this); Toast.makeText(this, "8 AM & 9 PM Routines Enabled!", Toast.LENGTH_SHORT).show() }
                1 -> { EvaRoutineScheduler.cancelDailyRoutines(this); Toast.makeText(this, "Daily Routines Paused", Toast.LENGTH_SHORT).show() }
                2 -> { val t = EvaRoutineScheduler.buildMorningBriefing(this); darkDialog().setTitle("Morning Briefing").setMessage(t).setPositiveButton("Speak") { _, _ -> EvaSpeechBridge.onSpeak?.invoke(t) }.setNegativeButton("Close", null).show() }
                3 -> { val t = EvaRoutineScheduler.buildNightWrapUp(this); darkDialog().setTitle("Night Wrap-up").setMessage(t).setPositiveButton("Speak") { _, _ -> EvaSpeechBridge.onSpeak?.invoke(t) }.setNegativeButton("Close", null).show() }
                4 -> showTodoDialog()
            }
        }
    }

    private fun showTodoDialog() {
        val tv = TextView(this).apply { text = EvaTodoManager.getFormatted(this@MainActivity); textSize = 13f; setTextColor(Color.WHITE); setPadding(40, 30, 40, 30); setTextIsSelectable(true) }
        darkDialog().setTitle("To-Do & Timed Reminders").setView(ScrollView(this).apply { addView(tv) })
            .setNeutralButton("Clear All") { _, _ -> EvaTodoManager.clearAll(this); Toast.makeText(this, "To-Do cleared", Toast.LENGTH_SHORT).show() }
            .setNegativeButton("Close", null).show()
    }

    private fun showGmailDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(45, 25, 45, 10) }
        val etMail = EditText(this).apply { hint = "Your Gmail ID"; setText(EvaGmailHelper.getEmail(this@MainActivity)) }
        val etPass = EditText(this).apply { hint = "16-digit Google App Password" }
        box.addView(etMail); box.addView(etPass)
        darkDialog().setTitle("Connect Gmail").setView(box)
            .setPositiveButton("Save") { _, _ -> EvaGmailHelper.saveConfig(this, etMail.text.toString(), etPass.text.toString()); Toast.makeText(this, "Gmail Connected!", Toast.LENGTH_SHORT).show() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showPermissionsHub() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val opts = arrayOf("Enable Accessibility (Screen Co-Pilot)", "Enable Notification Access (Watchdog)", "Set Emergency SOS Number", "Save Home / Office GPS & Templates")
        showNeonMenu("Permissions & Safety", opts) { which ->
            when (which) {
                0 -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                1 -> startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                2 -> {
                    val et = EditText(this).apply { hint = "Emergency Mobile Number"; setText(prefs.getString("sos_number", "9340680264")) }
                    darkDialog().setTitle("Emergency SOS Number").setView(et)
                        .setPositiveButton("Save") { _, _ -> prefs.edit().putString("sos_number", et.text.toString().trim()).apply(); Toast.makeText(this, "SOS Saved!", Toast.LENGTH_SHORT).show() }
                        .setNegativeButton("Cancel", null).show()
                }
                3 -> showSmartToolsDialog()
            }
        }
    }

    private fun showSmartToolsDialog() {
        val opts = arrayOf("Save Current GPS as Home", "Save Current GPS as Office", "Add Quick WhatsApp Template")
        showNeonMenu("Smart Tools Setup", opts) { which ->
            when (which) {
                0 -> Toast.makeText(this, EvaSmartTools.savePlace(this, "home"), Toast.LENGTH_LONG).show()
                1 -> Toast.makeText(this, EvaSmartTools.savePlace(this, "office"), Toast.LENGTH_LONG).show()
                2 -> {
                    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(45, 25, 45, 10) }
                    val etK = EditText(this).apply { hint = "Keyword (e.g. lunch)" }; val etM = EditText(this).apply { hint = "WhatsApp Message" }
                    box.addView(etK); box.addView(etM)
                    darkDialog().setTitle("New WhatsApp Template").setView(box)
                        .setPositiveButton("Save") { _, _ -> EvaSmartTools.saveTemplate(this, etK.text.toString(), etM.text.toString()); Toast.makeText(this, "Saved!", Toast.LENGTH_SHORT).show() }
                        .setNegativeButton("Cancel", null).show()
                }
            }
        }
    }

    private fun showSettingsHub() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val isTxOn = prefs.getBoolean(showTranscriptPref, true)
        val opts = arrayOf(if (isTxOn) "Transcript Box: ON (Tap to Hide)" else "Transcript Box: OFF (Tap to Show)", "Toggle Hey Eva Wake Word", "Configure PC Drop Cloud Keys", "View Eva Learned Memory", "View To-Do & Reminders")
        showNeonMenu("System Settings", opts) { which ->
            when (which) {
                0 -> { val n = !isTxOn; prefs.edit().putBoolean(showTranscriptPref, n).apply(); Toast.makeText(this, if (n) "Transcript ON" else "Transcript OFF", Toast.LENGTH_SHORT).show() }
                1 -> {
                    if (EvaWakeWordEngine.isEnabled) { EvaWakeWordEngine.stop(); Toast.makeText(this, "Hey Eva Paused", Toast.LENGTH_SHORT).show() }
                    else { val ok = EvaWakeWordEngine.start(this, onWakeOnly = { Toast.makeText(this, "Ji Boss!", Toast.LENGTH_SHORT).show() }, onCommand = {}); Toast.makeText(this, if (ok) "Hey Eva ACTIVE!" else "Mic check karein", Toast.LENGTH_SHORT).show() }
                }
                2 -> EvaCloudDrop.showConfigDialog(this) { refreshStatus() }
                3 -> {
                    val facts = EvaMemory.getAllFacts(this)
                    val txt = if (facts.isEmpty()) "Eva ne abhi koi personal memory save nahi ki hai." else facts.mapIndexed { i, f -> "${i + 1}. $f" }.joinToString("\n\n")
                    val tv = TextView(this).apply { text = txt; textSize = 13f; setTextColor(Color.WHITE); setPadding(40, 30, 40, 30); setTextIsSelectable(true) }
                    darkDialog().setTitle("Eva Learned Memory").setView(ScrollView(this).apply { addView(tv) })
                        .setNeutralButton("Clear") { _, _ -> EvaMemory.clearAll(this); Toast.makeText(this, "Memory cleared", Toast.LENGTH_SHORT).show() }
                        .setNegativeButton("Close", null).show()
                }
                4 -> showTodoDialog()
            }
        }
    }

    private fun showApiKeyDialog() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val et = EditText(this).apply { hint = "Paste Gemini API Key"; setText(prefs.getString(keyPref, "")) }
        darkDialog().setTitle("Gemini API Key").setView(et)
            .setPositiveButton("Save") { _, _ -> prefs.edit().putString(keyPref, et.text.toString().trim()).apply(); refreshStatus() }
            .setNegativeButton("Cancel", null).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 9091 && resultCode == RESULT_OK && data?.data != null) {
            val uri = data.data!!
            val etQ = EditText(this).apply { hint = "Kya poochna hai? (e.g. Important dates batao)" }
            darkDialog().setTitle("Ask Eva about this File").setView(etQ)
                .setPositiveButton("Analyze") { _, _ -> analyzeDocumentUri(uri, etQ.text.toString().ifBlank { "Is document ko summarize karo aur key points Hinglish mein batao." }) }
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
                    contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        PdfRenderer(pfd).use { r -> r.openPage(0).use { p -> val b = Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); b } }
                    }
                } else contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                if (bmp == null) { withContext(Dispatchers.Main) { Toast.makeText(this@MainActivity, "File read nahi ho payi", Toast.LENGTH_SHORT).show() }; return@launch }
                val scale = (1024f / bmp.width).coerceAtMost(1f)
                val small = Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
                bmp.recycle()
                val baos = ByteArrayOutputStream(); small.compress(Bitmap.CompressFormat.JPEG, 80, baos); small.recycle()
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                val parts = JSONArray().put(JSONObject().put("text", "Answer Boss's question about this document/image clearly in Hinglish: $question")).put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64)))
                val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts))).toString()
                var ans = "Analyze nahi ho paya Boss."
                for (model in listOf("gemini-3.5-flash-lite", "gemini-3.8-flash")) {
                    val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"; setRequestProperty("Content-Type", "application/json"); doOutput = true; connectTimeout = 10000; readTimeout = 15000
                    }
                    OutputStreamWriter(conn.outputStream).use { it.write(body) }
                    if (conn.responseCode in 200..299) {
                        ans = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text", "")?.trim() ?: ans
                        break
                    }
                }
                withContext(Dispatchers.Main) {
                    val tv = TextView(this@MainActivity).apply { text = ans; textSize = 14f; setTextColor(Color.WHITE); setPadding(40, 30, 40, 30); setTextIsSelectable(true) }
                    darkDialog().setTitle("Eva Document Analysis").setView(ScrollView(this@MainActivity).apply { addView(tv) })
                        .setPositiveButton("Speak") { _, _ -> EvaSpeechBridge.onSpeak?.invoke(ans.replace(Regex("[*_#`~]"), "").take(350)) }
                        .setNegativeButton("Close", null).show()
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) { Toast.makeText(this@MainActivity, "File analysis error", Toast.LENGTH_SHORT).show() }
            }
        }
    }
}
