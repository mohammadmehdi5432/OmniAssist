package com.omnassist.app

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.omnassist.app.data.AssistSettings
import com.omnassist.app.data.LANGUAGE_OPTIONS
import com.omnassist.app.data.TONE_OPTIONS
import com.omnassist.app.data.appLocaleFlagRes
import com.omnassist.app.data.languageFlagRes
import com.omnassist.app.data.languageLabelRes
import com.omnassist.app.data.toneLabelRes
import com.omnassist.app.overlay.EdgeHandleService
import com.omnassist.app.ui.theme.OmniAssistTheme
import com.omnassist.app.util.OfflineTranslator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource

class MainActivity : AppCompatActivity() {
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
                var setupOpen by remember { mutableStateOf(false) }
                var useProxy by remember { mutableStateOf(initial.useProxy) }
                var offlineMode by remember { mutableStateOf(initial.offlineMode) }
                var offlineFallback by remember { mutableStateOf(initial.offlineFallback) }
                var offlineStatus by remember { mutableStateOf<String?>(null) }
                var offlineDownloading by remember { mutableStateOf(false) }
                val uiScope = rememberCoroutineScope()
                val keys = remember {
                    mutableStateListOf<String>().also { list ->
                        if (initial.apiKeys.isEmpty()) list.add("") else list.addAll(initial.apiKeys)
                    }
                }

                var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(this@MainActivity)) }
                var edgeRunning by remember { mutableStateOf(initial.edgeEnabled) }
                var accessibilityEnabled by remember { mutableStateOf(isAccessibilityEnabled()) }

                fun persist(
                    nextSource: String = sourceLang,
                    nextTarget: String = targetLang,
                    nextExplain: String = explainLang,
                    nextTone: String = tone,
                    nextLocale: AppLocale = uiLocale,
                    nextKeys: List<String> = keys.toList(),
                    nextUseProxy: Boolean = useProxy,
                    nextOfflineMode: Boolean = offlineMode,
                    nextOfflineFallback: Boolean = offlineFallback,
                ) {
                    val cur = store.read()
                    store.save(
                        cur.copy(
                            apiKeys = nextKeys.map { it.trim() }.filter { it.isNotEmpty() },
                            sourceLang = nextSource,
                            targetLang = nextTarget,
                            explainLang = nextExplain,
                            tone = nextTone,
                            uiLocale = nextLocale,
                            useProxy = nextUseProxy,
                            offlineMode = nextOfflineMode,
                            offlineFallback = nextOfflineFallback,
                        ),
                    )
                }

                // Debounced auto-save when API keys change.
                LaunchedEffect(keys.toList()) {
                    delay(450)
                    persist(nextKeys = keys.toList())
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            overlayGranted = Settings.canDrawOverlays(this@MainActivity)
                            accessibilityEnabled = isAccessibilityEnabled()
                            edgeRunning = EdgeHandleService.isRunning()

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
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SectionCard(title = stringResource(R.string.section_ui_lang)) {
                                LocalePicker(selected = uiLocale) { locale ->
                                    uiLocale = locale
                                    // Persian UI → default translate target to Persian if still English.
                                    val nextTarget =
                                        if (locale == AppLocale.PERSIAN && targetLang == "English") {
                                            targetLang = "Persian"
                                            "Persian"
                                        } else {
                                            targetLang
                                        }
                                    persist(nextLocale = locale, nextTarget = nextTarget)
                                    AppCompatDelegate.setApplicationLocales(
                                        LocaleListCompat.forLanguageTags(locale.tag),
                                    )
                                    recreate()
                                }
                            }

                            SectionCard(
                                title = stringResource(R.string.section_route),
                                subtitle = stringResource(R.string.route_proxy_hint),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(stringResource(R.string.route_proxy))
                                    Switch(
                                        checked = useProxy,
                                        onCheckedChange = {
                                            useProxy = it
                                            persist(nextUseProxy = it)
                                        },
                                    )
                                }
                            }

                            SectionCard(
                                title = stringResource(R.string.section_offline),
                                subtitle = stringResource(R.string.offline_hint),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(stringResource(R.string.offline_mode))
                                    Switch(
                                        checked = offlineMode,
                                        onCheckedChange = {
                                            offlineMode = it
                                            persist(nextOfflineMode = it)
                                        },
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(stringResource(R.string.offline_fallback))
                                    Switch(
                                        checked = offlineFallback,
                                        onCheckedChange = {
                                            offlineFallback = it
                                            persist(nextOfflineFallback = it)
                                        },
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        if (offlineDownloading) return@OutlinedButton
                                        offlineDownloading = true
                                        offlineStatus = getString(R.string.offline_downloading)
                                        uiScope.launch {
                                            val toDownload = buildList {
                                                add(targetLang)
                                                if (sourceLang != "auto") add(sourceLang)
                                                add(initial.replyTargetLang)
                                                add("Persian")
                                                add("English")
                                                add("Chinese (Simplified)")
                                            }.filter { OfflineTranslator.mlKitCode(it) != null }.distinct()
                                            var allOk = true
                                            toDownload.forEachIndexed { idx, lang ->
                                                offlineStatus = "${getString(R.string.offline_downloading)} (${idx + 1}/${toDownload.size})"
                                                val r = OfflineTranslator.downloadModel(lang)
                                                if (r.isFailure) allOk = false
                                            }
                                            offlineDownloading = false
                                            offlineStatus = getString(
                                                if (allOk) R.string.offline_ready
                                                else R.string.offline_download_failed,
                                            )
                                        }
                                    },
                                    enabled = !offlineDownloading,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text(
                                        if (offlineDownloading) stringResource(R.string.offline_downloading)
                                        else stringResource(R.string.offline_download),
                                    )
                                }
                                offlineStatus?.let { msg ->
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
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
                                        visualTransformation = if (showKeys) {
                                            VisualTransformation.None
                                        } else {
                                            PasswordVisualTransformation()
                                        },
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

                            SectionCard(title = stringResource(R.string.section_languages)) {
                                LanguageDropdown(
                                    label = stringResource(R.string.section_source),
                                    options = LANGUAGE_OPTIONS,
                                    selected = sourceLang,
                                ) {
                                    sourceLang = it
                                    persist(nextSource = it)
                                }
                                Spacer(Modifier.height(10.dp))
                                LanguageDropdown(
                                    label = stringResource(R.string.section_target),
                                    options = LANGUAGE_OPTIONS.filter { it != "auto" },
                                    selected = targetLang,
                                ) {
                                    targetLang = it
                                    persist(nextTarget = it)
                                }
                                Spacer(Modifier.height(10.dp))
                                LanguageDropdown(
                                    label = stringResource(R.string.section_explain),
                                    options = LANGUAGE_OPTIONS.filter { it != "auto" },
                                    selected = explainLang,
                                ) {
                                    explainLang = it
                                    persist(nextExplain = it)
                                }
                            }

                            SectionCard(title = stringResource(R.string.section_tone)) {
                                ToneChips(selected = tone) {
                                    tone = it
                                    persist(nextTone = it)
                                }
                            }

                            SetupCard(
                                open = setupOpen,
                                onToggle = { setupOpen = !setupOpen },
                                overlayGranted = overlayGranted,
                                edgeRunning = edgeRunning,
                                accessibilityEnabled = accessibilityEnabled,
                                onEdgeChange = { on ->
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
                                onOpenAccessibility = {
                                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                },
                                onOpenAppSettings = {
                                    val uri = Uri.fromParts("package", packageName, null)
                                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
                                },
                            )

                            Spacer(Modifier.height(20.dp))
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
private fun HeaderBand() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.linearGradient(listOf(Color(0xFF0B1F33), Color(0xFF163A66), Color(0xFF2F6FED))),
            )
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 20.dp),
    ) {
        Column {
            Text(
                text = stringResource(R.string.app_name),
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.header_subtitle),
                color = Color.White.copy(alpha = 0.82f),
                style = MaterialTheme.typography.bodyMedium,
            )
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
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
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

@Composable
private fun SetupCard(
    open: Boolean,
    onToggle: () -> Unit,
    overlayGranted: Boolean,
    edgeRunning: Boolean,
    accessibilityEnabled: Boolean,
    onEdgeChange: (Boolean) -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.setup_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(R.string.setup_collapsed_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
            )
        }

        AnimatedVisibility(visible = open) {
            Column {
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.access_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                StatusLine(stringResource(R.string.status_overlay), overlayGranted)
                StatusLine(stringResource(R.string.status_edge_running), edgeRunning)
                StatusLine(stringResource(R.string.status_accessibility), accessibilityEnabled)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.edge_toggle))
                    Switch(checked = edgeRunning, onCheckedChange = onEdgeChange)
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onOpenAccessibility,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(stringResource(R.string.access_enable))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenAppSettings,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(stringResource(R.string.access_xiaomi))
                }
            }
        }
    }
}

