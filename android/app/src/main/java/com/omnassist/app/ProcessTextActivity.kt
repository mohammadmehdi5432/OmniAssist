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
 * Handles ACTION_PROCESS_TEXT from the system selection menu.
 * Uses a custom overlay (not ModalBottomSheet) to avoid translucent-window crashes.
 */
class ProcessTextActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0.45f)
        enableEdgeToEdge()

        val selected = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
        // Default false for editable fields when extra is missing on some OEMs
        val readonly = intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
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
                        setResult(
                            Activity.RESULT_OK,
                            Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, rewritten),
                        )
                        finish()
                    },
                    onDismiss = { finish() },
                )
            }
        }
    }
}
