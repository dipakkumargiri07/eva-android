package com.eva.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object EvaMemoryManager {
    private const val PREFS = "EvaMemoryPrefs"
    private const val KEY_MEM = "long_term_memories"

    fun saveMemory(ctx: Context, fact: String, isCore: Boolean = false): String {
        val clean = fact.trim()
        if (clean.isBlank()) return "Kya yaad rakhna hai clear nahi hua Boss."
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString(KEY_MEM, "[]") ?: "[]")

        // Duplicate check
        for (i in 0 until arr.length()) {
            if (arr.getJSONObject(i).optString("text").equals(clean, true)) {
                return "Yeh baat mujhe pehle se yaad hai Boss."
            }
        }
        val obj = JSONObject().apply {
            put("text", clean)
            put("core", isCore)
            put("date", SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date()))
        }
        arr.put(obj)
        prefs.edit().putString(KEY_MEM, arr.toString()).apply()
        return "Yaad rakh liya Boss: $clean"
    }

    fun getPromptContext(ctx: Context, userQuery: String): String {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString(KEY_MEM, "[]") ?: "[]")
        if (arr.length() == 0) return ""

        val words = userQuery.lowercase(Locale.US).split(Regex("\\s+")).filter { it.length > 3 }
        val coreList = mutableListOf<String>()
        val matchedList = mutableListOf<String>()

        for (i in arr.length() - 1 downTo 0) {
            val o = arr.getJSONObject(i)
            val txt = o.optString("text")
            if (o.optBoolean("core", false) && coreList.size < 25) {
                coreList.add(txt)
            } else if (words.any { txt.lowercase(Locale.US).contains(it) } && matchedList.size < 8) {
                matchedList.add(txt)
            }
        }
        val combined = (coreList + matchedList).distinct()
        return if (combined.isEmpty()) "" else "User Memory:\n- " + combined.joinToString("\n- ")
    }

    fun listMemories(ctx: Context): String {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString(KEY_MEM, "[]") ?: "[]")
        if (arr.length() == 0) return "Boss, abhi meri memory mein koi saved baat nahi hai."
        val items = mutableListOf<String>()
        val start = (arr.length() - 5).coerceAtLeast(0)
        for (i in arr.length() - 1 downTo start) {
            items.add(arr.getJSONObject(i).optString("text"))
        }
        return "Boss, total ${arr.length()} baatein yaad hain. Latest: ${items.joinToString("; ")}"
    }

    fun forgetMemory(ctx: Context, keyword: String): String {
        val q = keyword.trim().lowercase(Locale.US)
        if (q.isBlank()) return "Kaunsi baat bhoolni hai Boss?"
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString(KEY_MEM, "[]") ?: "[]")
        val kept = JSONArray()
        var removed = 0
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("text").lowercase(Locale.US).contains(q)) removed++ else kept.put(o)
        }
        prefs.edit().putString(KEY_MEM, kept.toString()).apply()
        return if (removed > 0) "Done Boss, $removed matching memory delete kar di hai."
        else "Is naam se koi saved memory nahi mili Boss."
    }
}
