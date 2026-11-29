package com.omnassist.app

import android.app.Activity
import android.content.Intent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.omnassist.app.network.AssistApi
import com.omnassist.app.ui.AssistOverlay
import com.omnassist.app.ui.theme.OmniAssistTheme

internal fun ComponentActivity.hostAssistUi(
    selectedText: String,
    readonly: Boolean,
    supportReplace: Boolean,
) {
    window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    window.setDimAmount(0.45f)
    enableEdgeToEdge()

    if (selectedText.isBlank()) {
        finish()
        return
    }

    val settings = (application as OmniAssistApp).settings.read()

    setContent {
        OmniAssistTheme {
            val api = remember { AssistApi() }
            AssistOverlay(
                selectedText = selectedText,
                readonly = readonly || !supportReplace,
                settings = settings,
                api = api,
                onReplace = { rewritten ->
                    if (supportReplace && !readonly) {
                        setResult(
                            Activity.RESULT_OK,
                            Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, rewritten),
                        )
                    }
                    finish()
                },
                onDismiss = { finish() },
            )
        }
    }
}
