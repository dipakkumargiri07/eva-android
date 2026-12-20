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
import android.media.AudioDeviceInfo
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
import kotlinx.coroutines.delay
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
                        handler.postDelayed({ startListening() }, if (isPaused) 850L else getSafeMicResumeDelayMs())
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
        } catch (_: Exception) { false }
    }

    private fun adjustVolume(mode: String) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        when (mode) {
            "max" -> am.setStreamVolume(AudioManager.STREAM_MUSIC, max, AudioManager.FLAG_SHOW_UI)
            "mute" -> am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
            "up" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            "down" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun getLiveLocationText(): String {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return "Boss, Location permission allow kar dijiye."
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
            try {
                val loc = lm.getLastKnownLocation(p)
                if (loc != null && (best == null || loc.accuracy < best.accuracy)) best = loc
            } catch (_: Exception) {}
        }
        val loc = best ?: return "GPS signal nahi mila Boss, Location ON karke try karein."
        return try {
            val addr = Geocoder(this, Locale.getDefault()).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()
            val area = listOfNotNull(addr?.subLocality, addr?.locality, addr?.adminArea).joinToString(", ")
            if (area.isNotBlank()) "Boss, aapki live location $area hai." else "Location %.4f, %.4f hai Boss.".format(loc.latitude, loc.longitude)
        } catch (_: Exception) { "Location %.4f, %.4f hai Boss.".format(loc.latitude, loc.longitude) }
    }

    private fun findContactPhone(nameQuery: String): Pair<String, String>? {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        val q = nameQuery.lowercase(Locale.getDefault()).trim()
        if (q.isEmpty()) return null
        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null
        ) ?: return null
        var partial: Pair<String, String>? = null
        cursor.use { c ->
            val ni = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val pi = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            if (ni >= 0 && pi >= 0) {
                while (c.moveToNext()) {
                    val n = c.getString(ni) ?: ""
                    val num = c.getString(pi) ?: ""
                    if (n.lowercase(Locale.getDefault()) == q) return n to num
                    if (partial == null && n.lowercase(Locale.getDefault()).contains(q)) partial = n to num
                }
            }
        }
        return partial
    }

    @Suppress("DEPRECATION")
    private fun sendSmsDirect(target: String, msg: String): String {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return "Boss, SMS permission allow kar dijiye."
        }
        val digits = target.replace(Regex("[^0-9+]"), "")
        val resolved = if (digits.length >= 10) target to digits else findContactPhone(target)
            ?: return "Contact '$target' nahi mila Boss."
        return try {
            SmsManager.getDefault().sendTextMessage(resolved.second, null, msg, null, null)
            "${resolved.first} ko SMS bhej diya Boss."
        } catch (_: Exception) { "SMS bhejne mein dikkat aayi Boss." }
    }

    private fun processCommand(userText: String) {
        val cmd = userText.lowercase(Locale.getDefault()).trim()
        if (cmd.contains("stop listening") || cmd == "stop" || cmd.contains("chup raho") || cmd.contains("so jao")) {
            isPaused = true; orbView.setState(SiriOrbView.State.IDLE); respond("Okay Boss, standby par hoon."); return
        }
        if (cmd.contains("home screen") || cmd.contains("home par jao") || cmd.contains("close app")) {
            goToHomeScreen(); respond("Home screen par aa gaye Boss."); return
        }
        if (cmd.contains("battery") || cmd.contains("charge")) {
            val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            respond("Battery abhi ${bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)} percent hai Boss."); return
        }
        if (cmd.contains("time kya") || cmd.contains("samay") || cmd.contains("aaj ki date")) {
            respond("Abhi ${SimpleDateFormat("hh:mm a, dd MMM yyyy", Locale.getDefault()).format(Date())} ho raha hai Boss."); return
        }
        if (cmd.contains("location") || cmd.contains("kahan hoon")) { respond(getLiveLocationText()); return }
        if (cmd.contains("camera kholo") || cmd == "open camera") {
            startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            respond("Camera khol diya Boss."); return
        }
        if (cmd.contains("torch jalao") || cmd.contains("flashlight on") || cmd.contains("torch on")) {
            setTorch(true); respond("Torch ON kar di Boss."); return
        }
        if (cmd.contains("flashlight band") || cmd.contains("torch band") || cmd.contains("torch off")) {
            setTorch(false); respond("Torch OFF kar di Boss."); return
        }
        if (cmd.contains("volume full")) { adjustVolume("max"); respond("Volume full kar diya Boss."); return }
        if (cmd.contains("volume mute")) { adjustVolume("mute"); respond("Volume mute kar diya Boss."); return }
        if (cmd.contains("volume kam") || cmd.contains("volume down")) { adjustVolume("down"); respond("Volume kam kar diya Boss."); return }
        if (cmd.contains("volume zyada") || cmd.contains("volume up")) { adjustVolume("up"); respond("Volume badha diya Boss."); return }
        if (cmd.contains("weather") || cmd.contains("mausam") || cmd.contains("temperature") || cmd.contains("thand") || cmd.contains("garmi") || cmd.contains("baarish") || cmd.contains("tapman")) {
            CoroutineScope(Dispatchers.IO).launch {
                val w = EvaHelpers.fetchWeatherSync(this@EvaFloatingService)
                withContext(Dispatchers.Main) { respond(w) }
            }; return
        }
        if (cmd.contains("good morning")) {
            CoroutineScope(Dispatchers.IO).launch {
                val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
                val bat = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                val time = SimpleDateFormat("hh:mm a, dd MMM", Locale.getDefault()).format(Date())
                val w = EvaHelpers.fetchWeatherSync(this@EvaFloatingService)
                withContext(Dispatchers.Main) { respond("Good morning Boss! Abhi $time hai, battery $bat percent hai. $w") }
            }; return
        }
        if (cmd.contains("note save karo") || cmd.startsWith("note ")) {
            val content = userText.replace(Regex("(?i)note save karo|ki|note"), "").trim()
            if (content.isNotEmpty()) { EvaHelpers.saveNote(this, content); respond("Note save kar liya Boss.") }
            else respond("Kya note save karna hai Boss?"); return
        }
        if (cmd.contains("mere notes padho") || cmd.contains("read notes")) {
            respond(EvaHelpers.readNotes(this)); return
        }
        if (cmd.contains("notes clear") || cmd.contains("note delete")) {
            EvaHelpers.clearNotes(this); respond("Saare notes clear kar diye Boss."); return
        }
        if (cmd.contains("message") && (cmd.contains("padho") || cmd.contains("read") || cmd.contains("batao")) || cmd.contains("notification padho")) {
            if (EvaNotificationListener.instance == null) {
                respond("Boss, pehle Eva app mein Notification Reader Access ON kar dijiye."); return
            }
            val msgs = EvaNotificationListener.getAllReadableMessages()
            if (msgs.isEmpty()) respond("Abhi koi naya WhatsApp ya SMS message nahi hai Boss.")
            else respond("Aapke messages hain: " + msgs.joinToString(". ")); return
        }
        if (cmd.contains("scroll down") || cmd.contains("niche scroll") || cmd.contains("neeche scroll") || cmd.contains("next video") || cmd.contains("next reel") || cmd.contains("agla video")) {
            if (EvaAccessibilityService.scrollDown()) respond("Niche scroll kar diya Boss.")
            else respond("Boss, pehle Eva app mein Scroll Accessibility ON kar dijiye."); return
        }
        if (cmd.contains("scroll up") || cmd.contains("upar scroll") || cmd.contains("previous video") || cmd.contains("pichla video")) {
            if (EvaAccessibilityService.scrollUp()) respond("Upar scroll kar diya Boss.")
            else respond("Boss, pehle Eva app mein Scroll Accessibility ON kar dijiye."); return
        }
        if (cmd == "back" || cmd.contains("back jao") || cmd.contains("peeche jao")) {
            if (EvaAccessibilityService.goBack()) respond("Back kar diya Boss.")
            else respond("Boss, pehle Scroll Accessibility ON kar dijiye."); return
        }
        if (cmd.contains("emergency help") || cmd.contains("sos")) {
            respond(EvaHelpers.sendEmergencySos(this)); return
        }
        if (cmd.contains("phone silent")) { respond(EvaHelpers.setRingerMode(this, "silent")); return }
        if (cmd.contains("phone vibrate")) { respond(EvaHelpers.setRingerMode(this, "vibrate")); return }
        if (cmd.contains("phone ring") || cmd.contains("phone normal")) { respond(EvaHelpers.setRingerMode(this, "normal")); return }
        if (cmd.contains("wifi") || cmd.contains("wi-fi")) {
            startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            respond("Wi-Fi settings khol di Boss."); return
        }
        if (cmd.contains("bluetooth")) {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            respond("Bluetooth settings khol di Boss."); return
        }
        if (cmd.contains("brightness")) {
            startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            respond("Display brightness settings khol di Boss."); return
        }
        if (cmd.contains("summarize") || cmd.contains("summary") || cmd.contains("messages ka summary")) {
            summarizeUnreadMessages(); return
        }
        askGemini(userText)
    }

    private fun launchAppDynamically(targetName: String): Boolean {
        val cleanTarget = targetName.lowercase(Locale.getDefault()).trim()
        val apps = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        for (info in apps) {
            val label = info.loadLabel(packageManager).toString().lowercase(Locale.getDefault())
            if (label == cleanTarget) {
                packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(it); return true
                }
            }
        }
        for (info in apps) {
            val label = info.loadLabel(packageManager).toString().lowercase(Locale.getDefault())
            val pkg = info.activityInfo.packageName.lowercase(Locale.getDefault())
            if (label.contains(cleanTarget) || pkg.contains(cleanTarget)) {
                packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(it); return true
                }
            }
        }
        return false
    }

    private fun getSafeMicResumeDelayMs(): Long {
        return try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val isBt = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            }
            if (isBt) 650L else 400L
        } catch (_: Exception) { 400L }
    }

    private fun summarizeUnreadMessages() {
        val digest = EvaNotificationListener.getUnreadDigest()
        if (digest.isBlank()) {
            respond("Boss, abhi koi naya message nahi hai.")
            return
        }
        askGemini("Summarize these unread notifications in 1 short Hinglish sentence for Boss:\n$digest")
    }

    private fun askGemini(prompt: String) {
        val apiKey = getSharedPreferences(prefsName, Context.MODE_PRIVATE).getString(keyPref, "") ?: ""
        if (apiKey.isEmpty()) { respond("Boss, pehle Gemini API Key save kar dijiye."); return }
        orbView.setState(SiriOrbView.State.THINKING)

        CoroutineScope(Dispatchers.IO).launch {
            val sysPrompt = """
                You are Eva, a fast Hinglish voice assistant for Boss.
                ALWAYS reply in natural Hinglish (Roman Hindi + English), NEVER pure English or Devanagari.
                Keep "reply" to 1 short sentence.
                Return 1 or multiple actions in the "actions" array in execution order.
                Supported actions: open_app, go_home, stop_listening, torch, volume, youtube, google, navigate, alarm, timer, camera, call, sms, whatsapp, reply_notification, summarize_messages, weather, chat.
            """.trimIndent()

            val schema = JSONObject("""
                {
                  "type": "OBJECT",
                  "properties": {
                    "reply": { "type": "STRING" },
                    "actions": {
                      "type": "ARRAY",
                      "items": {
                        "type": "OBJECT",
                        "properties": {
                          "action": { "type": "STRING" },
                          "app_name": { "type": "STRING" },
                          "state": { "type": "STRING" },
                          "mode": { "type": "STRING" },
                          "query": { "type": "STRING" },
                          "destination": { "type": "STRING" },
                          "target": { "type": "STRING" },
                          "message": { "type": "STRING" },
                          "hour": { "type": "INTEGER" },
                          "minute": { "type": "INTEGER" },
                          "minutes": { "type": "INTEGER" }
                        },
                        "required": ["action"]
                      }
                    }
                  },
                  "required": ["reply", "actions"]
                }
            """.trimIndent())

            conversationHistory.add(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt))))
            if (conversationHistory.size > 8) conversationHistory.removeAt(0)
            val contentsArr = JSONArray().apply { conversationHistory.forEach { put(it) } }
            val genCfg = JSONObject()
                .put("responseMimeType", "application/json")
                .put("responseSchema", schema)
                .put("temperature", 0.3)

            val body = JSONObject()
                .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sysPrompt))))
                .put("contents", contentsArr)
                .put("generationConfig", genCfg)
                .toString()

            var rawReply = ""
            for (model in listOf("gemini-3.5-flash-lite", "gemini-3.8-flash")) {
                try {
                    val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"; setRequestProperty("Content-Type", "application/json")
                        doOutput = true; connectTimeout = 6000; readTimeout = 8000
                    }
                    OutputStreamWriter(conn.outputStream).use { it.write(body) }
                    if (conn.responseCode in 200..299) {
                        val json = JSONObject(conn.inputStream.bufferedReader().readText())
                        rawReply = json.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
                            ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text", "")?.trim() ?: ""
                        if (rawReply.isNotEmpty()) break
                    }
                } catch (_: Exception) {}
            }
            withContext(Dispatchers.Main) { handleStructuredReply(rawReply) }
        }
    }

    private fun openWebUri(url: String) {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun handleStructuredReply(rawReply: String) {
        if (rawReply.isEmpty()) { respond("Sorry Boss, network mein dikkat hai."); return }
        val raw = rawReply.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val sIdx = raw.indexOf('{'); val eIdx = raw.lastIndexOf('}')
        val cleaned = if (sIdx != -1 && eIdx > sIdx) raw.substring(sIdx, eIdx + 1) else raw
        try {
            val obj = JSONObject(cleaned)
            val reply = obj.optString("reply", "Ho gaya Boss.")
            val actions = obj.optJSONArray("actions") ?: JSONArray()
            conversationHistory.add(JSONObject().put("role", "model").put("parts", JSONArray().put(JSONObject().put("text", reply))))

            var hasWeather = false
            for (i in 0 until actions.length()) {
                if (actions.optJSONObject(i)?.optString("action") == "weather") hasWeather = true
            }
            if (!hasWeather) respond(reply)

            CoroutineScope(Dispatchers.Main).launch {
                for (i in 0 until actions.length()) {
                    val item = actions.optJSONObject(i) ?: continue
                    executeSingleAction(item)
                    if (i < actions.length() - 1) delay(450L)
                }
            }
        } catch (_: Exception) {
            if (cleaned.contains("action", true) || cleaned.contains("query", true)) {
                respond("Sorry Boss, ek baar phir boliye.")
            } else {
                respond(cleaned.replace(Regex("[*_#`~{}]"), ""))
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun executeSingleAction(obj: JSONObject) {
        when (obj.optString("action", "chat")) {
            "open_app" -> {
                val appName = obj.optString("app_name", "")
                if (appName.isNotEmpty() && !launchAppDynamically(appName)) respond("Sorry Boss, $appName nahi mila.")
            }
            "go_home" -> goToHomeScreen()
            "stop_listening" -> { isPaused = true; orbView.setState(SiriOrbView.State.IDLE) }
            "torch" -> setTorch(obj.optString("state", "on").equals("on", true))
            "volume" -> adjustVolume(obj.optString("mode", "up"))
            "youtube" -> {
                val q = URLEncoder.encode(obj.optString("query", ""), "UTF-8")
                openWebUri("[https://www.youtube.com/results?search_query=$q](https://www.youtube.com/results?search_query=$q)")
            }
            "google" -> {
                val q = URLEncoder.encode(obj.optString("query", ""), "UTF-8")
                openWebUri("[https://www.google.com/search?q=$q](https://www.google.com/search?q=$q)")
            }
            "navigate" -> {
                val dest = URLEncoder.encode(obj.optString("destination", ""), "UTF-8")
                openWebUri("google.navigation:q=$dest")
            }
            "alarm" -> {
                val intent = Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, obj.optInt("hour", 7).coerceIn(0, 23))
                    .putExtra(AlarmClock.EXTRA_MINUTES, obj.optInt("minute", 0).coerceIn(0, 59))
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { startActivity(intent) } catch (_: Exception) { respond("Alarm set nahi ho paya Boss.") }
            }
            "timer" -> {
                val intent = Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, obj.optInt("minutes", 5).coerceAtLeast(1) * 60)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { startActivity(intent) } catch (_: Exception) { respond("Timer set nahi ho paya Boss.") }
            }
            "camera" -> startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "call" -> {
                val target = obj.optString("target", "")
                val digits = target.replace(Regex("[^0-9+]"), "")
                val num = if (digits.length >= 10) digits else findContactPhone(target)?.second
                if (!num.isNullOrBlank()) {
                    val act = if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) Intent.ACTION_CALL else Intent.ACTION_DIAL
                    startActivity(Intent(act, Uri.parse("tel:$num")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else respond("Contact '$target' nahi mila Boss.")
            }
            "sms" -> respond(sendSmsDirect(obj.optString("target", ""), obj.optString("message", "")))
            "whatsapp" -> {
                val target = obj.optString("target", "")
                val msg = obj.optString("message", "")
                val digits = target.replace(Regex("[^0-9+]"), "")
                val num = if (digits.length >= 10) digits else findContactPhone(target)?.second
                if (!num.isNullOrBlank()) EvaHelpers.openWhatsApp(this, num, msg)
                else respond("Contact '$target' nahi mila Boss.")
            }
            "reply_notification" -> {
                val ok = EvaNotificationListener.replyToSender(obj.optString("target", ""), obj.optString("message", ""))
                if (!ok) respond("Unka recent notification nahi mila Boss.")
            }
            "summarize_messages" -> summarizeUnreadMessages()
            "weather" -> {
                CoroutineScope(Dispatchers.IO).launch {
                    val w = EvaHelpers.fetchWeatherSync(this@EvaFloatingService)
                    withContext(Dispatchers.Main) { respond(w) }
                }
            }
            else -> {}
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
