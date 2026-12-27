package com.nexo.vivigpt.feature.settings.impl

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.vivigpt.core.common.ReminderTimeResolver
import com.nexo.vivigpt.core.common.SettingsJsonCodecs
import com.nexo.vivigpt.core.data.ViviClockIntents
import com.nexo.vivigpt.core.data.ViviReminderScheduler
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviAmbientBackground
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import com.nexo.vivigpt.core.designsystem.components.ViviGlassIconButton
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.model.ReminderRecord
import com.nexo.vivigpt.core.model.ReminderRepeat
import java.util.Calendar
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemindersScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reminders = remember(state.settings.remindersJson) {
        SettingsJsonCodecs.decodeReminders(state.settings.remindersJson).sortedBy { it.triggerAtMs }
    }
    var hasNotifPermission by remember { mutableStateOf(ViviReminderScheduler.notificationsAllowed(context)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasNotifPermission = ViviReminderScheduler.notificationsAllowed(context)
    }

    var textDraft by remember { mutableStateOf("") }
    var aiPromptDraft by remember { mutableStateOf("") }
    var minutesDraft by remember { mutableStateOf("30") }
    var repeat by remember { mutableStateOf(ReminderRepeat.NONE) }
    var clockNotice by remember { mutableStateOf<String?>(null) }
    val clockUnavailableMsg = stringResource(R.string.reminders_clock_unavailable)

    ViviAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ViviGlassIconButton(onClick = onBack, modifier = Modifier.testTag("reminders_back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_item_reminders),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!hasNotifPermission) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.reminders_perm_missing),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                ) {
                                    Text(stringResource(R.string.reminders_perm_btn))
                                }
                            }
                        }
                    }
                }

                item {
                    ViviGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = ViviCyan)
                                Text(
                                    text = stringResource(R.string.reminders_add_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            OutlinedTextField(
                                value = textDraft,
                                onValueChange = { textDraft = it },
                                modifier = Modifier.fillMaxWidth().testTag("reminder_text_input"),
                                placeholder = { Text(stringResource(R.string.reminders_text_hint)) },
                                shape = RoundedCornerShape(16.dp),
                                maxLines = 2,
                            )
                            OutlinedTextField(
                                value = aiPromptDraft,
                                onValueChange = { aiPromptDraft = it },
                                modifier = Modifier.fillMaxWidth().testTag("reminder_ai_prompt_input"),
                                label = { Text(stringResource(R.string.reminders_ai_digest)) },
                                placeholder = { Text(stringResource(R.string.reminders_ai_prompt_hint)) },
                                shape = RoundedCornerShape(16.dp),
                                maxLines = 3,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = minutesDraft,
                                    onValueChange = { raw -> minutesDraft = raw.filter { it.isDigit() }.take(5) },
                                    modifier = Modifier.weight(1f).testTag("reminder_minutes_input"),
                                    label = { Text(stringResource(R.string.reminders_in_minutes)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(
                                        ReminderRepeat.NONE to R.string.reminders_repeat_none,
                                        ReminderRepeat.DAILY to R.string.reminders_repeat_daily,
                                        ReminderRepeat.WEEKLY to R.string.reminders_repeat_weekly,
                                    ).forEach { (r, labelRes) ->
                                        FilterChip(
                                            selected = repeat == r,
                                            onClick = { repeat = r },
                                            label = { Text(stringResource(labelRes)) },
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    val mins = minutesDraft.toIntOrNull()?.coerceIn(1, 43_200) ?: 30
                                    val clean = textDraft.trim()
                                    if (clean.isNotEmpty()) {
                                        val record = ReminderRecord(
                                            id = UUID.randomUUID().toString(),
                                            text = clean,
                                            triggerAtMs = ReminderTimeResolver.resolveMillis(
                                                nowMs = System.currentTimeMillis(),
                                                inMinutes = mins,
                                                repeat = repeat,
                                            ),
                                            repeat = repeat,
                                            enabled = true,
                                            createdAtMs = System.currentTimeMillis(),
                                            aiPrompt = aiPromptDraft.trim(),
                                        )
                                        val updated = reminders + record
                                        viewModel.onEvent(SettingsUiEvent.SaveReminders(updated))
                                        ViviReminderScheduler.schedule(context.applicationContext, record)
                                        textDraft = ""
                                        aiPromptDraft = ""
                                    }
                                },
                                enabled = textDraft.isNotBlank(),
                                modifier = Modifier.fillMaxWidth().testTag("reminder_schedule_btn"),
                            ) {
                                Text(stringResource(R.string.reminders_schedule_btn))
                            }
                        }
                    }
                }

                item {
                    ViviGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.reminders_clock_section),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val cal = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
                                        val ok = ViviClockIntents.setAlarm(
                                            context,
                                            cal.get(Calendar.HOUR_OF_DAY),
                                            cal.get(Calendar.MINUTE),
                                            "ViviGPT",
                                        )
                                        if (!ok) clockNotice = clockUnavailableMsg
                                    },
                                ) {
                                    Icon(Icons.Outlined.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(stringResource(R.string.reminders_clock_alarm))
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (!ViviClockIntents.setTimer(context, 300, "ViviGPT Timer")) {
                                            clockNotice = clockUnavailableMsg
                                        }
                                    },
                                ) {
                                    Icon(Icons.Outlined.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(stringResource(R.string.reminders_clock_timer_5))
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (!ViviClockIntents.setTimer(context, 1500, "ViviGPT Focus")) {
                                            clockNotice = clockUnavailableMsg
                                        }
                                    },
                                ) {
                                    Icon(Icons.Outlined.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(stringResource(R.string.reminders_clock_timer_25))
                                }
                            }
                            if (clockNotice != null) {
                                Text(
                                    text = clockNotice.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }

                if (reminders.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.reminders_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    items(reminders, key = { it.id }) { item ->
                        ViviGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${ReminderTimeResolver.formatTimestamp(item.triggerAtMs)} · ${item.repeat.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ViviIndigo,
                                    )
                                    if (item.aiPrompt.isNotBlank()) {
                                        Text(
                                            text = "AI: ${item.aiPrompt}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ViviCyan,
                                            maxLines = 2,
                                        )
                                    }
                                }
                                Switch(
                                    checked = item.enabled,
                                    onCheckedChange = { enabled ->
                                        val updatedRecord = item.copy(enabled = enabled)
                                        val list = reminders.map { if (it.id == item.id) updatedRecord else it }
                                        viewModel.onEvent(SettingsUiEvent.SaveReminders(list))
                                        ViviReminderScheduler.schedule(context.applicationContext, updatedRecord)
                                    },
                                )
                                IconButton(
                                    onClick = {
                                        val list = reminders.filterNot { it.id == item.id }
                                        viewModel.onEvent(SettingsUiEvent.SaveReminders(list))
                                        ViviReminderScheduler.cancel(context.applicationContext, item.id)
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete reminder",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
