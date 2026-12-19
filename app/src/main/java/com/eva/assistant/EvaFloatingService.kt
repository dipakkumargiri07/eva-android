package com.eva.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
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

class EvaFloatingService : Service(), TextToSpeech.OnInitListener {

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: View
    private lateinit var orbView: SiriOrbView
    private lateinit var bubbleLayout: LinearLayout
    private lateinit var tvStatus: TextView
    private lateinit var tvSubtitle: TextView
    private lateinit var dotIndicator: View

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private val handler = Handler(Looper.getMainLooper())

    private var isListening = false
    private var isSpeaking = false
    private val prefsName = "EvaPrefs"
    private val keyPref = "gemini_api_key"

    private lateinit var params: WindowManager.LayoutParams

    override fun onCreate() {
        super.onCreate()
        startForegroundService()

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        setupOverlayView()

        tts = TextToSpeech(this, this)
        setupSpeechRecognizer()

        handler.postDelayed({ startListening() }, 1000)
    }

    private fun startForegroundService() {
        val channelId = "eva_floating_service"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId, "Eva Floating Assistant",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Eva Floating Assistant Active")
            .setContentText("Eva is listening hands-free in background")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()

        startForeground(1001, notification)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupOverlayView() {
        overlayView = LayoutInflater.from(this).inflate(R.layout.floating_eva_overlay, null)
        orbView = overlayView.findViewById(R.id.floatingOrb)
        bubbleLayout = overlayView.findViewById(R.id.bubbleLayout)
        tvStatus = overlayView.findViewById(R.id.tvStatus)
        tvSubtitle = overlayView.findViewById(R.id.tvSubtitle)
        dotIndicator = overlayView.findViewById(R.id.dotIndicator)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 20
            y = 500
        }

        windowManager.addView(overlayView, params)

        // Dragging & Tapping logic
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isMoving = false

        orbView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isMoving = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                        isMoving = true
                    }
                    params.x = initialX - dx
                    params.y = initialY + dy
                    windowManager.updateViewLayout(overlayView, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isMoving) {
                        // Tapped: Toggle manual listen / stop speaking
                        if (isSpeaking) {
                            tts?.stop()
                            isSpeaking = false
                            startListening()
                        } else {
                            startListening()
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("en", "IN")
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    isSpeaking = true
                    handler.post {
                        orbView.setState(SiriOrbView.State.SPEAKING)
                        tvStatus.text = "EVA • SPEAKING"
                        dotIndicator.setBackgroundResource(R.drawable.circle_dot_cyan)
                        bubbleLayout.visibility = View.VISIBLE
                    }
                }

                override fun onDone(utteranceId: String?) {
                    isSpeaking = false
                    handler.post {
                        orbView.setState(SiriOrbView.State.IDLE)
                        handler.postDelayed({ bubbleLayout.visibility = View.GONE }, 3000)
                        handler.postDelayed({ startListening() }, 500)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    isSpeaking = false
                    handler.post {
                        handler.postDelayed({ startListening() }, 500)
                    }
                }
            })
        }
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                orbView.setState(SiriOrbView.State.LISTENING)
                tvStatus.text = "EVA • LISTENING"
                bubbleLayout.visibility = View.VISIBLE
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                orbView.setRms(rmsdB)
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListening = false
                orbView.setState(SiriOrbView.State.THINKING)
                tvStatus.text = "EVA • THINKING"
            }
            override fun onError(error: Int) {
                isListening = false
                if (!isSpeaking) {
                    orbView.setState(SiriOrbView.State.IDLE)
                    handler.postDelayed({ startListening() }, 800)
                }
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val userText = matches?.firstOrNull()?.trim() ?: ""
                if (userText.isNotEmpty()) {
                    tvSubtitle.text = userText
                    processCommand(userText)
                } else {
                    handler.postDelayed({ startListening() }, 600)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrEmpty()) {
                    tvSubtitle.text = partial
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startListening() {
        if (isSpeaking || isListening) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        try {
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {}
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
                        startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        respond("Boss, $name open kar diya hai.")
                    } else {
                        respond("Sorry Boss, $name nahi mila.")
                    }
                    return
                }
            }
        }

        // 4. Ask Gemini AI
        askGemini(userText)
    }

    private fun askGemini(prompt: String) {
        val apiKey = getSharedPreferences(prefsName, Context.MODE_PRIVATE).getString(keyPref, "") ?: ""
        if (apiKey.isEmpty()) {
            respond("Boss, pehle API Key save kijiye.")
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            val reply = try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                    connectTimeout = 12000
                    readTimeout = 12000
                }

                val sysPrompt = "You are Eva, a smart, polite, futuristic personal AI assistant on a Samsung phone. Always call the user Boss. Understand Hindi, English, and Hinglish. Keep replies short (1-2 sentences) for smooth voice output. No markdown symbols."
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
                    "Sorry Boss, AI error aaya."
                }
            } catch (e: Exception) {
                "Sorry Boss, internet issue hai."
            }

            withContext(Dispatchers.Main) {
                respond(reply)
            }
        }
    }

    private fun respond(text: String) {
        tvSubtitle.text = text
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "eva_reply")
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        try {
            windowManager.removeView(overlayView)
        } catch (_: Exception) {}
        speechRecognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
