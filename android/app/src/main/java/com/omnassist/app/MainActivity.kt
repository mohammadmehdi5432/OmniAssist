package com.omnassist.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.omnassist.app.data.AppLocale
import com.omnassist.app.data.LANGUAGE_OPTIONS
import com.omnassist.app.data.SettingsStore
import com.omnassist.app.data.TONE_OPTIONS
import com.omnassist.app.ui.theme.OmniAssistTheme

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = (application as OmniAssistApp).settings

        setContent {
            OmniAssistTheme {
                var settings by remember { mutableStateOf(store.read()) }
                var keysText by remember { mutableStateOf(settings.apiKeysText) }
                var showKeys by remember { mutableStateOf(false) }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp, bottom = 20.dp),
                        )

                        SettingsCard {
                            Text(
                                text = stringResource(R.string.section_ui_lang),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(Modifier.height(8.dp))
                            LocaleRow(selected = settings.uiLocale) { locale ->
                                settings = settings.copy(uiLocale = locale)
                                store.save(settings.copy(apiKeys = SettingsStore.parseKeys(keysText)))
                                AppCompatDelegate.setApplicationLocales(
                                    LocaleListCompat.forLanguageTags(locale.tag),
                                )
                            }

                            Spacer(Modifier.height(18.dp))
                            Text(
                                text = stringResource(R.string.section_keys),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.keys_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                            )
                            OutlinedTextField(
                                value = keysText,
                                onValueChange = { keysText = it },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 3,
                                maxLines = 8,
                                visualTransformation = if (showKeys) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                label = { Text("API keys") },
                            )
                            TextButton(onClick = { showKeys = !showKeys }) {
                                Text(
                                    if (showKeys) stringResource(R.string.hide)
                                    else stringResource(R.string.show),
                                )
                            }

                            Spacer(Modifier.height(8.dp))
                            LabeledChips(
                                label = stringResource(R.string.section_source),
                                options = LANGUAGE_OPTIONS,
                                selected = settings.sourceLang,
                            ) { settings = settings.copy(sourceLang = it) }

                            LabeledChips(
                                label = stringResource(R.string.section_target),
                                options = LANGUAGE_OPTIONS.filter { it != "auto" },
                                selected = settings.targetLang,
                            ) { settings = settings.copy(targetLang = it) }

                            LabeledChips(
                                label = stringResource(R.string.section_explain),
                                options = LANGUAGE_OPTIONS.filter { it != "auto" },
                                selected = settings.explainLang,
                            ) { settings = settings.copy(explainLang = it) }

                            LabeledChips(
                                label = stringResource(R.string.section_tone),
                                options = TONE_OPTIONS,
                                selected = settings.tone,
                            ) { settings = settings.copy(tone = it) }

                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    val next = settings.copy(
                                        apiKeys = SettingsStore.parseKeys(keysText),
                                    )
                                    store.save(next)
                                    settings = next
                                    Toast.makeText(
                                        this@MainActivity,
                                        getString(R.string.saved),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.save))
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        SettingsCard {
                            Text(
                                text = stringResource(R.string.how_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(Modifier.height(8.dp))
                            HowLine("1", stringResource(R.string.how_1))
                            HowLine("2", stringResource(R.string.how_2))
                            HowLine("3", stringResource(R.string.how_3))
                            HowLine("4", stringResource(R.string.how_4))
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.how_tip),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = { content() },
    )
}

@Composable
private fun HowLine(num: String, text: String) {
    Text(
        text = "$num. $text",
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(vertical = 2.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocaleRow(selected: AppLocale, onSelect: (AppLocale) -> Unit) {
    val items = listOf(
        AppLocale.ENGLISH to stringResource(R.string.locale_en),
        AppLocale.PERSIAN to stringResource(R.string.locale_fa),
        AppLocale.ZH_HANS to stringResource(R.string.locale_zh_hans),
        AppLocale.ZH_HANT to stringResource(R.string.locale_zh_hant),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (locale, label) ->
            FilterChip(
                selected = selected == locale,
                onClick = { onSelect(locale) },
                label = { Text(label) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabeledChips(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option.equals(selected, ignoreCase = true),
                onClick = { onSelect(option) },
                label = { Text(option) },
            )
        }
    }
}
