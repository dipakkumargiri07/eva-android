package com.eva.assistant

import android.content.Context
import org.json.JSONArray

object EvaMemory {
    private const val PREFS = "EvaPrefs"
    private const val KEY = "eva_learned_memory"

    fun addFact(ctx: Context, fact: String) {
        val clean = fact.trim()
        if (clean.length < 4) return
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = try { JSONArray(p.getString(KEY, "[]")) } catch (_: Exception) { JSONArray() }
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val item = arr.optString(i, "").trim()
            if (item.isNotEmpty() && !item.equals(clean, ignoreCase = true)) list.add(item)
        }
        list.add(0, clean)
        val out = JSONArray()
        list.take(30).forEach { out.put(it) }
        p.edit().putString(KEY, out.toString()).apply()
    }

    fun getAllFacts(ctx: Context): List<String> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = try { JSONArray(p.getString(KEY, "[]")) } catch (_: Exception) { return emptyList() }
        return (0 until arr.length()).mapNotNull { arr.optString(it, "").takeIf { s -> s.isNotBlank() } }
    }

    fun getPromptBlock(ctx: Context): String {
        val facts = getAllFacts(ctx)
        if (facts.isEmpty()) return ""
        return "\nLearned facts & preferences about Boss (use these to improve answers):\n" +
            facts.joinToString("\n") { "- $it" }
    }

    fun clearAll(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
