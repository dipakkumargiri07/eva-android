package com.eva.assistant

import android.content.Context
import java.util.Locale

enum class EvaAgentRole(val title: String) {
    OPS_ADMIN("Ops & Admin Specialist"),
    RESEARCH("Deep Research Specialist"),
    TRADING_BRIDGE("Trading Bridge Agent"),
    GENERAL("Master Orchestrator")
}

object EvaMasterOrchestrator {

    fun detectRole(query: String): EvaAgentRole {
        val low = query.lowercase(Locale.US)
        return when {
            low.contains("trading agent") || low.contains("xauusd") || low.contains("gold") ||
                low.contains("forex") || low.contains("red folder") || low.contains("cpi") ||
                low.contains("nfp") || low.contains("fomc") -> EvaAgentRole.TRADING_BRIDGE

            low.contains("ops agent") || low.contains("admin agent") || low.contains("email") ||
                low.contains("draft") || low.contains("report") || low.contains("follow up") ||
                low.contains("followup") || low.contains("compliance") || low.contains("escalat") ||
                low.contains("meeting") || low.contains("notice") -> EvaAgentRole.OPS_ADMIN

            low.contains("research agent") || low.contains("deep research") || low.contains("analyze") ||
                low.contains("compare") || low.contains("strategy") || low.contains("plan banao") ||
                low.contains("architecture") || low.contains("explain in detail") -> EvaAgentRole.RESEARCH

            else -> EvaAgentRole.GENERAL
        }
    }

    fun buildOrchestratedPrompt(ctx: Context, rawQuery: String): Pair<EvaAgentRole, String> {
        val role = detectRole(rawQuery)
        val cleanQuery = rawQuery
            .replace(Regex("(?i)^(eva\\s+)?(ops agent|admin agent|research agent|trading agent|agent mode|master plan)[:\\s,-]*"), "")
            .trim()
            .ifBlank { rawQuery }

        val sb = StringBuilder()
        sb.append("You are Eva's ${role.title}. Reply in crisp, natural Hinglish suitable for voice (max 4-5 lines unless a draft/plan is requested).\n")

        when (role) {
            EvaAgentRole.OPS_ADMIN -> {
                sb.append("Focus on executive clarity, actionable next steps, and professional tone.\n")
                val pending = EvaSecondBrain.getPendingFollowUps(ctx, 4)
                if (pending.isNotEmpty()) {
                    sb.append("Open Follow-ups:\n")
                    pending.forEach { sb.append("- ${it.content}\n") }
                }
                val alerts = EvaWatchdog.getRecentAlerts(2)
                if (alerts.isNotEmpty()) {
                    sb.append("Recent Urgent Alerts:\n")
                    alerts.forEach { sb.append("- [${it.appName}] ${it.sender}: ${it.message.take(100)}\n") }
                }
            }
            EvaAgentRole.RESEARCH -> {
                sb.append("Provide structured, high-signal analysis with key takeaways and practical recommendations.\n")
            }
            EvaAgentRole.TRADING_BRIDGE -> {
                sb.append("Handle as a dedicated Market/XAUUSD specialist. Be precise on bias, risk, and event impact.\n")
                if (EvaMarketNewsHelper.lastItems.isNotEmpty()) {
                    sb.append("Latest Market Items:\n")
                    EvaMarketNewsHelper.lastItems.take(3).forEach { sb.append("- ${it.title}\n") }
                }
            }
            EvaAgentRole.GENERAL -> {
                sb.append("Act as a sharp, proactive JARVIS-level personal AI.\n")
            }
        }

        sb.append("\nTask: $cleanQuery")
        return role to sb.toString()
    }

    fun buildExecutiveStatus(ctx: Context): String {
        val pendingCount = EvaSecondBrain.getPendingFollowUps(ctx, 10).size
        val alerts = EvaWatchdog.getRecentAlerts(5)
        val criticalCount = alerts.count { it.priority == "CRITICAL" }
        val screenReady = EvaAccessibilityService.instance != null
        val watchdogState = if (EvaWatchdog.isEnabled) "active" else "paused"

        val parts = mutableListOf<String>()
        parts.add("Boss, Eva JARVIS systems online hain.")
        parts.add("Second Brain mein $pendingCount pending follow-ups hain.")
        parts.add(
            if (alerts.isEmpty()) "Watchdog $watchdogState hai aur koi urgent alert pending nahi hai."
            else "Watchdog $watchdogState hai, ${alerts.size} alerts hain jinmein $criticalCount critical hain."
        )
        parts.add(
            if (screenReady) "Live Screen Co-Pilot aur Cross-App Control ready hain."
            else "Live Screen Co-Pilot ke liye Accessibility on karna baaki hai."
        )
        return parts.joinToString(" ")
    }
}
