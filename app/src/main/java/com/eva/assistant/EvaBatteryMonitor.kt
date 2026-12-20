package com.eva.assistant

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

class EvaBatteryMonitor(private val onAlert: (String) -> Unit) : BroadcastReceiver() {
    private var warnedFull = false
    private var warnedLow = false
    private var warnedHot = false

    fun register(ctx: Context) {
        try { ctx.registerReceiver(this, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) } catch (_: Exception) {}
    }

    fun unregister(ctx: Context) {
        try { ctx.unregisterReceiver(this) } catch (_: Exception) {}
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent == null) return
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f

        if (pct >= 100 && charging && !warnedFull) {
            warnedFull = true
            onAlert("Boss, battery 100 percent full ho gayi hai, charger nikal dijiye.")
        } else if (pct < 98) warnedFull = false

        if (pct in 1..15 && !charging && !warnedLow) {
            warnedLow = true
            onAlert("Boss, battery sirf $pct percent bachi hai, please charge par laga dijiye.")
        } else if (pct > 20) warnedLow = false

        if (tempC >= 42.0f && !warnedHot) {
            warnedHot = true
            onAlert("Boss, phone thoda garam ho raha hai, temperature ${tempC.toInt()} degree hai.")
        } else if (tempC < 39.0f) warnedHot = false
    }
}
