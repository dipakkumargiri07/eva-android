package com.eva.assistant

import android.content.Context
import android.media.AudioManager
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

object EvaWakeWordEngine {
    @Volatile
    var isEnabled: Boolean = false
        private set

    private var recognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var appCtx: Context? = null
    private var onCommandCallback: ((String) -> Unit)? = null
    private var onWakeOnlyCallback: (() -> Unit)? = null
    private var armedUntilMs: Long = 0L

    private val wakeTriggers = listOf("hey eva", "hi eva", "ok eva", "hello eva", "hey iva", "suno eva")

    fun start(
        ctx: Context,
        onWakeOnly: () -> Unit,
        onCommand: (String) -> Unit
    ): Boolean {
        appCtx = ctx.applicationContext
        onWakeOnlyCallback = onWakeOnly
        onCommandCallback = onCommand

        if (!SpeechRecognizer.isRecognitionAvailable(ctx.applicationContext)) {
            return false
        }

        isEnabled = true
        mainHandler.post { startListeningInternal() }
        return true
    }

    fun stop() {
        isEnabled = false
        armedUntilMs = 0L
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post { destroyRecognizer() }
    }

    private fun startListeningInternal() {
        if (!isEnabled) return
        val ctx = appCtx ?: return

        // Avoid mic conflict during Meeting/Call recording
        if (EvaRecorderVault.isRecording) {
            scheduleRestart(3000L)
            return
        }

        destroyRecognizer()
        try {
            val sr = SpeechRecognizer.createSpeechRecognizer(ctx)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}

                override fun onError(error: Int) {
                    if (isEnabled) scheduleRestart(1200L)
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val heard = matches?.firstOrNull()?.trim() ?: ""
                    if (heard.isNotBlank()) {
                        handleHeardText(heard)
                    }
                    if (isEnabled) scheduleRestart(900L)
                }
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            sr.startListening(intent)
        } catch (_: Exception) {
            if (isEnabled) scheduleRestart(2500L)
        }
    }

    private fun handleHeardText(heard: String) {
        val low = heard.lowercase(Locale.US)
        val now = System.currentTimeMillis()

        // If already armed after "Hey Eva", treat this whole phrase as the command
        if (now <= armedUntilMs) {
            armedUntilMs = 0L
            onCommandCallback?.invoke(heard)
            return
        }

        val matchedTrigger = wakeTriggers.firstOrNull { low.contains(it) } ?: return
        val idx = low.indexOf(matchedTrigger)
        val trailing = heard.substring((idx + matchedTrigger.length).coerceAtMost(heard.length))
            .trim(',', '.', ' ', ':', '-')

        if (trailing.length >= 3) {
            onCommandCallback?.invoke(trailing)
        } else {
            armedUntilMs = now + 10_000L
            onWakeOnlyCallback?.invoke()
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({ startListeningInternal() }, delayMs)
    }

    private fun destroyRecognizer() {
        try { recognizer?.cancel() } catch (_: Exception) {}
        try { recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
    }
}
