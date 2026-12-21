package com.eva.assistant

import android.app.AlertDialog
import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object EvaRecorderVault {
    @Volatile
    var isRecording: Boolean = false
        private set

    @Volatile
    var currentMode: String = "Meeting"
        private set

    private var recorder: MediaRecorder? = null
    private var currentFilePath: String? = null
    private var startTimeMs: Long = 0L
    private var player: MediaPlayer? = null

    fun startRecording(ctx: Context, mode: String = "Meeting"): Pair<Boolean, String> {
        if (isRecording) {
            return false to "$currentMode recording pehle se chal rahi hai Boss."
        }
        return try {
            val dir = File(ctx.getExternalFilesDir(null), "EvaRecordings")
            if (!dir.exists()) dir.mkdirs()

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val prefix = if (mode.equals("Call", ignoreCase = true)) "Call" else "Meeting"
            val outFile = File(dir, "${prefix}_$stamp.m4a")

            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(ctx)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            rec.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96000)
                setAudioSamplingRate(44100)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }

            recorder = rec
            currentFilePath = outFile.absolutePath
            currentMode = prefix
            startTimeMs = System.currentTimeMillis()
            isRecording = true

            true to outFile.absolutePath
        } catch (e: Exception) {
            cleanupRecorder()
            false to "Recording start nahi ho payi: ${e.message}"
        }
    }

    fun stopAndSave(ctx: Context, noteSummary: String = ""): Triple<Boolean, String, String> {
        if (!isRecording) {
            return Triple(false, "Abhi koi recording active nahi hai Boss.", "")
        }
        val path = currentFilePath ?: ""
        val mode = currentMode
        val durSec = ((System.currentTimeMillis() - startTimeMs) / 1000L).coerceAtLeast(1L)
        cleanupRecorder()

        val timeLabel = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
        val title = "$mode Recording ($timeLabel)"
        val body = if (noteSummary.isNotBlank()) {
            noteSummary.trim()
        } else {
            "Duration: ${durSec}s. Audio Vault mein save hai — aap kabhi bhi play karke sun sakte hain."
        }

        EvaMeetingNotes.addNote(ctx, title, body, path)
        try {
            EvaSecondBrain.saveMemory(
                ctx,
                "$title (${durSec}s) saved in Vault. $body",
                category = "followup",
                entity = mode
            )
        } catch (_: Exception) {}

        val msg = "$mode recording stop aur save kar di hai Boss. Total duration $durSec seconds. Aap Vault mein sun aur padh sakte hain."
        return Triple(true, msg, path)
    }

    private fun cleanupRecorder() {
        try { recorder?.stop() } catch (_: Exception) {}
        try { recorder?.reset() } catch (_: Exception) {}
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null
        currentFilePath = null
        isRecording = false
    }

    fun playAudio(ctx: Context, path: String, onDone: () -> Unit = {}) {
        stopPlayback()
        val f = File(path)
        if (!f.exists()) {
            Toast.makeText(ctx, "Audio file nahi mili", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            player = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                start()
                setOnCompletionListener {
                    stopPlayback()
                    onDone()
                }
            }
            Toast.makeText(ctx, "Playing recording...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(ctx, "Play error: ${e.message}", Toast.LENGTH_SHORT).show()
            stopPlayback()
        }
    }

    fun stopPlayback() {
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
    }

    fun showVaultDialog(ctx: Context) {
        val notes = EvaMeetingNotes.getAllNotes(ctx)
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 24, 36, 24)
        }

        if (notes.isEmpty()) {
            val emptyTv = TextView(ctx).apply {
                text = "Abhi koi Meeting ya Call recording save nahi hai.\n\nStart karne ke liye bolein: 'Meeting shuru' ya 'Call record karo'."
                textSize = 14f
            }
            container.addView(emptyTv)
        } else {
            for (obj in notes) {
                val title = obj.optString("title", "Note")
                val time = obj.optString("time", "")
                val content = obj.optString("content", "")
                val audio = obj.optString("audio", "")

                val card = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, 16, 0, 20)
                }

                val tv = TextView(ctx).apply {
                    text = "$title\n$time\n$content"
                    textSize = 14f
                }
                card.addView(tv)

                if (audio.isNotBlank() && File(audio).exists()) {
                    val btnRow = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                    }
                    val playBtn = Button(ctx).apply {
                        text = "Play Audio"
                        setOnClickListener { playAudio(ctx, audio) }
                    }
                    val stopBtn = Button(ctx).apply {
                        text = "Stop"
                        setOnClickListener { stopPlayback() }
                    }
                    btnRow.addView(playBtn)
                    btnRow.addView(stopBtn)
                    card.addView(btnRow)
                }

                container.addView(card)
            }
        }

        val scroll = ScrollView(ctx).apply { addView(container) }
        AlertDialog.Builder(ctx)
            .setTitle("Recordings & Notes Vault")
            .setView(scroll)
            .setOnDismissListener { stopPlayback() }
            .setNegativeButton("Close") { _, _ -> stopPlayback() }
            .show()
    }
}
