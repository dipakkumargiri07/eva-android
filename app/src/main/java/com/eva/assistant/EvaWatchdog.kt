package com.eva.assistant

import android.content.Context
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

data class WatchdogAlert(
    val appName: String,
    val sender: String,
    val message: String,
    val priority: String, // "CRITICAL" or "HIGH"
    val draftReply: String,
    val timestamp: Long
)

object EvaWatchdog {
    @Volatile
    var isEnabled: Boolean = true

    private val alerts = CopyOnWriteArrayList<WatchdogAlert>()
    private val lastSpokenBySender = ConcurrentHashMap<String, Long>()
    private const val COOLDOWN_MS = 90_000L

    private val criticalKeywords = listOf(
        "urgent", "emergency", "asap", "immediately", "incident", "accident",
        "safety", "turant", "zaroori", "call me now", "missed call", "deadline",
        "approval needed", "escalat", "critical"
    )

    private val highKeywords = listOf(
        "payment", "invoice", "sir", "boss", "meeting", "update", "pending",
        "confirm", "schedule", "report", "please call", "call back"
    )

    fun onIncomingNotification(ctx: Context, pkg: String, title: String, text: String) {
        if (!isEnabled) return
        val cleanTitle = title.trim()
        val cleanText = text.trim()
        if (cleanTitle.isBlank() || cleanText.isBlank()) return
        if (pkg == ctx.packageName) return

        val appName = when {
            pkg.contains("whatsapp.w4b") -> "WhatsApp Business"
            pkg.contains("whatsapp") -> "WhatsApp"
            pkg.contains("gm") || pkg.contains("mail") -> "Gmail"
            pkg.contains("dialer") || pkg.contains("telecom") || pkg.contains("incall") -> "Phone"
            pkg.contains("messaging") || pkg.contains("mms") -> "SMS"
            else -> return // Ignore noisy non-communication apps
        }

        val combined = "$cleanTitle $cleanText".lowercase(Locale.US)
        val isCritical = criticalKeywords.any { combined.contains(it) } ||
            (appName == "Phone" && combined.contains("missed"))
        val isHigh = !isCritical && highKeywords.any { combined.contains(it) }

        if (!isCritical && !isHigh) return

        val priority = if (isCritical) "CRITICAL" else "HIGH"
        val draft = buildQuickDraft(appName, cleanTitle, cleanText, isCritical)
        val alert = WatchdogAlert(
            appName = appName,
            sender = cleanTitle,
            message = cleanText.take(220),
            priority = priority,
            draftReply = draft,
            timestamp = System.currentTimeMillis()
        )

        alerts.add(0, alert)
        while (alerts.size > 20) {
            alerts.removeAt(alerts.size - 1)
        }

        if (isCritical) {
            try {
                EvaSecondBrain.saveMemory(
                    ctx,
                    "Urgent ($appName) from $cleanTitle: ${cleanText.take(140)}",
                    category = "followup",
                    entity = cleanTitle
                )
            } catch (_: Exception) {}

            val key = "${appName}_${cleanTitle.lowercase(Locale.US)}"
            val now = System.currentTimeMillis()
            val prev = lastSpokenBySender[key] ?: 0L
            if (now - prev >= COOLDOWN_MS) {
                lastSpokenBySender[key] = now
                val shortMsg = cleanText.take(90).replace("\n", " ")
                val spoken = "Boss, $appName par $cleanTitle ka urgent alert hai: $shortMsg. Maine reply draft ready rakha hai."
                val bridge = EvaSpeechBridge.onSpeak
                if (bridge != null) {
                    bridge.invoke(spoken)
                } else {
                    EvaNeuralVoice.speak(ctx.applicationContext, spoken) {}
                }
            }
        }
    }

    private fun buildQuickDraft(appName: String, sender: String, msg: String, isCritical: Boolean): String {
        val low = msg.lowercase(Locale.US)
        return when {
            appName == "Phone" || low.contains("call") ->
                "Noted, abhi thoda busy hoon — main 10-15 minute mein call back karta hoon."
            low.contains("approval") || low.contains("confirm") ->
                "Received, main check karke aapko jaldi confirm karta hoon."
            isCritical ->
                "Noted, main isko priority par dekh raha hoon aur turant update deta hoon."
            else ->
                "Thanks for the update, maine note kar liya hai."
        }
    }

    fun getLatestAlert(): WatchdogAlert? = alerts.firstOrNull()

    fun getRecentAlerts(limit: Int = 5): List<WatchdogAlert> = alerts.take(limit)

    fun clearAlerts() {
        alerts.clear()
    }
}
