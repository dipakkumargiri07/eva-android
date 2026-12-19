package com.eva.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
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
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tvChat: TextView
    private lateinit var tvStatus: TextView
    private lateinit var scrollView: ScrollView
    private lateinit var btnMic: Button
    private lateinit var btnApiKey: Button

    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private val prefsName = "EvaPrefs"
    private val keyPref = "gemini_api_key"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvChat = findViewById(R.id.tvChat)
        tvStatus = findViewById(R.id.tvStatus)
        scrollView = findViewById(R.id.scrollView)
        btnMic = findViewById(R.id.btnMic)
        btnApiKey = findViewById(R.id.btnApiKey)

        tts = TextToSpeech(this, this)
        setupSpeechRecognizer()

        btnMic.setOnClickListener { checkMicAndListen() }
        btnApiKey.setOnClickListener { showApiKeyDialog() }

        if (getApiKey().isEmpty()) {
            showApiKeyDialog()
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("en", "IN")
        }
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                tvStatus.text = "Listening, Boss..."
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                tvStatus.text = "Thinking..."
            }
            override fun onError(error: Int) {
                tvStatus.text = "Ready (Tap to try again)"
            }
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val userText = matches?.firstOrNull()?.trim() ?: ""
                if (userText.isNotEmpty()) {
                    appendChat("Boss: $userText")
                    processCommand(userText)
                } else {
                    tvStatus.text = "Ready"
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun checkMicAndListen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            return
        }
        tts?.stop()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        }
        speechRecognizer?.startListening(intent)
    }

    private fun processCommand(userText: String) {
        val cmd = userText.lowercase(Locale.getDefault())

        // 1. Local Battery Check
        if (cmd.contains("battery") || cmd.contains("charge")) {
            val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            respond("Boss, aapke phone ki battery abhi $pct percent hai.")
            return
        }

        // 2. Local Time & Date
        if (cmd.contains("time") || cmd.contains("samay") || cmd.contains("date")) {
            val timeStr = SimpleDateFormat("hh:mm a, dd MMM yyyy", Locale.getDefault()).format(Date())
            respond("Boss, abhi $timeStr ho raha hai.")
            return
        }

        // 3. Open Apps
        if (cmd.contains("open ") || cmd.contains("kholo")) {
            val apps = mapOf(
                "youtube" to "com.google.android.youtube",
                "whatsapp" to "com.whatsapp",
                "chrome" to "com.android.chrome"
            )
            for ((name, pkg) in apps) {
                if (cmd.contains(name)) {
                    val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
                    if (launchIntent != null) {
                        startActivity(launchIntent)
                        respond("Boss, $name open kar diya hai.")
                    } else {
                        respond("Sorry Boss, $name aapke phone mein nahi mila.")
                    }
                    return
                }
            }
        }

        // 4. Ask Gemini AI
        askGemini(userText)
    }

    private fun askGemini(prompt: String) {
        val apiKey = getApiKey()
        if (apiKey.isEmpty()) {
            respond("Boss, pehle upar API Key button par tap karke apni Gemini API key save kijiye.")
            return
        }

        tvStatus.text = "Eva is thinking..."
        CoroutineScope(Dispatchers.IO).launch {
            val reply = try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                    connectTimeout = 15000
                    readTimeout = 15000
                }

                val sysPrompt = "You are Eva, a smart, polite, futuristic personal AI assistant on a Samsung phone. Always call the user Boss. Understand Hindi, English, and Hinglish. Keep replies short (1-3 sentences) for voice output. No markdown symbols."
                val body = JSONObject().apply {
                    put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sysPrompt))))
                    put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
                }

                OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }

                val responseText = if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader().readText()
                } else {
                    conn.errorStream?.bufferedReader()?.readText() ?: "HTTP Error ${conn.responseCode}"
                }

                val json = JSONObject(responseText)
                if (json.has("candidates")) {
                    json.getJSONArray("candidates")
                        .getJSONObject(0)
                        .getJSONObject("content")
                        .getJSONArray("parts")
                        .getJSONObject(0)
                        .getString("text")
                        .replace(Regex("[*_#`~]"), "")
                        .trim()
                } else {
                    "Sorry Boss, AI response mein error aaya."
                }
            } catch (e: Exception) {
                "Sorry Boss, internet ya API connection mein dikkat hai."
            }

            withContext(Dispatchers.Main) {
                respond(reply)
            }
        }
    }

    private fun respond(text: String) {
        appendChat("Eva: $text")
        tvStatus.text = "Ready"
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "eva_reply")
    }

    private fun appendChat(line: String) {
        tvChat.append("\n$line\n")
        scrollView.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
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
                tvStatus.text = "API Key Saved!"
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroy() {
        tts?.shutdown()
        speechRecognizer?.destroy()
        super.onDestroy()
    }
}
