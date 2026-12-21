package com.eva.assistant

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.Calendar

object EvaRoutineScheduler {
    const val ACTION_MORNING = "com.eva.assistant.ACTION_MORNING_BRIEFING"
    const val ACTION_NIGHT = "com.eva.assistant.ACTION_NIGHT_WRAPUP"
    private const val REQ_MORNING = 9081
    private const val REQ_NIGHT = 9082

    fun scheduleDailyRoutines(ctx: Context) {
        scheduleAt(ctx, 8, 0, ACTION_MORNING, REQ_MORNING)
        scheduleAt(ctx, 21, 0, ACTION_NIGHT, REQ_NIGHT)
        ctx.getSharedPreferences("EvaPrefs", Context.MODE_PRIVATE)
            .edit().putBoolean("eva_routines_enabled", true).apply()
    }

    fun cancelDailyRoutines(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        listOf(ACTION_MORNING to REQ_MORNING, ACTION_NIGHT to REQ_NIGHT).forEach { (act, req) ->
            val pi = PendingIntent.getBroadcast(
                ctx, req, Intent(ctx, EvaRoutineReceiver::class.java).setAction(act),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.cancel(pi)
        }
        ctx.getSharedPreferences("EvaPrefs", Context.MODE_PRIVATE)
            .edit().putBoolean("eva_routines_enabled", false).apply()
    }

    fun scheduleAt(ctx: Context, hour: Int, minute: Int, action: String, reqCode: Int) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val intent = Intent(ctx, EvaRoutineReceiver::class.java).setAction(action)
        val pi = PendingIntent.getBroadcast(
            ctx, reqCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
    }

    fun buildMorningBriefing(ctx: Context): String {
        val pending = EvaSecondBrain.getPendingFollowUps(ctx, 4)
        val alerts = EvaWatchdog.getRecentAlerts(3)
        val sb = StringBuilder("Good morning Boss. Aapka morning executive briefing ready hai. ")
        if (pending.isEmpty()) {
            sb.append("Second Brain mein koi pending follow-up nahi hai. ")
        } else {
            sb.append("Aaj ke ${pending.size} pending follow-ups hain: ")
            sb.append(pending.mapIndexed { i, m -> "Number ${i + 1}, ${m.content.take(70)}" }.joinToString(". "))
            sb.append(". ")
        }
        if (alerts.isNotEmpty()) {
            sb.append("Watchdog mein ${alerts.size} recent alerts hain, latest hai ${alerts.first().sender} se. ")
        }
        sb.append("Have a productive day Boss.")
        return sb.toString()
    }

    fun buildNightWrapUp(ctx: Context): String {
        val pending = EvaSecondBrain.getPendingFollowUps(ctx, 4)
        val alerts = EvaWatchdog.getRecentAlerts(3)
        val sb = StringBuilder("Good evening Boss. Aaj ka daily wrap-up yeh hai. ")
        if (pending.isEmpty()) {
            sb.append("Badhiya! Aaj ke saare follow-ups clear hain. ")
        } else {
            sb.append("Kal subah ke liye ${pending.size} follow-ups abhi pending hain: ")
            sb.append(pending.take(3).mapIndexed { i, m -> "Number ${i + 1}, ${m.content.take(65)}" }.joinToString(". "))
            sb.append(". ")
        }
        if (alerts.isNotEmpty()) {
            sb.append("Din bhar mein ${alerts.size} urgent alerts record hue hain. ")
        }
        sb.append("Aaram kijiye Boss, main background mein nazar rakhungi.")
        return sb.toString()
    }
}
