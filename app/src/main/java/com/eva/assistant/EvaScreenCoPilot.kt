package com.eva.assistant

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

object EvaScreenCoPilot {

    data class ScreenSnapshot(
        val packageName: String,
        val text: String
    )

    fun captureLiveScreenText(maxChars: Int = 2800): ScreenSnapshot? {
        val svc = EvaAccessibilityService.instance ?: return null
        val root = svc.rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString() ?: "unknown"
        val seen = LinkedHashSet<String>()
        val sb = StringBuilder()

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 22 || sb.length >= maxChars) return
            val t = node.text?.toString()?.trim()
            val d = node.contentDescription?.toString()?.trim()
            val piece = when {
                !t.isNullOrBlank() -> t
                !d.isNullOrBlank() -> d
                else -> null
            }
            if (!piece.isNullOrBlank() && piece.length >= 2 && seen.add(piece)) {
                if (sb.length + piece.length + 2 <= maxChars) {
                    sb.append(piece).append("\n")
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
            }
        }

        walk(root, 0)
        return ScreenSnapshot(pkg, sb.toString().trim())
    }

    fun typeIntoActiveField(text: String): Boolean {
        val svc = EvaAccessibilityService.instance ?: return false
        val root = svc.rootInActiveWindow ?: return false
        val target = findEditableNode(root) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun clickByText(label: String): Boolean {
        val svc = EvaAccessibilityService.instance ?: return false
        val root = svc.rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(label)
        if (matches.isNullOrEmpty()) return false
        for (node in matches) {
            var cur: AccessibilityNodeInfo? = node
            while (cur != null) {
                if (cur.isClickable) {
                    return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                cur = cur.parent
            }
        }
        return false
    }

    private fun findEditableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val found = findEditableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }
}
