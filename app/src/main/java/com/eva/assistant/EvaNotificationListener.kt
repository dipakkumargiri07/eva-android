package com.eva.assistant

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

data class ReplyTarget(
    val sender: String,
    val text: String,
    val pendingIntent: PendingIntent,
    val remoteInput: RemoteInput,
    val timestamp: Long = System.currentTimeMillis()
)

class EvaNotificationListener : NotificationListenerService() {
    companion object {
        var instance: EvaNotificationListener? = null
        val recentMessages = mutableListOf<String>()
        private val replyTargets = LinkedHashMap<String, ReplyTarget>()

        fun replyToSender(senderQuery: String, message: String): Boolean {
            val match = synchronized(replyTargets) {
                replyTargets.values.reversed().firstOrNull {
                    it.sender.contains(senderQuery, ignoreCase = true)
                }
            } ?: return false
            return try {
                val intent = Intent()
                val bundle = Bundle().apply {
                    putCharSequence(match.remoteInput.resultKey, message)
                }
                RemoteInput.addResultsToIntent(arrayOf(match.remoteInput), intent, bundle)
                match.pendingIntent.send(instance, 0, intent)
                true
            } catch (_: Exception) {
                false
            }
        }

        fun getUnreadDigest(): String {
            synchronized(replyTargets) {
                if (replyTargets.isNotEmpty()) {
                    return replyTargets.values.toList().takeLast(10)
                        .joinToString("\n") { "${it.sender}:${it.text}" }
                }
            }
            return getAllReadableMessages().joinToString("\n")
        }

        fun getAllReadableMessages(): List<String> {
            val list = mutableListOf<String>()
            try {
                instance?.activeNotifications?.forEach { sbn ->
                    val pkg = sbn.packageName ?: return@forEach
                    if (pkg.contains("whatsapp") || pkg.contains("messaging") || pkg.contains("mms") || pkg.contains("sms") || pkg.contains("instagram") || pkg.contains("android.gm")) {
                        val ex = sbn.notification?.extras ?: return@forEach
                        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
                        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: ""
                        if (title.isNotEmpty() && text.isNotEmpty() && !text.contains("new messages", true)) {
                            list.add("$title ne bheja:$text")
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
        val allowed = listOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging", "com.instagram.android", "com.google.android.gm")
        if (pkg !in allowed && !pkg.contains("messaging") && !pkg.contains("sms")) return

        val ex = sbn.notification?.extras ?: return
        val sender = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: return
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: return
        try { EvaWatchdog.onIncomingNotification(applicationContext, pkg, sender, text) } catch (_: Exception) {}
        if (sender.isEmpty() || text.isEmpty()) return

        synchronized(recentMessages) {
            recentMessages.add(0, "$sender ne bheja:$text")
            if (recentMessages.size > 6) recentMessages.removeAt(recentMessages.lastIndex)
        }

        val replyAction = sbn.notification.actions?.firstOrNull { it.remoteInputs?.isNotEmpty() == true }
        val remoteInput = replyAction?.remoteInputs?.firstOrNull()
        val pendingIntent = replyAction?.actionIntent
        if (remoteInput != null && pendingIntent != null) {
            synchronized(replyTargets) {
                replyTargets[sender.lowercase()] = ReplyTarget(sender, text, pendingIntent, remoteInput)
                if (replyTargets.size > 15) {
                    val firstKey = replyTargets.keys.firstOrNull()
                    if (firstKey != null) replyTargets.remove(firstKey)
                }
            }
        }
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }
}
