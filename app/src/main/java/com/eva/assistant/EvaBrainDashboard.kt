package com.eva.assistant

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object EvaBrainDashboard {

    fun createDashboardButton(ctx: Context): Button {
        return Button(ctx).apply {
            text = "Second Brain & JSON Backup"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1E3A5F"))
            setPadding(24, 20, 24, 20)
            setOnClickListener { showDashboard(ctx) }
        }
    }

    fun showDashboard(ctx: Context) {
        val pending = try { EvaSecondBrain.getPendingFollowUps(ctx, 30) } catch (_: Exception) { emptyList() }
        val alerts = try { EvaWatchdog.getRecentAlerts(15) } catch (_: Exception) { emptyList() }
        val notes = try { EvaMeetingNotes.getAllNotes(ctx) } catch (_: Exception) { emptyList() }

        val sb = StringBuilder()
        sb.append("=== PENDING FOLLOW-UPS (${pending.size}) ===\n")
        if (pending.isEmpty()) {
            sb.append("Koi pending follow-up nahi hai.\n")
        } else {
            pending.forEachIndexed { i, item ->
                sb.append("${i + 1}. ${item.content}\n")
            }
        }

        sb.append("\n=== WATCHDOG ALERTS (${alerts.size}) ===\n")
        if (alerts.isEmpty()) {
            sb.append("Koi recent urgent alert nahi hai.\n")
        } else {
            alerts.forEachIndexed { i, a ->
                sb.append("${i + 1}. [${a.priority} | ${a.appName}] ${a.sender}: ${a.message}\n")
            }
        }

        sb.append("\n=== RECORDINGS & NOTES (${notes.size}) ===\n")
        if (notes.isEmpty()) {
            sb.append("Koi saved note nahi hai.\n")
        } else {
            notes.take(10).forEachIndexed { i, n ->
                sb.append("${i + 1}. ${n.optString("title", "Note")} (${n.optString("time", "")})\n")
            }
        }

        val tv = TextView(ctx).apply {
            text = sb.toString()
            textSize = 13.5f
            setPadding(36, 24, 36, 24)
        }
        val scroll = ScrollView(ctx).apply { addView(tv) }

        AlertDialog.Builder(ctx)
            .setTitle("Eva Second Brain Dashboard")
            .setView(scroll)
            .setPositiveButton("Export JSON") { _, _ ->
                val (ok, msg) = exportBackupJson(ctx)
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                if (ok) shareBackupText(ctx, buildBackupJson(ctx))
            }
            .setNeutralButton("Restore Backup") { _, _ ->
                val (_, msg) = restoreLatestBackup(ctx)
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    fun buildBackupJson(ctx: Context): String {
        val root = JSONObject()
        root.put("exported_at", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))

        val followArr = JSONArray()
        try {
            EvaSecondBrain.getPendingFollowUps(ctx, 100).forEach { m ->
                followArr.put(JSONObject().put("content", m.content))
            }
        } catch (_: Exception) {}
        root.put("followups", followArr)

        val alertArr = JSONArray()
        try {
            EvaWatchdog.getRecentAlerts(30).forEach { a ->
                alertArr.put(
                    JSONObject()
                        .put("app", a.appName)
                        .put("sender", a.sender)
                        .put("priority", a.priority)
                        .put("message", a.message)
                )
            }
        } catch (_: Exception) {}
        root.put("watchdog_alerts", alertArr)

        val notesArr = JSONArray()
        try {
            EvaMeetingNotes.getAllNotes(ctx).forEach { n -> notesArr.put(n) }
        } catch (_: Exception) {}
        root.put("notes", notesArr)

        return root.toString(2)
    }

    fun exportBackupJson(ctx: Context): Pair<Boolean, String> {
        return try {
            val dir = File(ctx.getExternalFilesDir(null), "EvaBackups")
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, "Eva_SecondBrain_Backup.json")
            outFile.writeText(buildBackupJson(ctx))
            true to "Backup save ho gaya: ${outFile.name}"
        } catch (e: Exception) {
            false to "Backup error: ${e.message}"
        }
    }

    fun restoreLatestBackup(ctx: Context): Pair<Boolean, String> {
        return try {
            val file = File(File(ctx.getExternalFilesDir(null), "EvaBackups"), "Eva_SecondBrain_Backup.json")
            if (!file.exists()) {
                return false to "Koi purana JSON backup file nahi mila."
            }
            val root = JSONObject(file.readText())
            val arr = root.optJSONArray("followups") ?: JSONArray()
            var count = 0
            for (i in 0 until arr.length()) {
                val content = arr.optJSONObject(i)?.optString("content", "")?.trim() ?: ""
                if (content.isNotBlank()) {
                    EvaSecondBrain.saveMemory(ctx, content, category = "followup", entity = "Restored")
                    count++
                }
            }
            true to "$count follow-ups backup se restore ho gaye Boss."
        } catch (e: Exception) {
            false to "Restore error: ${e.message}"
        }
    }

    private fun shareBackupText(ctx: Context, jsonText: String) {
        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Eva Second Brain JSON Backup")
                putExtra(Intent.EXTRA_TEXT, jsonText)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(Intent.createChooser(sendIntent, "Share Eva Backup"))
        } catch (_: Exception) {}
    }
}
