package com.eva.assistant

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.*
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class EvaFloatingService : Service() {
    private lateinit var windowManager: WindowManager
    private lateinit var rootLayout: LinearLayout
    private lateinit var chatCard: LinearLayout
    private lateinit var chatStatusTv: TextView
    private lateinit var chatBodyTv: TextView
    private lateinit var inputRow: LinearLayout
    private lateinit var promptEt: EditText
    private lateinit var orbStack: FrameLayout
    private lateinit var verticalDock: LinearLayout
    private var params = WindowManager.LayoutParams()
    private var sr: SpeechRecognizer? = null
    private var isDockExpanded = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        EvaVoiceBrain.init(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel("eva_float_ch", "Eva Floating Core", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notif = NotificationCompat.Builder(this, "eva_float_ch").setContentTitle("Eva Quantum Core")
            .setContentText("EVA • ACTIVE").setSmallIcon(android.R.drawable.ic_dialog_info).setPriority(NotificationCompat.PRIORITY_LOW).build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try { startForeground(909, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) } catch (_: Exception) { startForeground(909, notif) }
        } else startForeground(909, notif)

        val dp = resources.displayMetrics.density
        fun Int.dp() = (this * dp).toInt()

        rootLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        chatCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(12.dp(), 10.dp(), 12.dp(), 10.dp())
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#EE111A2E"), Color.parseColor("#EE070B16"))).apply {
                setStroke((1.3f * dp).toInt(), Color.parseColor("#8800F0FF")); cornerRadius = 16f * dp
            }
            layoutParams = LinearLayout.LayoutParams(215.dp(), -2).apply { rightMargin = (-8).dp() }
            visibility = View.GONE
        }
        val topBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        chatStatusTv = TextView(this).apply { text = "EVA • VOICE"; textSize = 9.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00F0FF")); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        topBar.addView(chatStatusTv)
        topBar.addView(TextView(this).apply { text = "⌨ TYPE"; textSize = 9f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#CBD5E1")); setPadding(6.dp(), 2.dp(), 6.dp(), 2.dp()); setOnClickListener { setTyping(true) } })
        topBar.addView(TextView(this).apply { text = "✕"; textSize = 11f; setTextColor(Color.parseColor("#94A3B8")); setPadding(6.dp(), 2.dp(), 2.dp(), 2.dp()); setOnClickListener { stopSr(); EvaVoiceBrain.stopSpeaking(); setTyping(false); chatCard.visibility = View.GONE } })
        chatCard.addView(topBar)

        chatBodyTv = TextView(this).apply { text = "Boliye Boss..."; textSize = 12f; setTextColor(Color.WHITE); setLineSpacing(4f, 1f); setPadding(0, 6.dp(), 0, 4.dp()); maxLines = 8 }
        chatCard.addView(chatBodyTv)

        inputRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 4.dp(), 0, 0); visibility = View.GONE }
        promptEt = EditText(this).apply { hint = "Ask Eva..."; setHintTextColor(Color.parseColor("#64748B")); setTextColor(Color.WHITE); textSize = 12f; setSingleLine(true); setBackgroundColor(Color.parseColor("#1E293B")); setPadding(8.dp(), 6.dp(), 8.dp(), 6.dp()); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        inputRow.addView(promptEt)
        inputRow.addView(TextView(this).apply {
            text = "➤"; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#00F0FF")); setPadding(10.dp(), 6.dp(), 6.dp(), 6.dp())
            setOnClickListener { val q = promptEt.text.toString().trim(); if (q.isNotEmpty()) { promptEt.setText(""); setTyping(false); ask(q) } }
        })
        chatCard.addView(inputRow); rootLayout.addView(chatCard)
        orbStack = FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams(156.dp(), 156.dp()) }
        orbStack.addView(EvaFloatingOrbView(this), FrameLayout.LayoutParams(-1, -1))
        orbStack.addView(TextView(this).apply {
            text = "EVA • ACTIVE"; textSize = 9.5f; typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.06f; setTextColor(Color.parseColor("#E2E8F0")); setPadding(12.dp(), 4.dp(), 12.dp(), 4.dp())
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#DD1E293B"), Color.parseColor("#DD0F172A"))).apply { setStroke((1.1f * dp).toInt(), Color.parseColor("#777DD3FC")); cornerRadius = 14f * dp }
            layoutParams = FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = 8.dp() }
        })
        rootLayout.addView(orbStack)

        verticalDock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(8.dp(), 12.dp(), 8.dp(), 12.dp())
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#DD1E293B"), Color.parseColor("#DD0B1120"))).apply { setStroke((1.2f * dp).toInt(), Color.parseColor("#777DD3FC")); cornerRadius = 22f * dp }
            layoutParams = LinearLayout.LayoutParams(44.dp(), -2).apply { leftMargin = (-16).dp() }
        }
        fun addBtn(k: String, fn: () -> Unit) = verticalDock.addView(EvaHudIconView(this, k, "#CBD5E1").apply { layoutParams = LinearLayout.LayoutParams(22.dp(), 22.dp()).apply { topMargin = 6.dp(); bottomMargin = 6.dp() }; setOnClickListener { fn() } })
        fun addDiv() = verticalDock.addView(View(this).apply { setBackgroundColor(Color.parseColor("#3394A3B8")); layoutParams = LinearLayout.LayoutParams(22.dp(), (1f * dp).toInt()).apply { topMargin = 4.dp(); bottomMargin = 4.dp() } })
        addBtn("mic") { listenOnce() }; addDiv()
        addBtn("vision") { startActivity(Intent(this, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP); putExtra("eva_launch_mode", "vision") }) }; addDiv()
        addBtn("gear") { startActivity(Intent(this, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP) }) }
        rootLayout.addView(verticalDock)

        val lType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        params = WindowManager.LayoutParams(-2, -2, lType, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START; x = resources.displayMetrics.widthPixels - 186.dp(); y = (resources.displayMetrics.heightPixels * 0.36f).toInt()
        }
        windowManager.addView(rootLayout, params)
        setupDrag()
    }

    private fun setTyping(on: Boolean) {
        inputRow.visibility = if (on) View.VISIBLE else View.GONE
        params.flags = if (on) WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        try { windowManager.updateViewLayout(rootLayout, params) } catch (_: Exception) {}
        if (on) { promptEt.requestFocus(); (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.showSoftInput(promptEt, InputMethodManager.SHOW_IMPLICIT) }
    }

    private fun listenOnce() {
        chatCard.visibility = View.VISIBLE; EvaVoiceBrain.stopSpeaking()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            chatStatusTv.text = "TYPE MODE"; chatBodyTv.text = "Mic permission missing. Neeche likhkar baat karein:"; setTyping(true); return
        }
        Handler(Looper.getMainLooper()).post {
            try {
                stopSr()
                sr = SpeechRecognizer.createSpeechRecognizer(this).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(p: Bundle?) { chatStatusTv.text = "● LISTENING..."; chatBodyTv.text = "Boliye Boss, sun rahi hoon..." }
                        override fun onBeginningOfSpeech() {}; override fun onRmsChanged(v: Float) {}; override fun onBufferReceived(b: ByteArray?) {}
                        override fun onEndOfSpeech() { chatStatusTv.text = "◌ THINKING..." }
                        override fun onError(e: Int) { chatStatusTv.text = "TAP MIC OR TYPE"; chatBodyTv.text = "Awaaz clear nahi aayi ($e). 🎙 tap karein ya ⌨ TYPE karein." }
                        override fun onResults(r: Bundle?) { val s = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty(); if (s.isNotBlank()) ask(s) }
                        override fun onPartialResults(p: Bundle?) { val s = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty(); if (s.isNotBlank()) chatBodyTv.text = "“$s...”" }
                        override fun onEvent(t: Int, b: Bundle?) {}
                    })
                }
                sr?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM); putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN"); putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                })
            } catch (_: Exception) { setTyping(true) }
        }
    }

    private fun ask(q: String) {
        chatCard.visibility = View.VISIBLE; chatStatusTv.text = "✦ EVA THINKING..."; chatBodyTv.text = "You: $q\n\nSoch rahi hoon..."
        EvaVoiceBrain.askEva(this, q) { ans -> chatStatusTv.text = "● EVA AI"; chatBodyTv.text = "You: $q\n\nEva: $ans" }
    }

    private fun stopSr() { try { sr?.cancel(); sr?.destroy() } catch (_: Exception) {}; sr = null }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDrag() {
        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f; var drag = false
        orbStack.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { ix = params.x; iy = params.y; tx = e.rawX; ty = e.rawY; drag = false; true }
                MotionEvent.ACTION_MOVE -> { if (Math.abs(e.rawX - tx) > 10 || Math.abs(e.rawY - ty) > 10) drag = true; if (drag) { params.x = (ix + e.rawX - tx).toInt(); params.y = (iy + e.rawY - ty).toInt(); try { windowManager.updateViewLayout(rootLayout, params) } catch (_: Exception) {} }; true }
                MotionEvent.ACTION_UP -> {
                    if (!drag) { isDockExpanded = !isDockExpanded; verticalDock.visibility = if (isDockExpanded) View.VISIBLE else View.GONE }
                    else {
                        val sw = resources.displayMetrics.widthPixels; val endX = if (params.x + rootLayout.width / 2 < sw / 2) 0 else sw - rootLayout.width
                        ValueAnimator.ofInt(params.x, endX).apply { duration = 300; interpolator = OvershootInterpolator(1.1f); addUpdateListener { params.x = it.animatedValue as Int; try { windowManager.updateViewLayout(rootLayout, params) } catch (_: Exception) {} }; start() }
                    }; true
                }
                else -> false
            }
        }
    }

    override fun onDestroy() { super.onDestroy(); stopSr(); if (::rootLayout.isInitialized) try { windowManager.removeView(rootLayout) } catch (_: Exception) {} }
}
