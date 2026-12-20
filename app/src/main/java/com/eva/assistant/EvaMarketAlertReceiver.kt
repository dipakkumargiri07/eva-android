package com.eva.assistant

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

class EvaMarketAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "USD Red Folder Event"
        val detail = intent.getStringExtra("detail") ?: ""
        val spoken = "Boss, alert! 15 minute mein $title hai. XAUUSD mein heavy volatility aa sakti hai, positions check kar lein."

        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val chId = "eva_market_alerts"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(chId, "Eva Market Alerts", NotificationManager.IMPORTANCE_HIGH)
                nm.createNotificationChannel(ch)
            }
            val notif = NotificationCompat.Builder(context, chId)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Red Folder Alert (15 min)")
                .setContentText(if (detail.isNotBlank()) detail else title)
                .setStyle(NotificationCompat.BigTextStyle().bigText(if (detail.isNotBlank()) detail else spoken))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            nm.notify((System.currentTimeMillis() % 100000).toInt(), notif)
        } catch (_: Exception) {}

        // Speak via Swara (or EvaFloatingService bridge if active)
        val bridge = EvaSpeechBridge.onSpeak
        if (bridge != null) {
            bridge.invoke(spoken)
        } else {
            EvaNeuralVoice.speak(context.applicationContext, spoken) {}
        }
    }
}
