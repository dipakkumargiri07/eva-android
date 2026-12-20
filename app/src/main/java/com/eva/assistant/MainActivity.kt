package com.eva.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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

class MainActivity : AppCompatActivity() {

    private val prefsName = "EvaPrefs"
    private val keyPref = "gemini_api_key"
    private val showTranscriptPref = "show_transcript"

    private lateinit var permStatusTv: TextView
    private lateinit var apiStatusTv: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dp = resources.displayMetrics.density
        fun Int.dp() = (this * dp).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#050A14"))
            setPadding(16.dp(), 28.dp(), 16.dp(), 24.dp())
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4.dp(), 0, 4.dp(), 12.dp())
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "EVA AI"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#38BDF8"))
        })
        titleCol.addView(TextView(this).apply {
            text = "QUANTUM CORE ASSISTANT • V4.5 QUANTUM PRO"
            textSize = 10f
            letterSpacing = 0.08f
            setTextColor(Color.parseColor("#94A3B8"))
        })
        val badge = TextView(this).apply {
            text = "ONLINE • READY"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#22C55E"))
            setPadding(10.dp(), 5.dp(), 10.dp(), 5.dp())
            background = pillBg("#06281E", "#22C55E", 10f)
        }
        header.addView(titleCol)
        header.addView(badge)
        root.addView(header)

        root.addView(QuantumHudView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 220.dp())
        })
        root.addView(TextView(this).apply {
            text = "AUDIO SPECTRUM DETECTOR • STANDBY"
            textSize = 10f
            letterSpacing = 0.1f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, 4.dp(), 0, 14.dp())
        })

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14.dp(), 14.dp(), 14.dp(), 14.dp())
            background = pillBg("#091224", "#1E3A5F", 16f)
        }

        permStatusTv = TextView(this).apply {
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, 0, 0, 12.dp())
        }
        panel.addView(permStatusTv)

        panel.addView(makeActionBtn("START FLOATING EVA", "#0A2E42", "#00E5FF") { startEva() })
        panel.addView(makeActionBtn("STOP FLOATING EVA", "#1E1230", "#EF4444") {
            stopService(Intent(this, EvaFloatingService::class.java))
            Toast.makeText(this, "Eva band ho gayi Boss", Toast.LENGTH_SHORT).show()
        })

        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val isTxOn = prefs.getBoolean(showTranscriptPref, true)
        panel.addView(makeActionBtn(
            if (isTxOn) "TRANSCRIPT BOX: ON (TAP TO HIDE)" else "TRANSCRIPT BOX: OFF (TAP TO SHOW)",
            "#0D1B30",
            "#38BDF8"
        ) {
            val next = !prefs.getBoolean(showTranscriptPref, true)
            prefs.edit().putBoolean(showTranscriptPref, next).apply()
            Toast.makeText(this, if (next) "Transcript ON" else "Transcript OFF", Toast.LENGTH_SHORT).show()
            recreate()
        })

        panel.addView(makeActionBtn("VIEW NOTES & MEETINGS", "#0B2922", "#22C55E") {
            val allText = EvaMeetingNotes.getFormattedAllText(this)
            val tv = TextView(this).apply { text = allText; textSize = 13f; setPadding(40, 30, 40, 30); setTextIsSelectable(true) }
            AlertDialog.Builder(this).setTitle("Saved Notes & Meetings").setView(ScrollView(this).apply { addView(tv) })
                .setPositiveButton("Share") { _, _ ->
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, allText), "Share Notes"))
                }
                .setNeutralButton("Clear All") { _, _ -> EvaMeetingNotes.clearAll(this); Toast.makeText(this, "Notes cleared", Toast.LENGTH_SHORT).show() }
                .setNegativeButton("Close", null).show()
        })
        panel.addView(makeActionBtn("CONNECT GMAIL (READ & REPLY)", "#1E1B4B", "#38BDF8") {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(45, 25, 45, 10) }
            val etMail = EditText(this).apply { hint = "Your Gmail ID"; setText(EvaGmailHelper.getEmail(this@MainActivity)) }
            val etPass = EditText(this).apply { hint = "16-digit Google App Password" }
            box.addView(etMail); box.addView(etPass)
            AlertDialog.Builder(this).setTitle("Connect Gmail").setView(box)
                .setPositiveButton("Save") { _, _ ->
                    EvaGmailHelper.saveConfig(this, etMail.text.toString(), etPass.text.toString())
                    Toast.makeText(this, "Gmail Connected!", Toast.LENGTH_SHORT).show()
                }.setNegativeButton("Cancel", null).show()
        })
        panel.addView(makeActionBtn("EVA LEARNED MEMORY", "#2E1065", "#E879F9") {
            val facts = EvaMemory.getAllFacts(this)
            val txt = if (facts.isEmpty()) "Eva ne abhi koi personal memory save nahi ki hai." else facts.mapIndexed { i, f -> "${i + 1}. $f" }.joinToString("\n\n")
            val tv = TextView(this).apply { text = txt; textSize = 13f; setPadding(40, 30, 40, 30); setTextIsSelectable(true) }
            AlertDialog.Builder(this).setTitle("Eva Self-Learning Memory").setView(ScrollView(this).apply { addView(tv) })
                .setNeutralButton("Clear") { _, _ -> EvaMemory.clearAll(this); Toast.makeText(this, "Memory cleared", Toast.LENGTH_SHORT).show() }
                .setNegativeButton("Close", null).show()
        })
        panel.addView(makeActionBtn("ENABLE SCROLL ACCESSIBILITY", "#0D1B30", "#00E5FF") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        panel.addView(makeActionBtn("NOTIFICATION READER ACCESS", "#0D1B30", "#A855F7") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        panel.addView(makeActionBtn("SET EMERGENCY SOS NUMBER", "#2A1215", "#F97316") {
            val et = EditText(this).apply {
                hint = "Emergency Mobile Number"
                setText(prefs.getString("sos_number", "9340680264"))
            }
            AlertDialog.Builder(this).setTitle("Emergency SOS Number").setView(et)
                .setPositiveButton("Save") { _, _ ->
                    prefs.edit().putString("sos_number", et.text.toString().trim()).apply()
                    Toast.makeText(this, "SOS Number Saved!", Toast.LENGTH_SHORT).show()
                }.setNegativeButton("Cancel", null).show()
        })

        val apiCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14.dp(), 12.dp(), 14.dp(), 12.dp())
            background = pillBg("#0D1B30", "#334155", 12f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 10.dp()
            }
            setOnClickListener { showApiKeyDialog() }
        }
        apiCard.addView(TextView(this).apply {
            text = "API GATEWAY CONFIG"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        apiStatusTv = TextView(this).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 3.dp(), 0, 0)
        }
        apiCard.addView(apiStatusTv)
        panel.addView(apiCard)
        root.addView(panel)

        val protoPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12.dp(), 12.dp(), 12.dp(), 12.dp())
            background = pillBg("#091224", "#1E3A5F", 16f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 14.dp()
            }
        }
        protoPanel.addView(TextView(this).apply {
            text = "COMMAND PROTOCOLS"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(4.dp(), 0, 0, 10.dp())
        })

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(makeProtoTile("Flashlight\nControl", "Boliye: Torch jalao"))
        row1.addView(makeProtoTile("Camera &\nDirect Call", "Boliye: Camera kholo"))
        row1.addView(makeProtoTile("YouTube &\nGoogle", "Boliye: YouTube par..."))
        protoPanel.addView(row1)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 8.dp()
            }
        }
        row2.addView(makeProtoTile("Navigation\nMaps", "Boliye: ...ka rasta"))
        row2.addView(makeProtoTile("Chrono\nAlarm", "Boliye: Alarm lagao"))
        row2.addView(makeProtoTile("Audio\nMaster", "Boliye: Volume full"))
        protoPanel.addView(row2)
        root.addView(protoPanel)

        root.addView(TextView(this).apply {
            text = "Created by: Dipak  •  9340680264\nEmail: dipakkumargiri07@gmail.com"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 20.dp(), 0, 12.dp())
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
            setStroke((1.5f * d).toInt(), Color.parseColor(stroke))
            cornerRadius = radiusDp * d
        }
    }

    private fun makeActionBtn(label: String, fill: String, stroke: String, onClick: () -> Unit): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            text = label
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, (14 * d).toInt(), 0, (14 * d).toInt())
            background = pillBg(fill, stroke, 12f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (8 * d).toInt()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeProtoTile(title: String, hint: String): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            text = title
            textSize = 11f
            setTextColor(Color.parseColor("#E2E8F0"))
            gravity = Gravity.CENTER
            setPadding((6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt())
            background = pillBg("#0D1B30", "#1E3A5F", 10f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins((3 * d).toInt(), 0, (3 * d).toInt(), 0)
            }
            setOnClickListener { Toast.makeText(this@MainActivity, hint, Toast.LENGTH_SHORT).show() }
        }
    }

    private fun refreshStatus() {
        val ov = if (Settings.canDrawOverlays(this)) "ON" else "OFF"
        val mic = if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) "ON" else "OFF"
        val loc = if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) "ON" else "OFF"
        permStatusTv.text = "OVERLAY [$ov] • MIC [$mic] • LOC [$loc]"
        val hasKey = !getSharedPreferences(prefsName, Context.MODE_PRIVATE).getString(keyPref, "").isNullOrBlank()
        apiStatusTv.text = "Provider: Gemini 3.5 Flash  |  Status: ${if (hasKey) "Active" else "Key Missing"}"
    }

    private fun startEva() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.CAMERA,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.SEND_SMS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101)
            return
        }
        ContextCompat.startForegroundService(this, Intent(this, EvaFloatingService::class.java))
        Toast.makeText(this, "Eva Quantum Core Active Boss!", Toast.LENGTH_SHORT).show()
    }

    private fun showApiKeyDialog() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val et = EditText(this).apply {
            hint = "Paste Gemini API Key"
            setText(prefs.getString(keyPref, ""))
        }
        AlertDialog.Builder(this)
            .setTitle("Gemini API Key")
            .setView(et)
            .setPositiveButton("Save") { _, _ ->
                prefs.edit().putString(keyPref, et.text.toString().trim()).apply()
                refreshStatus()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