@Composable
private fun StatusLine(label: String, ok: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 2.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(if (ok) Color(0xFF16A34A) else Color(0xFFDC2626)),
        )
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalePicker(selected: AppLocale, onSelect: (AppLocale) -> Unit) {
    val items = listOf(
        AppLocale.ENGLISH to stringResource(R.string.locale_en),
        AppLocale.PERSIAN to stringResource(R.string.locale_fa),
        AppLocale.ZH_HANS to stringResource(R.string.locale_zh_hans),
        AppLocale.ZH_HANT to stringResource(R.string.locale_zh_hant),
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (locale, label) ->
            FilterChip(
                selected = selected == locale,
                onClick = { onSelect(locale) },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FlagImage(appLocaleFlagRes(locale))
                        Spacer(Modifier.width(8.dp))
                        Text(label)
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

@Composable
private fun FlagImage(resId: Int) {
    Image(
        painter = painterResource(resId),
        contentDescription = null,
        modifier = Modifier
            .width(22.dp)
            .height(15.dp)
            .clip(RoundedCornerShape(3.dp))
            .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(3.dp)),
        contentScale = ContentScale.Crop,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguageDropdown(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = stringResource(languageLabelRes(selected))
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            leadingIcon = { FlagImage(languageFlagRes(selected)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FlagImage(languageFlagRes(option))
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(languageLabelRes(option)))
                        }
                    },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToneChips(selected: String, onSelect: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TONE_OPTIONS.forEach { option ->
            FilterChip(
                selected = option.equals(selected, ignoreCase = true),
                onClick = { onSelect(option) },
                label = { Text(stringResource(toneLabelRes(option))) },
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
