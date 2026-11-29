package com.omnassist.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omnassist.app.data.AssistSettings
import com.omnassist.app.network.AssistAction
import com.omnassist.app.network.AssistApi
import com.omnassist.app.network.AssistResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistBottomSheet(
    selectedText: String,
    readonly: Boolean,
    settings: AssistSettings,
    api: AssistApi,
    onReplace: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var tab by remember { mutableStateOf(AssistAction.TRANSLATE) }
    var result by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf("") }
    var autoRan by remember { mutableStateOf(false) }

    fun run(action: AssistAction) {
        scope.launch {
            loading = true
            error = null
            when (val res = api.assist(settings, action, selectedText, question.takeIf { action == AssistAction.ASK })) {
                is AssistResult.Ok -> result = res.text
                is AssistResult.Err -> {
                    result = ""
                    error = res.message
                }
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (!autoRan && settings.apiKey.isNotBlank()) {
            autoRan = true
            run(AssistAction.TRANSLATE)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "OmniAssist",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "${settings.sourceLang} → ${settings.targetLang} · ${settings.tone}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = selectedText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 96.dp)
                    .verticalScroll(rememberScrollState()),
            )

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TabChip("Translate", tab == AssistAction.TRANSLATE) {
                    tab = AssistAction.TRANSLATE
                    run(AssistAction.TRANSLATE)
                }
                TabChip("Explain", tab == AssistAction.EXPLAIN) {
                    tab = AssistAction.EXPLAIN
                    run(AssistAction.EXPLAIN)
                }
                TabChip("Ask AI", tab == AssistAction.ASK) {
                    tab = AssistAction.ASK
                }
            }

            if (tab == AssistAction.ASK) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = false,
                    minLines = 2,
                    label = { Text("Your question") },
                    placeholder = { Text("Make it funnier / more polite…") },
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { run(AssistAction.ASK) },
                    enabled = !loading && question.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Ask")
                }
            }

            Spacer(Modifier.height(14.dp))

            when {
                loading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                error != null -> {
                    Text(
                        text = error!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                result.isNotBlank() -> {
                    Text(
                        text = result,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 72.dp, max = 280.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
                else -> {
                    Text(
                        text = if (settings.apiKey.isBlank()) {
                            "Open OmniAssist and add your Gemini API key first."
                        } else {
                            "Pick an action above."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        copyText(context, result.ifBlank { selectedText })
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    },
                    enabled = result.isNotBlank() || selectedText.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Copy")
                }

                if (!readonly && result.isNotBlank()) {
                    Button(
                        onClick = { onReplace(result) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Replace")
                    }
                } else {
                    Button(
                        onClick = {
                            shareText(context, result.ifBlank { selectedText })
                        },
                        enabled = result.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Share")
                    }
                }
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text("Close")
            }
        }
    }
}

@Composable
private fun TabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
    )
}

private fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("OmniAssist", text))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share"))
}
