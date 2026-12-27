package com.omnassist.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import com.omnassist.app.util.ChatPlaceholders

class OmniAccessibilityService : AccessibilityService() {

    data class ScreenTextBox(val rect: Rect, val text: String)

    companion object {
        @Volatile
        private var instance: OmniAccessibilityService? = null

        fun captureEditableTextOrSelection(): String {
            return instance?.captureInputOrSelection().orEmpty()
        }

        fun captureScreenTextBoxes(): List<ScreenTextBox> {
            return instance?.captureTextBoxesInternal().orEmpty()
        }

        fun replaceInFocusedInput(context: Context, text: String): Boolean {
            val service = instance ?: return false
            return service.replaceEditableInternal(context, text)
        }

        /**
         * Dismissing the overlay first is required — otherwise FOCUS_INPUT is our own EditText.
         */
        fun replaceAfterDelay(
            context: Context,
            text: String,
            delayMs: Long = 350L,
            onDone: (Boolean) -> Unit,
        ) {
            val service = instance
            if (service == null) {
                onDone(false)
                return
            }
            Handler(Looper.getMainLooper()).postDelayed({
                onDone(service.replaceEditableInternal(context, text))
            }, delayMs)
        }

        fun isConnected(): Boolean = instance != null
    }

    override fun onServiceConnected() {
        instance = this
        serviceInfo = serviceInfo?.apply {
            // Do NOT request accessibility button — keep only window retrieval.
            flags = (flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS) and
                AccessibilityServiceInfo.FLAG_REQUEST_ACCESSIBILITY_BUTTON.inv()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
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
        findBestEditable()?.use { node ->
            extractSelection(node)?.let { sel ->
                return ChatPlaceholders.realTextOrEmpty(sel)
            }
            val raw = node.text?.toString()?.trim().orEmpty()
            if (raw.isBlank()) return ""
            // Telegram/WeChat often report the hint ("پیام...") as text when empty.
            if (Build.VERSION.SDK_INT >= 26) {
                val hint = node.hintText?.toString()?.trim().orEmpty()
                if (hint.isNotEmpty() && raw.equals(hint, ignoreCase = true)) return ""
            }
            return ChatPlaceholders.realTextOrEmpty(raw)
        }
        return ""
    }

    private fun replaceEditableInternal(context: Context, text: String): Boolean {
        val target = findBestEditable() ?: return false
        target.use { node ->
            // Focus the chat field first (overlay had stolen focus).
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)

            val setArgs = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)) {
                return true
            }

            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("OmniAssist", text))

            val full = node.text?.length ?: 0
            if (full > 0) {
                val sel = Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, full)
                }
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel)
            }
            if (node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
                return true
            }

            // Some IMEs need a second paste attempt after focus settles.
            return node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }
    }

    private fun captureTextBoxesInternal(): List<ScreenTextBox> {
        val myPkg = packageName
        val rawBoxes = mutableListOf<ScreenTextBox>()
        val dm = resources.displayMetrics
        val maxW = (dm.widthPixels * 0.98f).toInt()
        val maxH = (dm.heightPixels * 0.85f).toInt()

        // Prefer real application windows so status bar, keyboard, and overlays don't pollute boxes.
        windows?.forEach { window ->
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) return@forEach
            val root = window.root ?: return@forEach
            try {
                if (root.packageName?.toString() == myPkg) return@forEach
                collectTextBoxes(root, rawBoxes, maxW, maxH)
            } finally {
                root.recycle()
            }
        }

        if (rawBoxes.isEmpty()) {
            val root = rootInActiveWindow
            if (root != null) {
                try {
                    if (root.packageName?.toString() != myPkg) {
                        collectTextBoxes(root, rawBoxes, maxW, maxH)
                    }
                } finally {
                    root.recycle()
                }
            }
        }

        if (rawBoxes.isEmpty()) return emptyList()

        // Prefer smaller (more specific) nodes when a container repeats the exact same text.
        val sortedByArea = rawBoxes.sortedBy { it.rect.width().toLong() * it.rect.height().toLong() }
        val deduped = mutableListOf<ScreenTextBox>()
        for (box in sortedByArea) {
            val duplicate = deduped.any { existing ->
                existing.text == box.text &&
                    (existing.rect == box.rect || box.rect.contains(existing.rect))
            }
            if (!duplicate) deduped.add(box)
        }
        return deduped.sortedWith(compareBy({ it.rect.top }, { it.rect.left }))
    }

    private fun collectTextBoxes(
        node: AccessibilityNodeInfo,
        out: MutableList<ScreenTextBox>,
        maxW: Int,
        maxH: Int,
    ) {
        if (!node.isVisibleToUser) return

        val beforeCount = out.size
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            try {
                collectTextBoxes(child, out, maxW, maxH)
            } finally {
                child.recycle()
            }
        }
        val childrenAddedText = out.size > beforeCount

        val rawText = node.text?.toString()?.trim().orEmpty()
        val candidate = when {
            rawText.isNotBlank() -> rawText
            !childrenAddedText -> node.contentDescription?.toString()?.trim().orEmpty()
            else -> ""
        }

        if (candidate.isNotBlank()) {
            val isHint = Build.VERSION.SDK_INT >= 26 &&
                candidate.equals(node.hintText?.toString()?.trim().orEmpty(), ignoreCase = true)
            val cleaned = if (isHint) "" else ChatPlaceholders.realTextOrEmpty(candidate)
            if (cleaned.isNotBlank()) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                val validSize = rect.width() >= 12 && rect.height() >= 12 &&
                    !(rect.width() >= maxW && rect.height() >= maxH)
                if (validSize && rect.right > 0 && rect.bottom > 0) {
                    out.add(ScreenTextBox(rect, cleaned))
                }
            }
        }
    }

    private fun findBestEditable(): AccessibilityNodeInfo? {
        val myPkg = packageName
        val candidates = mutableListOf<AccessibilityNodeInfo>()

        // Prefer application windows that are not OmniAssist.
        windows?.forEach { window ->
            if (window.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) return@forEach
            val root = window.root ?: return@forEach
            try {
                if (root.packageName?.toString() == myPkg) return@forEach
                collectEditables(root, candidates)
            } finally {
                root.recycle()
            }
        }

        if (candidates.isEmpty()) {
            val root = rootInActiveWindow
            if (root != null) {
                try {
                    if (root.packageName?.toString() != myPkg) {
                        collectEditables(root, candidates)
                    }
                } finally {
                    root.recycle()
                }
            }
        }

        if (candidates.isEmpty()) return null

        val focused = candidates.firstOrNull { it.isFocused }
        val chosen = focused ?: candidates.maxByOrNull { it.text?.length ?: 0 } ?: candidates.first()
        // Return a copy; recycle the rest.
        val result = AccessibilityNodeInfo.obtain(chosen)
        candidates.forEach { it.recycle() }
        return result
    }

    private fun collectEditables(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>) {
        if (node.isEditable && node.isVisibleToUser) {
            out.add(AccessibilityNodeInfo.obtain(node))
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            try {
                collectEditables(child, out)
            } finally {
                child.recycle()
            }
        }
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

    private inline fun <T> AccessibilityNodeInfo.use(block: (AccessibilityNodeInfo) -> T): T {
        try {
            return block(this)
        } finally {
            recycle()
        }
    }
}
