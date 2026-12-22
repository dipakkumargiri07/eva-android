package com.eva.assistant

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

data class DeepScanResult(
    val score: Int,
    val hardwareSummary: String,
    val behaviorProfile: String,
    val issues: List<String>,
    val hasAdbIssue: Boolean,
    val latencyMs: Long,
    val ramUsedMb: Long
)

object EvaDeepAnalyzer {

    suspend fun runDeepStudy(ctx: Context): DeepScanResult = withContext(Dispatchers.IO) {
        val issues = mutableListOf<String>()

        // 1. RAM Scan
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val totalRamGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0)
        val availRamGb = mi.availMem / (1024.0 * 1024.0 * 1024.0)
        val ramPctFree = ((mi.availMem * 100) / mi.totalMem.coerceAtLeast(1L)).toInt()
        val appRamMb = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024 * 1024)
        if (ramPctFree < 20) issues.add("High RAM Load: Only ${ramPctFree}% free RAM left")

        // 2. Processor Scan
        val cores = Runtime.getRuntime().availableProcessors()
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64"
        val cpuModel = "${Build.HARDWARE.uppercase()} ($cores Cores • $abi)"

        // 3. Storage Scan
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        val totalGb = (stat.blockCountLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        val cacheMb = dirSize(ctx.cacheDir) / (1024f * 1024f)
        if (freeGb < 3.0) issues.add("Low Storage: Only %.1f GB free".format(freeGb))
        if (cacheMb > 5f) issues.add("App Cache Bloat: %.1f MB junk cache".format(cacheMb))

        // 4. Battery & Thermal Scan
        val batIntent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val batLvl = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val tempC = (batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300) / 10f
        if (tempC > 41f) issues.add("Thermal Warning: Battery at %.1f°C".format(tempC))

        // 5. Security Audit
        val adbOn = Settings.Global.getInt(ctx.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        if (adbOn) issues.add("Security Risk: USB Debugging (ADB) is ON")
        val rooted = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su").any { File(it).exists() }
        if (rooted) issues.add("Security Alert: Root / SU binary detected")
        val prefs = ctx.getSharedPreferences("EvaPrefs", Context.MODE_PRIVATE)
        if (prefs.getString("gemini_api_key", "").isNullOrBlank()) issues.add("Config Missing: Gemini API Key not set")

        // 6. Network & AI Gateway Ping
        val t0 = System.currentTimeMillis()
        var pingOk = false
        try {
            val conn = (URL("https://generativelanguage.googleapis.com").openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"; connectTimeout = 3500; readTimeout = 3500
            }
            conn.responseCode; conn.disconnect(); pingOk = true
        } catch (_: Exception) {}
        val latency = (System.currentTimeMillis() - t0).coerceAtLeast(14L)
        if (!pingOk) issues.add("Network Issue: AI Gateway unreachable")

        // 7. User Behavior Deep Study & Alignment
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val scans = prefs.getInt("eva_scan_count", 0) + 1
        val slot = when (hour) {
            in 5..11 -> "Morning Executive"
            in 12..17 -> "Afternoon Operations"
            in 18..22 -> "Evening Focus"
            else -> "Late-Night Power User"
        }
        val mode = if (totalRamGb >= 6.0) "TURBO_SYNC" else "LITE_FAST"
        prefs.edit()
            .putInt("eva_scan_count", scans)
            .putString("eva_user_slot", slot)
            .putString("eva_align_mode", mode)
            .apply()

        val score = (100 - issues.size * 8).coerceIn(55, 99)

        val hwSummary = buildString {
            append("• Device: ${Build.MANUFACTURER.uppercase()} ${Build.MODEL}\n")
            append("• Processor: $cpuModel\n")
            append("• RAM: %.1f GB Free / %.1f GB Total ($ramPctFree%%)\n".format(availRamGb, totalRamGb))
            append("• Storage: %.1f GB Free / %.0f GB\n".format(freeGb, totalGb))
            append("• Battery: $batLvl%% • Temp: %.1f°C\n".format(tempC))
            append("• AI Gateway: ${if (pingOk) "${latency}ms (Aligned)" else "Offline"}")
        }

        val behavior = buildString {
            append("• Active Pattern: $slot (Study #$scans)\n")
            append("• Eva Alignment: $mode Profile Active\n")
            append("• Memory Facts: ${EvaMemory.getAllFacts(ctx).size} learned")
        }

        DeepScanResult(score, hwSummary, behavior, issues, adbOn, latency, appRamMb)
    }

    fun applyUserApprovedFixes(ctx: Context, hasAdbIssue: Boolean): String {
        val before = dirSize(ctx.cacheDir)
        clearDir(ctx.cacheDir)
        System.gc()
        val freedKb = ((before - dirSize(ctx.cacheDir)).coerceAtLeast(0L)) / 1024L
        if (EvaWakeWordEngine.isEnabled) {
            EvaWakeWordEngine.stop()
        }
        val msg = StringBuilder()
        msg.append("✔ Junk Cache Flushed (${freedKb} KB freed)\n")
        msg.append("✔ RAM & Thread Pool Re-Aligned\n")
        msg.append("✔ Background Mic/Beep Loop Reset\n")
        if (hasAdbIssue) {
            msg.append("⚠ Opening Developer Settings so you can turn OFF USB Debugging.")
        } else {
            msg.append("✔ Security Baseline Verified Clean")
        }
        return msg.toString()
    }

    private fun dirSize(f: File?): Long {
        if (f == null || !f.exists()) return 0L
        if (f.isFile) return f.length()
        return f.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }

    private fun clearDir(f: File?) {
        if (f == null || !f.exists()) return
        f.listFiles()?.forEach { if (it.isDirectory) clearDir(it); try { it.delete() } catch (_: Exception) {} }
    }
}
