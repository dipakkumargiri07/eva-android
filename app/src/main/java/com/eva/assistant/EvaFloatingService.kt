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
import android.graphics.Bitmap
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.util.Calendar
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
    private var isMeetingRecording = false
    private var isTranslatorMode = false
    private var batteryMonitor: EvaBatteryMonitor? = null
    private val locCheckRunnable = object : Runnable {
        override fun run() {
            EvaSmartTools.checkLocationReminders(this@EvaFloatingService)?.let { respond(it) }
            handler.postDelayed(this, 60_000L)
        }
    }
    private var meetingAudioErrCount = 0
    private var meetingAudioPath = ""
    private val meetingLines = mutableListOf<String>()

    private val prefsName = "EvaPrefs"
    private val keyPref = "gemini_api_key"
    private val showTranscriptPref = "show_transcript"
    private val conversationHistory = mutableListOf<JSONObject>()

    private lateinit var params: WindowManager.LayoutParams

    override fun onCreate() {
        super.onCreate()
        startForegroundService()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        EvaSpeechBridge.onSpeak = { msg -> handler.post { respond(msg) } }
        batteryMonitor = EvaBatteryMonitor { msg -> handler.post { respond(msg) } }.also { it.register(this) }
        handler.postDelayed(locCheckRunnable, 30_000L)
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
                if (isMeetingRecording) {
                    if (error == SpeechRecognizer.ERROR_AUDIO) { meetingAudioErrCount++; if (meetingAudioErrCount >= 2) EvaMeetingNotes.stopAudio() }
                    handler.postDelayed({ startListening() }, 350L); return
                }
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

        val smartReply = EvaSmartRouter.handleCommand(this@EvaFloatingService, userText)
        if (smartReply != null) {
            respond(smartReply)
            return
        }
                if (userText.isEmpty() || handledCurrentUtterance) {
                    handler.postDelayed({ startListening() }, 300L); return
                }
                if (isTranslatorMode) {
                    val low = userText.lowercase(Locale.getDefault())
                    if (low.contains("translate mode off") || low.contains("translate band") || low.contains("translator band")) {
                        isTranslatorMode = false
                        respond("Live translator mode band kar diya hai Boss.")
                    } else {
                        translateLiveWithGemini(userText)
                    }
                    return
                }
                if (isMeetingRecording) {
                    val low = userText.lowercase(Locale.getDefault())
                    if (low.contains("recording band") || low.contains("recording stop") || low.contains("stop recording") || low.contains("meeting band")) {
                        stopMeetingRecording()
                    } else {
                        val ts = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                        meetingLines.add("[$ts] $userText")
                        updateTranscript("REC ● $userText")
                        handler.postDelayed({ startListening() }, 250L)
                    }
                    return
                }
                if (isPaused) {
                    val lower = userText.lowercase(Locale.getDefault())
                    if (lower.contains("hey eva") || lower.contains("hello eva") || lower.contains("eva")) {
                        isPaused = false
                        val rem = lower.replace("hey eva", "").replace("hello eva", "").replace("eva", "").trim()
                        if (rem.isEmpty()) respond(getTimeGreeting()) else processCommand(rem)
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
        val lowCmd = userText.lowercase(java.util.Locale.US)
        val isDetailReq = EvaMarketNewsHelper.lastItems.isNotEmpty() && (
            lowCmd.contains("detail") || lowCmd.contains("explain") ||
            lowCmd.contains("impact") || lowCmd.contains("aur batao") ||
            lowCmd.contains("pehli") || lowCmd.contains("dusri") ||
            lowCmd.contains("tisri") || lowCmd.contains("number ")
        )
        if (isDetailReq) {
            val item = EvaMarketNewsHelper.findItemForDetail(userText)
            if (item != null) {
                respond("Ek second Boss, detail nikal rahi hoon.")
                askGemini(
                    "Is news/event ko 3-4 simple Hinglish lines mein explain karo. " +
                    "Agar yeh ForexFactory USD Red Folder event hai toh Forecast vs Previous ke hisaab se XAUUSD (Gold) par possible bullish ya bearish impact bhi short mein batao: ${item.detail}"
                )
                return
            }
        }

        // === TRUE HANDS-FREE WAKE WORD ("HEY EVA") ===
        if (lowCmd.contains("wake word on") || lowCmd.contains("hands free on") ||
            lowCmd.contains("hey eva chalu") || lowCmd.contains("wake word chalu")) {
            val ok = EvaWakeWordEngine.start(
                this,
                onWakeOnly = { respond("Ji Boss, boliye.") },
                onCommand = { cmd -> processCommand(cmd) }
            )
            respond(
                if (ok) "Hands-free Wake Word active hai Boss. Ab aap bina tap kiye 'Hey Eva' bolkar command de sakte hain."
                else "Boss, is device par SpeechRecognizer available nahi hai."
            )
            return
        }
        if (lowCmd.contains("wake word band") || lowCmd.contains("wake word off") ||
            lowCmd.contains("hands free off") || lowCmd.contains("hands free band")) {
            EvaWakeWordEngine.stop()
            respond("Thik hai Boss, hands-free Wake Word pause kar diya hai.")
            return
        }

        // === SECOND BRAIN DASHBOARD & JSON BACKUP ===
        if (lowCmd.contains("backup banao") || lowCmd.contains("backup save") || lowCmd.contains("json backup")) {
            val (_, msg) = EvaBrainDashboard.exportBackupJson(this)
            respond("Done Boss, $msg")
            return
        }

        // === ZERO-TOUCH CONTACT-TO-WHATSAPP PIPELINE ===
        val waRegex = Regex("(?i)^(?:eva\\s+)?(.+?)\\s+ko\\s+whatsapp\\s+(?:karo|bhejo|send\\s+karo|message\\s+karo)(?:\\s+ki)?\\s+(.+)$")
        val waMatch = waRegex.find(userText.trim())
        if (waMatch != null) {
            val contactName = waMatch.groupValues[1].trim()
            val waMsg = waMatch.groupValues[2].trim()
            if (contactName.isNotBlank() && waMsg.isNotBlank()) {
                EvaWhatsAppPipeline.sendWhatsAppToContact(this, contactName, waMsg, true) { status ->
                    respond(status)
                }
                return
            }
        }

        // === AUTONOMOUS SCHEDULED ROUTINES (8 AM & 9 PM) ===
        if (lowCmd.contains("routine on") || lowCmd.contains("routine chalu") ||
            lowCmd.contains("daily briefing on") || lowCmd.contains("auto briefing chalu")) {
            EvaRoutineScheduler.scheduleDailyRoutines(this)
            respond("Done Boss, daily routines set kar di hain. Subah 8 baje Morning Briefing aur raat 9 baje Daily Wrap-up khud chalega.")
            return
        }
        if (lowCmd.contains("routine band") || lowCmd.contains("routine off") ||
            lowCmd.contains("daily briefing off") || lowCmd.contains("auto briefing band")) {
            EvaRoutineScheduler.cancelDailyRoutines(this)
            respond("Thik hai Boss, daily scheduled routines pause kar di hain.")
            return
        }
        if (lowCmd.contains("morning briefing")) {
            respond(EvaRoutineScheduler.buildMorningBriefing(this))
            return
        }
        if (lowCmd.contains("night wrap") || lowCmd.contains("daily wrap")) {
            respond(EvaRoutineScheduler.buildNightWrapUp(this))
            return
        }

        // === VISION & CAMERA CO-PILOT (PHOTOS, CHARTS & SCANNED PDFS) ===
        val isVisionReq = lowCmd.contains("photo ko analyze") || lowCmd.contains("photo padho") ||
            lowCmd.contains("chart ko analyze") || lowCmd.contains("chart padho") ||
            lowCmd.contains("image analyze") || lowCmd.contains("vision mode") ||
            lowCmd.contains("notice ka summary") || lowCmd.contains("is photo") ||
            lowCmd.contains("is chart")
        if (isVisionReq) {
            respond("Ek second Boss, screen ki image analyze kar rahi hoon.")
            EvaVisionCoPilot.analyzeLiveScreenImage(this, userText) { visionReply ->
                respond(visionReply)
            }
            return
        }

        // === SMART MEETING & CALL RECORDER (SILENT MODE + VAULT) ===
        val isCallRecStart = lowCmd.contains("call ko record") || lowCmd.contains("call record karo") ||
            lowCmd.contains("call recording start") || lowCmd.contains("is call ko record")
        val isMeetRecStart = lowCmd.contains("meeting mode active") || lowCmd.contains("meeting shuru") ||
            lowCmd.contains("meeting suru") || lowCmd.contains("meeting start") ||
            lowCmd.contains("recording start") || lowCmd.contains("record karo")
        if (isCallRecStart || isMeetRecStart) {
            val mode = if (isCallRecStart) "Call" else "Meeting"
            val (ok, info) = EvaRecorderVault.startRecording(this, mode)
            if (ok) {
                val tip = if (mode == "Call") "Speakerphone on rakhein taaki dono side clear record ho." else "Main silent mode mein sab record kar rahi hoon."
                respond("$mode recording start kar di hai Boss. $tip Khatam hone par 'recording stop karo' bol dein.")
            } else {
                respond(info)
            }
            return
        }

        val isRecStop = lowCmd.contains("meeting khatam") || lowCmd.contains("meeting band") ||
            lowCmd.contains("meeting stop") || lowCmd.contains("recording band") ||
            lowCmd.contains("recording stop") || lowCmd.contains("call recording stop")
        if (isRecStop && EvaRecorderVault.isRecording) {
            val (_, msg, _) = EvaRecorderVault.stopAndSave(this)
            respond(msg)
            return
        }

        // === MASTER ORCHESTRATOR (MULTI-AGENT BRAIN) ===
        if (lowCmd.contains("jarvis status") || lowCmd.contains("system status") ||
            lowCmd.contains("full briefing") || lowCmd.contains("mission control")) {
            val status = EvaMasterOrchestrator.buildExecutiveStatus(this)
            respond(status)
            return
        }

        val isExplicitAgent = lowCmd.startsWith("ops agent") || lowCmd.startsWith("admin agent") ||
            lowCmd.startsWith("research agent") || lowCmd.startsWith("trading agent") ||
            lowCmd.startsWith("agent mode") || lowCmd.startsWith("master plan")
        if (isExplicitAgent) {
            val (role, orchestratedPrompt) = EvaMasterOrchestrator.buildOrchestratedPrompt(this, userText)
            respond("${role.title} ko assign kar rahi hoon Boss.")
            askGemini(orchestratedPrompt)
            return
        }

        // === AUTONOMOUS BACKGROUND WATCHDOG (PROACTIVE AI) ===
        if (lowCmd.contains("watchdog band") || lowCmd.contains("watchdog off")) {
            EvaWatchdog.isEnabled = false
            respond("Thik hai Boss, Background Watchdog pause kar diya hai.")
            return
        }
        if (lowCmd.contains("watchdog on") || lowCmd.contains("watchdog chalu")) {
            EvaWatchdog.isEnabled = true
            respond("Background Watchdog active hai Boss, main urgent alerts par nazar rakhungi.")
            return
        }
        if (lowCmd.contains("urgent alert") || lowCmd.contains("watchdog alert") ||
            lowCmd.contains("koi urgent message") || lowCmd.contains("latest alert")) {
            val recent = EvaWatchdog.getRecentAlerts(4)
            if (recent.isEmpty()) {
                respond("Boss, abhi tak koi urgent alert nahi aaya hai.")
            } else {
                val summary = recent.mapIndexed { i, a ->
                    "Number ${i + 1}, ${a.appName} par ${a.sender}: ${a.message.take(70)}"
                }.joinToString(". ")
                respond("Boss, aapke ${recent.size} urgent alerts hain: $summary.")
            }
            return
        }
        if (lowCmd.contains("draft reply batao") || lowCmd.contains("draft padho")) {
            val latest = EvaWatchdog.getLatestAlert()
            if (latest == null) {
                respond("Boss, abhi koi draft reply pending nahi hai.")
            } else {
                respond("${latest.sender} ke liye ready draft hai: ${latest.draftReply}")
            }
            return
        }
        if (lowCmd.contains("draft type karo") || lowCmd.contains("draft send karo")) {
            val latest = EvaWatchdog.getLatestAlert()
            if (latest == null) {
                respond("Boss, koi draft reply ready nahi hai.")
            } else if (lowCmd.contains("send")) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    val (ok, res) = EvaAutoExecutor.runSteps(
                        this@EvaFloatingService,
                        listOf(
                            AutoStep("TYPE", latest.draftReply),
                            AutoStep("WAIT", "400"),
                            AutoStep("CLICK", "Send")
                        )
                    )
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        respond(if (ok) "Done Boss, draft reply type karke send kar diya." else "Boss, $res")
                    }
                }
            } else {
                val ok = EvaScreenCoPilot.typeIntoActiveField(latest.draftReply)
                respond(if (ok) "Draft reply type kar diya Boss." else "Boss, screen par koi active text box nahi mila.")
            }
            return
        }

        // === AUTONOMOUS CROSS-APP EXECUTION (TRUE PHONE CONTROL) ===
        if (lowCmd.startsWith("type karke send karo") || lowCmd.startsWith("likh kar send karo")) {
            val msg = userText.replace(Regex("(?i)^(type karke send karo|likh kar send karo)[:\\s,-]*"), "").trim()
            if (msg.isNotBlank()) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    val (ok, res) = EvaAutoExecutor.runSteps(
                        this@EvaFloatingService,
                        listOf(
                            AutoStep("TYPE", msg),
                            AutoStep("WAIT", "400"),
                            AutoStep("CLICK", "Send")
                        )
                    )
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        respond(if (ok) "Done Boss, type karke send kar diya." else "Boss, $res")
                    }
                }
                return
            }
        }

        if (lowCmd.startsWith("type karo") || lowCmd.startsWith("likho ")) {
            val msg = userText.replace(Regex("(?i)^(type karo|likho)[:\\s,-]*"), "").trim()
            if (msg.isNotBlank()) {
                val ok = EvaScreenCoPilot.typeIntoActiveField(msg)
                respond(if (ok) "Type kar diya Boss." else "Boss, screen par koi active text box nahi mila.")
                return
            }
        }

        if (lowCmd.startsWith("click karo") || lowCmd.startsWith("tap karo") || lowCmd.startsWith("dabao ")) {
            val btn = userText.replace(Regex("(?i)^(click karo|tap karo|dabao)[:\\s,-]*"), "").trim()
            if (btn.isNotBlank()) {
                val ok = EvaScreenCoPilot.clickByText(btn)
                respond(if (ok) "$btn par click kar diya Boss." else "Boss, screen par '$btn' button nahi mila.")
                return
            }
        }

        if (lowCmd.startsWith("auto open ") && lowCmd.contains(" aur type karo ")) {
            val afterOpen = userText.substringAfter("open ", "").trim()
            val appPart = afterOpen.substringBefore(" aur type karo ", "").trim()
            val textPart = afterOpen.substringAfter(" aur type karo ", "").trim()
            if (appPart.isNotBlank() && textPart.isNotBlank()) {
                respond("Thik hai Boss, $appPart khol kar type kar rahi hoon.")
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    val (ok, res) = EvaAutoExecutor.runSteps(
                        this@EvaFloatingService,
                        listOf(
                            AutoStep("OPEN_APP", appPart),
                            AutoStep("WAIT", "2200"),
                            AutoStep("TYPE", textPart)
                        )
                    )
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        respond(if (ok) "Done Boss, $appPart mein type kar diya." else "Boss, $res")
                    }
                }
                return
            }
        }

        // === LIVE SCREEN CO-PILOT (REAL-TIME CONTEXT) ===
        val isScreenReq = lowCmd.contains("screen padho") || lowCmd.contains("screen summary") ||
            lowCmd.contains("screen analyze") || lowCmd.contains("screen par kya") ||
            lowCmd.contains("ismein kya likha") || lowCmd.contains("isme kya likha") ||
            lowCmd.contains("iska reply") || lowCmd.contains("smart reply") ||
            lowCmd.contains("ismein kya risk")
        if (isScreenReq) {
            val snap = EvaScreenCoPilot.captureLiveScreenText()
            if (snap == null || snap.text.isBlank()) {
                respond("Boss, screen read nahi ho pa rahi. Ek baar Accessibility permission check kar lein.")
            } else {
                respond("Ek second Boss, screen analyze kar rahi hoon.")
                val taskPrompt = if (lowCmd.contains("reply")) {
                    "Neeche user ki current mobile screen (${snap.packageName}) ka text hai. Iska context samajh kar ek crisp, polite aur professional reply Hinglish/English mein suggest karo (sirf reply text, max 2-3 lines):\n\n${snap.text}"
                } else {
                    "Neeche user ki current mobile screen (${snap.packageName}) ka live text hai. User ka sawaal hai: '$userText'. Is screen ka short, clear 3-4 line Hinglish summary aur key points batao:\n\n${snap.text}"
                }
                askGemini(taskPrompt)
            }
            return
        }

        // === SECOND BRAIN (LONG-TERM MEMORY) ===
        val isSaveMem = lowCmd.startsWith("yaad rakhna") || lowCmd.startsWith("note karo") ||
            lowCmd.contains("memory mein save") || lowCmd.contains("follow up save") ||
            lowCmd.contains("yaad rakhna ki") || lowCmd.startsWith("save karo")
        if (isSaveMem) {
            val cleaned = userText
                .replace(Regex("(?i)^(eva\\s+)?(yaad rakhna(\\s+ki)?|note karo|save karo|follow up save karo|memory mein save karo)[:\\s,-]*"), "")
                .trim()
            if (cleaned.isNotBlank()) {
                val cat = if (lowCmd.contains("follow") || lowCmd.contains("pending") || lowCmd.contains("kal ") || lowCmd.contains("call ") || lowCmd.contains("meeting")) "followup" else "fact"
                EvaSecondBrain.saveMemory(this, cleaned, category = cat)
                respond("Done Boss, maine Second Brain mein save kar liya: $cleaned")
                return
            }
        }

        val isPendingReq = lowCmd.contains("pending follow") || lowCmd.contains("pending kaam") ||
            lowCmd.contains("follow up list") || lowCmd.contains("kya pending hai")
        if (isPendingReq) {
            val items = EvaSecondBrain.getPendingFollowUps(this, 6)
            if (items.isEmpty()) {
                respond("Boss, abhi koi pending follow-up save nahi hai.")
            } else {
                val summary = items.mapIndexed { idx, m -> "Number ${idx + 1}, ${m.content}" }.joinToString(". ")
                respond("Boss, aapke ${items.size} pending follow-ups hain: $summary.")
            }
            return
        }

        val isDoneReq = (lowCmd.contains("done") || lowCmd.contains("complete") || lowCmd.contains("ho gaya")) &&
            (lowCmd.contains("follow") || lowCmd.contains("kaam") || lowCmd.contains("task") || lowCmd.contains("mark"))
        if (isDoneReq) {
            val updated = EvaSecondBrain.markDoneByKeyword(this, userText)
            if (updated > 0) {
                respond("Done Boss, maine us follow-up ko complete mark kar diya hai.")
            } else {
                respond("Boss, is naam ka koi open follow-up nahi mila.")
            }
            return
        }

        val isBriefingReq = lowCmd.contains("aaj ki news") || lowCmd.contains("news batao") ||
            lowCmd.contains("morning briefing") || lowCmd.contains("forex news") ||
            lowCmd.contains("red folder") || lowCmd.contains("gold news") ||
            lowCmd.contains("market news") || lowCmd.contains("khabar")
        if (isBriefingReq) {
            respond("Ek second Boss, ForexFactory aur aaj ki news check kar rahi hoon.")
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                val brief = EvaMarketNewsHelper.fetchMorningBriefing(this@EvaFloatingService)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    respond(brief.ifBlank { "Boss, abhi news fetch nahi ho payi." })
                }
            }
            return
        }
        val cmd = userText.lowercase(Locale.getDefault()).trim()
        if (cmd == "eva" || cmd == "hey eva" || cmd == "hello eva") { isPaused = false; respond(getTimeGreeting()); return }
        if (cmd.contains("stop listening") || cmd == "stop" || cmd == "eva stop" || cmd.contains("chup raho") || cmd.contains("band raho") || cmd.contains("so jao")) {
            isPaused = true; orbView.setState(SiriOrbView.State.IDLE); respond("Ok Boss"); return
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
        if (cmd.contains("translate mode on") || cmd.contains("translator on") || cmd.contains("translate shuru")) {
            isTranslatorMode = true
            respond("Live translator mode ON hai Boss. Hindi mein boliye main English mein bolungi."); return
        }
        if (cmd.contains("clipboard")) {
            val clip = EvaSmartTools.getClipboardText(this)
            if (clip.isBlank()) { respond("Boss, clipboard abhi khali hai."); return }
            askGemini("Boss copied this text to clipboard: \"$clip\". Boss says: \"$userText\". Answer concisely in natural Hinglish."); return
        }
        if (cmd.contains("to-do padho") || cmd.contains("todo padho") || cmd.contains("mere task") || cmd.contains("pending task")) {
            respond(EvaTodoManager.readAloud(this)); return
        }
        if (cmd.contains("location save karo")) {
            val place = cmd.replace("location save karo", "").replace("eva", "").replace("yahan ko", "").trim().ifBlank { "office" }
            respond(EvaSmartTools.savePlace(this, place)); return
        }
        if (cmd.contains("template bhejo")) {
            val tpl = EvaSmartTools.findTemplate(this, cmd)
            if (tpl != null) {
                val target = cmd.substringBefore("ko").replace("eva", "").trim()
                val num = findContactPhone(target)?.second
                if (!num.isNullOrBlank()) { EvaHelpers.openWhatsApp(this, num, tpl); respond("Template message bhej rahi hoon Boss."); return }
            }
        }
        if (cmd.contains("recording start") || cmd.contains("recording shuru") || cmd.contains("start recording") || cmd.contains("meeting record")) {
            startMeetingRecording(); return
        }
        if (cmd.contains("recording band") || cmd.contains("recording stop") || cmd.contains("stop recording") || cmd.contains("meeting band")) {
            stopMeetingRecording(); return
        }
        if (cmd.contains("screenshot") || cmd.contains("screen padho") || cmd.contains("screen read") || cmd.contains("screen analyze") || cmd.contains("screen ka reply")) {
            val needAi = cmd.contains("padho") || cmd.contains("read") || cmd.contains("analyze") || cmd.contains("reply") || cmd.contains("batao") || cmd.contains("kya")
            if (needAi) analyzeScreenWithGemini(userText) else takeQuickScreenshot()
            return
        }
        if (cmd.contains("email") || cmd.contains("gmail") || cmd.contains("mail")) {
            if (cmd.contains("reply") || cmd.contains("bhejo") || cmd.contains("send")) {
                askGemini(userText); return
            }
            if (cmd.contains("padho") || cmd.contains("batao") || cmd.contains("check") || cmd.contains("latest") || cmd.contains("read")) {
                readAndSummarizeEmails(); return
            }
        }
        if (cmd.contains("note save") || cmd.contains("note likh") || cmd.contains("note kar") || cmd.startsWith("note ")) {
            val content = userText.replace(Regex("(?i)eva|ek|note save karo|note likho|note likh lo|note karo|note kar lo|ki|note"), "").trim()
            if (content.isNotEmpty()) { EvaMeetingNotes.addNote(this, "Quick Note", content); respond("Note save kar liya Boss.") }
            else respond("Kya note save karna hai Boss?"); return
        }
        if (cmd.contains("notes padho") || cmd.contains("note padho") || cmd.contains("read notes") || cmd.contains("mere notes")) {
            respond(EvaMeetingNotes.readAloudSummary(this)); return
        }
        if (cmd.contains("notes clear") || cmd.contains("note delete")) {
            EvaMeetingNotes.clearAll(this); respond("Saare notes clear kar diye Boss."); return
        }
        if (cmd.contains("yaad rakhna") || cmd.contains("yaad rakho")) {
            val fact = userText.replace(Regex("(?i)eva|yaad rakhna|yaad rakho|ki"), "").trim()
            if (fact.isNotEmpty()) { EvaMemory.addFact(this, fact); respond("Haan Boss, yeh baat maine apni memory mein save kar li hai."); return }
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

    private fun askGemini(rawPrompt: String) {
        val memCtx = EvaSecondBrain.buildContextForPrompt(this, rawPrompt)
        val prompt = if (memCtx.isNotBlank()) "$memCtx\nUser Query: $rawPrompt" else rawPrompt
        val apiKey = getSharedPreferences(prefsName, Context.MODE_PRIVATE).getString(keyPref, "") ?: ""
        if (apiKey.isEmpty()) { respond("Boss, pehle Gemini API Key save kar dijiye."); return }
        orbView.setState(SiriOrbView.State.THINKING)

        CoroutineScope(Dispatchers.IO).launch {
            val sysPrompt = """
                You are Eva, a fast Hinglish voice assistant for Boss.
                ALWAYS reply in natural Hinglish (Roman Hindi + English), NEVER pure English or Devanagari.
                Keep "reply" to 1 short sentence.
                Return 1 or multiple actions in the "actions" array in execution order.
                Supported actions: open_app, go_home, stop_listening, torch, volume, youtube, google, navigate, alarm, timer, camera, call, sms, whatsapp, reply_notification, summarize_messages, save_note, read_notes, start_recording, stop_recording, screenshot, analyze_screen, read_email, reply_email, add_todo, read_todo, add_calendar, add_location_reminder, weather, chat.
                If Boss shares a personal preference, routine, or correction, store a short 1-line note in the "remember" field so you learn over time.${EvaMemory.getPromptBlock(this@EvaFloatingService)}
            """.trimIndent()

            val schema = JSONObject("""
                {
                  "type": "OBJECT",
                  "properties": {
                    "reply": { "type": "STRING" },
                    "remember": { "type": "STRING" },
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
            val mem = obj.optString("remember", "").trim()
            if (mem.isNotEmpty()) EvaMemory.addFact(this, mem)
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
                openWebUri("https://www.youtube.com/results?search_query=$q")
            }
            "google" -> {
                val q = URLEncoder.encode(obj.optString("query", ""), "UTF-8")
                openWebUri("https://www.google.com/search?q=$q")
            }
            "navigate" -> {
                val dest = URLEncoder.encode(obj.optString("destination", ""), "UTF-8")
                openWebUri("google.navigation:q=$dest")
            }
            "alarm" -> {
                val h = obj.optInt("hour", 7).coerceIn(0, 23); val m = obj.optInt("minute", 0).coerceIn(0, 59)
                val msg = obj.optString("message", "Eva Alarm").ifBlank { "Eva Alarm" }
                val i1 = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, m).putExtra(AlarmClock.EXTRA_MESSAGE, msg).putExtra(AlarmClock.EXTRA_SKIP_UI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { startActivity(i1) } catch (_: Exception) {
                    val i2 = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, m).putExtra(AlarmClock.EXTRA_MESSAGE, msg).putExtra(AlarmClock.EXTRA_SKIP_UI, false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try { startActivity(i2) } catch (_: Exception) { respond("Alarm set nahi ho paya Boss.") }
                }
            }
            "timer" -> {
                val secs = obj.optInt("minutes", 5).coerceAtLeast(1) * 60
                val i1 = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, secs).putExtra(AlarmClock.EXTRA_SKIP_UI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { startActivity(i1) } catch (_: Exception) {
                    val i2 = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, secs).putExtra(AlarmClock.EXTRA_SKIP_UI, false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try { startActivity(i2) } catch (_: Exception) { respond("Timer set nahi ho paya Boss.") }
                }
            }
            "save_note" -> {
                val txt = obj.optString("message", "").ifBlank { obj.optString("query", "") }
                if (txt.isNotBlank()) EvaMeetingNotes.addNote(this, "Quick Note", txt)
            }
            "read_notes" -> respond(EvaMeetingNotes.readAloudSummary(this))
            "start_recording" -> startMeetingRecording()
            "stop_recording" -> stopMeetingRecording()
            "screenshot" -> takeQuickScreenshot()
            "analyze_screen" -> analyzeScreenWithGemini(obj.optString("query", "Is screen ko padho aur Hinglish mein batao."))
            "read_email" -> readAndSummarizeEmails()
            "add_todo" -> {
                val task = obj.optString("message", "").ifBlank { obj.optString("query", "") }
                val h = if (obj.has("hour")) obj.optInt("hour", -1) else -1
                val m = obj.optInt("minute", 0)
                if (task.isNotBlank()) respond(EvaTodoManager.addTask(this, task, h, m))
            }
            "read_todo" -> respond(EvaTodoManager.readAloud(this))
            "add_calendar" -> {
                val title = obj.optString("message", "").ifBlank { obj.optString("query", "Meeting") }
                val ok = EvaSmartTools.addCalendarEvent(this, title, obj.optInt("hour", 10), obj.optInt("minute", 0))
                if (!ok) respond("Calendar event open nahi ho paya Boss.")
            }
            "add_location_reminder" -> {
                val place = obj.optString("destination", "office")
                val task = obj.optString("message", "").ifBlank { obj.optString("query", "") }
                respond(EvaSmartTools.addLocationReminder(this, place, task))
            }
            "reply_email" -> CoroutineScope(Dispatchers.IO).launch {
                val res = EvaGmailHelper.sendEmailReply(this@EvaFloatingService, obj.optString("target", ""), obj.optString("query", ""), obj.optString("message", ""))
                withContext(Dispatchers.Main) { respond(res) }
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

    private fun getTimeGreeting(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greet = when (h) {
            in 5..11 -> "Good morning Boss"
            in 12..16 -> "Good afternoon Boss"
            else -> "Good evening Boss"
        }
        return "$greet, kaise hain aap? Batayiye kya karoon?"
    }

    private fun takeQuickScreenshot() {
        EvaAccessibilityService.captureScreen(this, true) { bmp, path ->
            bmp?.recycle()
            handler.post {
                if (path != null) respond("Screenshot save kar liya hai Boss.")
                else respond("Boss, screenshot ke liye Accessibility ON hona chahiye.")
            }
        }
    }

    private fun analyzeScreenWithGemini(instruction: String) {
        val apiKey = getSharedPreferences(prefsName, Context.MODE_PRIVATE).getString(keyPref, "") ?: ""
        if (apiKey.isBlank()) { respond("Boss, pehle Gemini API Key save kijiye."); return }
        orbView.setState(SiriOrbView.State.THINKING)
        EvaAccessibilityService.captureScreen(this, true) { bmp, _ ->
            if (bmp == null) {
                handler.post { respond("Boss, screen capture nahi ho payi. Accessibility ON check karein.") }
                return@captureScreen
            }
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val scale = (960f / bmp.width).coerceAtMost(1f)
                    val small = Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
                    bmp.recycle()
                    val baos = ByteArrayOutputStream()
                    small.compress(Bitmap.CompressFormat.JPEG, 75, baos)
                    small.recycle()
                    val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

                    val parts = JSONArray()
                        .put(JSONObject().put("text", "You are Eva, Boss's Hinglish voice assistant. Analyze this phone screenshot and answer Boss's request in 2 short natural Hinglish sentences (Roman Hindi + English, no markdown): $instruction"))
                        .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64)))
                    val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts))).toString()
                    var ans = ""
                    for (model in listOf("gemini-3.5-flash-lite", "gemini-3.8-flash")) {
                        val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
                            requestMethod = "POST"; setRequestProperty("Content-Type", "application/json")
                            doOutput = true; connectTimeout = 8000; readTimeout = 12000
                        }
                        OutputStreamWriter(conn.outputStream).use { it.write(body) }
                        if (conn.responseCode in 200..299) {
                            ans = JSONObject(conn.inputStream.bufferedReader().readText())
                                .optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
                                ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text", "")?.trim() ?: ""
                            if (ans.isNotEmpty()) break
                        }
                    }
                    withContext(Dispatchers.Main) {
                        respond(if (ans.isNotBlank()) ans.replace(Regex("[*_#`~]"), "") else "Screen analyze nahi ho payi Boss.")
                    }
                } catch (_: Exception) {
                    withContext(Dispatchers.Main) { respond("Screen analysis mein network error aaya Boss.") }
                }
            }
        }
    }

    private fun startMeetingRecording() {
        if (isMeetingRecording) { respond("Recording pehle se chal rahi hai Boss."); return }
        meetingLines.clear(); meetingAudioErrCount = 0; isPaused = false; isMeetingRecording = true
        meetingAudioPath = EvaMeetingNotes.startAudio(this) ?: ""
        updateTranscript("REC ● Meeting recording & live notes ON")
        respond("Meeting recording aur live notes shuru kar diye hain Boss.")
    }

    private fun stopMeetingRecording() {
        if (!isMeetingRecording) { respond("Abhi koi recording nahi chal rahi hai Boss."); return }
        isMeetingRecording = false
        val savedAudio = EvaMeetingNotes.stopAudio() ?: meetingAudioPath
        val rawTranscript = meetingLines.joinToString("\n")
        if (rawTranscript.isBlank()) {
            if (savedAudio.isNotBlank()) {
                EvaMeetingNotes.addNote(this, "Meeting Recording", "Audio recorded.", savedAudio)
                respond("Meeting audio save ho gaya Boss.")
            } else respond("Koi conversation record nahi hui Boss.")
            return
        }
        EvaMeetingNotes.addNote(this, "Meeting Notes & Tasks", rawTranscript, savedAudio)
        respond("Recording band kar di Boss. Meeting notes aur tasks save ho gaye hain.")
        val apiKey = getSharedPreferences(prefsName, Context.MODE_PRIVATE).getString(keyPref, "") ?: ""
        if (apiKey.isNotBlank()) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val prompt = "Extract key tasks/action items and a short summary in Hinglish bullet points from this meeting transcript:\n$rawTranscript"
        val memCtx = EvaMemoryManager.getPromptContext(this@EvaFloatingService, prompt)
        val finalPrompt = if (memCtx.isNotBlank()) "$memCtx\n\n$prompt" else prompt
                    val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt))))).toString()
                    val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"; setRequestProperty("Content-Type", "application/json"); doOutput = true; connectTimeout = 8000; readTimeout = 10000
                    }
                    OutputStreamWriter(conn.outputStream).use { it.write(body) }
                    if (conn.responseCode in 200..299) {
                        val txt = JSONObject(conn.inputStream.bufferedReader().readText())
                            .optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
                            ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text", "")?.trim() ?: ""
                        if (txt.isNotBlank()) EvaMeetingNotes.updateLatestNote(this@EvaFloatingService, "$txt\n\n--- Full Transcript ---\n$rawTranscript")
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private fun readAndSummarizeEmails() {
        orbView.setState(SiriOrbView.State.THINKING)
        CoroutineScope(Dispatchers.IO).launch {
            val (ok, raw) = EvaGmailHelper.fetchLatestEmailsRaw(this@EvaFloatingService)
            if (!ok) { withContext(Dispatchers.Main) { respond(raw) }; return@launch }
            val apiKey = getSharedPreferences(prefsName, Context.MODE_PRIVATE).getString(keyPref, "") ?: ""
            if (apiKey.isBlank()) { withContext(Dispatchers.Main) { respond(raw) }; return@launch }
            try {
                val prompt = "You are Eva, Boss's natural Hinglish assistant. Summarize these latest emails in 2-3 natural conversational Hinglish sentences (group duplicate alerts, no bullet points, no robotic 'Mail 1'). If any email needs a reply or task, briefly ask Boss if you should reply or add to To-Do:\n$raw"
                val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt))))).toString()
                var summary = raw
                for (model in listOf("gemini-3.5-flash-lite", "gemini-3.8-flash")) {
                    val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"; setRequestProperty("Content-Type", "application/json"); doOutput = true; connectTimeout = 8000; readTimeout = 10000
                    }
                    OutputStreamWriter(conn.outputStream).use { it.write(body) }
                    if (conn.responseCode in 200..299) {
                        summary = JSONObject(conn.inputStream.bufferedReader().readText())
                            .optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
                            ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text", "")?.trim() ?: summary
                        break
                    }
                }
                withContext(Dispatchers.Main) { respond(summary.replace(Regex("[*_#`~]"), "")) }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) { respond(raw) }
            }
        }
    }

    private fun translateLiveWithGemini(text: String) {
        val apiKey = getSharedPreferences(prefsName, Context.MODE_PRIVATE).getString(keyPref, "") ?: ""
        if (apiKey.isBlank()) { respond("Boss, Gemini API key set nahi hai."); return }
        orbView.setState(SiriOrbView.State.THINKING)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prompt = "Translate this text. If it is Hindi/Hinglish, translate to natural English. If it is English, translate to natural Hindi (Roman script). Return ONLY the translated sentence: $text"
                val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt))))).toString()
                val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; setRequestProperty("Content-Type", "application/json"); doOutput = true; connectTimeout = 6000; readTimeout = 8000
                }
                OutputStreamWriter(conn.outputStream).use { it.write(body) }
                val out = if (conn.responseCode in 200..299) {
                    JSONObject(conn.inputStream.bufferedReader().readText())
                        .optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
                        ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text", "")?.trim() ?: ""
                } else ""
                withContext(Dispatchers.Main) { respond(out.ifBlank { "Translate nahi ho paya Boss." }) }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) { respond("Network error hai Boss.") }
            }
        }
    }

    private fun respond(text: String) {
        updateTranscript("Eva: $text")
        tts?.stop()
        EvaNeuralVoice.speak(this, text) {
            handler.post {
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "eva_reply")
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        try { windowManager.removeView(overlayView) } catch (_: Exception) {}
        transcriptCard?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        speechRecognizer?.destroy()
        EvaNeuralVoice.stop()
        tts?.shutdown()
        EvaSpeechBridge.onSpeak = null
        batteryMonitor?.unregister(this)
        handler.removeCallbacks(locCheckRunnable)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
