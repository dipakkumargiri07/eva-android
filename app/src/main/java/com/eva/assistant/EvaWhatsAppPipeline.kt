package com.eva.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object EvaWhatsAppPipeline {

    fun sendWhatsAppToContact(
        ctx: Context,
        contactName: String,
        message: String,
        autoClickSend: Boolean = true,
        onStatus: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED
        ) {
            onStatus("Boss, Contacts permission allow nahi hai. Phone Settings mein Eva ko Contacts permission de dein.")
            return
        }

        val match = findContactPhone(ctx, contactName)
        if (match == null) {
            onStatus("Boss, '$contactName' naam ka koi contact phone mein nahi mila.")
            return
        }

        val (resolvedName, cleanNumber) = match
        val url = "https://wa.me/$cleanNumber?text=${Uri.encode(message)}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            ctx.startActivity(intent)
        } catch (e: Exception) {
            onStatus("Boss, WhatsApp open nahi ho paya: ${e.message}")
            return
        }

        if (!autoClickSend) {
            onStatus("$resolvedName ki WhatsApp chat khol kar message ready kar diya hai Boss.")
            return
        }

        onStatus("$resolvedName ko WhatsApp bhej rahi hoon Boss.")
        CoroutineScope(Dispatchers.IO).launch {
            delay(2600L)
            val sent = EvaScreenCoPilot.clickByText("Send")
            withContext(Dispatchers.Main) {
                if (sent) {
                    onStatus("Done Boss, $resolvedName ko WhatsApp message send ho gaya.")
                } else {
                    onStatus("Boss, $resolvedName ki chat mein message type ho gaya hai — bas Send tap kar dein.")
                }
            }
        }
    }

    private fun findContactPhone(ctx: Context, queryName: String): Pair<String, String>? {
        val target = queryName.trim()
        if (target.isBlank()) return null

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$target%")

        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val name = cursor.getString(0) ?: target
                val rawNum = cursor.getString(1) ?: return null
                val digits = rawNum.replace(Regex("[^0-9]"), "")
                val normalized = when {
                    digits.length == 10 -> "91$digits"
                    digits.startsWith("0") && digits.length == 11 -> "91${digits.substring(1)}"
                    else -> digits
                }
                if (normalized.length >= 10) return name to normalized
            }
        }
        return null
    }
}
