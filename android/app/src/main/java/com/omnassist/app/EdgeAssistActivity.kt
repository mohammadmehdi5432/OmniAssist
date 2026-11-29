package com.omnassist.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

class EdgeAssistActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val selected = intent.getStringExtra(EXTRA_TEXT)?.trim().orEmpty().ifBlank {
            clipboardText(this)
        }
        hostAssistUi(
            selectedText = selected,
            readonly = false,
            processTextResult = false,
            enableAccessibilityReplace = true,
        )
    }

    companion object {
        const val EXTRA_TEXT = "extra_text"

        fun start(context: Context, text: String) {
            val i = Intent(context, EdgeAssistActivity::class.java).apply {
                putExtra(EXTRA_TEXT, text)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            }
            context.startActivity(i)
        }

        fun clipboardText(context: Context): String {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cm.primaryClip ?: return ""
            if (clip.itemCount == 0) return ""
            return clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
        }
    }
}
