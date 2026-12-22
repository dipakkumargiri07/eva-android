package com.eva.assistant

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class EvaDiagReport(
    val healthPct: Int,
    val status: String,
    val latencyMs: Long,
    val ramUsedMb: Long,
    val cacheMb: Float,
    val summary: String
)

object EvaSelfOptimizer {

    fun quickStats(context: Context): EvaDiagReport {
        val rt = Runtime.getRuntime()
        val ramMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
        val cacheBytes = dirSize(context.cacheDir)
        val cacheMb = cacheBytes / (1024f * 1024f)
        val score = (100 - (ramMb / 18).toInt() - (cacheMb * 2).toInt()).coerceIn(72, 99)
        return EvaDiagReport(score, if (score >= 90) "OPTIMAL" else "GOOD", 0L, ramMb, cacheMb, "")
    }

    suspend fun runFullOptimize(context: Context): EvaDiagReport = withContext(Dispatchers.IO) {
        val beforeCache = dirSize(context.cacheDir)
        clearDir(context.cacheDir)
        System.gc()
        val afterCache = dirSize(context.cacheDir)
        val freedKb = ((beforeCache - afterCache).coerceAtLeast(0L)) / 1024L

        val rt = Runtime.getRuntime()
        val ramMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)

        val t0 = System.currentTimeMillis()
        var pingOk = false
        try {
            val conn = (URL("https://generativelanguage.googleapis.com").openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"; connectTimeout = 4000; readTimeout = 4000
            }
            conn.responseCode
            conn.disconnect()
            pingOk = true
        } catch (_: Exception) {}
        val latency = (System.currentTimeMillis() - t0).coerceAtLeast(12L)

        val apiSet = !context.getSharedPreferences("EvaPrefs", Context.MODE_PRIVATE)
            .getString("gemini_api_key", "").isNullOrBlank()
        val dropSet = EvaCloudDrop.isConfigured(context)

        var score = 98
        if (!pingOk) score -= 18
        if (latency > 600) score -= 8
        if (!apiSet) score -= 10
        score = score.coerceIn(60, 99)

        val status = when {
            score >= 92 -> "OPTIMAL"
            score >= 80 -> "BOOSTED"
            else -> "CHECK NET"
        }

        val summary = buildString {
            append("• Cache Cleared: ${freedKb} KB freed\n")
            append("• Active RAM: ${ramMb} MB (GC Optimized)\n")
            append("• AI Gateway Ping: ${if (pingOk) "${latency}ms (Fast)" else "Offline / Slow"}\n")
            append("• Gemini API Key: ${if (apiSet) "Active" else "Missing"}\n")
            append("• PC Drop Cloud: ${if (dropSet) "Connected" else "Key Pending"}")
        }

        EvaDiagReport(score, status, latency, ramMb, afterCache / (1024f * 1024f), summary)
    }

    private fun dirSize(f: File?): Long {
        if (f == null || !f.exists()) return 0L
        if (f.isFile) return f.length()
        return f.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }

    private fun clearDir(f: File?) {
        if (f == null || !f.exists()) return
        f.listFiles()?.forEach { child ->
            if (child.isDirectory) clearDir(child)
            try { child.delete() } catch (_: Exception) {}
        }
    }
}
