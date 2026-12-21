package com.eva.assistant

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class EvaRoutineReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val enabled = context.getSharedPreferences("EvaPrefs", Context.MODE_PRIVATE)
            .getBoolean("eva_routines_enabled", true)
        if (!enabled) return

        val spoken = when (action) {
            EvaRoutineScheduler.ACTION_MORNING -> {
                EvaRoutineScheduler.scheduleAt(context, 8, 0, EvaRoutineScheduler.ACTION_MORNING, 9081)
                EvaRoutineScheduler.buildMorningBriefing(context)
            }
            EvaRoutineScheduler.ACTION_NIGHT -> {
                EvaRoutineScheduler.scheduleAt(context, 21, 0, EvaRoutineScheduler.ACTION_NIGHT, 9082)
                EvaRoutineScheduler.buildNightWrapUp(context)
            }
            else -> return
        }

        val bridge = EvaSpeechBridge.onSpeak
        if (bridge != null) {
            bridge.invoke(spoken)
        } else {
            EvaNeuralVoice.speak(context.applicationContext, spoken) {}
        }
    }
}
