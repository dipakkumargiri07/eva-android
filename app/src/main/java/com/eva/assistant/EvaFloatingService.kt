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
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.telephony.SmsManager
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
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class EvaFloatingService : Service(), TextToSpeech.OnInitListener {

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: View
    private lateinit var orbView: SiriOrbView

    private var transcriptCard: LinearLayout? = null
    private var transcriptTv: TextView? = null
    private var transcriptParams: WindowManager.LayoutParams? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private val handler = Handler(Looper.getMainLooper())

    private var isListening = false
    private var isSpeaking = false
    private var isPaused = false
    private var handledCurrentUtterance = false

    private val prefsName = "EvaPrefs"
    private val keyPref = "gemini_api_key"
    private val showTranscriptPref = "show_transcript"
    private val conversationHistory = mutableListOf<JSONObject>()

    private lateinit var params: WindowManager.LayoutParams

    override fun onCreate() {
        super.onCreate()
        startForegroundService()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        setupOverlayView()
        setupTranscriptView()
        tts = TextToSpeech(this, this)
        setupSpeechRecognizer()
        handler.postDelayed({ startListening() }, 400)
    }

    private fun startForegroundService() {
        val channelId = "eva_floating_service"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Eva Floating Assistant", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Eva Floating Assistant Active")
            .setContentText("Hey Eva bolkar wake up karein Boss")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
        startForeground(1001, notification)
    }

    private fun isTranscriptEnabled(): Boolean =
        getSharedPreferences(prefsName, Context.MODE_PRIVATE).getBoolean(showTranscriptPref, true)

    private fun setupTranscriptView() {
        val d = resources.displayMetrics.density
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#D9071022"))
                setStroke((1.5f * d).toInt(), Color.parseColor("#00E5FF"))
                cornerRadius = 12f * d
            }
        }
        val tv = TextView(this).apply {
            text = "Eva ready hai Boss — boliye"
            textSize = 12f
            setTextColor(Color.parseColor("#E2E8F0"))
            maxLines = 3
        }
        card.addView(tv)
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val tp = WindowManager.LayoutParams(
            (255 * d).toInt(), WindowManager.LayoutParams.WRAP_CONTENT, layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * d).toInt()
            y = (110 * d).toInt()
        }
        transcriptCard = card; transcriptTv = tv; transcriptParams = tp
        if (isTranscriptEnabled()) {
            try { windowManager.addView(card, tp) } catch (_: Exception) {}
        }
    }

    private fun updateTranscript(text: String) {
        if (!isTranscriptEnabled()) return
        handler.post {
            val card = transcriptCard ?: return@post
            val tv = transcriptTv ?: return@post
            val tp = transcriptParams ?: return@post
            tv.text = text
            if (card.windowToken == null) {
                try { windowManager.addView(card, tp) } catch (_: Exception) {}
            }
        }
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
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 16; y = 500 }
        windowManager.addView(overlayView, params)

        var initialX = 0; var initialY = 0; var initialTouchX = 0f; var initialTouchY = 0f; var isMoving = false
        orbView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x; initialY = params.y
                    initialTouchX = event.rawX; initialTouchY = event.rawY
                    isMoving = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) isMoving = true
                    params.x = initialX - dx; params.y = initialY + dy
                    windowManager.updateViewLayout(overlayView, params); true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isMoving) {
                        if (isSpeaking) { tts?.stop(); isSpeaking = false }
                        isPaused = false; startListening()
                    }
                    true
                }
                else -> false
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            EvaHelpers.applyBestNeuralVoice(tts)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    isSpeaking = true
                    handler.post { orbView.setState(SiriOrbView.State.SPEAKING) }
                }
                override fun onDone(utteranceId: String?) {
                    isSpeaking = false
                    handler.post {
                        orbView.setState(SiriOrbView.State.IDLE)
                        handler.postDelayed({ startListening() }, if (isPaused) 850L else 200L)
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    isSpeaking = false
                    handler.postDelayed({ startListening() }, 450L)
                }
            })
        }
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true; handledCurrentUtterance = false
                orbView.setState(if (!isPaused) SiriOrbView.State.LISTENING else SiriOrbView.State.IDLE)
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { if (!isPaused) orbView.setRms(rmsdB) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListening = false
                if (!isPaused) orbView.setState(SiriOrbView.State.THINKING)
            }
            override fun onError(error: Int) {
                isListening = false
                if (!isSpeaking) {
                    orbView.setState(SiriOrbView.State.IDLE)
                    handler.postDelayed({ startListening() }, if (isPaused) 1000L else 400L)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim() ?: return
                if (p.isEmpty() || isPaused) return
                updateTranscript("Sun rahi hoon: $p")
                val lower = p.lowercase(Locale.getDefault())
                val isFastCmd = lower.contains("torch") || lower.contains("flashlight") ||
                    lower.contains("camera kholo") || lower.contains("volume full") ||
                    lower.contains("volume mute") || lower.contains("battery") || lower.contains("time kya")
                if (!handledCurrentUtterance && isFastCmd) {
                    handledCurrentUtterance = true
                    try { speechRecognizer?.stopListening() } catch (_: Exception) {}
                    processCommand(p)
                }
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val userText = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim() ?: ""
                if (userText.isEmpty() || handledCurrentUtterance) {
                    handler.postDelayed({ startListening() }, 300L); return
                }
                if (isPaused) {
                    val lower = userText.lowercase(Locale.getDefault())
                    if (lower.contains("hey eva") || lower.contains("hello eva") || lower.contains("eva")) {
                        isPaused = false
                        val rem = lower.replace("hey eva", "").replace("hello eva", "").replace("eva", "").trim()
                        if (rem.isEmpty()) respond("Haan Boss, boliye.") else processCommand(rem)
                    } else {
                        handler.postDelayed({ startListening() }, 850L)
                    }
                } else {
                    updateTranscript("Aapne bola: $userText")
                    processCommand(userText)
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startListening() {
        if (isSpeaking || isListening) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 550L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 450L)
            }
        }
        try { speechRecognizer?.startListening(intent) } catch (_: Exception) {}
    }

    private fun goToHomeScreen() {
        startActivity(Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME); flags = Intent.FLAG_ACTIVITY_NEW_TASK
        })
    }

    private fun setTorch(on: Boolean): Boolean {
        return try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull() ?: return false
            cm.setTorchMode(id, on); true
        } catch (_: Exception) {
            val m = Regex("\"reply\"\\s*:\\s*\"([^\"]+)\"").find(cleaned)?.groupValues?.getOrNull(1)
            if (!m.isNullOrBlank()) respond(m)
            else if (cleaned.contains("action", true) || cleaned.contains("query", true)) respond("Sorry Boss, ek baar phir boliye.")
            else respond(cleaned.replace(Regex("[*_#`~{}\\[\\]\"]"), ""))
        }
    }

    private fun respond(text: String) {
        updateTranscript("Eva: $text")
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "eva_reply")
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        try { windowManager.removeView(overlayView) } catch (_: Exception) {}
        transcriptCard?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        speechRecognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
