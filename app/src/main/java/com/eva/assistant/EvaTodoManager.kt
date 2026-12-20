package com.eva.assistant

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object EvaSpeechBridge {
    var onSpeak: ((String) -> Unit)? = null
}

object EvaTodoManager {
    private const val PREFS = "EvaPrefs"
    private const val KEY = "eva_todo_list"

    fun addTask(ctx: Context, task: String, hour: Int = -1, minute: Int = 0): String {
        val clean = task.trim()
        if (clean.isBlank()) return "Kya task add karna hai Boss?"
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = try { JSONArray(p.getString(KEY, "[]")) } catch (_: Exception) { JSONArray() }
        val id = (System.currentTimeMillis() % 100000).toInt()
        var timeLabel = "No timer"
        var triggerAt = 0L

        if (hour in 0..23) {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            triggerAt = cal.timeInMillis
            timeLabel = SimpleDateFormat("hh:mm a, dd MMM", Locale.getDefault()).format(Date(triggerAt))
            scheduleReminder(ctx, id, clean, triggerAt)
        }

        val obj = JSONObject().put("id", id).put("task", clean).put("time", timeLabel).put("done", false)
        val updated = JSONArray().put(obj)
        for (i in 0 until arr.length().coerceAtMost(39)) updated.put(arr.get(i))
        p.edit().putString(KEY, updated.toString()).apply()

        return if (triggerAt > 0L) "To-do add kar diya Boss, $timeLabel par yaad dila dungi."
        else "To-do list mein add kar diya Boss."
    }

    private fun scheduleReminder(ctx: Context, id: Int, task: String, triggerAtMs: Long) {
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(ctx, EvaTodoReceiver::class.java).putExtra("task", task).putExtra("id", id)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
            val pi = PendingIntent.getBroadcast(ctx, id, intent, flags)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }
        } catch (_: Exception) {}
    }

    fun getAll(ctx: Context): List<JSONObject> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = try { JSONArray(p.getString(KEY, "[]")) } catch (_: Exception) { return emptyList() }
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    fun getFormatted(ctx: Context): String {
        val list = getAll(ctx)
        if (list.isEmpty()) return "Boss, aapki To-Do list abhi khali hai."
        return list.mapIndexed { idx, o ->
            val mark = if (o.optBoolean("done")) "[DONE]" else "[PENDING]"
            "${idx + 1}. $mark ${o.optString("task")} (${o.optString("time")})"
        }.joinToString("\n\n")
    }

    fun readAloud(ctx: Context): String {
        val pending = getAll(ctx).filter { !it.optBoolean("done") }
        if (pending.isEmpty()) return "Boss, abhi koi pending to-do task nahi hai."
        return "Aapke pending tasks hain: " + pending.take(4).joinToString(". Agla: ") {
            "${it.optString("task")} (${it.optString("time")})"
        }
    }

    fun clearAll(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
