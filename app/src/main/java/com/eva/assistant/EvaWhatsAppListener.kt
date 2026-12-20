package com.eva.assistant

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.Locale

class EvaWhatsAppListener : NotificationListenerService() {

    data class WaMsg(
        val sender: String,
        val text: String,
        val replyIntent: PendingIntent?,
        val remoteInputs: Array<RemoteInput>?,
        val ts: Long = System.currentTimeMillis()
    )

    companion object {
        private val waPackages = setOf("com.whatsapp", "com.whatsapp.w4b")
        private val messages = mutableListOf<WaMsg>()

        @Synchronized
        fun addMessage(msg: WaMsg) {
            // Avoid duplicate consecutive entries
            val last = messages.lastOrNull()
            if (last != null && last.sender == msg.sender && last.text == msg.text && (msg.ts - last.ts) < 5000L) return
            messages.add(msg)
            if (messages.size > 25) messages.removeAt(0)
        }

        @Synchronized
        fun getUnreadSummary(): String {
            if (messages.isEmpty()) return "Boss, abhi koi naya WhatsApp message nahi aaya hai."
            val recent = messages.takeLast(5).reversed()
            return recent.mapIndexed { idx, m ->
                "${idx + 1}. ${m.sender}: ${m.text}"
            }.joinToString("\n")
        }

        @Synchronized
        fun replyToSender(ctx: Context, senderQuery: String, replyText: String): String {
            if (messages.isEmpty()) return "Reply karne ke liye koi recent WhatsApp message nahi hai Boss."
            val q = senderQuery.trim().lowercase(Locale.US)
            val target = if (q.isBlank()) {
                messages.lastOrNull { it.replyIntent != null && it.remoteInputs != null }
            } else {
                messages.lastOrNull {
                    it.sender.lowercase(Locale.US).contains(q) && it.replyIntent != null && it.remoteInputs != null
                }
            } ?: return "Matching WhatsApp chat nahi mili jisko direct reply kiya ja sake Boss."

            return try {
                val intent = Intent()
                val bundle = Bundle()
                target.remoteInputs!!.forEach { ri ->
                    bundle.putCharSequence(ri.resultKey, replyText)
                }
                RemoteInput.addResultsToIntent(target.remoteInputs, intent, bundle)
                target.replyIntent!!.send(ctx, 0, intent)
                "Done Boss, ${target.sender} ko WhatsApp reply bhej diya hai."
            } catch (e: Exception) {
                "WhatsApp direct reply fail ho gaya Boss."
            }
        }

        @Synchronized
        fun clearMessages() {
            messages.clear()
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName !in waPackages) return
        val notif = sbn.notification ?: return
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notif.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: return
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: return
        if (title.equals("WhatsApp", true) || text.contains("Checking for new messages", true)) return

        var replyPi: PendingIntent? = null
        var replyInputs: Array<RemoteInput>? = null
        notif.actions?.forEach { act ->
            if (!act.remoteInputs.isNullOrEmpty()) {
                replyPi = act.actionIntent
                replyInputs = act.remoteInputs
            }
        }

        addMessage(WaMsg(sender = title, text = text, replyIntent = replyPi, remoteInputs = replyInputs))
    }
}
