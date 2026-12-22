package com.eva.assistant

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object EvaCloudDrop {
    private const val PREF = "EvaPrefs"
    private const val URL_KEY = "sb_url"
    private const val ANON_KEY = "sb_anon_key"
    private const val DEFAULT_URL = "https://ckcwwvguylrpchktszxv.supabase.co"
    private const val BUCKET = "eva-drop"

    fun getUrl(ctx: Context): String =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(URL_KEY, DEFAULT_URL)?.trimEnd('/') ?: DEFAULT_URL

    fun getKey(ctx: Context): String =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(ANON_KEY, "")?.trim() ?: ""

    fun isConfigured(ctx: Context): Boolean = getUrl(ctx).startsWith("http") && getKey(ctx).isNotBlank()

    fun showConfigDialog(ctx: Context, onSaved: () -> Unit = {}) {
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(45, 25, 45, 10) }
        val etUrl = EditText(ctx).apply { hint = "Supabase Project URL"; setText(getUrl(ctx)) }
        val etKey = EditText(ctx).apply { hint = "Supabase Anon / Publishable Key"; setText(getKey(ctx)) }
        box.addView(etUrl); box.addView(etKey)
        AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("PC Drop Cloud Setup")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putString(URL_KEY, etUrl.text.toString().trim().trimEnd('/'))
                    .putString(ANON_KEY, etKey.text.toString().trim())
                    .apply()
                Toast.makeText(ctx, "PC Drop Connected!", Toast.LENGTH_SHORT).show()
                onSaved()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    fun showDropDialog(ctx: Context) {
        if (!isConfigured(ctx)) {
            showConfigDialog(ctx) { showDropDialog(ctx) }
            return
        }
        Toast.makeText(ctx, "PC Drop files fetch ho rahi hain...", Toast.LENGTH_SHORT).show()
        CoroutineScope(Dispatchers.IO).launch {
            val files = fetchFileList(ctx)
            withContext(Dispatchers.Main) {
                if (files == null) {
                    AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle("PC Drop Sync")
                        .setMessage("Cloud se connect nahi ho paya. Supabase Key aur 'eva-drop' bucket policies check karein.")
                        .setPositiveButton("Edit Keys") { _, _ -> showConfigDialog(ctx) }
                        .setNegativeButton("Close", null).show()
                    return@withContext
                }
                if (files.isEmpty()) {
                    AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle("PC Drop Cloud")
                        .setMessage("Abhi koi file upload nahi hai.\nLaptop se eva_pc_drop.html kholkar file drop karein.")
                        .setNeutralButton("Edit Keys") { _, _ -> showConfigDialog(ctx) }
                        .setNegativeButton("Close", null).show()
                    return@withContext
                }
                val names = files.toTypedArray()
                AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("PC Drop Files (${names.size})")
                    .setItems(names) { _, which ->
                        val fname = names[which]
                        AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                            .setTitle(fname)
                            .setPositiveButton("Download to Phone") { _, _ -> downloadFile(ctx, fname) }
                            .setNeutralButton("Delete from Cloud") { _, _ -> deleteFile(ctx, fname) }
                            .setNegativeButton("Cancel", null).show()
                    }
                    .setNeutralButton("Settings") { _, _ -> showConfigDialog(ctx) }
                    .setNegativeButton("Close", null).show()
            }
        }
    }

    private fun fetchFileList(ctx: Context): List<String>? {
        return try {
            val conn = (URL("${getUrl(ctx)}/storage/v1/object/list/$BUCKET").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("apikey", getKey(ctx))
                setRequestProperty("Authorization", "Bearer ${getKey(ctx)}")
                setRequestProperty("Content-Type", "application/json")
                doOutput = true; connectTimeout = 8000; readTimeout = 8000
            }
            val body = JSONObject().put("prefix", "").put("limit", 50).put("offset", 0)
                .put("sortBy", JSONObject().put("column", "created_at").put("order", "desc")).toString()
            OutputStreamWriter(conn.outputStream).use { it.write(body) }
            if (conn.responseCode !in 200..299) return null
            val arr = JSONArray(conn.inputStream.bufferedReader().readText())
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val n = arr.optJSONObject(i)?.optString("name", "") ?: ""
                if (n.isNotBlank() && !n.startsWith(".")) out.add(n)
            }
            out
        } catch (_: Exception) { null }
    }

    private fun downloadFile(ctx: Context, fileName: String) {
        try {
            val encoded = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
            val dlUrl = "${getUrl(ctx)}/storage/v1/object/public/$BUCKET/$encoded"
            val req = DownloadManager.Request(Uri.parse(dlUrl))
                .setTitle("Eva PC Drop: $fileName")
                .setDescription("Downloading from Laptop...")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "EvaDrop/$fileName")
            val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(req)
            Toast.makeText(ctx, "Downloading to Downloads/EvaDrop/$fileName", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(ctx, "Download failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun deleteFile(ctx: Context, fileName: String) {
        CoroutineScope(Dispatchers.IO).launch {
            val ok = try {
                val encoded = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
                val conn = (URL("${getUrl(ctx)}/storage/v1/object/$BUCKET/$encoded").openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    setRequestProperty("apikey", getKey(ctx))
                    setRequestProperty("Authorization", "Bearer ${getKey(ctx)}")
                }
                conn.responseCode in 200..299
            } catch (_: Exception) { false }
            withContext(Dispatchers.Main) {
                Toast.makeText(ctx, if (ok) "Cloud se delete ho gaya!" else "Delete fail hua", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
