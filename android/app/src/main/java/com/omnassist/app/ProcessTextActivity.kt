package com.omnassist.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.omnassist.app.network.AssistApi
import com.omnassist.app.ui.AssistOverlay
import com.omnassist.app.ui.theme.OmniAssistTheme

/**
 * Handles both:
 * - ACTION_PROCESS_TEXT (system text selection menu)
 * - ACTION_SEND text/plain (Share sheet fallback)
 */
class ProcessTextActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0.45f)
        enableEdgeToEdge()

        val selected = extractText(intent)
        val readonly = when (intent?.action) {
            Intent.ACTION_PROCESS_TEXT ->
                intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
            else -> true
        }
        val settings = (application as OmniAssistApp).settings.read()

        if (selected.isBlank()) {
            finish()
            return
        }

        setContent {
            OmniAssistTheme {
                val api = remember { AssistApi() }
                AssistOverlay(
                    selectedText = selected,
                    readonly = readonly,
                    settings = settings,
                    api = api,
                    onReplace = { rewritten ->
                        if (intent?.action == Intent.ACTION_PROCESS_TEXT && !readonly) {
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

    private fun extractText(intent: Intent?): String {
        if (intent == null) return ""
        val process = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        if (!process.isNullOrBlank()) return process.trim()
        val send = intent.getStringExtra(Intent.EXTRA_TEXT)
        if (!send.isNullOrBlank()) return send.trim()
        val stream = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        return stream?.trim().orEmpty()
    }
}
