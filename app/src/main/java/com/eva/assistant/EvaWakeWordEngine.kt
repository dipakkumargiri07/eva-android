package com.eva.assistant

import android.content.Context

object EvaWakeWordEngine {
    var isEnabled: Boolean = false

    fun start(
        context: Context,
        onWakeOnly: () -> Unit = {},
        onCommand: (String) -> Unit = {}
    ): Boolean {
        isEnabled = false
        return false
    }

    fun stop() {
        isEnabled = false
    }
}
