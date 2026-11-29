package com.omnassist.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

class EdgeAssistActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val selected = intent.getStringExtra(EXTRA_TEXT)?.trim().orEmpty()
        hostAssistUi(
            selectedText = selected,
            readonly = false,
            processTextResult = false,
            enableAccessibilityReplace = true,
            allowClipboardPrefillAfterFocus = true,
        )
    }

    companion object {
        const val EXTRA_TEXT = "extra_text"

        fun start(context: android.content.Context, text: String) {
            val i = Intent(context, EdgeAssistActivity::class.java).apply {
                putExtra(EXTRA_TEXT, text)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(i)
        }
    }
}
