package com.eva.assistant

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class EvaNotificationListener : NotificationListenerService() {
    companion object {
        var instance: EvaNotificationListener? = null
        val recentMessages = mutableListOf<String>()

        fun getAllReadableMessages(): List<String> {
            val list = mutableListOf<String>()
            try {
                instance?.activeNotifications?.forEach { sbn ->
                    val pkg = sbn.packageName ?: return@forEach
                    if (pkg.contains("whatsapp") || pkg.contains("messaging") || pkg.contains("mms") || pkg.contains("sms") || pkg.contains("instagram")) {
                        val ex = sbn.notification?.extras ?: return@forEach
                        val title = ex.getCharSequence("android.title")?.toString()?.trim() ?: ""
                        val text = ex.getCharSequence("android.text")?.toString()?.trim() ?: ""
                        if (title.isNotEmpty() && text.isNotEmpty() && !text.contains("new messages", true)) {
                            list.add("$title ne bheja: $text")
                        }
                    }
                }
            } catch (_: Exception) {}
            if (list.isEmpty()) {
                synchronized(recentMessages) { list.addAll(recentMessages) }
            }
            return list.distinct().take(4)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        if (!(pkg.contains("whatsapp") || pkg.contains("messaging") || pkg.contains("mms") || pkg.contains("sms"))) return
        val ex = sbn.notification?.extras ?: return
        val title = ex.getCharSequence("android.title")?.toString()?.trim() ?: ""
        val text = ex.getCharSequence("android.text")?.toString()?.trim() ?: ""
        if (title.isNotEmpty() && text.isNotEmpty()) {
            synchronized(recentMessages) {
                recentMessages.add(0, "$title ne bheja: $text")
                if (recentMessages.size > 6) recentMessages.removeAt(recentMessages.lastIndex)
            }
        }
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }
}
