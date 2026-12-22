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

    private lateinit var ribbonWave: LiquidRibbonWaveView
    private lateinit var speedGauge: SpatialSpeedGaugeView
    private lateinit var glassToggle: SpatialGlassToggle
    private lateinit var healthPillTv: TextView
    private lateinit var ramCacheTv: TextView
    private lateinit var floatingSubTv: TextView
    private lateinit var dropSubTv: TextView
    private lateinit var dropPillTv: TextView
    private lateinit var heyEvaBtn: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        fun Int.dp() = (this * dp).toInt()

        val frame = FrameLayout(this)
        frame.addView(SpatialAuroraView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        })

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14.dp(), 20.dp(), 14.dp(), 16.dp())
        }

        // === HEADER ===
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4.dp(), 0, 4.dp(), 6.dp())
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "EVA AI"; textSize = 24f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
        })
        titleCol.addView(TextView(this).apply {
            text = "v6.5 SPATIAL ASSISTANT"; textSize = 11f; letterSpacing = 0.08f; setTextColor(Color.parseColor("#CBD5E1"))
        })
        healthPillTv = TextView(this).apply {
            text = "● 98% HEALTH • READY"; textSize = 10.5f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#E2E8F0")); setPadding(12.dp(), 6.dp(), 12.dp(), 6.dp())
            background = glassBg("#33FFFFFF", "#66FFFFFF", 18f)
        }
        header.addView(titleCol); header.addView(healthPillTv)
        root.addView(header)

        // === LIQUID GLASS RIBBON WAVE ===
        ribbonWave = LiquidRibbonWaveView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 92.dp()).apply { bottomMargin = 8.dp() }
        }
        root.addView(ribbonWave)

        // === ASYMMETRIC BENTO ROW ===
        val bentoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10.dp() }
        }

        // Left Tall Card: Self-Analysis & Boost
        val leftBento = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(12.dp(), 14.dp(), 12.dp(), 14.dp())
            background = glassBg("#26FFFFFF", "#4DFFFFFF", 18f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.05f).apply { rightMargin = 5.dp() }
        }
        leftBento.addView(TextView(this).apply {
            text = "SELF-ANALYSIS & BOOST"; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        })
        leftBento.addView(TextView(this).apply {
            text = "Diagnose & optimize speed"; textSize = 9.5f; setTextColor(Color.parseColor("#CBD5E1")); gravity = Gravity.CENTER; setPadding(0, 2.dp(), 0, 6.dp())
        })
        speedGauge = SpatialSpeedGaugeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(126.dp(), 118.dp())
        }
        leftBento.addView(speedGauge)
        ramCacheTv = TextView(this).apply {
            text = "RAM: -- • Cache: --"; textSize = 9.5f; setTextColor(Color.parseColor("#CBD5E1")); gravity = Gravity.CENTER; setPadding(0, 2.dp(), 0, 8.dp())
        }
        leftBento.addView(ramCacheTv)
        leftBento.addView(TextView(this).apply {
            text = "OPTIMIZE SYSTEM →"; textSize = 10.5f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F172A")); gravity = Gravity.CENTER
            setPadding(12.dp(), 9.dp(), 12.dp(), 9.dp())
            background = glassBg("#F1F5F9", "#FFFFFF", 18f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            setOnClickListener { runSelfAnalysis() }
        })
        bentoRow.addView(leftBento)

        // Right Column: Floating Eva + PC Drop Sync
        val rightCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.95f).apply { leftMargin = 5.dp() }
        }
        val floatCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(12.dp(), 14.dp(), 12.dp(), 14.dp())
            background = glassBg("#26FFFFFF", "#4DFFFFFF", 18f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 0.95f).apply { bottomMargin = 8.dp() }
            setOnClickListener { toggleFloatingEva() }
        }
        floatCard.addView(TextView(this).apply {
            text = "FLOATING EVA"; textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
        })
        floatingSubTv = TextView(this).apply {
            text = "Assistant: Standby"; textSize = 10f; setTextColor(Color.parseColor("#CBD5E1")); setPadding(0, 2.dp(), 0, 10.dp())
        }
        floatCard.addView(floatingSubTv)
        glassToggle = SpatialGlassToggle(this).apply { layoutParams = LinearLayout.LayoutParams(78.dp(), 36.dp()) }
        floatCard.addView(glassToggle)
        rightCol.addView(floatCard)

        val dropCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(12.dp(), 14.dp(), 12.dp(), 14.dp())
            background = glassBg("#26FFFFFF", "#4DFFFFFF", 18f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.05f)
            setOnClickListener { EvaCloudDrop.showDropDialog(this@MainActivity) }
        }
        dropCard.addView(EvaIconView(this, "overlay", "#E2E8F0").apply {
            layoutParams = LinearLayout.LayoutParams(32.dp(), 32.dp()).apply { bottomMargin = 6.dp() }
        })
        dropCard.addView(TextView(this).apply {
            text = "PC DROP SYNC"; textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
        })
        dropSubTv = TextView(this).apply {
            text = "Cloud Bridge"; textSize = 10f; setTextColor(Color.parseColor("#CBD5E1")); setPadding(0, 2.dp(), 0, 8.dp())
        }
        dropCard.addView(dropSubTv)
        dropPillTv = TextView(this).apply {
            text = "● SETUP"; textSize = 9.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            setPadding(12.dp(), 4.dp(), 12.dp(), 4.dp()); background = glassBg("#33FFFFFF", "#55FFFFFF", 12f)
        }
        dropCard.addView(dropPillTv)
        rightCol.addView(dropCard)

        bentoRow.addView(rightCol)
        root.addView(bentoRow)

        // === 2x2 FROSTED GLASS TILES ===
        val tileRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 9.dp() }
        }
        tileRow1.addView(makeGlassTile("brain", "Second Brain", "Memory & 1-Tap JSON") { EvaBrainDashboard.showDashboard(this) })
        tileRow1.addView(makeGlassTile("vault", "Meeting Vault", "Silent Audio & Notes") { EvaRecorderVault.showVaultDialog(this) })
        root.addView(tileRow1)

        val tileRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 14.dp() }
        }
        tileRow2.addView(makeGlassTile("vision", "Vision Co-Pilot", "Analyze Photos & PDFs") {
            val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*"))
            }
            startActivityForResult(pick, 9091)
        })
        tileRow2.addView(makeGlassTile("clock", "Daily Routines", "8 AM Brief • 9 PM Wrap") { showRoutinesDialog() })
        root.addView(tileRow2)

        // === FLOATING FROSTED GLASS DOCK + CENTER HEY EVA ORB ===
        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(8.dp(), 6.dp(), 8.dp(), 6.dp())
            background = glassBg("#28FFFFFF", "#55FFFFFF", 28f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        dock.addView(makeDockItem("mail", "Gmail") { showGmailDialog() })
        dock.addView(makeDockItem("shield", "Perms") { showPermissionsHub() })

        heyEvaBtn = TextView(this).apply {
            text = "Hey Eva"; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F172A")); gravity = Gravity.CENTER
            background = glassBg("#F8FAFC", "#FDBA74", 32f)
            layoutParams = LinearLayout.LayoutParams(64.dp(), 64.dp()).apply { setMargins(4.dp(), 0, 4.dp(), 0) }
            setOnClickListener { toggleWakeWord() }
            setOnLongClickListener { showTodoDialog(); true }
        }
        dock.addView(heyEvaBtn)

        dock.addView(makeDockItem("gear", "Settings") { showSettingsHub() })
        dock.addView(makeDockItem("api", "API") { showApiKeyDialog() })
        root.addView(dock)

        root.addView(TextView(this).apply {
            text = "Created by: Dipak • 9340680264 • dipakkumargiri07@gmail.com"
            textSize = 10.5f; gravity = Gravity.CENTER; setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 12.dp(), 0, 6.dp())
        })

        frame.addView(ScrollView(this).apply {
            isFillViewport = true; addView(root)
        })
        setContentView(frame)
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        ribbonWave.isAnimating = true; ribbonWave.invalidate()
        refreshStatus()
    }

    override fun onPause() {
        super.onPause()
        ribbonWave.isAnimating = false
    }

    private fun glassBg(fill: String, stroke: String, radiusDp: Float): GradientDrawable {
        val d = resources.displayMetrics.density
        return GradientDrawable().apply {
            setColor(Color.parseColor(fill))
            setStroke((1.1f * d).toInt(), Color.parseColor(stroke))
            cornerRadius = radiusDp * d
        }
    }

    private fun makeGlassTile(icon: String, title: String, sub: String, onClick: () -> Unit): LinearLayout {
        val d = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding((10 * d).toInt(), (11 * d).toInt(), (10 * d).toInt(), (11 * d).toInt())
            background = glassBg("#26FFFFFF", "#4DFFFFFF", 16f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins((4 * d).toInt(), 0, (4 * d).toInt(), 0) }
            val iconBox = FrameLayout(this@MainActivity).apply {
                background = glassBg("#22FFFFFF", "#44FFFFFF", 10f)
                layoutParams = LinearLayout.LayoutParams((32 * d).toInt(), (32 * d).toInt()).apply { rightMargin = (8 * d).toInt() }
                addView(EvaIconView(this@MainActivity, icon, "#F1F5F9").apply {
                    layoutParams = FrameLayout.LayoutParams((20 * d).toInt(), (20 * d).toInt(), Gravity.CENTER)
                })
            }
            addView(iconBox)
            val col = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            col.addView(TextView(this@MainActivity).apply { text = title; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) })
            col.addView(TextView(this@MainActivity).apply { text = sub; textSize = 9.5f; setTextColor(Color.parseColor("#CBD5E1")) })
            addView(col)
            setOnClickListener { onClick() }
        }
    }

    private fun makeDockItem(icon: String, label: String, onClick: () -> Unit): LinearLayout {
        val d = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(0, (4 * d).toInt(), 0, (4 * d).toInt())
            addView(EvaIconView(this@MainActivity, icon, "#E2E8F0").apply { layoutParams = LinearLayout.LayoutParams((20 * d).toInt(), (20 * d).toInt()).apply { bottomMargin = (3 * d).toInt() } })
            addView(TextView(this@MainActivity).apply { text = label; textSize = 9.5f; setTextColor(Color.parseColor("#E2E8F0")) })
            setOnClickListener { onClick() }
        }
    }

    private fun darkDialog() = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)

    private fun refreshStatus() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val quick = EvaSelfOptimizer.quickStats(this)
        speedGauge.setStats(quick.healthPct, quick.status, "Tap Optimize")
        ramCacheTv.text = "RAM: ${quick.ramUsedMb}MB • Cache: %.1fMB".format(quick.cacheMb)
        healthPillTv.text = "● ${quick.healthPct}% HEALTH • READY"

        val isFloating = prefs.getBoolean(floatingActivePref, false)
        glassToggle.isOn = isFloating
        floatingSubTv.text = if (isFloating) "Assistant: Active" else "Assistant: Standby"

        val dropOk = EvaCloudDrop.isConfigured(this)
        dropSubTv.text = if (dropOk) "Cloud Bridge • Connected" else "Tap to Connect"
        dropPillTv.text = if (dropOk) "● READY" else "● SETUP"

        heyEvaBtn.text = if (EvaWakeWordEngine.isEnabled) "LIVE" else "Hey Eva"
    }

    private fun runSelfAnalysis() {
        Toast.makeText(this, "Eva Self-Analysis & Optimize chal raha hai...", Toast.LENGTH_SHORT).show()
        CoroutineScope(Dispatchers.Main).launch {
            val rep = EvaSelfOptimizer.runFullOptimize(this@MainActivity)
            speedGauge.setStats(rep.healthPct, rep.status, "${rep.latencyMs}ms latency")
            ramCacheTv.text = "RAM: ${rep.ramUsedMb}MB • Cache: %.1fMB".format(rep.cacheMb)
            healthPillTv.text = "● ${rep.healthPct}% HEALTH • ${rep.latencyMs}ms"
            darkDialog().setTitle("Eva Self-Analysis Report (${rep.healthPct}%)").setMessage(rep.summary).setPositiveButton("OK", null).show()
        }
    }

    private fun toggleWakeWord() {
        if (EvaWakeWordEngine.isEnabled) {
            EvaWakeWordEngine.stop()
            Toast.makeText(this, "Hey Eva Wake Word Paused", Toast.LENGTH_SHORT).show()
        } else {
            val ok = EvaWakeWordEngine.start(this, onWakeOnly = { Toast.makeText(this, "Ji Boss, boliye!", Toast.LENGTH_SHORT).show() }, onCommand = {})
            Toast.makeText(this, if (ok) "Hey Eva Hands-Free ACTIVE!" else "Mic permission/SpeechRecognizer check karein", Toast.LENGTH_SHORT).show()
        }
        refreshStatus()
    }

    private fun toggleFloatingEva() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        if (prefs.getBoolean(floatingActivePref, false)) {
            stopService(Intent(this, EvaFloatingService::class.java))
            prefs.edit().putBoolean(floatingActivePref, false).apply()
            Toast.makeText(this, "Eva band ho gayi Boss", Toast.LENGTH_SHORT).show()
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
        Toast.makeText(this, "Eva v6.5 Spatial Core Active!", Toast.LENGTH_SHORT).show()
        refreshStatus()
    }

    private fun showRoutinesDialog() {
        val opts = arrayOf("Enable Daily Routines (8 AM & 9 PM)", "Pause Daily Routines", "Test Morning Briefing", "Test Night Wrap-up", "View To-Do & Reminders")
        darkDialog().setTitle("Autonomous Daily Routines").setItems(opts) { _, which ->
            when (which) {
                0 -> { EvaRoutineScheduler.scheduleDailyRoutines(this); Toast.makeText(this, "8 AM & 9 PM Routines Enabled!", Toast.LENGTH_SHORT).show() }
                1 -> { EvaRoutineScheduler.cancelDailyRoutines(this); Toast.makeText(this, "Daily Routines Paused", Toast.LENGTH_SHORT).show() }
                2 -> { val t = EvaRoutineScheduler.buildMorningBriefing(this); darkDialog().setTitle("Morning Briefing").setMessage(t).setPositiveButton("Speak") { _, _ -> EvaSpeechBridge.onSpeak?.invoke(t) }.setNegativeButton("Close", null).show() }
                3 -> { val t = EvaRoutineScheduler.buildNightWrapUp(this); darkDialog().setTitle("Night Wrap-up").setMessage(t).setPositiveButton("Speak") { _, _ -> EvaSpeechBridge.onSpeak?.invoke(t) }.setNegativeButton("Close", null).show() }
                4 -> showTodoDialog()
            }
        }.show()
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
        darkDialog().setTitle("Permissions & Safety").setItems(opts) { _, which ->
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
        }.show()
    }

    private fun showSmartToolsDialog() {
        val opts = arrayOf("Save Current GPS as Home", "Save Current GPS as Office", "Add Quick WhatsApp Template")
        darkDialog().setTitle("Smart Tools Setup").setItems(opts) { _, which ->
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
        }.show()
    }

    private fun showSettingsHub() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val isTxOn = prefs.getBoolean(showTranscriptPref, true)
        val opts = arrayOf(if (isTxOn) "Transcript Box: ON (Tap to Hide)" else "Transcript Box: OFF (Tap to Show)", "View Eva Learned Memory", "Configure PC Drop Cloud Keys", "View To-Do & Reminders")
        darkDialog().setTitle("System Settings").setItems(opts) { _, which ->
            when (which) {
                0 -> { val n = !isTxOn; prefs.edit().putBoolean(showTranscriptPref, n).apply(); Toast.makeText(this, if (n) "Transcript ON" else "Transcript OFF", Toast.LENGTH_SHORT).show() }
                1 -> {
                    val facts = EvaMemory.getAllFacts(this)
                    val txt = if (facts.isEmpty()) "Eva ne abhi koi personal memory save nahi ki hai." else facts.mapIndexed { i, f -> "${i + 1}. $f" }.joinToString("\n\n")
                    val tv = TextView(this).apply { text = txt; textSize = 13f; setTextColor(Color.WHITE); setPadding(40, 30, 40, 30); setTextIsSelectable(true) }
                    darkDialog().setTitle("Eva Learned Memory").setView(ScrollView(this).apply { addView(tv) })
                        .setNeutralButton("Clear") { _, _ -> EvaMemory.clearAll(this); Toast.makeText(this, "Memory cleared", Toast.LENGTH_SHORT).show() }
                        .setNegativeButton("Close", null).show()
                }
                2 -> EvaCloudDrop.showConfigDialog(this) { refreshStatus() }
                3 -> showTodoDialog()
            }
        }.show()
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
