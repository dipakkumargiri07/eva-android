package com.eva.assistant

import android.content.Context
import android.media.MediaPlayer
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

object EvaNeuralVoice {
    private const val VOICE = "hi-IN-SwaraNeural"
    private const val TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    private const val GEC_VER = "1-130.0.2849.68"

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private var player: MediaPlayer? = null

    fun stop() {
        try {
            player?.stop()
            player?.release()
        } catch (_: Exception) {}
        player = null
    }

    private fun generateSecMsGec(): String {
        val unixSec = System.currentTimeMillis() / 1000L
        var ticks = unixSec + 11644473600L
        ticks -= (ticks % 300L)
        val winTicks = ticks * 10000000L
        val raw = "${winTicks}${TOKEN}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02X".format(it) }
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun detectEmotionProsody(text: String): Pair<String, String> {
        val low = text.lowercase(Locale.US)
        return when {
            low.contains("sorry") || low.contains("fail") || low.contains("error") ||
            low.contains("nahi mila") || low.contains("alert") || low.contains("volatility") -> Pair("-4%", "-2Hz")
            text.contains("!") || low.contains("good morning") || low.contains("badhiya") ||
            low.contains("welcome") || low.contains("done boss") -> Pair("+8%", "+4Hz")
            text.contains("?") -> Pair("+3%", "+2Hz")
            else -> Pair("+4%", "+0Hz")
        }
    }

    fun speak(
        ctx: Context,
        text: String,
        onDone: () -> Unit = {},
        onFallback: () -> Unit
    ) {
        val clean = text.trim()
        if (clean.isBlank()) { onDone(); return }
        stop()

        val (rate, pitch) = detectEmotionProsody(clean)
        val connId = UUID.randomUUID().toString().replace("-", "")
        val gec = generateSecMsGec()
        val url = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1" +
            "?TrustedClientToken=$TOKEN&ConnectionId=$connId&Sec-MS-GEC=$gec&Sec-MS-GEC-Version=$GEC_VER"

        val req = Request.Builder()
            .url(url)
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36 Edg/130.0.0.0")
            .build()

        val audioOut = ByteArrayOutputStream()
        var handled = false

        client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val cfg = "Content-Type:application/json; charset=utf-8\r\nPath:speech.config\r\n\r\n" +
                    "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"}," +
                    "\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}"
                webSocket.send(cfg)

                val reqId = UUID.randomUUID().toString().replace("-", "")
                val ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='hi-IN'>" +
                    "<voice name='$VOICE'><prosody rate='$rate' pitch='$pitch'>${escapeXml(clean)}</prosody></voice></speak>"
                val msg = "X-RequestId:$reqId\r\nContent-Type:application/ssml+xml\r\nPath:ssml\r\n\r\n$ssml"
                webSocket.send(msg)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val arr = bytes.toByteArray()
                if (arr.size > 2) {
                    val headerLen = ((arr[0].toInt() and 0xFF) shl 8) or (arr[1].toInt() and 0xFF)
                    val start = 2 + headerLen
                    if (start < arr.size) audioOut.write(arr, start, arr.size - start)
                }
            }

            override fun onMessage(webSocket: WebSocket, textMsg: String) {
                if (textMsg.contains("Path:turn.end")) {
                    handled = true
                    webSocket.close(1000, "done")
                    val mp3 = audioOut.toByteArray()
                    if (mp3.isEmpty()) { onFallback(); return }
                    try {
                        val f = File(ctx.cacheDir, "eva_swara_out.mp3")
                        f.writeBytes(mp3)
                        stop()
                        player = MediaPlayer().apply {
                            setDataSource(f.absolutePath)
                            setOnCompletionListener { stop(); onDone() }
                            setOnErrorListener { _, _, _ -> stop(); onFallback(); true }
                            prepare()
                            start()
                        }
                    } catch (_: Exception) {
                        onFallback()
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!handled) { handled = true; onFallback() }
            }
        })
    }
}
