package com.eva.assistant

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class EvaNotificationListener : NotificationListenerService() {
    companion object {
        val recentMessages = mutableListOf<String>()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        val allowed = pkg.contains("whatsapp") || pkg.contains("messaging") || pkg.contains("mms") || pkg.contains("sms")
        if (!allowed) return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString()?.trim() ?: ""
        val text = extras.getCharSequence("android.text")?.toString()?.trim() ?: ""
        if (title.isNotEmpty() && text.isNotEmpty()) {
            val entry = "$title ne bheja: $text"
            synchronized(recentMessages) {
                recentMessages.add(0, entry)
                if (recentMessages.size > 5) recentMessages.removeAt(recentMessages.lastIndex)
            }
        }
    }
}
