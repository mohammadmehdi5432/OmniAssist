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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.omnassist.app.network.AssistApi
import com.omnassist.app.ui.AssistOverlay
import com.omnassist.app.ui.theme.OmniAssistTheme

internal fun ComponentActivity.hostAssistUi(
    selectedText: String,
    readonly: Boolean,
    processTextResult: Boolean,
    enableAccessibilityReplace: Boolean,
    allowClipboardPrefillAfterFocus: Boolean,
) {
    window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    window.setDimAmount(0.45f)
    enableEdgeToEdge()

    val settings = (application as OmniAssistApp).settings.read()

    setContent {
        OmniAssistTheme {
            val api = remember { AssistApi() }
            var text by remember { mutableStateOf(selectedText) }
            var loadedClipboard by remember { mutableStateOf(false) }

            if (allowClipboardPrefillAfterFocus && text.isBlank() && !loadedClipboard) {
                window.decorView.postDelayed({
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = cm.primaryClip
                    val clipText = if (clip != null && clip.itemCount > 0) {
                        clip.getItemAt(0).coerceToText(this)?.toString()?.trim().orEmpty()
                    } else {
                        ""
                    }
                    if (clipText.isNotBlank()) {
                        text = clipText
                    }
                    loadedClipboard = true
                }, 150)
            }

            AssistOverlay(
                selectedText = text,
                readonly = readonly,
                settings = settings,
                api = api,
                onTextChanged = { text = it },
                onReplace = { rewritten ->
                    if (processTextResult && !readonly) {
                        setResult(Activity.RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, rewritten))
                        finish()
                        return@AssistOverlay
                    }

                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("OmniAssist", rewritten))

                    if (enableAccessibilityReplace && OmniAccessibilityService.isConnected()) {
                        val appCtx = applicationContext
                        finish()
                        OmniAccessibilityService.replaceAfterDelay(appCtx, rewritten, 400L) { ok ->
                            val msg = if (ok) {
                                appCtx.getString(R.string.replaced_via_a11y)
                            } else {
                                appCtx.getString(R.string.copied_replace_fallback)
                            }
                            Toast.makeText(appCtx, msg, Toast.LENGTH_LONG).show()
                        }
                        return@AssistOverlay
                    }

                    Toast.makeText(this, getString(R.string.copied_replace_fallback), Toast.LENGTH_LONG).show()
                    finish()
                },
                onDismiss = { finish() },
            )
        }
    }
}
