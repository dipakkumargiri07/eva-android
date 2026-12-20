package com.eva.assistant

import android.content.Context
import android.util.Base64
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.Charset
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

object EvaGmailHelper {
    private const val PREFS = "EvaPrefs"
    @Volatile var lastFromEmail: String = ""
    @Volatile var lastSubject: String = ""

    private val botSenders = listOf(
        "notifications@github.com",
        "noreply",
        "no-reply",
        "donotreply",
        "do-not-reply",
        "mailer-daemon",
        "bounce@",
        "newsletter"
    )

    fun saveConfig(ctx: Context, email: String, appPass: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("gmail_email", email.trim())
            .putString("gmail_app_pass", appPass.replace(" ", "").trim())
            .apply()
    }

    fun getEmail(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("gmail_email", "") ?: ""

    private fun getPass(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("gmail_app_pass", "") ?: ""

    fun isConfigured(ctx: Context): Boolean = getEmail(ctx).isNotBlank() && getPass(ctx).isNotBlank()

    private fun decodeMimeWord(input: String): String {
        val regex = Regex("""=\?([^?]+)\?([BQqb])\?([^?]+)\?=""")
        return regex.replace(input) { m ->
            val charset = try { Charset.forName(m.groupValues[1]) } catch (_: Exception) { Charsets.UTF_8 }
            val enc = m.groupValues[2].uppercase()
            val payload = m.groupValues[3]
            try {
                if (enc == "B") {
                    String(Base64.decode(payload, Base64.DEFAULT), charset)
                } else {
                    val baos = ByteArrayOutputStream()
                    var i = 0
                    while (i < payload.length) {
                        val c = payload[i]
                        if (c == '_') { baos.write(' '.code); i++ }
                        else if (c == '=' && i + 2 < payload.length) {
                            val hex = payload.substring(i + 1, i + 3).toIntOrNull(16)
                            if (hex != null) { baos.write(hex); i += 3 } else { baos.write(c.code); i++ }
                        } else { baos.write(c.code); i++ }
                    }
                    String(baos.toByteArray(), charset)
                }
            } catch (_: Exception) { payload }
        }.replace(Regex("""[^\p{L}\p{N}\p{P}\p{Z}]"""), "").replace(Regex("""\s+"""), " ").trim()
    }

    private fun readImapResp(r: BufferedReader, tag: String): List<String> {
        val lines = mutableListOf<String>()
        while (true) {
            val l = r.readLine() ?: break
            lines.add(l)
            if (l.startsWith("$tag ")) break
        }
        return lines
    }

    fun fetchLatestEmails(ctx: Context): String = fetchLatestEmailsRaw(ctx).second

    fun fetchLatestEmailsRaw(ctx: Context): Pair<Boolean, String> {
        val email = getEmail(ctx)
        val pass = getPass(ctx)
        if (email.isBlank() || pass.isBlank()) return false to "Boss, pehle Eva app mein Connect Gmail par jakar Gmail aur App Password save kijiye."
        return try {
            val sock = (SSLSocketFactory.getDefault().createSocket("imap.gmail.com", 993) as SSLSocket).apply { soTimeout = 12000 }
            val r = BufferedReader(InputStreamReader(sock.inputStream))
            val w = BufferedWriter(OutputStreamWriter(sock.outputStream))
            r.readLine()

            w.write("A1 LOGIN \"$email\" \"$pass\"\r\n"); w.flush()
            if (!(readImapResp(r, "A1").lastOrNull() ?: "").contains("OK", true)) {
                sock.close(); return false to "Gmail login fail ho gaya Boss, App Password check kijiye."
            }

            w.write("A2 SELECT INBOX\r\n"); w.flush()
            var total = 0
            readImapResp(r, "A2").forEach { l ->
                val m = Regex("""\*\s+(\d+)\s+EXISTS""").find(l)
                if (m != null) total = m.groupValues[1].toIntOrNull() ?: 0
            }
            if (total <= 0) { sock.close(); return false to "Boss, aapke Gmail inbox mein koi mail nahi hai." }

            val start = (total - 24).coerceAtLeast(1)
            w.write("A3 FETCH $start:$total (BODY.PEEK[HEADER.FIELDS (FROM SUBJECT)])\r\n"); w.flush()
            val fetchLines = readImapResp(r, "A3")
            w.write("A4 LOGOUT\r\n"); w.flush()
            sock.close()

            val mails = mutableListOf<Pair<String, String>>()
            var curFrom = ""; var curSub = ""
            for (l in fetchLines) {
                when {
                    l.startsWith("From:", true) -> curFrom = decodeMimeWord(l.substringAfter(":").trim())
                    l.startsWith("Subject:", true) -> curSub = decodeMimeWord(l.substringAfter(":").trim())
                    l.trim() == ")" && (curFrom.isNotEmpty() || curSub.isNotEmpty()) -> {
                        mails.add(curFrom to curSub); curFrom = ""; curSub = ""
                    }
                }
            }
            if (curFrom.isNotEmpty() || curSub.isNotEmpty()) mails.add(curFrom to curSub)

            val ordered = mails.reversed()
            val primaryMails = ordered.filter { (from, _) ->
                val fLow = from.lowercase()
                botSenders.none { fLow.contains(it) }
            }.take(5)

            val finalMails = if (primaryMails.isNotEmpty()) primaryMails else ordered.take(5)
            if (finalMails.isEmpty()) return false to "Boss, latest emails read nahi ho payin."

            val latest = finalMails.first()
            lastFromEmail = Regex("""<([^>]+)>""").find(latest.first)?.groupValues?.getOrNull(1) ?: latest.first
            lastSubject = latest.second.ifBlank { "Reply from Eva" }

            val digest = finalMails.mapIndexed { idx, (f, s) ->
                val senderName = f.substringBefore("<").replace("\"", "").trim().ifBlank { f }
                "${idx + 1}. From: $senderName | Subject: ${s.ifBlank { "No subject" }}"
            }.joinToString("\n")
            true to digest
        } catch (_: Exception) { false to "Gmail server se connect nahi ho paya Boss." }
    }

    fun sendEmailReply(ctx: Context, targetEmail: String, subject: String, bodyText: String): String {
        val email = getEmail(ctx)
        val pass = getPass(ctx)
        if (email.isBlank() || pass.isBlank()) return "Boss, pehle Connect Gmail mein apna Gmail set kijiye."
        val to = targetEmail.ifBlank { lastFromEmail }
        if (!to.contains("@")) return "Kisko email bhejna hai samajh nahi aaya Boss, pehle latest emails check karein."
        val sub = if (subject.isNotBlank()) subject else "Re: $lastSubject"
        return try {
            val sock = (SSLSocketFactory.getDefault().createSocket("smtp.gmail.com", 465) as SSLSocket).apply { soTimeout = 10000 }
            val r = BufferedReader(InputStreamReader(sock.inputStream))
            val w = BufferedWriter(OutputStreamWriter(sock.outputStream))
            fun sendCmd(cmd: String): String { w.write("$cmd\r\n"); w.flush(); return r.readLine() ?: "" }
            r.readLine()
            w.write("EHLO localhost\r\n"); w.flush()
            while (true) { val l = r.readLine() ?: break; if (l.startsWith("250 ")) break }
            sendCmd("AUTH LOGIN")
            sendCmd(Base64.encodeToString(email.toByteArray(), Base64.NO_WRAP))
            if (!sendCmd(Base64.encodeToString(pass.toByteArray(), Base64.NO_WRAP)).startsWith("235")) {
                sock.close(); return "Gmail authentication fail ho gaya Boss."
            }
            sendCmd("MAIL FROM:<$email>")
            sendCmd("RCPT TO:<$to>")
            sendCmd("DATA")
            w.write("From: $email\r\nTo: $to\r\nSubject: $sub\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n$bodyText\r\n.\r\n")
            w.flush()
            val ok = (r.readLine() ?: "").startsWith("250")
            sendCmd("QUIT")
            sock.close()
            if (ok) "$to ko email reply bhej diya hai Boss." else "Email bhejne mein dikkat aayi Boss."
        } catch (_: Exception) { "Email send nahi ho paya Boss, network check karein." }
    }
}
