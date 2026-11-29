package com.omnassist.app

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.omnassist.app.data.AppLocale
import com.omnassist.app.data.LANGUAGE_OPTIONS
import com.omnassist.app.data.TONE_OPTIONS
import com.omnassist.app.overlay.EdgeHandleService
import com.omnassist.app.ui.theme.OmniAssistTheme

class MainActivity : ComponentActivity() {
    private var awaitingOverlayGrant: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = (application as OmniAssistApp).settings

        setContent {
            OmniAssistTheme {
                val initial = remember { store.read() }
                var sourceLang by remember { mutableStateOf(initial.sourceLang) }
                var targetLang by remember { mutableStateOf(initial.targetLang) }
                var explainLang by remember { mutableStateOf(initial.explainLang) }
                var tone by remember { mutableStateOf(initial.tone) }
                var uiLocale by remember { mutableStateOf(initial.uiLocale) }
                var showKeys by remember { mutableStateOf(false) }
                val keys = remember {
                    mutableStateListOf<String>().also { list ->
                        if (initial.apiKeys.isEmpty()) list.add("") else list.addAll(initial.apiKeys)
                    }
                }
                var testText by remember { mutableStateOf("") }

                var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(this@MainActivity)) }
                var edgeRunning by remember { mutableStateOf(initial.edgeEnabled) }
                var accessibilityEnabled by remember { mutableStateOf(isAccessibilityEnabled()) }
                var processOk by remember { mutableStateOf(TextMenuStatus.isProcessTextRegistered(this@MainActivity)) }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            overlayGranted = Settings.canDrawOverlays(this@MainActivity)
                            accessibilityEnabled = isAccessibilityEnabled()
                            edgeRunning = EdgeHandleService.isRunning()
                            processOk = TextMenuStatus.isProcessTextRegistered(this@MainActivity)

