package com.eva.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    private lateinit var micPillTv: TextView
    private lateinit var overlayPillTv: TextView
    private lateinit var wakePillTv: TextView
    private lateinit var apiSubTv: TextView
    private lateinit var floatingSubTv: TextView
    private lateinit var floatingToggleSwitch: EvaToggleSwitch

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dp = resources.displayMetrics.density
        fun Int.dp() = (this * dp).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#050A14"))
            setPadding(16.dp(), 24.dp(), 16.dp(), 20.dp())
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4.dp(), 0, 4.dp(), 8.dp())
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "EVA AI"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#38BDF8"))
        })
        titleCol.addView(TextView(this).apply {
            text = "V6.0 AUTONOMOUS PRO"
            textSize = 11f
            letterSpacing = 0.1f
            setTextColor(Color.parseColor("#94A3B8"))
        })
        val badge = TextView(this).apply {
            text = "● ONLINE • READY"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#22C55E"))
            setPadding(12.dp(), 6.dp(), 12.dp(), 6.dp())
            background = pillBg("#06281E", "#22C55E", 16f)
        }
        header.addView(titleCol)
        header.addView(badge)
        root.addView(header)

        root.addView(QuantumHudView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 195.dp())
        })

        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 6.dp()
                bottomMargin = 14.dp()
            }
        }
        micPillTv = makeStatusPill("#0B1A2E", "#0EA5E9")
        overlayPillTv = makeStatusPill("#14132E", "#8B5CF6")
        wakePillTv = makeStatusPill("#0A2229", "#14B8A6")
        statusRow.addView(micPillTv)
        statusRow.addView(overlayPillTv)
        statusRow.addView(wakePillTv)
        root.addView(statusRow)

        val toggleCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
            background = pillBg("#0A2236", "#00E5FF", 16f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12.dp() }
            setOnClickListener { toggleFloatingEva() }
        }
        toggleCard.addView(EvaIconView(this, "power", "#38BDF8").apply { layoutParams = LinearLayout.LayoutParams(34.dp(), 34.dp()).apply { rightMargin = 12.dp() } })
        val toggleTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        toggleTextCol.addView(TextView(this).apply {
            text = "FLOATING EVA"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        floatingSubTv = TextView(this).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 2.dp(), 0, 0)
        }
        toggleTextCol.addView(floatingSubTv)

        floatingToggleSwitch = EvaToggleSwitch(this).apply {
            layoutParams = LinearLayout.LayoutParams(52.dp(), 28.dp())
        }
        toggleCard.addView(toggleTextCol)
        toggleCard.addView(floatingToggleSwitch)
        root.addView(toggleCard)

        val gridRow1 = makeGridRow()
        gridRow1.addView(makeGridCard("brain", "SECOND BRAIN & BACKUP", "Memory Graph • 1-Tap JSON", "#18102B", "#A855F7") {
            EvaBrainDashboard.showDashboard(this)
        })
        gridRow1.addView(makeGridCard("vault", "MEETING & CALL VAULT", "Silent Recorder • Vault Saved", "#0A1F33", "#38BDF8") {
            EvaRecorderVault.showVaultDialog(this)
        })
        root.addView(gridRow1)

        val gridRow2 = makeGridRow()
        gridRow2.addView(makeGridCard("vision", "VISION CO-PILOT", "Analyze Photos & Charts", "#0A222E", "#06B6D4") {
            val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*"))
            }
            startActivityForResult(pick, 9091)
        })
        gridRow2.addView(makeGridCard("clock", "DAILY ROUTINES", "8 AM Brief • 9 PM Wrap", "#241A0E", "#F59E0B") {
            showRoutinesDialog()
        })
        root.addView(gridRow2)

        val gridRow3 = makeGridRow()
        gridRow3.addView(makeGridCard("todo", "TO-DO & REMINDERS", "Tasks & Timed Reminders", "#21112E", "#E879F9") {
            showTodoDialog()
        })
        val apiCard = makeGridCard("api", "API GATEWAY CONFIG", "Gemini 3.8 Flash • Active", "#0A2420", "#10B981") {
            showApiKeyDialog()
        }
        apiSubTv = (apiCard.getChildAt(1) as LinearLayout).getChildAt(1) as TextView
        gridRow3.addView(apiCard)
        root.addView(gridRow3)

        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(8.dp(), 10.dp(), 8.dp(), 10.dp())
            background = pillBg("#091224", "#1E3A5F", 16f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8.dp() }
        }
        dock.addView(makeDockBtn("mail", "GMAIL") { showGmailDialog() })
        dock.addView(makeDockBtn("shield", "PERMISSIONS") { showPermissionsHub() })
        dock.addView(makeDockBtn("gear", "SETTINGS") { showSettingsHub() })
        root.addView(dock)

        root.addView(TextView(this).apply {
            text = "Created by: Dipak  •  9340680264\nEmail: dipakkumargiri07@gmail.com"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, 16.dp(), 0, 8.dp())
        })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#050A14"))
            addView(root)
        })
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun pillBg(fill: String, stroke: String, radiusDp: Float): GradientDrawable {
        val d = resources.displayMetrics.density
        return GradientDrawable().apply {
            setColor(Color.parseColor(fill))
            setStroke((1.3f * d).toInt(), Color.parseColor(stroke))
            cornerRadius = radiusDp * d
        }
    }

    private fun makeStatusPill(fill: String, stroke: String): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#E2E8F0"))
            gravity = Gravity.CENTER
            setPadding((8 * d).toInt(), (6 * d).toInt(), (8 * d).toInt(), (6 * d).toInt())
            background = pillBg(fill, stroke, 10f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins((3 * d).toInt(), 0, (3 * d).toInt(), 0)
            }
        }
    }

    private fun makeGridRow(): LinearLayout {
        val d = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10 * d).toInt() }
        }
    }

    private fun makeGridCard(icon: String, title: String, subtitle: String, fill: String, stroke: String, onClick: () -> Unit): LinearLayout {
        val d = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt())
            background = pillBg(fill, stroke, 14f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins((4 * d).toInt(), 0, (4 * d).toInt(), 0)
            }
            addView(EvaIconView(this@MainActivity, icon, stroke).apply {
                layoutParams = LinearLayout.LayoutParams((28 * d).toInt(), (28 * d).toInt()).apply { rightMargin = (8 * d).toInt() }
            })
            val col = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(this@MainActivity).apply {
                text = title; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            })
            col.addView(TextView(this@MainActivity).apply {
                text = subtitle; textSize = 9.5f; setTextColor(Color.parseColor("#94A3B8")); setPadding(0, (2 * d).toInt(), 0, 0)
            })
            addView(col)
            setOnClickListener { onClick() }
        }
    }

    private fun makeDockBtn(icon: String, label: String, onClick: () -> Unit): LinearLayout {
        val d = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding((6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt())
            background = pillBg("#0D1B30", "#334155", 14f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins((3 * d).toInt(), 0, (3 * d).toInt(), 0)
            }
            addView(EvaIconView(this@MainActivity, icon, "#94A3B8").apply {
                layoutParams = LinearLayout.LayoutParams((16 * d).toInt(), (16 * d).toInt()).apply { rightMargin = (5 * d).toInt() }
            })
            addView(TextView(this@MainActivity).apply {
                text = label; textSize = 10f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#E2E8F0"))
            })
            setOnClickListener { onClick() }
        }
    }

    private fun refreshStatus() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val ov = if (Settings.canDrawOverlays(this)) "ON" else "OFF"
        val mic = if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) "ON" else "OFF"
        val wake = if (EvaWakeWordEngine.isEnabled) "ON" else "READY"
        micPillTv.text = "MIC: $mic"
        overlayPillTv.text = "OVERLAY: $ov"
        wakePillTv.text = "HEY EVA: $wake"
        val hasKey = !prefs.getString(keyPref, "").isNullOrBlank()
        apiSubTv.text = if (hasKey) "Gemini Flash • Active" else "Key Missing • Tap"
        val isFloating = prefs.getBoolean(floatingActivePref, false)
        floatingToggleSwitch.isOn = isFloating
        floatingSubTv.text = if (isFloating) "TAP TO TOGGLE • ACTIVE" else "TAP TO TOGGLE • STANDBY"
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
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.CAMERA, Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS, Manifest.permission.SEND_SMS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) perms.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) { ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101); return }
        ContextCompat.startForegroundService(this, Intent(this, EvaFloatingService::class.java))
        getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().putBoolean(floatingActivePref, true).apply()
        Toast.makeText(this, "Eva v6.0 Autonomous Core Active!", Toast.LENGTH_SHORT).show()
        refreshStatus()
    }

    private fun showRoutinesDialog() {
        val opts = arrayOf("Enable Daily Routines (8 AM & 9 PM)", "Pause Daily Routines", "Test Morning Briefing Now", "Test Night Wrap-up Now")
        AlertDialog.Builder(this).setTitle("Autonomous Daily Routines").setItems(opts) { _, which ->
            when (which) {
                0 -> { EvaRoutineScheduler.scheduleDailyRoutines(this); Toast.makeText(this, "8 AM & 9 PM Routines Enabled!", Toast.LENGTH_SHORT).show() }
                1 -> { EvaRoutineScheduler.cancelDailyRoutines(this); Toast.makeText(this, "Daily Routines Paused", Toast.LENGTH_SHORT).show() }
                2 -> { val t = EvaRoutineScheduler.buildMorningBriefing(this); AlertDialog.Builder(this).setTitle("Morning Briefing").setMessage(t).setPositiveButton("Speak") { _, _ -> EvaSpeechBridge.onSpeak?.invoke(t) }.setNegativeButton("Close", null).show() }
                3 -> { val t = EvaRoutineScheduler.buildNightWrapUp(this); AlertDialog.Builder(this).setTitle("Night Wrap-up").setMessage(t).setPositiveButton("Speak") { _, _ -> EvaSpeechBridge.onSpeak?.invoke(t) }.setNegativeButton("Close", null).show() }
            }
        }.show()
    }

    private fun showTodoDialog() {
        val tv = TextView(this).apply { text = EvaTodoManager.getFormatted(this@MainActivity); textSize = 13f; setPadding(40, 30, 40, 30); setTextIsSelectable(true) }
        AlertDialog.Builder(this).setTitle("To-Do & Timed Reminders").setView(ScrollView(this).apply { addView(tv) })
            .setNeutralButton("Clear All") { _, _ -> EvaTodoManager.clearAll(this); Toast.makeText(this, "To-Do cleared", Toast.LENGTH_SHORT).show() }
            .setNegativeButton("Close", null).show()
    }

    private fun showGmailDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(45, 25, 45, 10) }
        val etMail = EditText(this).apply { hint = "Your Gmail ID"; setText(EvaGmailHelper.getEmail(this@MainActivity)) }
        val etPass = EditText(this).apply { hint = "16-digit Google App Password" }
        box.addView(etMail); box.addView(etPass)
        AlertDialog.Builder(this).setTitle("Connect Gmail").setView(box)
            .setPositiveButton("Save") { _, _ -> EvaGmailHelper.saveConfig(this, etMail.text.toString(), etPass.text.toString()); Toast.makeText(this, "Gmail Connected!", Toast.LENGTH_SHORT).show() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showPermissionsHub() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val opts = arrayOf("Enable Accessibility (Screen Co-Pilot & Auto-Control)", "Enable Notification Access (Watchdog)", "Set Emergency SOS Number", "Save Home / Office GPS & WhatsApp Templates")
        AlertDialog.Builder(this).setTitle("Permissions & Safety").setItems(opts) { _, which ->
            when (which) {
                0 -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                1 -> startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                2 -> {
                    val et = EditText(this).apply { hint = "Emergency Mobile Number"; setText(prefs.getString("sos_number", "9340680264")) }
                    AlertDialog.Builder(this).setTitle("Emergency SOS Number").setView(et)
                        .setPositiveButton("Save") { _, _ -> prefs.edit().putString("sos_number", et.text.toString().trim()).apply(); Toast.makeText(this, "SOS Number Saved!", Toast.LENGTH_SHORT).show() }
                        .setNegativeButton("Cancel", null).show()
                }
                3 -> showSmartToolsDialog()
            }
        }.show()
    }

    private fun showSmartToolsDialog() {
        val opts = arrayOf("Save Current GPS as Home", "Save Current GPS as Office", "Add Quick WhatsApp Template")
        AlertDialog.Builder(this).setTitle("Smart Tools Setup").setItems(opts) { _, which ->
            when (which) {
                0 -> Toast.makeText(this, EvaSmartTools.savePlace(this, "home"), Toast.LENGTH_LONG).show()
                1 -> Toast.makeText(this, EvaSmartTools.savePlace(this, "office"), Toast.LENGTH_LONG).show()
                2 -> {
                    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(45, 25, 45, 10) }
                    val etK = EditText(this).apply { hint = "Keyword (e.g. lunch, traffic)" }
                    val etM = EditText(this).apply { hint = "WhatsApp Message" }
                    box.addView(etK); box.addView(etM)
                    AlertDialog.Builder(this).setTitle("New WhatsApp Template").setView(box)
                        .setPositiveButton("Save") { _, _ -> EvaSmartTools.saveTemplate(this, etK.text.toString(), etM.text.toString()); Toast.makeText(this, "Template Saved!", Toast.LENGTH_SHORT).show() }
                        .setNegativeButton("Cancel", null).show()
                }
            }
        }.show()
    }

    private fun showSettingsHub() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val isTxOn = prefs.getBoolean(showTranscriptPref, true)
        val opts = arrayOf(if (isTxOn) "Transcript Box: ON (Tap to Hide)" else "Transcript Box: OFF (Tap to Show)", "View Eva Learned Memory", "Stop Hands-Free Wake Word ('Hey Eva')")
        AlertDialog.Builder(this).setTitle("System Settings").setItems(opts) { _, which ->
            when (which) {
                0 -> { val n = !isTxOn; prefs.edit().putBoolean(showTranscriptPref, n).apply(); Toast.makeText(this, if (n) "Transcript ON" else "Transcript OFF", Toast.LENGTH_SHORT).show() }
                1 -> {
                    val facts = EvaMemory.getAllFacts(this)
                    val txt = if (facts.isEmpty()) "Eva ne abhi koi personal memory save nahi ki hai." else facts.mapIndexed { i, f -> "${i + 1}. $f" }.joinToString("\n\n")
                    val tv = TextView(this).apply { text = txt; textSize = 13f; setPadding(40, 30, 40, 30); setTextIsSelectable(true) }
                    AlertDialog.Builder(this).setTitle("Eva Self-Learning Memory").setView(ScrollView(this).apply { addView(tv) })
                        .setNeutralButton("Clear") { _, _ -> EvaMemory.clearAll(this); Toast.makeText(this, "Memory cleared", Toast.LENGTH_SHORT).show() }
                        .setNegativeButton("Close", null).show()
                }
                2 -> { EvaWakeWordEngine.stop(); Toast.makeText(this, "Wake Word paused", Toast.LENGTH_SHORT).show(); refreshStatus() }
            }
        }.show()
    }

    private fun showApiKeyDialog() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val et = EditText(this).apply { hint = "Paste Gemini API Key"; setText(prefs.getString(keyPref, "")) }
        AlertDialog.Builder(this).setTitle("Gemini API Key").setView(et)
            .setPositiveButton("Save") { _, _ -> prefs.edit().putString(keyPref, et.text.toString().trim()).apply(); refreshStatus() }
            .setNegativeButton("Cancel", null).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 9091 && resultCode == RESULT_OK && data?.data != null) {
            val uri = data.data!!
            val etQ = EditText(this).apply { hint = "Kya poochna hai? (e.g. Important dates aur amount batao)" }
            AlertDialog.Builder(this).setTitle("Ask Eva about this File").setView(etQ)
                .setPositiveButton("Analyze") { _, _ ->
                    val q = etQ.text.toString().ifBlank { "Is document ya photo ko summarize karo aur key points Hinglish mein batao." }
                    analyzeDocumentUri(uri, q)
                }.setNegativeButton("Cancel", null).show()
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
                    val tv = TextView(this@MainActivity).apply { text = ans; textSize = 14f; setPadding(40, 30, 40, 30); setTextIsSelectable(true) }
                    AlertDialog.Builder(this@MainActivity).setTitle("Eva Document Analysis").setView(ScrollView(this@MainActivity).apply { addView(tv) })
                        .setPositiveButton("Speak") { _, _ -> EvaSpeechBridge.onSpeak?.invoke(ans.replace(Regex("[*_#`~]"), "").take(350)) }
                        .setNegativeButton("Close", null).show()
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) { Toast.makeText(this@MainActivity, "File analysis error", Toast.LENGTH_SHORT).show() }
            }
        }
    }
}
