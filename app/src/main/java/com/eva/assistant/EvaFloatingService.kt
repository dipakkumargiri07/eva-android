package com.eva.assistant

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.*
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class EvaFloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var parentLayout: FrameLayout
    private lateinit var orbContainer: LinearLayout
    private lateinit var orbView: EvaFloatingOrbView
    private lateinit var tagView: TextView
    private lateinit var menuPill: LinearLayout

    private var params = WindowManager.LayoutParams()
    private var isMenuExpanded = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startForeground(909, buildNotification())

        val dp = resources.displayMetrics.density
        fun Int.dp() = (this * dp).toInt()

        // 1. Main Overlay Layout Container
        parentLayout = FrameLayout(this)

        // Vertical orb + tag stack
        orbContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // "EVA • ACTIVE" Frosted Tag Badge
        tagView = TextView(this).apply {
            text = "EVA • ACTIVE"
            textSize = 7.5f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#00F0FF"))
            setPadding(7.dp(), 3.dp(), 7.dp(), 3.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DD0B1120"))
                setStroke((1.2f * dp).toInt(), Color.parseColor("#5500F0FF"))
                cornerRadius = 10f * dp
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 2.dp()
            }
        }
        orbContainer.addView(tagView)

        // 3D Quantum Orb
        orbView = EvaFloatingOrbView(this).apply {
            layoutParams = LinearLayout.LayoutParams(72.dp(), 72.dp())
        }
        orbContainer.addView(orbView)
        parentLayout.addView(orbContainer)

        // 2. Expandable Action Pill (🎙 • 🔍 • ⚙)
        menuPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10.dp(), 6.dp(), 10.dp(), 6.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DD0B1120"))
                setStroke((1.2f * dp).toInt(), Color.parseColor("#4400F0FF"))
                cornerRadius = 18f * dp
            }
            visibility = View.GONE
            alpha = 0f
            translationX = -20f * dp
        }

        // Mic Action
        menuPill.addView(EvaIconView(this, "mic", "#00F0FF").apply {
            layoutParams = LinearLayout.LayoutParams(18.dp(), 18.dp()).apply { rightMargin = 12.dp() }
            setOnClickListener {
                Intent(this@EvaFloatingService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(this)
                }
            }
        })

        // Vision/Scan Action
        menuPill.addView(EvaIconView(this, "vision", "#00F0FF").apply {
            layoutParams = LinearLayout.LayoutParams(18.dp(), 18.dp()).apply { rightMargin = 12.dp() }
            setOnClickListener {
                Intent(this@EvaFloatingService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(this)
                }
            }
        })

        // Settings Action
        menuPill.addView(EvaIconView(this, "gear", "#00F0FF").apply {
            layoutParams = LinearLayout.LayoutParams(18.dp(), 18.dp())
            setOnClickListener {
                Intent(this@EvaFloatingService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(this)
                }
            }
        })

        val menuParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            rightMargin = 78.dp()
        }
        parentLayout.addView(menuPill, menuParams)

        // 3. Window Manager Layout Params
        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - 92.dp()
            y = resources.displayMetrics.heightPixels / 2 - 50.dp()
        }

        windowManager.addView(parentLayout, params)
        setupDragAndTouchPhysics()
    }

    private fun toggleMenu() {
        isMenuExpanded = !isMenuExpanded
        val dp = resources.displayMetrics.density
        if (isMenuExpanded) {
            menuPill.visibility = View.VISIBLE
            menuPill.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(280)
                .setInterpolator(OvershootInterpolator(1.2f))
                .start()
        } else {
            menuPill.animate()
                .alpha(0f)
                .translationX(-20f * dp)
                .setDuration(220)
                .withEndAction { menuPill.visibility = View.GONE }
                .start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDragAndTouchPhysics() {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        orbView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                        isDragging = true
                    }
                    if (isDragging) {
                        params.x = (initialX + dx).toInt()
                        params.y = (initialY + dy).toInt()
                        windowManager.updateViewLayout(parentLayout, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        toggleMenu()
                    } else {
                        // Spring Snap to nearest edge
                        val screenWidth = resources.displayMetrics.widthPixels
                        val targetX = if (params.x + parentLayout.width / 2 < screenWidth / 2) 8 else screenWidth - parentLayout.width - 8
                        ValueAnimator.ofInt(params.x, targetX).apply {
                            duration = 350
                            interpolator = OvershootInterpolator(1.1f)
                            addUpdateListener {
                                params.x = it.animatedValue as Int
                                windowManager.updateViewLayout(parentLayout, params)
                            }
                            start()
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val chan = NotificationChannel("eva_float_ch", "Eva Floating Core", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(chan)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, "eva_float_ch")
            .setContentTitle("Eva Quantum Floating Core")
            .setContentText("Eva AI Assistant Overlay Active")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::parentLayout.isInitialized) {
            windowManager.removeView(parentLayout)
        }
    }
}
