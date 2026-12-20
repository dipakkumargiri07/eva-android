package com.eva.assistant

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object EvaMeetingNotes {
    private const val PREFS = "EvaPrefs"
    private const val KEY_LIST = "eva_notes_v2"
    private var recorder: MediaRecorder? = null
    private var currentFilePath: String? = null

    fun addNote(ctx: Context, title: String, content: String, audioPath: String = "") {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = try { JSONArray(p.getString(KEY_LIST, "[]")) } catch (_: Exception) { JSONArray() }
        val time = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
        val obj = JSONObject().put("title", title).put("time", time)
            .put("content", content.trim()).put("audio", audioPath)
        val updated = JSONArray().put(obj)
        for (i in 0 until arr.length().coerceAtMost(29)) updated.put(arr.get(i))
        p.edit().putString(KEY_LIST, updated.toString()).apply()
    }

    fun updateLatestNote(ctx: Context, newContent: String) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = try { JSONArray(p.getString(KEY_LIST, "[]")) } catch (_: Exception) { return }
        if (arr.length() == 0) return
        arr.getJSONObject(0).put("content", newContent.trim())
        p.edit().putString(KEY_LIST, arr.toString()).apply()
    }

    fun getAllNotes(ctx: Context): List<JSONObject> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val list = mutableListOf<JSONObject>()
        try {
            val arr = JSONArray(p.getString(KEY_LIST, "[]"))
            for (i in 0 until arr.length()) list.add(arr.getJSONObject(i))
        } catch (_: Exception) {}
        return list
    }

    fun getFormattedAllText(ctx: Context): String {
        val list = getAllNotes(ctx)
        if (list.isEmpty()) return "Abhi koi note ya meeting record save nahi hai Boss."
        return list.mapIndexed { idx, o ->
            val audioInfo = if (o.optString("audio").isNotBlank()) "\nAudio: ${o.optString("audio")}" else ""
            "${idx + 1}. [${o.optString("time")}] ${o.optString("title")}\n${o.optString("content")}$audioInfo"
        }.joinToString("\n\n--------------------\n\n")
    }

    fun readAloudSummary(ctx: Context): String {
        val list = getAllNotes(ctx)
        if (list.isEmpty()) return EvaHelpers.readNotes(ctx)
        return list.take(3).joinToString(". Agla note: ") {
            "${it.optString("title")}: ${it.optString("content").take(140)}"
        }
    }

    fun clearAll(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_LIST).remove("eva_notes").apply()
    }

    @Suppress("DEPRECATION")
    fun startAudio(ctx: Context): String? {
        stopAudio()
        return try {
            val dir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "EvaRecordings")
            if (!dir.exists()) dir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val file = File(dir, "Meeting_$stamp.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(ctx) else MediaRecorder()
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(96000)
            mr.setAudioSamplingRate(44100)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            currentFilePath = file.absolutePath
            currentFilePath
        } catch (_: Exception) { recorder = null; currentFilePath = null; null }
    }

    fun stopAudio(): String? {
        val path = currentFilePath
        try { recorder?.stop() } catch (_: Exception) {}
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null; currentFilePath = null
        return path
    }
}
