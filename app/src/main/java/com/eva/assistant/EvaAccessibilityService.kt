package com.eva.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class EvaAccessibilityService : AccessibilityService() {

    companion object {
        var instance: EvaAccessibilityService? = null

        fun scrollDown(): Boolean = instance?.performSwipe(0.5f, 0.78f, 0.5f, 0.22f) ?: false
        fun scrollUp(): Boolean = instance?.performSwipe(0.5f, 0.25f, 0.5f, 0.78f) ?: false
        fun goBack(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_BACK) ?: false
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!WhatsAppAutoSender.isArmedAndValid()) return
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return

        val root = rootInActiveWindow ?: return
        val sendNodes = root.findAccessibilityNodeInfosByViewId("com.whatsapp:id/send")
            .ifEmpty { root.findAccessibilityNodeInfosByText("Send") }
        val sendButton = sendNodes.firstOrNull { it.isClickable && it.isEnabled }
        if (sendButton != null) {
            WhatsAppAutoSender.disarm()
            sendButton.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    private fun performSwipe(x1r: Float, y1r: Float, x2r: Float, y2r: Float): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val dm = resources.displayMetrics
        val path = Path().apply {
            moveTo(dm.widthPixels * x1r, dm.heightPixels * y1r)
            lineTo(dm.widthPixels * x2r, dm.heightPixels * y2r)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 260L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }
}
