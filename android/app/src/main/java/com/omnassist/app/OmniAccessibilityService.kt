package com.omnassist.app

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

/**
 * Optional path when ACTION_PROCESS_TEXT does not appear in Telegram/OEM menus.
 * User enables it in system Accessibility settings (the Allow screen).
 * Then taps the system Accessibility button → opens OmniAssist with selected text.
 */
class OmniAccessibilityService : AccessibilityService() {

    private val buttonCallback =
        object : AccessibilityButtonController.AccessibilityButtonCallback() {
            override fun onClicked(controller: AccessibilityButtonController) {
                openWithSelection()
            }
        }

    override fun onServiceConnected() {
        serviceInfo = serviceInfo?.apply {
            flags = flags or
                AccessibilityServiceInfo.FLAG_REQUEST_ACCESSIBILITY_BUTTON or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        accessibilityButtonController.registerAccessibilityButtonCallback(buttonCallback)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        runCatching {
            accessibilityButtonController.unregisterAccessibilityButtonCallback(buttonCallback)
        }
        super.onDestroy()
    }

    private fun openWithSelection() {
        val text = findSelectedText()
        if (text.isBlank()) {
            Toast.makeText(this, getString(R.string.a11y_no_selection), Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(this, ProcessTextActivity::class.java).apply {
            action = Intent.ACTION_PROCESS_TEXT
            putExtra(Intent.EXTRA_PROCESS_TEXT, text)
            putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
            )
        }
        startActivity(intent)
    }

    private fun findSelectedText(): String {
        val root = rootInActiveWindow ?: return ""
        try {
            findSelection(root)?.let { return it }
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { focused ->
                try {
                    extractSelection(focused)?.let { return it }
                    focused.text?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
                } finally {
                    focused.recycle()
                }
            }
        } finally {
            root.recycle()
        }
        return ""
    }

    private fun findSelection(node: AccessibilityNodeInfo): String? {
        extractSelection(node)?.let { return it }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            try {
                findSelection(child)?.let { return it }
            } finally {
                child.recycle()
            }
        }
        return null
    }

    private fun extractSelection(node: AccessibilityNodeInfo): String? {
        val text = node.text?.toString() ?: return null
        if (text.isBlank()) return null
        val start = node.textSelectionStart
        val end = node.textSelectionEnd
        if (start >= 0 && end > start && end <= text.length) {
            return text.substring(start, end).trim().ifBlank { null }
        }
        return null
    }
}
