package com.eva.assistant

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.delay
import java.util.Locale

data class AutoStep(
    val action: String, // "OPEN_APP", "WAIT", "TYPE", "CLICK", "SCROLL_DOWN", "SCROLL_UP", "BACK"
    val value: String = ""
)

object EvaAutoExecutor {

    suspend fun runSteps(ctx: Context, steps: List<AutoStep>): Pair<Boolean, String> {
        for ((idx, step) in steps.withIndex()) {
            val ok = when (step.action.uppercase(Locale.US)) {
                "OPEN_APP" -> openAppByName(ctx, step.value)
                "WAIT" -> {
                    val ms = step.value.toLongOrNull() ?: 1500L
                    delay(ms.coerceIn(200L, 6000L))
                    true
                }
                "TYPE" -> EvaScreenCoPilot.typeIntoActiveField(step.value)
                "CLICK" -> EvaScreenCoPilot.clickByText(step.value)
                "SCROLL_DOWN" -> EvaAccessibilityService.scrollDown()
                "SCROLL_UP" -> EvaAccessibilityService.scrollUp()
                "BACK" -> EvaAccessibilityService.goBack()
                else -> false
            }
            if (!ok) {
                return false to "Step ${idx + 1} (${step.action}: ${step.value}) fail ho gaya."
            }
            delay(450L)
        }
        return true to "Saare ${steps.size} steps successfully complete ho gaye Boss."
    }

    fun openAppByName(ctx: Context, appName: String): Boolean {
        val target = appName.trim().lowercase(Locale.US)
        if (target.isBlank()) return false
        val pm = ctx.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(mainIntent, 0)
        for (info in apps) {
            val label = info.loadLabel(pm).toString().lowercase(Locale.US)
            val pkg = info.activityInfo.packageName.lowercase(Locale.US)
            if (label == target || label.contains(target) || pkg.contains(target)) {
                pm.getLaunchIntentForPackage(info.activityInfo.packageName)?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(it)
                    return true
                }
            }
        }
        return false
    }
}
