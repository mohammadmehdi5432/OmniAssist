package com.omnassist.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.WindowManager
import android.widget.Toast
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
    processTextResult: Boolean,
    enableAccessibilityReplace: Boolean,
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
                readonly = readonly,
                settings = settings,
                api = api,
                onReplace = { rewritten ->
                    if (processTextResult && !readonly) {
                        setResult(
                            Activity.RESULT_OK,
                            Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, rewritten),
                        )
                        finish()
                        return@AssistOverlay
                    }

                    if (enableAccessibilityReplace) {
                        val ok = OmniAccessibilityService.replaceInFocusedInput(this, rewritten)
                        if (ok) {
                            Toast.makeText(this, getString(R.string.replaced_via_a11y), Toast.LENGTH_SHORT).show()
                            finish()
                            return@AssistOverlay
                        }
                    }

                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("OmniAssist", rewritten))
                    Toast.makeText(this, getString(R.string.copied_replace_fallback), Toast.LENGTH_LONG).show()
                    finish()
                },
                onDismiss = { finish() },
            )
        }
    }
}
