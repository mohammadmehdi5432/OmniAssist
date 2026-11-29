package com.omnassist.app

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

class OmniAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        private var instance: OmniAccessibilityService? = null

        fun captureEditableTextOrSelection(): String {
            return instance?.captureInputOrSelection().orEmpty()
        }

        fun replaceInFocusedInput(context: Context, text: String): Boolean {
            val service = instance ?: return false
            return service.replaceFocusedInputInternal(context, text)
        }

        fun isConnected(): Boolean = instance != null
    }

    private val buttonCallback =
        object : AccessibilityButtonController.AccessibilityButtonCallback() {
            override fun onClicked(controller: AccessibilityButtonController) {
                openWithSelection()
            }
        }

    override fun onServiceConnected() {
        instance = this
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
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun openWithSelection() {
        val text = captureInputOrSelection()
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

    private fun captureInputOrSelection(): String {
        val root = rootInActiveWindow ?: return ""
        try {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { focused ->
                try {
                    extractSelection(focused)?.let { return it }
                    focused.text?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
                } finally {
                    focused.recycle()
                }
            }
            findSelection(root)?.let { return it }
        } finally {
            root.recycle()
        }
        return ""
    }

    private fun replaceFocusedInputInternal(context: Context, text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        try {
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
            try {
                val setArgs = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                }
                val setDone = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)
                if (setDone) return true

                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("OmniAssist", text))

                val full = focused.text?.length ?: 0
                if (full > 0) {
                    val sel = Bundle().apply {
                        putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                        putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, full)
                    }
                    focused.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel)
                }
                val pasteDone = focused.performAction(AccessibilityNodeInfo.ACTION_PASTE)
                return pasteDone
            } finally {
                focused.recycle()
            }
        } finally {
            root.recycle()
        }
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
