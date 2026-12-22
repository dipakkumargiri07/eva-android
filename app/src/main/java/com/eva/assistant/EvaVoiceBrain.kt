package com.eva.assistant

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object EvaVoiceBrain {
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    fun init(ctx: Context) {
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { st ->
            if (st == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale("hi", "IN"))
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) tts?.setLanguage(Locale.US)
                tts?.setSpeechRate(1.02f)
                ttsReady = true
            }
        }
        EvaSpeechBridge.onSpeak = { speak(it) }
    }

    fun speak(text: String) {
        if (!ttsReady || text.isBlank()) return
        val clean = text.replace("*", "").replace("#", "").replace("`", "").take(450)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "eva_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() { tts?.stop() }

    fun askEva(ctx: Context, rawQuery: String, onReply: (String) -> Unit) {
        init(ctx)
        val q = rawQuery.trim()
        val low = q.lowercase(Locale.ROOT)
        val local = when {
            low.contains("time") || low.contains("samay") || low.contains("kitne baje") ->
                "Abhi ${SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())} baj rahe hain Boss."
            low.contains("battery") || low.contains("ram") || low.contains("health") -> {
                val s = EvaDeepAnalyzer.getLiveSnapshot(ctx)
                "System health ${s.score}% hai. ${s.ramSub}, battery ${s.batPct}% aur temp ${s.tempC}°C hai."
            }
            low.contains("whatsapp") -> openApp(ctx, "com.whatsapp", "WhatsApp open kar rahi hoon Boss.")
            low.contains("youtube") -> openApp(ctx, "com.google.android.youtube", "YouTube open kar rahi hoon.")
            low.contains("chrome") -> openApp(ctx, "com.android.chrome", "Chrome open kar rahi hoon.")
            low.contains("setting") -> {
                ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "Settings open kar di hai."
            }
            else -> null
        }
        if (local != null) { onReply(local); speak(local); return }

        val key = ctx.getSharedPreferences("EvaPrefs", Context.MODE_PRIVATE).getString("gemini_api_key", "")?.trim() ?: ""
        if (key.isBlank()) {
            val m = "Boss, pehle Eva app ke API Gateway mein Gemini API Key save karein."
            onReply(m); speak(m); return
        }
        CoroutineScope(Dispatchers.IO).launch {
            val ans = queryGemini(key, q)
            withContext(Dispatchers.Main) { onReply(ans); speak(ans) }
        }
    }

    private fun openApp(ctx: Context, pkg: String, msg: String): String {
        val it = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return "Yeh app install nahi hai Boss."
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(it); return msg
    }

    private fun queryGemini(apiKey: String, prompt: String): String {
        val body = JSONObject().put("contents", JSONArray().put(
            JSONObject().put("role", "user").put("parts", JSONArray().put(
                JSONObject().put("text", "You are Eva AI, Dipak's crisp assistant. Reply in natural Hinglish in max 3 short sentences.\n\nUser: $prompt")
            ))
        )).toString()
        var err = "Network ya API Key check karein."
        for (m in listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-1.5-flash")) {
            try {
                val c = (URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; setRequestProperty("Content-Type", "application/json"); doOutput = true; connectTimeout = 10000; readTimeout = 15000
                }
                OutputStreamWriter(c.outputStream).use { it.write(body) }
                if (c.responseCode in 200..299) {
                    val t = JSONObject(c.inputStream.bufferedReader().readText()).optJSONArray("candidates")?.optJSONObject(0)
                        ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text", "")?.trim()
                    if (!t.isNullOrBlank()) return t
                } else err = "API Error ${c.responseCode}"
            } catch (e: Exception) { err = e.localizedMessage ?: "Offline" }
        }
        return "Eva connect nahi ho payi: $err"
    }
}
