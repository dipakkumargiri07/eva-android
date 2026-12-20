package com.eva.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

object EvaHelpers {

    fun applyBestNeuralVoice(tts: TextToSpeech?) {
        if (tts == null) return
        tts.language = Locale("en", "IN")
        tts.setPitch(1.12f)
        tts.setSpeechRate(1.05f)
        try {
            val voices = tts.voices ?: return
            val preferred = listOf("en-in-x-ena-network", "en-in-x-enc-network", "en-in-x-end-network", "hi-in-x-hia-network", "hi-in-x-hid-network", "en-in-x-ena-local", "hi-in-x-hia-local")
            val best = preferred.firstNotNullOfOrNull { target ->
                voices.firstOrNull { it.name.equals(target, true) || it.name.contains(target, true) }
            } ?: voices.firstOrNull {
                it.locale.country.equals("IN", true) && !it.name.contains("ene", true) && !it.name.contains("end-male", true)
            }
            if (best != null) tts.voice = best
        } catch (_: Exception) {}
    }

    @SuppressLint("MissingPermission")
    fun getBestLocation(ctx: Context): Location? {
        val fine = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
            try {
                val loc = lm.getLastKnownLocation(p)
                if (loc != null && (best == null || loc.accuracy < best.accuracy)) best = loc
            } catch (_: Exception) {}
        }
        return best
    }

    fun fetchWeatherSync(ctx: Context): String {
        val loc = getBestLocation(ctx)
        val lat = loc?.latitude ?: 23.2599
        val lon = loc?.longitude ?: 77.4126
        return try {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,weather_code"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000; readTimeout = 4000
            }
            val cur = JSONObject(conn.inputStream.bufferedReader().readText()).getJSONObject("current")
            val temp = cur.optDouble("temperature_2m", 0.0).toInt()
            val hum = cur.optInt("relative_humidity_2m", 0)
            val code = cur.optInt("weather_code", 0)
            val desc = when (code) {
                0 -> "aasman bilkul saaf hai"
                in 1..3 -> "halke baadal hain"
                in 45..48 -> "kohra hai"
                in 51..67 -> "baarish ho rahi hai"
                in 80..99 -> "tez baarish ya toofan ke aasaar hain"
                else -> "mausam normal hai"
            }
            "Boss, abhi temperature $temp degree hai, humidity $hum percent hai, aur $desc."
        } catch (_: Exception) {
            "Boss, weather server se connect nahi ho paya."
        }
    }

    fun openWhatsApp(ctx: Context, rawPhone: String, msg: String) {
        var digits = rawPhone.replace(Regex("[^0-9]"), "")
        if (digits.length == 10) digits = "91$digits"
        val q = URLEncoder.encode(msg, "UTF-8")
        val uri = Uri.parse("https://api.whatsapp.com/send?phone=$digits&text=$q")
        WhatsAppAutoSender.arm()
        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun setRingerMode(ctx: Context, mode: String): String {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return try {
            when (mode) {
                "silent" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !nm.isNotificationPolicyAccessGranted) {
                        am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                        "Phone vibrate par kar diya Boss, silent ke liye DND access chahiye."
                    } else {
                        am.ringerMode = AudioManager.RINGER_MODE_SILENT
                        "Phone silent kar diya Boss."
                    }
                }
                "vibrate" -> { am.ringerMode = AudioManager.RINGER_MODE_VIBRATE; "Phone vibrate mode par hai Boss." }
                else -> { am.ringerMode = AudioManager.RINGER_MODE_NORMAL; "Phone normal ring mode par kar diya Boss." }
            }
        } catch (_: Exception) { "Sound mode change nahi ho paya Boss." }
    }

    fun saveNote(ctx: Context, note: String) {
        val p = ctx.getSharedPreferences("EvaPrefs", Context.MODE_PRIVATE)
        val old = p.getString("eva_notes", "") ?: ""
        val updated = if (old.isBlank()) note else "$old || $note"
        p.edit().putString("eva_notes", updated).apply()
    }

    fun readNotes(ctx: Context): String {
        val n = ctx.getSharedPreferences("EvaPrefs", Context.MODE_PRIVATE).getString("eva_notes", "") ?: ""
        return if (n.isBlank()) "Boss, abhi koi note save nahi hai." else "Aapke notes hain: ${n.replace(" || ", ". Agla note: ")}"
    }

    fun clearNotes(ctx: Context) {
        ctx.getSharedPreferences("EvaPrefs", Context.MODE_PRIVATE).edit().remove("eva_notes").apply()
    }

    @Suppress("DEPRECATION")
    fun sendEmergencySos(ctx: Context): String {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return "Boss, SOS ke liye SMS permission allow kijiye."
        }
        val num = ctx.getSharedPreferences("EvaPrefs", Context.MODE_PRIVATE)
            .getString("sos_number", "9340680264") ?: "9340680264"
        val loc = getBestLocation(ctx)
        val link = if (loc != null) "https://maps.google.com/?q=${loc.latitude},${loc.longitude}" else "Location unavailable"
        return try {
            SmsManager.getDefault().sendTextMessage(num, null, "EMERGENCY SOS! Help needed. Live location: $link", null, null)
            "Emergency SOS aur aapki live location $num par bhej di hai Boss!"
        } catch (_: Exception) { "SOS SMS bhejne mein dikkat aayi Boss." }
    }
}

object WhatsAppAutoSender {
    @Volatile var pendingSend: Boolean = false
    @Volatile var armedAtMs: Long = 0L

    fun arm() {
        pendingSend = true
        armedAtMs = System.currentTimeMillis()
    }

    fun isArmedAndValid(): Boolean {
        if (!pendingSend) return false
        val expired = (System.currentTimeMillis() - armedAtMs) > 10_000L
        if (expired) pendingSend = false
        return !expired
    }

    fun disarm() {
        pendingSend = false
    }
}
