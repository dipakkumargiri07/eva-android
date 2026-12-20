package com.eva.assistant

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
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
    private lateinit var terminalTv: TextView
    private lateinit var hudView: MatrixHudView
    private var evaRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        window.statusBarColor = Color.parseColor("#040C0E")
        window.navigationBarColor = Color.parseColor("#040C0E")

        requestCorePermissions()
        setContentView(buildCyberOpsUi())
        refreshTerminalLogs()
    }

    override fun onResume() {
        super.onResume()
        if (::terminalTv.isInitialized) refreshTerminalLogs()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildCyberOpsUi(): View {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#040C0E"))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(22))
        }

        // 1. Cyber Header Title
        root.addView(TextView(this).apply {
            text = "EVA v4.6 // TACTICAL CYBER-OPS // QUANTUM PRO"
            setTextColor(Color.parseColor("#00FF9D"))
            textSize = 13.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(6))
        })

        // 2. Sub-telemetry strip
        val battInfo = getBatteryStatusText()
        root.addView(TextView(this).apply {
            text = "SYS_STATUS: [ROOT_ACTIVE] // GEOFENCE: ARMED\nDECRYPT_ENGINE: IMAP_SMTP // $battInfo"
            setTextColor(Color.parseColor("#8800F0FF"))
            textSize = 10f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = cyberBox("#08171A", "#2200FF9D", 6)
        })

        // 3. Live Matrix HUD Radar + Audio Waveform
        hudView = MatrixHudView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(250)).apply {
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
            setOnClickListener { toggleEvaService() }
        }
        root.addView(hudView)

        // 4. Root Terminal Console Box
        terminalTv = TextView(this).apply {
            setTextColor(Color.parseColor("#B8FFE5"))
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = cyberBox("#061619", "#00FF9D", 10, 2)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }
        root.addView(terminalTv)

        // 5. 2-Column Tactical Cyber Button Grid
        root.addView(makeGridRow(
            makeCyberBtn("[01_GMAIL_DECRYPT]", "READ & REPLY", "#00F0FF") { showGmailDialog() },
            makeCyberBtn("[02_TERMINAL_LOGS]", "NOTES & MEETINGS", "#00FF9D") { showNotesDialog() }
        ))
        root.addView(makeGridRow(
            makeCyberBtn("[03_API_GATEWAY]", "GEMINI API KEY", "#00FF9D") { showApiKeyDialog() },
            makeCyberBtn("[04_TASK_SCHEDULER]", "TO-DO & REMINDERS", "#00FF9D") { showTodoDialog() }
        ))
        root.addView(makeGridRow(
            makeCyberBtn("[05_PACKET_ANALYZER]", "ASK PDF & PHOTO", "#00FF9D") { openFilePicker() },
            makeCyberBtn("[06_GPS_GEOFENCING]", "HOME / OFFICE / TPL", "#00FF9D") { showSmartToolsDialog() }
        ))
        root.addView(makeGridRow(
            makeCyberBtn("[07_LAUNCH_EVA_HUD]", "START / STOP ORB", "#00F0FF") { toggleEvaService() },
            makeCyberBtn("[08_ACCESSIBILITY]", "SCROLL & SCREEN", "#00FF9D") {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        ))
        root.addView(makeGridRow(
            makeCyberBtn("[09_EMERGENCY_SOS]", "ENCRYPTED CONTACT", "#FF4D6D") { showSosDialog() },
            makeCyberBtn("[10_PERMISSIONS]", "GRANT ALL ACCESS", "#00FF9D") { requestCorePermissions() }
        ))

        // 6. Footer Shell Prompt
        root.addView(TextView(this).apply {
            text = "API GATEWAY: GEMINI FLASH // STATUS: ARMED & ACTIVE\nroot@eva:~# _"
            setTextColor(Color.parseColor("#7700FF9D"))
            textSize = 10f
            typeface = Typeface.MONOSPACE
            setPadding(dp(4), dp(10), dp(4), dp(4))
        })

        scroll.addView(root)
        return scroll
    }

    private fun cyberBox(fillHex: String, strokeHex: String, radiusDp: Int, strokeDp: Int = 1): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(fillHex))
            setStroke(dp(strokeDp), Color.parseColor(strokeHex))
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun makeGridRow(left: View, right: View): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
            addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(4) })
            addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(4) })
        }
    }

    private fun makeCyberBtn(codeTitle: String, subTitle: String, accentHex: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = cyberBox("#081B1F", accentHex, 6, 1)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }

            addView(TextView(context).apply {
                text = codeTitle
                setTextColor(Color.parseColor(accentHex))
                textSize = 11f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                maxLines = 1
            })
            addView(TextView(context).apply {
                text = "  $subTitle"
                setTextColor(Color.parseColor("#D8F3EE"))
                textSize = 9.5f
                typeface = Typeface.MONOSPACE
                setPadding(0, dp(3), 0, 0)
            })
        }
    }

    private fun refreshTerminalLogs() {
        val p = getSharedPreferences(prefsName, MODE_PRIVATE)
        val hasKey = !p.getString("gemini_api_key", "").isNullOrBlank()
        val hasGmail = EvaGmailHelper.isConfigured(this)
        val pendingCount = EvaTodoManager.getAll(this).count { !it.optBoolean("done") }
        val sos = p.getString("emergency_number", "") ?: ""

        terminalTv.text = buildString {
            append("> root@eva:~\$ initializing_system... OK\n")
            append("> [API_KEY]: ${if (hasKey) "Gemini Gateway Armed" else "MISSING - Tap [03_API_GATEWAY]"}\n")
            append("> [GMAIL_DECRYPT]: ${if (hasGmail) "Connected (${EvaGmailHelper.getEmail(this@MainActivity)})" else "Not configured"}\n")
            append("> [REMINDERS]: $pendingCount active timed task(s) armed\n")
            append("> [SOS_NODE]: ${if (sos.isNotBlank()) "Locked ($sos)" else "Unassigned"}\n")
            append("> [SYS_HUD]: ${if (evaRunning) "FLOATING ORB ONLINE..." else "Tap Radar Core to start Eva..._"}")
        }
    }

    private fun getBatteryStatusText(): String {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10
        return "BATT: $pct% TEMP: ${temp}C"
    }

    private fun toggleEvaService() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Pehle 'Appear on top' permission allow karein", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val intent = Intent(this, EvaFloatingService::class.java)
        if (!evaRunning) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
            evaRunning = true
            hudView.setSystemActive(true)
            Toast.makeText(this, "Eva Cyber HUD Activated!", Toast.LENGTH_SHORT).show()
        } else {
            stopService(intent)
            evaRunning = false
            hudView.setSystemActive(false)
            Toast.makeText(this, "Eva Cyber HUD Stopped", Toast.LENGTH_SHORT).show()
        }
        refreshTerminalLogs()
    }

    private fun showApiKeyDialog() {
        val p = getSharedPreferences(prefsName, MODE_PRIVATE)
        val et = EditText(this).apply {
            hint = "Paste Gemini API Key"
            setText(p.getString("gemini_api_key", ""))
        }
        AlertDialog.Builder(this).setTitle("Gemini API Gateway").setView(et)
            .setPositiveButton("Save") { _, _ ->
                p.edit().putString("gemini_api_key", et.text.toString().trim()).apply()
                Toast.makeText(this, "API Key Saved!", Toast.LENGTH_SHORT).show()
                refreshTerminalLogs()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun showGmailDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(45, 25, 45, 10) }
        val etEmail = EditText(this).apply { hint = "Gmail ID"; setText(EvaGmailHelper.getEmail(this@MainActivity)) }
        val etPass = EditText(this).apply {
            hint = "16-Digit Google App Password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        box.addView(etEmail); box.addView(etPass)
        AlertDialog.Builder(this).setTitle("Connect Gmail (IMAP/SMTP)").setView(box)
            .setPositiveButton("Save") { _, _ ->
                EvaGmailHelper.saveConfig(this, etEmail.text.toString(), etPass.text.toString())
                Toast.makeText(this, "Gmail Connected!", Toast.LENGTH_SHORT).show()
                refreshTerminalLogs()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun showTodoDialog() {
        val tv = TextView(this).apply {
            text = EvaTodoManager.getFormatted(this@MainActivity)
            textSize = 13f
            setPadding(40, 30, 40, 30)
            setTextIsSelectable(true)
        }
        AlertDialog.Builder(this).setTitle("To-Do & Timed Reminders")
            .setView(ScrollView(this).apply { addView(tv) })
            .setNeutralButton("Clear All") { _, _ ->
                EvaTodoManager.clearAll(this)
                Toast.makeText(this, "To-Do cleared", Toast.LENGTH_SHORT).show()
                refreshTerminalLogs()
            }.setNegativeButton("Close", null).show()
    }

    private fun showNotesDialog() {
        val p = getSharedPreferences(prefsName, MODE_PRIVATE)
        val notes = p.getString("eva_notes", "") ?: ""
        val meetings = p.getString("eva_meetings", "") ?: ""
        val combined = buildString {
            append("=== NOTES ===\n")
            append(notes.ifBlank { "No saved notes." })
            append("\n\n=== MEETINGS ===\n")
            append(meetings.ifBlank { "No saved meetings." })
        }
        val tv = TextView(this).apply { text = combined; textSize = 13f; setPadding(40, 30, 40, 30); setTextIsSelectable(true) }
        AlertDialog.Builder(this).setTitle("Terminal Logs: Notes & Meetings")
            .setView(ScrollView(this).apply { addView(tv) })
            .setNegativeButton("Close", null).show()
    }

    private fun showSmartToolsDialog() {
        val opts = arrayOf("Save Current GPS as Home", "Save Current GPS as Office", "Add Quick WhatsApp Template")
        AlertDialog.Builder(this).setTitle("Geofencing & Templates").setItems(opts) { _, which ->
            when (which) {
                0 -> Toast.makeText(this, EvaSmartTools.savePlace(this, "home"), Toast.LENGTH_LONG).show()
                1 -> Toast.makeText(this, EvaSmartTools.savePlace(this, "office"), Toast.LENGTH_LONG).show()
                2 -> {
                    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(45, 25, 45, 10) }
                    val etK = EditText(this).apply { hint = "Keyword (e.g. lunch, traffic)" }
                    val etM = EditText(this).apply { hint = "WhatsApp Message" }
                    box.addView(etK); box.addView(etM)
                    AlertDialog.Builder(this).setTitle("New WhatsApp Template").setView(box)
                        .setPositiveButton("Save") { _, _ ->
                            EvaSmartTools.saveTemplate(this, etK.text.toString(), etM.text.toString())
                            Toast.makeText(this, "Template Saved!", Toast.LENGTH_SHORT).show()
                        }.setNegativeButton("Cancel", null).show()
                }
            }
        }.show()
    }

    private fun showSosDialog() {
        val p = getSharedPreferences(prefsName, MODE_PRIVATE)
        val et = EditText(this).apply {
            hint = "Emergency Phone Number"
            inputType = InputType.TYPE_CLASS_PHONE
            setText(p.getString("emergency_number", ""))
        }
        AlertDialog.Builder(this).setTitle("Emergency SOS Contact").setView(et)
            .setPositiveButton("Save") { _, _ ->
                p.edit().putString("emergency_number", et.text.toString().trim()).apply()
                Toast.makeText(this, "SOS Contact Saved!", Toast.LENGTH_SHORT).show()
                refreshTerminalLogs()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun openFilePicker() {
        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/*"))
        }
        startActivityForResult(pick, 9091)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 9091 && resultCode == RESULT_OK && data?.data != null) {
            val uri = data.data!!
            val etQ = EditText(this).apply { hint = "Kya poochna hai? (e.g. Important dates aur amount batao)" }
            AlertDialog.Builder(this).setTitle("Packet Analyzer (PDF/Photo Q&A)").setView(etQ)
                .setPositiveButton("Analyze") { _, _ ->
                    val q = etQ.text.toString().ifBlank { "Is document ya photo ko summarize karo aur key points Hinglish mein batao." }
                    analyzeDocumentUri(uri, q)
                }.setNegativeButton("Cancel", null).show()
        }
    }

    private fun analyzeDocumentUri(uri: Uri, question: String) {
        val apiKey = getSharedPreferences(prefsName, MODE_PRIVATE).getString("gemini_api_key", "") ?: ""
        if (apiKey.isBlank()) { Toast.makeText(this, "Pehle Gemini API Key save karein", Toast.LENGTH_SHORT).show(); return }
        Toast.makeText(this, "Eva file decrypt/analyze kar rahi hai...", Toast.LENGTH_SHORT).show()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val mime = contentResolver.getType(uri) ?: ""
                val bmp: Bitmap? = if (mime.contains("pdf")) {
                    contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            renderer.openPage(0).use { page ->
                                val b = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                                page.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                b
                            }
                        }
                    }
                } else {
                    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }
                if (bmp == null) {
                    withContext(Dispatchers.Main) { Toast.makeText(this@MainActivity, "File read nahi ho payi", Toast.LENGTH_SHORT).show() }
                    return@launch
                }
                val scale = (1024f / bmp.width).coerceAtMost(1f)
                val small = Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
                bmp.recycle()
                val baos = ByteArrayOutputStream()
                small.compress(Bitmap.CompressFormat.JPEG, 80, baos)
                small.recycle()
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

                val parts = JSONArray()
                    .put(JSONObject().put("text", "Answer Boss's question about this document/image clearly in Hinglish: $question"))
                    .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64)))
                val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts))).toString()
                var ans = "Analyze nahi ho paya Boss."
                for (model in listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-1.5-flash")) {
                    val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"; setRequestProperty("Content-Type", "application/json"); doOutput = true; connectTimeout = 10000; readTimeout = 15000
                    }
                    OutputStreamWriter(conn.outputStream).use { it.write(body) }
                    if (conn.responseCode in 200..299) {
                        ans = JSONObject(conn.inputStream.bufferedReader().readText())
                            .optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
                            ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text", "")?.trim() ?: ans
                        break
                    }
                }
                withContext(Dispatchers.Main) {
                    val tv = TextView(this@MainActivity).apply { text = ans; textSize = 14f; setPadding(40, 30, 40, 30); setTextIsSelectable(true) }
                    AlertDialog.Builder(this@MainActivity).setTitle("Eva Packet Analysis").setView(ScrollView(this@MainActivity).apply { addView(tv) })
                        .setPositiveButton("Speak") { _, _ -> EvaSpeechBridge.onSpeak?.invoke(ans.replace(Regex("[*_#`~]"), "").take(350)) }
                        .setNegativeButton("Close", null).show()
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) { Toast.makeText(this@MainActivity, "File analysis error", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    private fun requestCorePermissions() {
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.WRITE_CALENDAR
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) ActivityCompat.requestPermissions(this, missing.toTypedArray(), 1001)
    }
}
