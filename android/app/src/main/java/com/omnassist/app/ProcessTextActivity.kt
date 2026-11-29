package com.omnassist.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

class ProcessTextActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val selected = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty().trim()
        val readonly = intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
        hostAssistUi(
            selectedText = selected,
            readonly = readonly,
            processTextResult = true,
            enableAccessibilityReplace = false,
            allowClipboardPrefillAfterFocus = false,
        )
    }
}
