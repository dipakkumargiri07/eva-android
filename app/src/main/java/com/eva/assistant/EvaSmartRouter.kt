package com.eva.assistant

import android.content.Context
import android.content.Intent
import android.provider.Settings
import java.util.Locale

object EvaSmartRouter {

    fun handleCommand(ctx: Context, rawText: String): String? {
        val t = rawText.trim()
        val low = t.lowercase(Locale.US)
        if (low.isBlank()) return null

        // 1. WhatsApp Notification Permission Setup
        if ((low.contains("whatsapp") && (low.contains("setup") || low.contains("connect") || low.contains("permission"))) ||
            low.contains("notification access")) {
            val i = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(i)
            return "Boss, Notification Access khol diya hai. List mein Eva ko ON kar dein, phir WhatsApp messages auto-read honge."
        }

        // 2. WhatsApp Unread Messages Check
        if (low.contains("whatsapp") && (low.contains("check") || low.contains("padho") || low.contains("read") || low.contains("message"))) {
            return EvaWhatsAppListener.getUnreadSummary()
        }

        // 3. WhatsApp Direct Reply (e.g. "WhatsApp reply Rahul ko bolo main 10 min mein aata hoon" or "WhatsApp reply ok done")
        if (low.contains("whatsapp") && (low.contains("reply") || low.contains("bhej"))) {
            val afterReply = t.replace(Regex("""(?i).*?(?:reply|bhej(?:o| do)?)\s*"""), "").trim()
            if (afterReply.isBlank()) return "Kya reply bhejna hai woh bhi bolein Boss."
            val match = Regex("""(?i)^([a-zA-Z0-9 ]+?)\s+(?:ko\s+)?(?:bolo|likho|message|ki)\s+(.+)$""").find(afterReply)
            return if (match != null) {
                EvaWhatsAppListener.replyToSender(ctx, match.groupValues[1], match.groupValues[2])
            } else {
                EvaWhatsAppListener.replyToSender(ctx, "", afterReply)
            }
        }

        // 4. Memory — Save (e.g. "Eva yaad rakhna..." / "Remember...")
        if (low.contains("yaad rakhna") || low.contains("yaad rakho") || low.startsWith("remember ")) {
            val fact = t.replace(Regex("""(?i).*?(?:yaad rakhna|yaad rakho|remember)\s*(?:ki)?\s*"""), "").trim()
            val isCore = low.contains("hamesha") || low.contains("always") || low.contains("mera naam") || low.contains("rule")
            return EvaMemoryManager.saveMemory(ctx, fact, isCore)
        }

        // 5. Memory — List
        if (low.contains("kya yaad hai") || low.contains("memory batao") || low.contains("meri memory")) {
            return EvaMemoryManager.listMemories(ctx)
        }

        // 6. Memory — Forget
        if (low.contains("bhool jao") || low.contains("memory delete") || low.startsWith("forget ")) {
            val kw = t.replace(Regex("""(?i)(eva|yaad|memory|delete|karo|bhool jao|forget|ki baat)"""), "").trim()
            return EvaMemoryManager.forgetMemory(ctx, kw)
        }

        return null
    }
}
