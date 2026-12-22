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
import android.widget.Toast
import androidx.core.app.NotificationCompat

class EvaFloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var rootLayout: LinearLayout
    private lateinit var orbStack: FrameLayout
    private lateinit var orbView: EvaFloatingOrbView
    private lateinit var tagView: TextView
    private lateinit var verticalDock: LinearLayout

    private var params = WindowManager.LayoutParams()
    private var isDockExpanded = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startForeground(909, buildNotification())

        val dp = resources.displayMetrics.density
        fun Int.dp() = (this * dp).toInt()

        // Horizontal container: [ 3D Galactic Orb + EVA•ACTIVE Badge ] + [ Vertical Action Dock ]
        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // 1. 3D Galactic Orb + Top Floating "EVA • ACTIVE" Badge (Exact Reference 54176_2)
        orbStack = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(168.dp(), 168.dp())
        }

        orbView = EvaFloatingOrbView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        orbStack.addView(orbView)

        tagView = TextView(this).apply {
            text = "EVA • ACTIVE"
            textSize = 9.5f; typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.06f
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(12.dp(), 4.dp(), 12.dp(), 4.dp())
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#CC1E293B"), Color.parseColor("#CC0F172A"))
            ).apply {
                setStroke((1.1f * dp).toInt(), Color.parseColor("#667DD3FC"))
                cornerRadius = 14f * dp
            }
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                topMargin = 10.dp()
            }
        }
        orbStack.addView(tagView)
        rootLayout.addView(orbStack)

        // 2. Vertical Right-Side Frosted Glass Action Pill [ 🎙 | 🔍 | ⚙ ]
        verticalDock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(8.dp(), 12.dp(), 8.dp(), 12.dp())
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#CC1E293B"), Color.parseColor("#CC0B1120"))
            ).apply {
                setStroke((1.2f * dp).toInt(), Color.parseColor("#667DD3FC"))
                cornerRadius = 22f * dp
            }
            layoutParams = LinearLayout.LayoutParams(44.dp(), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = (-14).dp()
            }
        }

        fun addDockAction(iconKind: String, onTap: () -> Unit) {
            val btn = EvaHudIconView(this, iconKind, "#CBD5E1").apply {
                layoutParams = LinearLayout.LayoutParams(22.dp(), 22.dp()).apply {
                    topMargin = 6.dp(); bottomMargin = 6.dp()
                }
                setOnClickListener { onTap() }
            }
            verticalDock.addView(btn)
        }

        fun addDivider() {
            verticalDock.addView(View(this).apply {
                setBackgroundColor(Color.parseColor("#3394A3B8"))
                layoutParams = LinearLayout.LayoutParams(22.dp(), (1f * dp).toInt()).apply {
                    topMargin = 4.dp(); bottomMargin = 4.dp()
                }
            })
        }

        addDockAction("mic") {
            Toast.makeText(this, "Eva Voice Command Ready", Toast.LENGTH_SHORT).show()
            openMainApp("voice")
        }
        addDivider()
        addDockAction("vision") {
            Toast.makeText(this, "Opening Eva Vision Scanner", Toast.LENGTH_SHORT).show()
            openMainApp("vision")
        }
        addDivider()
        addDockAction("gear") {
            openMainApp("dashboard")
        }

        rootLayout.addView(verticalDock)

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
            x = resources.displayMetrics.widthPixels - 196.dp()
            y = (resources.displayMetrics.heightPixels * 0.36f).toInt()
        }

        windowManager.addView(rootLayout, params)
        setupDragPhysics()
    }

    private fun openMainApp(mode: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("eva_launch_mode", mode)
        }
        startActivity(intent)
    }

    private fun toggleVerticalDock() {
        isDockExpanded = !isDockExpanded
        if (isDockExpanded) {
            verticalDock.visibility = View.VISIBLE
            verticalDock.animate().alpha(1f).scaleY(1f).setDuration(240)
                .setInterpolator(OvershootInterpolator(1.2f)).start()
        } else {
            verticalDock.animate().alpha(0f).scaleY(0.7f).setDuration(180)
                .withEndAction { verticalDock.visibility = View.GONE }.start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDragPhysics() {
        var initX = 0; var initY = 0
        var touchX = 0f; var touchY = 0f
        var dragging = false

        orbStack.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x; initY = params.y
                    touchX = e.rawX; touchY = e.rawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - touchX
                    val dy = e.rawY - touchY
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) dragging = true
                    if (dragging) {
                        params.x = (initX + dx).toInt()
                        params.y = (initY + dy).toInt()
                        windowManager.updateViewLayout(rootLayout, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) {
                        toggleVerticalDock()
                    } else {
                        val sw = resources.displayMetrics.widthPixels
                        val targetX = if (params.x + rootLayout.width / 2 < sw / 2) 0
                                      else sw - rootLayout.width
                        ValueAnimator.ofInt(params.x, targetX).apply {
                            duration = 320
                            interpolator = OvershootInterpolator(1.1f)
                            addUpdateListener {
                                params.x = it.animatedValue as Int
                                try { windowManager.updateViewLayout(rootLayout, params) } catch (_: Exception) {}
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
            val ch = NotificationChannel("eva_float_ch", "Eva Floating Core", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, "eva_float_ch")
            .setContentTitle("Eva Quantum Core")
            .setContentText("EVA • ACTIVE")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::rootLayout.isInitialized) {
            try { windowManager.removeView(rootLayout) } catch (_: Exception) {}
        }
    }
}
