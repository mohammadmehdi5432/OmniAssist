package com.omnassist.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

/** Share-sheet fallback (ACTION_SEND text/plain). */
class ShareAssistActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val selected = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        hostAssistUi(
            selectedText = selected,
            readonly = true,
            supportReplace = false,
        )
    }
}
