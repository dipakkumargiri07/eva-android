package com.eva.assistant

import android.content.Context
import android.util.Base64
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

object EvaGmailHelper {
    private const val PREFS = "EvaPrefs"
    @Volatile var lastFromEmail: String = ""
    @Volatile var lastSubject: String = ""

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

    private fun readImapResp(r: BufferedReader, tag: String): List<String> {
        val lines = mutableListOf<String>()
        while (true) {
            val l = r.readLine() ?: break
            lines.add(l)
            if (l.startsWith("$tag ")) break
        }
        return lines
    }

    fun fetchLatestEmails(ctx: Context): String {
        val email = getEmail(ctx)
        val pass = getPass(ctx)
        if (email.isBlank() || pass.isBlank()) return "Boss, pehle Eva app mein Connect Gmail par jakar Gmail aur App Password save kijiye."
        return try {
            val sock = (SSLSocketFactory.getDefault().createSocket("imap.gmail.com", 993) as SSLSocket).apply {
                soTimeout = 10000
            }
            val r = BufferedReader(InputStreamReader(sock.inputStream))
            val w = BufferedWriter(OutputStreamWriter(sock.outputStream))
            r.readLine() // greeting

            w.write("A1 LOGIN \"$email\" \"$pass\"\r\n"); w.flush()
            val loginRes = readImapResp(r, "A1").lastOrNull() ?: ""
            if (!loginRes.contains("OK", true)) { sock.close(); return "Gmail login fail ho gaya Boss, App Password check kijiye." }

            w.write("A2 SELECT INBOX\r\n"); w.flush()
            val selLines = readImapResp(r, "A2")
            var total = 0
            selLines.forEach { l ->
                val m = Regex("""\*\s+(\d+)\s+EXISTS""").find(l)
                if (m != null) total = m.groupValues[1].toIntOrNull() ?: 0
            }
            if (total <= 0) { sock.close(); return "Boss, aapke Gmail inbox mein koi mail nahi hai." }

            val start = (total - 2).coerceAtLeast(1)
            w.write("A3 FETCH $start:$total (BODY.PEEK[HEADER.FIELDS (FROM SUBJECT)])\r\n"); w.flush()
            val fetchLines = readImapResp(r, "A3")
            w.write("A4 LOGOUT\r\n"); w.flush()
            sock.close()

            val mails = mutableListOf<Pair<String, String>>()
            var curFrom = ""; var curSub = ""
            for (l in fetchLines) {
                when {
                    l.startsWith("From:", true) -> curFrom = l.substringAfter(":").trim()
                    l.startsWith("Subject:", true) -> curSub = l.substringAfter(":").trim()
                    l.trim() == ")" && (curFrom.isNotEmpty() || curSub.isNotEmpty()) -> {
                        mails.add(curFrom to curSub); curFrom = ""; curSub = ""
                    }
                }
            }
            if (curFrom.isNotEmpty() || curSub.isNotEmpty()) mails.add(curFrom to curSub)
            val ordered = mails.reversed()
            if (ordered.isEmpty()) return "Boss, latest emails read nahi ho payin."

            val latest = ordered.first()
            lastFromEmail = Regex("""<([^>]+)>""").find(latest.first)?.groupValues?.getOrNull(1) ?: latest.first
            lastSubject = latest.second.ifBlank { "Reply from Eva" }

            ordered.mapIndexed { idx, (f, s) ->
                val senderName = f.substringBefore("<").replace("\"", "").trim().ifBlank { f }
                "Mail ${idx + 1}, $senderName se, subject: ${s.ifBlank { "No subject" }}"
            }.joinToString(". ")
        } catch (_: Exception) { "Gmail server se connect nahi ho paya Boss." }
    }

    fun sendEmailReply(ctx: Context, targetEmail: String, subject: String, bodyText: String): String {
        val email = getEmail(ctx)
        val pass = getPass(ctx)
        if (email.isBlank() || pass.isBlank()) return "Boss, pehle Connect Gmail mein apna Gmail set kijiye."
        val to = targetEmail.ifBlank { lastFromEmail }
        if (!to.contains("@")) return "Kisko email bhejna hai samajh nahi aaya Boss, pehle latest emails check karein."
        val sub = if (subject.isNotBlank()) subject else "Re: $lastSubject"
        return try {
            val sock = (SSLSocketFactory.getDefault().createSocket("smtp.gmail.com", 465) as SSLSocket).apply {
                soTimeout = 10000
            }
            val r = BufferedReader(InputStreamReader(sock.inputStream))
            val w = BufferedWriter(OutputStreamWriter(sock.outputStream))
            fun sendCmd(cmd: String): String { w.write("$cmd\r\n"); w.flush(); return r.readLine() ?: "" }
            r.readLine() // 220
            w.write("EHLO localhost\r\n"); w.flush()
            while (true) { val l = r.readLine() ?: break; if (l.startsWith("250 ")) break }
            sendCmd("AUTH LOGIN")
            sendCmd(Base64.encodeToString(email.toByteArray(), Base64.NO_WRAP))
            val authRes = sendCmd(Base64.encodeToString(pass.toByteArray(), Base64.NO_WRAP))
            if (!authRes.startsWith("235")) { sock.close(); return "Gmail authentication fail ho gaya Boss." }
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
