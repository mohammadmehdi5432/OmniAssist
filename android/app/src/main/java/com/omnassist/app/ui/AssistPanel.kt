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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.dp
import com.omnassist.app.R
import com.omnassist.app.data.AssistSettings
import com.omnassist.app.network.AssistAction
import com.omnassist.app.network.AssistApi
import com.omnassist.app.network.AssistResult
import com.omnassist.app.util.MarkdownLite
import com.omnassist.app.util.OfflineTranslator
import com.omnassist.app.util.TtsHelper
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
    var panelExpanded by remember { mutableStateOf(false) }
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
                .then(if (panelExpanded) Modifier.fillMaxHeight() else Modifier)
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
                onExpandedChange = { panelExpanded = it },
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
    onExpandedChange: (Boolean) -> Unit,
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
    var copiedFlash by remember { mutableStateOf(false) }
    var resultExpanded by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    var resultIsOffline by remember { mutableStateOf(false) }
    var inputCopiedFlash by remember { mutableStateOf(false) }

    val tts = remember(context) {
        TtsHelper(context) { speaking -> isSpeaking = speaking }
    }
    DisposableEffect(tts) {
        onDispose { tts.release() }
    }

    fun setExpanded(value: Boolean) {
        resultExpanded = value
        onExpandedChange(value)
    }

    LaunchedEffect(copiedFlash) {
        if (copiedFlash) {
            delay(1400)
            copiedFlash = false
        }
    }

    LaunchedEffect(inputCopiedFlash) {
        if (inputCopiedFlash) {
            delay(1200)
            inputCopiedFlash = false
        }
    }

    fun mapError(code: String): String = when (code) {
        "NO_KEYS" -> context.getString(R.string.err_no_keys)
        "EMPTY" -> context.getString(R.string.err_empty)
        "FAILED" -> context.getString(R.string.err_failed)
        "ERR_INVALID_KEY" -> context.getString(R.string.err_invalid_key)
        "ERR_QUOTA" -> context.getString(R.string.err_quota)
        "ERR_TIMEOUT" -> context.getString(R.string.err_timeout)
        "ERR_BLOCKED" -> context.getString(R.string.err_blocked)
        "ERR_SERVER" -> context.getString(R.string.err_server)
        "ERR_NETWORK" -> context.getString(R.string.err_network)
        "ERR_PROVIDER" -> context.getString(R.string.err_provider)
        "ERR_QUESTION_REQUIRED" -> context.getString(R.string.err_question_required)
        else -> if (code.startsWith("ERR_")) context.getString(R.string.err_provider) else code
    }

    fun run(action: AssistAction) {
        if (inputText.isBlank()) {
            error = context.getString(R.string.err_no_input)
            return
        }
        tts.stop()
        scope.launch {
            loading = true
            error = null
            resultIsOffline = false

            if (action == AssistAction.TRANSLATE && settings.offlineMode) {
                when (
                    val off = OfflineTranslator.translate(
                        text = inputText,
                        sourceLang = settings.sourceLang,
                        targetLang = settings.targetLang,
                        allowDownload = true,
                    )
                ) {
                    is OfflineTranslator.Outcome.Ok -> {
                        result = off.text
                        resultIsOffline = true
                    }
                    is OfflineTranslator.Outcome.Err -> {
                        result = ""
                        error = when (off.reason) {
                            "UNSUPPORTED" -> context.getString(R.string.offline_unsupported)
                            "MODEL_MISSING" -> context.getString(R.string.offline_model_missing)
                            else -> context.getString(R.string.offline_download_failed)
                        }
                    }
                }
                loading = false
                return@launch
            }

            if (settings.apiKeys.isEmpty() && action == AssistAction.TRANSLATE && settings.offlineFallback) {
                val off = OfflineTranslator.translate(
                    text = inputText,
                    sourceLang = settings.sourceLang,
                    targetLang = settings.targetLang,
                    allowDownload = false,
                )
                if (off is OfflineTranslator.Outcome.Ok) {
                    result = off.text
                    resultIsOffline = true
                    loading = false
                    return@launch
                }
            }

            when (
                val res = api.assist(
                    settings = settings,
                    action = action,
                    text = inputText,
                    question = question.takeIf { action == AssistAction.ASK },
                    context = settings.lastContextOriginal.takeIf { it.isNotBlank() },
                )
            ) {
                is AssistResult.Ok -> {
                    result = res.text
                    if (action == AssistAction.EXPLAIN) setExpanded(true)
                }
                is AssistResult.Err -> {
                    val canFallback = action == AssistAction.TRANSLATE &&
                        settings.offlineFallback &&
                        res.code in setOf("ERR_NETWORK", "ERR_TIMEOUT", "ERR_QUOTA", "ERR_SERVER")
                    if (canFallback) {
                        val off = OfflineTranslator.translate(
                            text = inputText,
                            sourceLang = settings.sourceLang,
                            targetLang = settings.targetLang,
                            allowDownload = false,
                        )
                        if (off is OfflineTranslator.Outcome.Ok) {
                            result = off.text
                            resultIsOffline = true
                            loading = false
                            return@launch
                        }
                    }
                    result = ""
                    error = mapError(res.code)
                }
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (!autoRan && selectedText.isNotBlank() &&
            (settings.apiKeys.isNotEmpty() || settings.offlineMode || settings.offlineFallback)
        ) {
            autoRan = true
            run(AssistAction.TRANSLATE)
        } else if (settings.apiKeys.isEmpty() && !settings.offlineMode) {
            error = context.getString(R.string.err_no_keys)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (resultExpanded) Modifier.fillMaxHeight() else Modifier)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 40.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                )
            }
            if (result.isNotBlank()) {
                IconButton(onClick = { setExpanded(!resultExpanded) }) {
                    Icon(
                        if (resultExpanded) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = stringResource(
                            if (resultExpanded) R.string.collapse else R.string.expand,
                        ),
                    )
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
            }
        }

        if (!resultExpanded) {
            Spacer(Modifier.height(8.dp))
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
                trailingIcon = {
                    if (inputText.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    copyText(context, inputText)
                                    inputCopiedFlash = true
                                },
                            ) {
                                Icon(
                                    if (inputCopiedFlash) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = stringResource(R.string.copy_input),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    tts.stop()
                                    inputText = ""
                                    onTextChanged("")
                                    result = ""
                                    resultIsOffline = false
                                    error = null
                                    setExpanded(false)
                                },
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = stringResource(R.string.clear_input),
                                )
                            }
                        }
                    }
                },
            )

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = tab == AssistAction.TRANSLATE,
                    onClick = {
                        tab = AssistAction.TRANSLATE
                        setExpanded(false)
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
        } else {
            Spacer(Modifier.height(8.dp))
        }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (resultIsOffline) {
                        Text(
                            text = stringResource(R.string.offline_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    IconButton(
                        onClick = {
                            val spokenLang = if (tab == AssistAction.EXPLAIN) {
                                settings.explainLang
                            } else {
                                settings.targetLang
                            }
                            tts.toggle(result, spokenLang)
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            if (isSpeaking) Icons.Default.Stop else Icons.Default.VolumeUp,
                            contentDescription = stringResource(
                                if (isSpeaking) R.string.stop_speak else R.string.speak,
                            ),
                            tint = if (isSpeaking) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    text = if (tab == AssistAction.EXPLAIN) {
                        MarkdownLite.toAnnotated(result)
                    } else {
                        AnnotatedString(result)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (resultExpanded) Modifier.weight(1f)
                            else Modifier.heightIn(min = 72.dp, max = 260.dp),
                        )
                        .verticalScroll(rememberScrollState()),
                )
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
