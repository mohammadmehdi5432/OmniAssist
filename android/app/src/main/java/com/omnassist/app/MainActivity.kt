package com.omnassist.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.omnassist.app.data.AssistSettings
import com.omnassist.app.data.LANGUAGE_OPTIONS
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
                var showKey by remember { mutableStateOf(false) }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF0F3D3E),
                                    Color(0xFF1A4F50),
                                    Color(0xFFF7F3EC),
                                ),
                            ),
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                    ) {
                        Text(
                            text = "OmniAssist",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Text(
                            text = "Select text in any app → OmniAssist. Your Gemini key stays on your phone; requests go through your proxy.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Connection",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            OutlinedTextField(
                                value = settings.serverUrl,
                                onValueChange = { settings = settings.copy(serverUrl = it) },
                                label = { Text("Proxy URL") },
                                supportingText = {
                                    Text("Phone: http://141.11.45.43:8787 · Emulator: http://10.0.2.2:8787")
                                },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = settings.apiKey,
                                onValueChange = { settings = settings.copy(apiKey = it) },
                                label = { Text("Gemini API key") },
                                visualTransformation = if (showKey) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    FilterChip(
                                        selected = showKey,
                                        onClick = { showKey = !showKey },
                                        label = { Text(if (showKey) "Hide" else "Show") },
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                            )

                            Spacer(Modifier.height(4.dp))
                            Text("Source language", fontWeight = FontWeight.Medium)
                            ChipRow(
                                options = LANGUAGE_OPTIONS,
                                selected = settings.sourceLang,
                            ) { settings = settings.copy(sourceLang = it) }

                            Text("Target language", fontWeight = FontWeight.Medium)
                            ChipRow(
                                options = LANGUAGE_OPTIONS.filter { it != "auto" },
                                selected = settings.targetLang,
                            ) { settings = settings.copy(targetLang = it) }

                            Text("Explain / Ask replies in", fontWeight = FontWeight.Medium)
                            ChipRow(
                                options = LANGUAGE_OPTIONS.filter { it != "auto" },
                                selected = settings.explainLang,
                            ) { settings = settings.copy(explainLang = it) }

                            Text("Tone", fontWeight = FontWeight.Medium)
                            ChipRow(
                                options = TONE_OPTIONS,
                                selected = settings.tone,
                            ) { settings = settings.copy(tone = it) }

                            Button(
                                onClick = {
                                    store.save(settings)
                                    Toast.makeText(this@MainActivity, "Saved", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Save settings")
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "How to use",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text("1. Open Telegram / WeChat / Tandem.")
                            Text("2. Long-press or double-tap to select text.")
                            Text("3. Tap OmniAssist in the system text menu.")
                            Text("4. Translate & Polish, Explain, or Ask AI.")
                            Text("5. In editable fields, Replace writes the result back.")
                            Text(
                                text = "Tip: some apps hide the system menu on received messages — copy the text or select inside the input box.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.height(40.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@androidx.compose.runtime.Composable
private fun ChipRow(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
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
