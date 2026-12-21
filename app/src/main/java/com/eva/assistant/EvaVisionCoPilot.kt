package com.eva.assistant

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object EvaVisionCoPilot {

    fun analyzeLiveScreenImage(
        ctx: Context,
        userQuestion: String,
        onResult: (String) -> Unit
    ) {
        val prefs = ctx.getSharedPreferences("EvaPrefs", Context.MODE_PRIVATE)
        val apiKey = prefs.getString("gemini_api_key", null)
            ?: prefs.getString("api_key", null)
            ?: prefs.getString("geminiKey", "")
            ?: ""

        if (apiKey.isBlank()) {
            onResult("Boss, Gemini API key set nahi hai.")
            return
        }

        EvaAccessibilityService.captureScreen(ctx, true) { bmp, _ ->
            if (bmp == null) {
                onResult("Boss, screen capture nahi ho payi. Ek baar Accessibility permission check kar lein.")
                return@captureScreen
            }

            CoroutineScope(Dispatchers.IO).launch {
                val reply = callGeminiVision(apiKey, bmp, userQuestion)
                withContext(Dispatchers.Main) {
                    onResult(reply)
                }
            }
        }
    }

    private fun callGeminiVision(apiKey: String, bitmap: Bitmap, userQuestion: String): String {
        val scaled = scaleBitmap(bitmap, 1024)
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 75, baos)
        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

        val promptText = "You are Eva Vision Co-Pilot. Look at this mobile screen image (could be a photo, scanned PDF, handwritten register, WhatsApp notice, or chart). User request: '$userQuestion'. Give a crisp, accurate 3-4 line Hinglish summary with exact numbers, key points, or risks visible in the image."

        val parts = JSONArray()
            .put(JSONObject().put("text", promptText))
            .put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", b64)
                )
            )

        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("temperature", 0.2))
            .toString()

        for (model in listOf("gemini-3.5-flash-lite", "gemini-3.8-flash")) {
            try {
                val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                    connectTimeout = 10000
                    readTimeout = 15000
                }
                OutputStreamWriter(conn.outputStream).use { it.write(body) }
                if (conn.responseCode in 200..299) {
                    val json = JSONObject(conn.inputStream.bufferedReader().readText())
                    val text = json.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text", "")
                        ?.trim() ?: ""
                    if (text.isNotEmpty()) return text
                }
            } catch (_: Exception) {}
        }
        return "Boss, image analyze karte waqt network ya API issue aa gaya. Ek baar dubara try karein."
    }

    private fun scaleBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(src, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
    }
}
