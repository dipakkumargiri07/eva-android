package com.eva.assistant

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class MarketNewsItem(
    val index: Int,
    val category: String,
    val title: String,
    val detail: String,
    val eventTimeMillis: Long = 0L
)

object EvaMarketNewsHelper {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    @Volatile
    var lastItems: List<MarketNewsItem> = emptyList()
        private set

    private const val FF_URL = "https://nfs.faireconomy.media/ff_calendar_thisweek.json"
    private const val BIZ_RSS = "https://news.google.com/rss/headlines/section/topic/BUSINESS?hl=en-IN&gl=IN&ceid=IN:en"
    private const val IND_RSS = "https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en"

    fun fetchMorningBriefing(ctx: Context): String {
        val items = mutableListOf<MarketNewsItem>()
        val sb = StringBuilder()
        var idx = 1

        // 1. ForexFactory USD Red Folder (Today IST)
        val redEvents = fetchUsdRedFolderToday()
        if (redEvents.isEmpty()) {
            sb.append("Boss, aaj USD ka koi Red Folder high impact event nahi hai, XAUUSD relatively calm reh sakta hai. ")
        } else {
            sb.append("Boss, aaj USD ke ${redEvents.size} Red Folder high impact events hain: ")
            var scheduledCount = 0
            for (ev in redEvents) {
                val item = ev.copy(index = idx++)
                items.add(item)
                sb.append("Number ${item.index}, ${item.title}. ")
                if (scheduleReminder15MinBefore(ctx, item)) scheduledCount++
            }
            if (scheduledCount > 0) {
                sb.append("Maine inka 15 minute pehle ka reminder set kar diya hai. ")
            }
        }

        // 2. India Business News (Top 2)
        val biz = fetchRssTop(BIZ_RSS, "Business", 2)
        if (biz.isNotEmpty()) {
            sb.append("Business news mein: ")
            for (b in biz) {
                val item = b.copy(index = idx++)
                items.add(item)
                sb.append("Number ${item.index}, ${item.title}. ")
            }
        }

        // 3. Top Indian News (Top 2)
        val ind = fetchRssTop(IND_RSS, "India News", 2)
        if (ind.isNotEmpty()) {
            sb.append("Aur Top India news mein: ")
            for (n in ind) {
                val item = n.copy(index = idx++)
                items.add(item)
                sb.append("Number ${item.index}, ${item.title}. ")
            }
        }

        lastItems = items
        if (items.isNotEmpty()) {
            sb.append("Kisi bhi news ka number ya naam boliye, main detail mein bata dungi.")
        }
        return sb.toString().trim()
    }

    private fun fetchUsdRedFolderToday(): List<MarketNewsItem> {
        val out = mutableListOf<MarketNewsItem>()
        try {
            val req = Request.Builder().url(FF_URL).header("User-Agent", "Mozilla/5.0").build()
            val body = client.newCall(req).execute().use { if (it.isSuccessful) it.body?.string() else null } ?: return out
            val arr = JSONArray(body)

            val istTz = TimeZone.getTimeZone("Asia/Kolkata")
            val todayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = istTz }
            val timeFmt = SimpleDateFormat("hh:mm a", Locale.US).apply { timeZone = istTz }
            val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
            val todayStr = todayFmt.format(Date())

            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val country = o.optString("country", "")
                val impact = o.optString("impact", "")
                if (!country.equals("USD", true) || !impact.equals("High", true)) continue

                val dateStr = o.optString("date", "")
                val dt = try { isoFmt.parse(dateStr) } catch (_: Exception) { null } ?: continue
                if (todayFmt.format(dt) != todayStr) continue

                val title = o.optString("title", "USD Event")
                val forecast = o.optString("forecast", "").ifBlank { "N/A" }
                val previous = o.optString("previous", "").ifBlank { "N/A" }
                val istTime = timeFmt.format(dt)

                val spokenTitle = "$istTime baje USD $title"
                val detail = "Event: USD $title (Red Folder High Impact) | Time: $istTime IST | Forecast: $forecast | Previous: $previous"
                out.add(MarketNewsItem(0, "ForexFactory USD", spokenTitle, detail, dt.time))
            }
        } catch (_: Exception) {}
        return out
    }

    private fun fetchRssTop(url: String, category: String, limit: Int): List<MarketNewsItem> {
        val out = mutableListOf<MarketNewsItem>()
        try {
            val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
            val xml = client.newCall(req).execute().use { if (it.isSuccessful) it.body?.string() else null } ?: return out

            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(StringReader(xml))
            var inItem = false
            var title = ""
            var desc = ""
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT && out.size < limit) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        if (parser.name == "item") {
                            inItem = true; title = ""; desc = ""
                        } else if (inItem && parser.name == "title") {
                            title = parser.nextText().substringBeforeLast(" - ").trim()
                        } else if (inItem && parser.name == "description") {
                            desc = parser.nextText().replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "item" && inItem) {
                            inItem = false
                            if (title.isNotBlank()) {
                                out.add(MarketNewsItem(0, category, title, "$category: $title. $desc"))
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (_: Exception) {}
        return out
    }

    private fun scheduleReminder15MinBefore(ctx: Context, item: MarketNewsItem): Boolean {
        if (item.eventTimeMillis <= 0L) return false
        val triggerAt = item.eventTimeMillis - (15L * 60L * 1000L)
        if (triggerAt <= System.currentTimeMillis()) return false

        val prefs = ctx.getSharedPreferences("eva_ff_reminders", Context.MODE_PRIVATE)
        val key = "ff_${item.eventTimeMillis}_${item.title.hashCode()}"
        if (prefs.getBoolean(key, false)) return false

        return try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(ctx, EvaMarketAlertReceiver::class.java).apply {
                putExtra("title", item.title)
                putExtra("detail", item.detail)
            }
            val pi = PendingIntent.getBroadcast(
                ctx,
                key.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            prefs.edit().putBoolean(key, true).apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun findItemForDetail(query: String): MarketNewsItem? {
        if (lastItems.isEmpty()) return null
        val q = query.lowercase(Locale.US)

        // Match by number (1, 2, pehli, dusri, etc.)
        val numMap = mapOf(
            "1" to 1, "pehli" to 1, "first" to 1, "ek" to 1,
            "2" to 2, "dusri" to 2, "doosri" to 2, "second" to 2,
            "3" to 3, "tisri" to 3, "teesri" to 3, "third" to 3,
            "4" to 4, "chauthi" to 4, "fourth" to 4,
            "5" to 5, "panchvi" to 5, "fifth" to 5,
            "6" to 6, "chhati" to 6, "sixth" to 6
        )
        for ((k, v) in numMap) {
            if (Regex("\\b$k\\b").containsMatchIn(q)) {
                lastItems.firstOrNull { it.index == v }?.let { return it }
            }
        }

        // Match by keyword (gold, cpi, nfp, business, etc.)
        val words = q.split(Regex("\\s+")).filter { it.length >= 3 }
        for (item in lastItems) {
            val hay = "${item.category} ${item.title} ${item.detail}".lowercase(Locale.US)
            if (words.any { hay.contains(it) }) return item
        }
        return lastItems.firstOrNull()
    }
}