                            if ((awaitingOverlayGrant || store.read().edgeEnabled) && overlayGranted) {
                                EdgeHandleService.start(this@MainActivity)
                                edgeRunning = true
                            }
                            if (!overlayGranted) {
                                edgeRunning = false
                            }
                            awaitingOverlayGrant = false
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding(),
                    ) {
                        HeaderBand()

                        Column(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            SectionCard(
                                title = stringResource(R.string.access_title),
                                subtitle = stringResource(R.string.access_body),
                            ) {
                                StatusLine(
                                    label = stringResource(R.string.status_overlay),
                                    ok = overlayGranted,
                                )
                                StatusLine(
                                    label = stringResource(R.string.status_edge_running),
                                    ok = edgeRunning,
                                )
                                StatusLine(
                                    label = stringResource(R.string.status_accessibility),
                                    ok = accessibilityEnabled,
                                )
                                StatusLine(
                                    label = if (processOk) stringResource(R.string.access_status_ok)
                                    else stringResource(R.string.access_status_bad),
                                    ok = processOk,
                                )

                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(stringResource(R.string.edge_toggle))
                                    Switch(
                                        checked = edgeRunning,
                                        onCheckedChange = { on ->
                                            if (on) {
                                                store.setEdgeEnabled(true)
                                                if (!Settings.canDrawOverlays(this@MainActivity)) {
                                                    awaitingOverlayGrant = true
                                                    startActivity(
                                                        Intent(
                                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                            Uri.parse("package:$packageName"),
                                                        ),
                                                    )
                                                } else {
                                                    EdgeHandleService.start(this@MainActivity)
                                                    edgeRunning = true
                                                }
                                            } else {
                                                store.setEdgeEnabled(false)
                                                EdgeHandleService.stop(this@MainActivity)
                                                edgeRunning = false
                                            }
                                        },
                                    )
                                }

                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text(stringResource(R.string.access_enable))
                                }

                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        val uri = Uri.fromParts("package", packageName, null)
                                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text(stringResource(R.string.access_xiaomi))
                                }
                            }

                            SectionCard(title = stringResource(R.string.section_ui_lang)) {
                                LocalePicker(selected = uiLocale) { locale ->
                                    uiLocale = locale
                                    store.save(
                                        store.read().copy(
                                            apiKeys = keys.map { it.trim() }.filter { it.isNotEmpty() },
                                            sourceLang = sourceLang,
                                            targetLang = targetLang,
                                            explainLang = explainLang,
                                            tone = tone,
                                            uiLocale = locale,
                                        ),
                                    )
                                    AppCompatDelegate.setApplicationLocales(
                                        LocaleListCompat.forLanguageTags(locale.tag),
                                    )
                                    recreate()
                                }
                            }

                            SectionCard(
                                title = stringResource(R.string.section_keys),
                                subtitle = stringResource(R.string.keys_hint),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    IconButton(onClick = { showKeys = !showKeys }) {
                                        Icon(
                                            if (showKeys) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                keys.forEachIndexed { index, value ->
                                    OutlinedTextField(
                                        value = value,
                                        onValueChange = { keys[index] = it },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 10.dp),
                                        singleLine = true,
                                        label = { Text(stringResource(R.string.key_label, index + 1)) },
                                        placeholder = { Text(stringResource(R.string.key_placeholder)) },
                                        visualTransformation = if (showKeys) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            if (keys.size > 1) {
                                                IconButton(onClick = { keys.removeAt(index) }) {
                                                    Icon(
                                                        Icons.Default.DeleteOutline,
                                                        contentDescription = stringResource(R.string.remove_key),
                                                        tint = MaterialTheme.colorScheme.error,
                                                    )
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = fieldColors(),
                                    )
                                }
                                OutlinedButton(
                                    onClick = { keys.add("") },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.add_key))
                                }
                            }

                            SectionCard(title = stringResource(R.string.section_source)) {
                                ChipGrid(LANGUAGE_OPTIONS, sourceLang) { sourceLang = it }
                            }
                            SectionCard(title = stringResource(R.string.section_target)) {
                                ChipGrid(LANGUAGE_OPTIONS.filter { it != "auto" }, targetLang) { targetLang = it }
                            }
                            SectionCard(title = stringResource(R.string.section_explain)) {
                                ChipGrid(LANGUAGE_OPTIONS.filter { it != "auto" }, explainLang) { explainLang = it }
                            }
                            SectionCard(title = stringResource(R.string.section_tone)) {
                                ChipGrid(TONE_OPTIONS, tone) { tone = it }
                            }

                            SectionCard(
                                title = stringResource(R.string.test_box_title),
                                subtitle = stringResource(R.string.test_box_hint),
                            ) {
                                OutlinedTextField(
                                    value = testText,
                                    onValueChange = { testText = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    minLines = 3,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fieldColors(),
                                )
                            }

                            Button(
                                onClick = {
                                    val cleaned = keys.map { it.trim() }.filter { it.isNotEmpty() }
                                    if (cleaned.isEmpty()) {
                                        Toast.makeText(this@MainActivity, getString(R.string.err_no_keys), Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    store.save(
                                        store.read().copy(
                                            apiKeys = cleaned,
                                            sourceLang = sourceLang,
                                            targetLang = targetLang,
                                            explainLang = explainLang,
                                            tone = tone,
                                            uiLocale = uiLocale,
                                        ),
                                    )
                                    keys.clear(); keys.addAll(cleaned)
                                    Toast.makeText(this@MainActivity, getString(R.string.saved), Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            ) {
                                Text(stringResource(R.string.save), style = MaterialTheme.typography.labelLarge)
                            }
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = ComponentName(this, OmniAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':').apply { setString(enabled) }
        for (item in splitter) {
            if (item.equals(expected, ignoreCase = true)) return true
        }
        return false
    }
}

@Composable
private fun StatusLine(label: String, ok: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✅" else "❌")
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun HeaderBand() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(listOf(Color(0xFF0B1F33), Color(0xFF163A66), Color(0xFF2F6FED))),
            )
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("OA", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = stringResource(R.string.header_subtitle),
                    color = Color.White.copy(alpha = 0.82f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalePicker(selected: AppLocale, onSelect: (AppLocale) -> Unit) {
    val items = listOf(
        Triple(AppLocale.ENGLISH, "🇬🇧", stringResource(R.string.locale_en)),
        Triple(AppLocale.PERSIAN, "🇮🇷", stringResource(R.string.locale_fa)),
        Triple(AppLocale.ZH_HANS, "🇨🇳", stringResource(R.string.locale_zh_hans)),
        Triple(AppLocale.ZH_HANT, "🇹🇼", stringResource(R.string.locale_zh_hant)),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (locale, flag, label) ->
            FilterChip(
                selected = selected == locale,
                onClick = { onSelect(locale) },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(flag, fontSize = 16.sp); Spacer(Modifier.width(6.dp)); Text(label)
                    }
                },
                shape = RoundedCornerShape(22.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipGrid(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = option.equals(selected, ignoreCase = true),
                onClick = { onSelect(option) },
                label = { Text(option) },
                shape = RoundedCornerShape(22.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
)
