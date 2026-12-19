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
import kotlin.math.abs

class EvaFloatingService : Service(), TextToSpeech.OnInitListener {

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: View
    private lateinit var orbView: SiriOrbView

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private val handler = Handler(Looper.getMainLooper())

    private var isListening = false
    private var isSpeaking = false
    private var isPaused = false // true = Standby mode (only listens for "Hey Eva" / "Hello Eva" / "Eva")

    private val prefsName = "EvaPrefs"
    private val keyPref = "gemini_api_key"
    private val conversationHistory = mutableListOf<JSONObject>()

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
            .setContentText("Say 'Hey Eva' anytime to wake up")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()

        startForeground(1001, notification)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupOverlayView() {
        overlayView = LayoutInflater.from(this).inflate(R.layout.floating_eva_overlay, null)
        orbView = overlayView.findViewById(R.id.floatingOrb)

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
            x = 16
            y = 500
        }

        windowManager.addView(overlayView, params)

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
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        isMoving = true
                    }
                    params.x = initialX - dx
                    params.y = initialY + dy
                    windowManager.updateViewLayout(overlayView, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isMoving) {
                        if (isSpeaking) {
                            tts?.stop()
                            isSpeaking = false
                            isPaused = false
                            startListening()
                        } else {
                            isPaused = false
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
                    handler.post { orbView.setState(SiriOrbView.State.SPEAKING) }
                }

                override fun onDone(utteranceId: String?) {
                    isSpeaking = false
                    handler.post {
                        orbView.setState(SiriOrbView.State.IDLE)
                        val delay = if (isPaused) 1200L else 450L
                        handler.postDelayed({ startListening() }, delay)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    isSpeaking = false
                    handler.post {
                        handler.postDelayed({ startListening() }, 800)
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
                if (!isPaused) {
                    orbView.setState(SiriOrbView.State.LISTENING)
                } else {
                    orbView.setState(SiriOrbView.State.IDLE)
                }
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                if (!isPaused) {
                    orbView.setRms(rmsdB)
                }
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListening = false
                if (!isPaused) {
                    orbView.setState(SiriOrbView.State.THINKING)
                }
            }
            override fun onError(error: Int) {
                isListening = false
                if (!isSpeaking) {
                    orbView.setState(SiriOrbView.State.IDLE)
                    val retryDelay = if (isPaused) 1500L else 900L
                    handler.postDelayed({ startListening() }, retryDelay)
                }
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val userText = matches?.firstOrNull()?.trim() ?: ""

                if (userText.isEmpty()) {
                    val delay = if (isPaused) 1200L else 600L
                    handler.postDelayed({ startListening() }, delay)
                    return
                }

                if (isPaused) {
                    val lower = userText.lowercase(Locale.getDefault())
                    if (lower.contains("hey eva") || lower.contains("hello eva") || lower.contains("eva")) {
                        isPaused = false
                        orbView.setState(SiriOrbView.State.LISTENING)
                        val remaining = lower
                            .replace("hey eva", "")
                            .replace("hello eva", "")
                            .replace("eva", "")
                            .trim()
                        if (remaining.isEmpty()) {
                            respond("Haan Boss, boliye.")
                        } else {
                            processCommand(remaining)
                        }
                    } else {
                        // Stay in standby silently
                        handler.postDelayed({ startListening() }, 1200)
                    }
                } else {
                    processCommand(userText)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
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

    private fun goToHomeScreen() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
    }

    private fun processCommand(userText: String) {
        val cmd = userText.lowercase(Locale.getDefault())

        // 1. Pause / Standby Mode
        if (cmd.contains("stop listening") || cmd == "stop" || cmd.contains("chup raho") || cmd.contains("so jao")) {
            isPaused = true
            orbView.setState(SiriOrbView.State.IDLE)
            respond("Okay Boss, main standby par hoon. Jab zaroorat ho Hey Eva bol dijiyega.")
            return
        }

        // 2. Go Home / Close App fallback
        if (cmd.contains("home screen") || cmd.contains("home par jao") || cmd.contains("band karo") || cmd.contains("close app")) {
            goToHomeScreen()
            respond("Boss, home screen par aa gaye hain.")
            return
        }

        // 3. Battery Check
        if (cmd.contains("battery") || cmd.contains("charge")) {
            val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            respond("Boss, aapke phone ki battery abhi $pct percent hai.")
            return
        }

        // 4. Time & Date
        if (cmd.contains("time") || cmd.contains("samay") || cmd.contains("date")) {
            val timeStr = SimpleDateFormat("hh:mm a, dd MMM yyyy", Locale.getDefault()).format(Date())
            respond("Boss, abhi $timeStr ho raha hai.")
            return
        }

        // 5. Intelligent Gemini Brain
        askGemini(userText)
    }

    private fun launchAppDynamically(targetName: String): Boolean {
        val cleanTarget = targetName.lowercase(Locale.getDefault()).trim()
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = packageManager.queryIntentActivities(mainIntent, 0)

        for (info in apps) {
            val label = info.loadLabel(packageManager).toString().lowercase(Locale.getDefault())
            if (label == cleanTarget) {
                val intent = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(intent)
                    return true
                }
            }
        }

        for (info in apps) {
            val label = info.loadLabel(packageManager).toString().lowercase(Locale.getDefault())
            val pkg = info.activityInfo.packageName.lowercase(Locale.getDefault())
            if (label.contains(cleanTarget) || pkg.contains(cleanTarget)) {
                val intent = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(intent)
                    return true
                }
            }
        }
        return false
    }

    private fun askGemini(prompt: String) {
        val apiKey = getSharedPreferences(prefsName, Context.MODE_PRIVATE).getString(keyPref, "") ?: ""
        if (apiKey.isEmpty()) {
            respond("Boss, pehle Eva app mein apni Gemini API Key save kijiye.")
            return
        }

        orbView.setState(SiriOrbView.State.THINKING)

        CoroutineScope(Dispatchers.IO).launch {
            val rawReply = try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                    connectTimeout = 12000
                    readTimeout = 12000
                }

                val sysPrompt = """
                    You are Eva, a smart, futuristic personal AI assistant on an Android phone. Always address the user as "Boss".
                    Understand Hindi, English, and Hinglish naturally.
                    Respond ONLY with a valid JSON object (no markdown, no extra text):
                    - If Boss wants to open an app: {"action":"open_app","app_name":"exact app name like WhatsApp, Instagram, YouTube, Settings, Gmail, Chrome, Exness, MetaTrader 5","reply":"short confirmation in Boss's language"}
                    - If Boss wants to close an app or go to home screen: {"action":"go_home","reply":"short confirmation that we are back on home screen"}
                    - If Boss wants you to pause/stop listening: {"action":"stop_listening","reply":"short standby confirmation"}
                    - For normal chat/questions: {"action":"chat","reply":"short natural 1-2 sentence reply in Boss's language"}
                """.trimIndent()

                conversationHistory.add(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    }
                )
                if (conversationHistory.size > 10) {
                    conversationHistory.removeAt(0)
                }

                val contentsArr = JSONArray()
                conversationHistory.forEach { contentsArr.put(it) }

                val body = JSONObject().apply {
                    put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sysPrompt))))
                    put("contents", contentsArr)
                }

                OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }

                val responseText = if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader().readText()
                } else {
                    conn.errorStream?.bufferedReader()?.readText() ?: ""
                }

                val json = JSONObject(responseText)
                if (json.has("candidates")) {
                    json.getJSONArray("candidates")
                        .getJSONObject(0)
                        .getJSONObject("content")
                        .getJSONArray("parts")
                        .getJSONObject(0)
                        .getString("text")
                        .trim()
                } else ""
            } catch (e: Exception) {
                ""
            }

            withContext(Dispatchers.Main) {
                handleStructuredReply(rawReply)
            }
        }
    }

    private fun handleStructuredReply(rawReply: String) {
        if (rawReply.isEmpty()) {
            respond("Sorry Boss, internet ya API connection mein dikkat hai.")
            return
        }

        val cleaned = rawReply
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        try {
            val obj = JSONObject(cleaned)
            val action = obj.optString("action", "chat")
            val reply = obj.optString("reply", "Haan Boss.")

            conversationHistory.add(
                JSONObject().apply {
                    put("role", "model")
                    put("parts", JSONArray().put(JSONObject().put("text", reply)))
                }
            )

            when (action) {
                "open_app" -> {
                    val appName = obj.optString("app_name", "")
                    if (appName.isNotEmpty() && launchAppDynamically(appName)) {
                        respond(reply)
                    } else {
                        respond("Sorry Boss, $appName aapke phone mein nahi mila.")
                    }
                }
                "go_home" -> {
                    goToHomeScreen()
                    respond(reply)
                }
                "stop_listening" -> {
                    isPaused = true
                    orbView.setState(SiriOrbView.State.IDLE)
                    respond(reply)
                }
                else -> respond(reply)
            }
        } catch (e: Exception) {
            respond(cleaned.replace(Regex("[*_#`~{}]"), ""))
        }
    }

    private fun respond(text: String) {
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
