package com.eva.assistant

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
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
    private lateinit var verticalDock: LinearLayout
    private var params = WindowManager.LayoutParams()
    private var isDockExpanded = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel("eva_float_ch", "Eva Floating Core", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        val notif = NotificationCompat.Builder(this, "eva_float_ch")
            .setContentTitle("Eva Quantum Core").setContentText("EVA • ACTIVE")
            .setSmallIcon(android.R.drawable.ic_dialog_info).setPriority(NotificationCompat.PRIORITY_LOW).build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try { startForeground(909, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) }
            catch (_: Exception) { startForeground(909, notif) }
        } else startForeground(909, notif)

        val dp = resources.displayMetrics.density
        fun Int.dp() = (this * dp).toInt()

        rootLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        orbStack = FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams(164.dp(), 164.dp()) }
        orbStack.addView(EvaFloatingOrbView(this), FrameLayout.LayoutParams(-1, -1))
        orbStack.addView(TextView(this).apply {
            text = "EVA • ACTIVE"; textSize = 9.5f; typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.06f
            setTextColor(Color.parseColor("#E2E8F0")); setPadding(12.dp(), 4.dp(), 12.dp(), 4.dp())
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#DD1E293B"), Color.parseColor("#DD0F172A"))).apply {
                setStroke((1.1f * dp).toInt(), Color.parseColor("#777DD3FC")); cornerRadius = 14f * dp
            }
            layoutParams = FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = 10.dp() }
        })
        rootLayout.addView(orbStack)

        verticalDock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(8.dp(), 12.dp(), 8.dp(), 12.dp())
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#DD1E293B"), Color.parseColor("#DD0B1120"))).apply {
                setStroke((1.2f * dp).toInt(), Color.parseColor("#777DD3FC")); cornerRadius = 22f * dp
            }
            layoutParams = LinearLayout.LayoutParams(44.dp(), -2).apply { leftMargin = (-16).dp() }
        }
        fun addBtn(kind: String, mode: String, toast: String) {
            verticalDock.addView(EvaHudIconView(this, kind, "#CBD5E1").apply {
                layoutParams = LinearLayout.LayoutParams(22.dp(), 22.dp()).apply { topMargin = 6.dp(); bottomMargin = 6.dp() }
                setOnClickListener {
                    if (toast.isNotEmpty()) Toast.makeText(this@EvaFloatingService, toast, Toast.LENGTH_SHORT).show()
                    startActivity(Intent(this@EvaFloatingService, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        putExtra("eva_launch_mode", mode)
                    })
                }
            })
        }
        fun addDiv() = verticalDock.addView(View(this).apply { setBackgroundColor(Color.parseColor("#3394A3B8")); layoutParams = LinearLayout.LayoutParams(22.dp(), (1f * dp).toInt()).apply { topMargin = 4.dp(); bottomMargin = 4.dp() } })
        addBtn("mic", "voice", "Eva Voice Ready"); addDiv(); addBtn("vision", "vision", "Opening Vision Scanner"); addDiv(); addBtn("gear", "dashboard", "")
        rootLayout.addView(verticalDock)

        val lType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        params = WindowManager.LayoutParams(-2, -2, lType, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - 194.dp()
            y = (resources.displayMetrics.heightPixels * 0.36f).toInt()
        }
        windowManager.addView(rootLayout, params)
        setupDrag()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDrag() {
        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f; var drag = false
        orbStack.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { ix = params.x; iy = params.y; tx = e.rawX; ty = e.rawY; drag = false; true }
                MotionEvent.ACTION_MOVE -> {
                    if (Math.abs(e.rawX - tx) > 10 || Math.abs(e.rawY - ty) > 10) drag = true
                    if (drag) { params.x = (ix + e.rawX - tx).toInt(); params.y = (iy + e.rawY - ty).toInt(); try { windowManager.updateViewLayout(rootLayout, params) } catch (_: Exception) {} }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!drag) {
                        isDockExpanded = !isDockExpanded
                        verticalDock.visibility = if (isDockExpanded) View.VISIBLE else View.GONE
                    } else {
                        val sw = resources.displayMetrics.widthPixels
                        val endX = if (params.x + rootLayout.width / 2 < sw / 2) 0 else sw - rootLayout.width
                        ValueAnimator.ofInt(params.x, endX).apply {
                            duration = 300; interpolator = OvershootInterpolator(1.1f)
                            addUpdateListener { params.x = it.animatedValue as Int; try { windowManager.updateViewLayout(rootLayout, params) } catch (_: Exception) {} }
                            start()
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::rootLayout.isInitialized) try { windowManager.removeView(rootLayout) } catch (_: Exception) {}
    }
}
