package com.eva.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.os.Environment
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.io.File
import java.io.FileOutputStream

class EvaAccessibilityService : AccessibilityService() {

    companion object {
        var instance: EvaAccessibilityService? = null

        fun scrollDown(): Boolean = instance?.performSwipe(0.5f, 0.78f, 0.5f, 0.22f) ?: false
        fun scrollUp(): Boolean = instance?.performSwipe(0.5f, 0.25f, 0.5f, 0.78f) ?: false
        fun goBack(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_BACK) ?: false

        fun captureScreen(ctx: Context, saveToDisk: Boolean, onResult: (Bitmap?, String?) -> Unit) {
            val svc = instance
            if (svc == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                onResult(null, null); return
            }
            svc.takeScreenshot(Display.DEFAULT_DISPLAY, svc.mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(res: ScreenshotResult) {
                    try {
                        val hw = Bitmap.wrapHardwareBuffer(res.hardwareBuffer, res.colorSpace)
                        val bmp = hw?.copy(Bitmap.Config.ARGB_8888, false)
                        hw?.recycle()
                        res.hardwareBuffer.close()
                        var path: String? = null
                        if (bmp != null && saveToDisk) {
                            val dir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "EvaScreenshots")
                            if (!dir.exists()) dir.mkdirs()
                            val f = File(dir, "Eva_${System.currentTimeMillis()}.jpg")
                            FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                            path = f.absolutePath
                        }
                        onResult(bmp, path)
                    } catch (_: Exception) { onResult(null, null) }
                }
                override fun onFailure(errorCode: Int) { onResult(null, null) }
            })
        }
    }

    override fun onServiceConnected() { super.onServiceConnected(); instance = this }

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
    override fun onDestroy() { instance = null; super.onDestroy() }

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
