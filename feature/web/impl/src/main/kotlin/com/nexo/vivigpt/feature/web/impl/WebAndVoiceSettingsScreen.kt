package com.nexo.vivigpt.feature.web.impl

import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviAmbientBackground
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import com.nexo.vivigpt.core.designsystem.components.ViviSubScreenTopBar
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.SearchProviderKind
import com.nexo.vivigpt.core.model.VoiceEngine
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebAndVoiceSettingsScreen(
    viewModel: WebAndVoiceViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val context = LocalContext.current
    val samplePhrase = stringResource(R.string.voice_tts_sample_text)
    var groqDraft by remember(settings.groqApiKey) { mutableStateOf(settings.groqApiKey) }
    var groqKeyVisible by remember { mutableStateOf(false) }
    val activeProviderKey = settings.searchApiKeysByProvider[settings.searchProvider] ?: settings.searchApiKey
    var searchKeyDraft by remember(settings.searchProvider, activeProviderKey) { mutableStateOf(activeProviderKey) }
    var searchKeyVisible by remember { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }
    val savedToastText = stringResource(R.string.web_api_key_saved)

    val tts = remember(context) {
        TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
        }
    }
    DisposableEffect(tts) {
        onDispose {
            runCatching {
                tts.stop()
                tts.shutdown()
            }
        }
    }

    ViviAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                ViviSubScreenTopBar(
                    title = stringResource(R.string.web_voice_title),
                    subtitle = stringResource(R.string.web_voice_subtitle),
                    onBack = onBack,
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 820.dp)
                        .testTag("web_voice_settings_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        ViviGlassCard(shape = RoundedCornerShape(24.dp)) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                SectionHeader(
                                    icon = Icons.Outlined.Public,
                                    title = stringResource(R.string.web_search_card_title),
                                    subtitle = stringResource(R.string.web_search_card_sub),
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                ToggleRow(
                                    title = stringResource(R.string.web_keyless_title),
                                    subtitle = stringResource(R.string.web_keyless_sub),
                                    checked = settings.keylessMultiEngineSearch,
                                    testTag = "web_keyless_switch",
                                    onCheckedChange = {
                                        viewModel.onEvent(WebVoiceUiEvent.SetKeylessMultiEngine(it))
                                    },
                                )
                                Text(
                                    text = stringResource(R.string.chat_search_depth),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    SearchDepth.entries.forEach { depth ->
                                        FilterChip(
                                            selected = settings.searchDepth == depth,
                                            onClick = { viewModel.onEvent(WebVoiceUiEvent.SetSearchDepth(depth)) },
                                            label = { Text(depthLabel(depth)) },
                                            modifier = Modifier.testTag("depth_chip_${depth.name.lowercase()}"),
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                Text(
                                    text = stringResource(R.string.web_provider_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    SearchProviderKind.entries.forEach { provider ->
                                        FilterChip(
                                            selected = settings.searchProvider == provider.id,
                                            onClick = { viewModel.onEvent(WebVoiceUiEvent.SetSearchProvider(provider.id)) },
                                            label = { Text(searchProviderLabel(provider)) },
                                            modifier = Modifier.testTag("search_provider_chip_${provider.id}"),
                                        )
                                    }
                                }
                                AnimatedVisibility(visible = settings.searchProvider != SearchProviderKind.KEYLESS.id) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = searchKeyDraft,
                                            onValueChange = { searchKeyDraft = it },
                                            label = { Text(stringResource(R.string.web_api_key_label)) },
                                            placeholder = { Text(stringResource(R.string.providers_api_key_hint)) },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { searchKeyVisible = !searchKeyVisible },
                                                    modifier = Modifier.testTag("toggle_search_api_key_visibility"),
                                                ) {
                                                    Icon(
                                                        imageVector = if (searchKeyVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                        contentDescription = stringResource(
                                                            if (searchKeyVisible) R.string.providers_hide_api_key else R.string.providers_show_api_key,
                                                        ),
                                                    )
                                                }
                                            },
                                            visualTransformation = if (searchKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(
                                                autoCorrectEnabled = false,
                                                keyboardType = KeyboardType.Password,
                                            ),
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("search_api_key_input"),
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            OutlinedButton(
                                                enabled = !state.verifyingKey && searchKeyDraft.isNotBlank(),
                                                onClick = {
                                                    viewModel.onEvent(
                                                        WebVoiceUiEvent.VerifySearchApiKey(settings.searchProvider, searchKeyDraft),
                                                    )
                                                },
                                                modifier = Modifier.testTag("search_api_key_verify_button"),
                                            ) {
                                                if (state.verifyingKey) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp,
                                                    )
                                                } else {
                                                    Text(stringResource(R.string.web_verify_key))
                                                }
                                            }
                                            Button(
                                                onClick = {
                                                    viewModel.onEvent(
                                                        WebVoiceUiEvent.SaveSearchApiKey(settings.searchProvider, searchKeyDraft),
                                                    )
                                                    android.widget.Toast.makeText(
                                                        context,
                                                        savedToastText,
                                                        android.widget.Toast.LENGTH_SHORT,
                                                    ).show()
                                                },
                                                modifier = Modifier.testTag("search_api_key_save_button"),
                                            ) {
                                                Text(stringResource(R.string.providers_custom_save))
                                            }
                                        }
                                    }
                                }
                                state.verifyStatus?.let { status ->
                                    Text(
                                        text = status,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (status.startsWith("Failed", ignoreCase = true)) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                    )
                                }
                                TextButton(
                                    onClick = { viewModel.onEvent(WebVoiceUiEvent.ClearWebCache) },
                                    modifier = Modifier.testTag("web_clear_cache_button"),
                                ) {
                                    Text(stringResource(R.string.web_clear_cache))
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                ToggleRow(
                                    title = stringResource(R.string.web_offline_allow_title),
                                    subtitle = stringResource(R.string.web_offline_allow_sub),
                                    checked = settings.allowWebSearchOnOfflineModels,
                                    testTag = "web_offline_allow_switch",
                                    onCheckedChange = {
                                        viewModel.onEvent(WebVoiceUiEvent.SetAllowOfflineWebSearch(it))
                                    },
                                )
                            }
                        }
                    }

                    item {
                        ViviGlassCard(shape = RoundedCornerShape(24.dp)) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                SectionHeader(
                                    icon = Icons.Outlined.Mic,
                                    title = stringResource(R.string.voice_card_title),
                                    subtitle = stringResource(R.string.voice_stt_sub),
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                Text(
                                    text = stringResource(R.string.voice_stt_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = settings.voiceEngine == VoiceEngine.INBUILT,
                                        onClick = { viewModel.onEvent(WebVoiceUiEvent.SetVoiceEngine(VoiceEngine.INBUILT)) },
                                        label = { Text(stringResource(R.string.voice_stt_google)) },
                                        modifier = Modifier.testTag("stt_android_chip"),
                                    )
                                    FilterChip(
                                        selected = settings.voiceEngine == VoiceEngine.GROQ_WHISPER,
                                        onClick = {
                                            viewModel.onEvent(WebVoiceUiEvent.SetVoiceEngine(VoiceEngine.GROQ_WHISPER))
                                        },
                                        label = { Text(stringResource(R.string.voice_stt_groq)) },
                                        modifier = Modifier.testTag("stt_groq_chip"),
                                    )
                                }
                                AnimatedVisibility(visible = settings.voiceEngine == VoiceEngine.GROQ_WHISPER) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = groqDraft,
                                            onValueChange = { groqDraft = it },
                                            label = { Text(stringResource(R.string.providers_your_api_key)) },
                                            placeholder = { Text(stringResource(R.string.providers_api_key_hint)) },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { groqKeyVisible = !groqKeyVisible },
                                                    modifier = Modifier.testTag("toggle_groq_key_visibility"),
                                                ) {
                                                    Icon(
                                                        imageVector = if (groqKeyVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                        contentDescription = stringResource(
                                                            if (groqKeyVisible) R.string.providers_hide_api_key else R.string.providers_show_api_key,
                                                        ),
                                                    )
                                                }
                                            },
                                            visualTransformation = if (groqKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(
                                                autoCorrectEnabled = false,
                                                keyboardType = KeyboardType.Password,
                                            ),
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("groq_api_key_input"),
                                        )
                                        Button(
                                            onClick = { viewModel.onEvent(WebVoiceUiEvent.SaveGroqKey(groqDraft)) },
                                            modifier = Modifier.align(Alignment.End),
                                        ) {
                                            Text(stringResource(R.string.providers_custom_save))
                                        }
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.voice_tts_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = stringResource(R.string.voice_tts_sub),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = String.format(Locale.US, "%.2fx", settings.ttsRate),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = settings.ttsRate,
                                    onValueChange = { viewModel.onEvent(WebVoiceUiEvent.SetTtsRate(it)) },
                                    valueRange = 0.6f..1.8f,
                                    modifier = Modifier.testTag("tts_rate_slider"),
                                )
                                Text(
                                    text = stringResource(R.string.voice_tts_info),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(2.dp))
                                OutlinedButton(
                                    onClick = {
                                        if (ttsReady) {
                                            tts.language = Locale.getDefault()
                                            tts.setSpeechRate(settings.ttsRate.coerceIn(0.6f, 1.8f))
                                            tts.speak(samplePhrase, TextToSpeech.QUEUE_FLUSH, null, "vivi_preview")
                                        }
                                    },
                                    modifier = Modifier.testTag("tts_test_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.VolumeUp,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.size(8.dp))
                                    Text(stringResource(R.string.voice_tts_test))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun searchProviderLabel(provider: SearchProviderKind): String = when (provider) {
    SearchProviderKind.KEYLESS -> stringResource(R.string.web_provider_keyless)
    SearchProviderKind.TAVILY -> stringResource(R.string.web_provider_tavily)
    SearchProviderKind.EXA -> stringResource(R.string.web_provider_exa)
    SearchProviderKind.BRAVE -> stringResource(R.string.web_provider_brave)
    SearchProviderKind.SERPER -> stringResource(R.string.web_provider_serper)
    SearchProviderKind.SERPAPI -> stringResource(R.string.web_provider_serpapi)
    SearchProviderKind.JINA -> stringResource(R.string.web_provider_jina)
    SearchProviderKind.FIRECRAWL -> stringResource(R.string.web_provider_firecrawl)
    SearchProviderKind.PERPLEXITY -> stringResource(R.string.web_provider_perplexity)
}

@Composable
private fun SectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun depthLabel(depth: SearchDepth): String = when (depth) {
    SearchDepth.OFF -> stringResource(R.string.chat_search_depth_off)
    SearchDepth.INSTANT -> stringResource(R.string.chat_search_depth_instant)
    SearchDepth.AUTO -> stringResource(R.string.chat_search_depth_auto)
    SearchDepth.DEEP -> stringResource(R.string.chat_search_depth_deep)
    SearchDepth.DEEP_RESEARCH -> stringResource(R.string.chat_search_depth_research)
    SearchDepth.MAX_RESEARCH -> stringResource(R.string.chat_search_depth_max)
}
