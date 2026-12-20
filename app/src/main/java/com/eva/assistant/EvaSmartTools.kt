package com.eva.assistant

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.annotation.SuppressLint
import android.location.Location
import android.location.LocationManager
import android.provider.CalendarContract
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object EvaSmartTools {
    private const val PREFS = "EvaPrefs"

    @SuppressLint("MissingPermission")
    private fun getLastLoc(ctx: Context): Location? {
        return try {
            val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = lm.getProviders(true)
            var best: Location? = null
            for (prov in providers) {
                val l = lm.getLastKnownLocation(prov) ?: continue
                if (best == null || l.accuracy < best.accuracy) best = l
            }
            best
        } catch (_: Exception) { null }
    }

    // --- 11. Location-Based Reminders ---
    fun savePlace(ctx: Context, name: String): String {
        val loc = getLastLoc(ctx) ?: return "Boss, GPS location nahi mil rahi. Location ON check karein."
        val key = name.trim().lowercase()
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val obj = try { JSONObject(p.getString("eva_places", "{}")) } catch (_: Exception) { JSONObject() }
        obj.put(key, JSONObject().put("lat", loc.latitude).put("lng", loc.longitude))
        p.edit().putString("eva_places", obj.toString()).apply()
        return "$name ki location save kar li hai Boss."
    }

    fun addLocationReminder(ctx: Context, place: String, task: String): String {
        val key = place.trim().lowercase()
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val places = try { JSONObject(p.getString("eva_places", "{}")) } catch (_: Exception) { JSONObject() }
        if (!places.has(key)) return "Boss, pehle '$place' ki location save karni hogi. Wahan jakar bolein: $place location save karo."
        val arr = try { JSONArray(p.getString("eva_loc_rems", "[]")) } catch (_: Exception) { JSONArray() }
        arr.put(JSONObject().put("place", key).put("task", task.trim()).put("triggered", false))
        p.edit().putString("eva_loc_rems", arr.toString()).apply()
        return "Theek hai Boss, $place pahunchte hi yaad dila dungi: $task"
    }

    fun checkLocationReminders(ctx: Context): String? {
        val loc = getLastLoc(ctx) ?: return null
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val places = try { JSONObject(p.getString("eva_places", "{}")) } catch (_: Exception) { return null }
        val arr = try { JSONArray(p.getString("eva_loc_rems", "[]")) } catch (_: Exception) { return null }
        var changed = false
        var hitMsg: String? = null
        val dist = FloatArray(1)
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            if (item.optBoolean("triggered")) continue
            val pl = places.optJSONObject(item.optString("place")) ?: continue
            Location.distanceBetween(loc.latitude, loc.longitude, pl.optDouble("lat"), pl.optDouble("lng"), dist)
            if (dist[0] <= 180f) {
                item.put("triggered", true)
                changed = true
                hitMsg = "Boss, aap ${item.optString("place")} pahunch gaye hain. Yaad rakhna: ${item.optString("task")}"
                break
            }
        }
        if (changed) p.edit().putString("eva_loc_rems", arr.toString()).apply()
        return hitMsg
    }

    // --- 12. Smart Clipboard Assistant ---
    fun getClipboardText(ctx: Context): String {
        return try {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim() ?: ""
        } catch (_: Exception) { "" }
    }

    // --- 15. Google Calendar & Meeting Sync ---
    fun addCalendarEvent(ctx: Context, title: String, hour: Int, minute: Int): Boolean {
        return try {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                set(Calendar.MINUTE, minute.coerceIn(0, 59))
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, title.ifBlank { "Eva Meeting" })
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, cal.timeInMillis)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, cal.timeInMillis + 60 * 60 * 1000L)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
            true
        } catch (_: Exception) { false }
    }

    // --- 16. Quick WhatsApp Templates ---
    fun getTemplates(ctx: Context): MutableMap<String, String> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = p.getString("eva_wa_templates", "") ?: ""
        val map = linkedMapOf(
            "meeting" to "Abhi meeting mein hoon, thodi der mein call karta hoon.",
            "report" to "Morning report bhej di hai, please check kar lijiye.",
            "busy" to "Abhi thoda busy hoon, free hote hi reply karta hoon."
        )
        if (raw.isNotBlank()) {
            try {
                val obj = JSONObject(raw)
                obj.keys().forEach { k -> map[k] = obj.optString(k) }
            } catch (_: Exception) {}
        }
        return map
    }

    fun saveTemplate(ctx: Context, key: String, message: String) {
        val map = getTemplates(ctx)
        map[key.trim().lowercase()] = message.trim()
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("eva_wa_templates", obj.toString()).apply()
    }

    fun findTemplate(ctx: Context, query: String): String? {
        val q = query.lowercase()
        return getTemplates(ctx).entries.firstOrNull { q.contains(it.key) }?.value
    }
}
