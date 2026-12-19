package com.eva.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var btnToggleOverlay: Button
    private lateinit var btnApiKey: Button
    private lateinit var tvStatus: TextView

    private val prefsName = "EvaPrefs"
    private val keyPref = "gemini_api_key"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        btnToggleOverlay = findViewById(R.id.btnMic)
        btnApiKey = findViewById(R.id.btnApiKey)
        tvStatus = findViewById(R.id.tvStatus)

        btnToggleOverlay.text = "START FLOATING ASSISTANT"
        tvStatus.text = "Status: Idle (Tap to activate)"

        btnToggleOverlay.setOnClickListener {
            checkPermissionsAndToggleService()
        }

        btnApiKey.setOnClickListener { showApiKeyDialog() }

        if (getApiKey().isEmpty()) {
            showApiKeyDialog()
        }
    }

    private fun checkPermissionsAndToggleService() {
        // 1. Audio Recording Permission
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            return
        }

        // 2. Notification Permission (Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 102)
                return
            }
        }

        // 3. Draw Over Other Apps Permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Please enable 'Appear on top' permission for Eva", Toast.LENGTH_LONG).show()
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivityForResult(intent, 201)
            return
        }

        // 4. Start Floating Assistant Service
        val serviceIntent = Intent(this, EvaFloatingService::class.java)
        startService(serviceIntent)
        tvStatus.text = "Eva Floating Assistant: ACTIVE"
        btnToggleOverlay.text = "FLOATING MODE ACTIVE"
        Toast.makeText(this, "Eva Floating Assistant started!", Toast.LENGTH_SHORT).show()
        finish() // Return to Home Screen
    }

    private fun getApiKey(): String {
        return getSharedPreferences(prefsName, Context.MODE_PRIVATE).getString(keyPref, "") ?: ""
    }

    private fun showApiKeyDialog() {
        val input = EditText(this).apply {
            hint = "Paste Gemini API Key here"
            setText(getApiKey())
        }
        AlertDialog.Builder(this)
            .setTitle("Gemini API Key")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                    .edit()
                    .putString(keyPref, input.text.toString().trim())
                    .apply()
                Toast.makeText(this, "API Key Saved!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
