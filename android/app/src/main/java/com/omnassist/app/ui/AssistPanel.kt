package com.omnassist.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omnassist.app.R
import com.omnassist.app.data.AssistSettings
import com.omnassist.app.network.AssistAction
import com.omnassist.app.network.AssistApi
import com.omnassist.app.network.AssistResult
import com.omnassist.app.util.MarkdownLite
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AssistOverlay(
    selectedText: String,
    readonly: Boolean,
    settings: AssistSettings,
    api: AssistApi,
    onTextChanged: (String) -> Unit,
    onReplace: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onDismiss,
                ),
        )
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            shadowElevation = 8.dp,
        ) {
            AssistPanelContent(
                selectedText = selectedText,
                readonly = readonly,
                settings = settings,
                api = api,
                onTextChanged = onTextChanged,
                onReplace = onReplace,
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
private fun AssistPanelContent(
    selectedText: String,
    readonly: Boolean,
    settings: AssistSettings,
    api: AssistApi,
    onTextChanged: (String) -> Unit,
    onReplace: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var tab by remember { mutableStateOf(AssistAction.TRANSLATE) }
    var inputText by remember(selectedText) { mutableStateOf(selectedText) }
    var result by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf("") }
    var autoRan by remember { mutableStateOf(false) }
    var usedKey by remember { mutableStateOf<Int?>(null) }
    var copiedFlash by remember { mutableStateOf(false) }

    LaunchedEffect(copiedFlash) {
        if (copiedFlash) {
            delay(1400)
            copiedFlash = false
        }
    }

    fun mapError(code: String): String = when (code) {
        "NO_KEYS" -> context.getString(R.string.err_no_keys)
        "EMPTY" -> context.getString(R.string.err_empty)
        "FAILED" -> context.getString(R.string.err_failed)
        else -> code
    }

    fun run(action: AssistAction) {
        if (inputText.isBlank()) {
            error = context.getString(R.string.err_no_input)
            return
        }
        scope.launch {
            loading = true
            error = null
            usedKey = null
            when (
                val res = api.assist(
                    settings,
                    action,
                    inputText,
                    question.takeIf { action == AssistAction.ASK },
                )
            ) {
                is AssistResult.Ok -> {
                    result = res.text
                    usedKey = res.keyIndex + 1
                }
                is AssistResult.Err -> {
                    result = ""
                    error = mapError(res.message)
                }
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (!autoRan && settings.apiKeys.isNotEmpty() && selectedText.isNotBlank()) {
            autoRan = true
            run(AssistAction.TRANSLATE)
        } else if (settings.apiKeys.isEmpty()) {
            error = context.getString(R.string.err_no_keys)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 20.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .width(40.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        )
        Spacer(Modifier.height(14.dp))

        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "${settings.sourceLang} → ${settings.targetLang} · ${settings.tone}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = inputText,
            onValueChange = {
                inputText = it
                onTextChanged(it)
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp, max = 140.dp),
            minLines = 2,
            label = { Text(stringResource(R.string.input_text_label)) },
        )

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = tab == AssistAction.TRANSLATE,
                onClick = {
                    tab = AssistAction.TRANSLATE
                    run(AssistAction.TRANSLATE)
                },
                label = { Text(stringResource(R.string.action_translate)) },
            )
            FilterChip(
                selected = tab == AssistAction.EXPLAIN,
                onClick = {
                    tab = AssistAction.EXPLAIN
                    run(AssistAction.EXPLAIN)
                },
                label = { Text(stringResource(R.string.action_explain)) },
            )
            FilterChip(
                selected = tab == AssistAction.ASK,
                onClick = { tab = AssistAction.ASK },
                label = { Text(stringResource(R.string.action_ask)) },
            )
        }

        if (tab == AssistAction.ASK) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                label = { Text(stringResource(R.string.ask_hint)) },
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { run(AssistAction.ASK) },
                enabled = !loading && question.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_ask))
            }
        }

        Spacer(Modifier.height(14.dp))

        when {
            loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalArrangement = Arrangement.Center,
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
                    text = if (tab == AssistAction.EXPLAIN) {
                        MarkdownLite.toAnnotated(result)
                    } else {
                        AnnotatedString(result)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp, max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                )
                usedKey?.let {
                    Text(
                        text = stringResource(R.string.used_key, it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            else -> {
                Text(
                    text = stringResource(R.string.pick_action),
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
                    val raw = result.ifBlank { inputText }
                    val toCopy = if (tab == AssistAction.EXPLAIN && result.isNotBlank()) {
                        MarkdownLite.toAnnotated(raw).text
                    } else {
                        raw
                    }
                    copyText(context, toCopy)
                    copiedFlash = true
                },
                enabled = !copiedFlash && (result.isNotBlank() || selectedText.isNotBlank()),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    if (copiedFlash) Icons.Default.Check else Icons.Default.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (copiedFlash) stringResource(R.string.copied)
                    else stringResource(R.string.copy),
                )
            }

            if (!readonly && result.isNotBlank()) {
                Button(
                    onClick = { onReplace(result) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.replace))
                }
            } else {
                Button(
                    onClick = { shareText(context, result.ifBlank { inputText }) },
                    enabled = result.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.share))
                }
            }
        }

        TextButton(
            onClick = onDismiss,
            modifier = Modifier.align(Alignment.End),
        ) {
            Text(stringResource(R.string.close))
        }
    }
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
    context.startActivity(Intent.createChooser(intent, null))
}
