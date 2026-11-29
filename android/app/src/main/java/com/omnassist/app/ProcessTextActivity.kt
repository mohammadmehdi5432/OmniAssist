package com.omnassist.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.omnassist.app.network.AssistApi
import com.omnassist.app.ui.AssistBottomSheet
import com.omnassist.app.ui.theme.OmniAssistTheme

class ProcessTextActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val selected = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
        val readonly = intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
        val app = application as OmniAssistApp
        val settings = app.settings.read()

        if (selected.isBlank()) {
            finish()
            return
        }

        setContent {
            OmniAssistTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f)),
                ) {
                    val api = remember { AssistApi() }
                    AssistBottomSheet(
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
}
