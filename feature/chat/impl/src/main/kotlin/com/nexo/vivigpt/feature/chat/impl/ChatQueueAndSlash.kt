package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SettingsSuggest
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.QueueEntry
import com.nexo.vivigpt.core.model.SteeringMode

internal enum class QuickSlashCommand(val command: String, val icon: ImageVector) {
    BTW("/btw", Icons.Outlined.Forum),
    DEEP("/deep", Icons.Outlined.TravelExplore),
    PLAN("/plan", Icons.Outlined.Checklist),
    GOAL("/goal", Icons.Outlined.Flag),
    REMIND("/remind", Icons.Outlined.Schedule),
    ALARM("/alarm", Icons.Outlined.Alarm),
    TIMER("/timer", Icons.Outlined.Timer),
    RECALL("/recall", Icons.Outlined.History),
    TOOLS("/tools", Icons.Outlined.Build),
    IMPROVE("/improve", Icons.Outlined.AutoAwesome),
    COMPACT("/compact", Icons.Outlined.Compress),
    AUTOCOMPACT("/autocompact", Icons.Outlined.SettingsSuggest),
    CONTEXT("/context", Icons.Outlined.DataUsage),
    COST("/cost", Icons.Outlined.Paid),
    MODELS("/models", Icons.Outlined.SmartToy),
    AGENTS("/agents", Icons.Outlined.PersonOutline),
    ENV("/env", Icons.Outlined.Terminal),
    DOCTOR("/doctor", Icons.Outlined.MedicalServices),
    ARENA("/arena", Icons.Outlined.CompareArrows),
    IMAGINE("/imagine", Icons.Outlined.Image),
    VOICE("/voice", Icons.Outlined.Mic),
    CLEAR("/clear", Icons.Outlined.DeleteOutline),
}

@Composable
internal fun ComposerSlashMenu(
    rawInput: String,
    onSelect: (QuickSlashCommand) -> Unit,
) {
    val activeToken = remember(rawInput) {
        val lastToken = rawInput.substringAfterLast(' ').substringAfterLast('\n')
        when {
            rawInput.startsWith("/") && !rawInput.contains(' ') -> rawInput.removePrefix("/").lowercase()
            lastToken.startsWith("/") -> lastToken.removePrefix("/").lowercase()
            else -> null
        }
    }
    val matches = remember(activeToken) {
        val filter = activeToken ?: return@remember emptyList()
        QuickSlashCommand.entries.filter {
            filter.isEmpty() || it.command.removePrefix("/").startsWith(filter)
        }
    }
    AnimatedVisibility(
        visible = activeToken != null && matches.isNotEmpty(),
        enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
    ) {
        val glass = LocalViviGlass.current
        val scheme = MaterialTheme.colorScheme
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .testTag("slash_command_menu"),
            shape = RoundedCornerShape(22.dp),
            color = glass.glassSurfaceElevated,
            border = BorderStroke(1.dp, glass.glassBorder),
        ) {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.slash_menu_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
                matches.take(7).forEach { cmd ->
                    val subtitle = when (cmd) {
                        QuickSlashCommand.BTW -> stringResource(R.string.slash_btw_sub)
                        QuickSlashCommand.DEEP -> stringResource(R.string.slash_deep_sub)
                        QuickSlashCommand.PLAN -> stringResource(R.string.slash_plan_sub)
                        QuickSlashCommand.GOAL -> stringResource(R.string.slash_goal_sub)
                        QuickSlashCommand.REMIND -> stringResource(R.string.slash_remind_sub)
                        QuickSlashCommand.ALARM -> stringResource(R.string.slash_alarm_sub)
                        QuickSlashCommand.TIMER -> stringResource(R.string.slash_timer_sub)
                        QuickSlashCommand.RECALL -> stringResource(R.string.slash_recall_sub)
                        QuickSlashCommand.TOOLS -> stringResource(R.string.slash_tools_sub)
                        QuickSlashCommand.IMPROVE -> stringResource(R.string.slash_improve_sub)
                        QuickSlashCommand.COMPACT -> stringResource(R.string.slash_compact_sub)
                        QuickSlashCommand.AUTOCOMPACT -> stringResource(R.string.slash_autocompact_sub)
                        QuickSlashCommand.CONTEXT -> stringResource(R.string.slash_context_sub)
                        QuickSlashCommand.COST -> stringResource(R.string.slash_cost_sub)
                        QuickSlashCommand.MODELS -> stringResource(R.string.slash_models_sub)
                        QuickSlashCommand.AGENTS -> stringResource(R.string.slash_agents_sub)
                        QuickSlashCommand.ENV -> stringResource(R.string.slash_env_sub)
                        QuickSlashCommand.DOCTOR -> stringResource(R.string.slash_doctor_sub)
                        QuickSlashCommand.ARENA -> stringResource(R.string.slash_arena_sub)
                        QuickSlashCommand.IMAGINE -> stringResource(R.string.slash_imagine_sub)
                        QuickSlashCommand.VOICE -> stringResource(R.string.slash_voice_sub)
                        QuickSlashCommand.CLEAR -> stringResource(R.string.slash_clear_sub)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(cmd) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .background(ViviViolet.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(cmd.icon, contentDescription = null, tint = ViviViolet, modifier = Modifier.size(18.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cmd.command,
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MessageQueueCard(
    queuedEntries: List<QueueEntry>,
    steeringMode: SteeringMode,
    isGenerating: Boolean,
    onToggleSteeringMode: () -> Unit,
    onSendNow: (String) -> Unit,
    onEdit: (String) -> Unit,
    onReorder: (String, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
) {
    if (queuedEntries.isEmpty() && !isGenerating) return
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme

    if (queuedEntries.isEmpty()) return

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .testTag("message_queue_card"),
        shape = RoundedCornerShape(18.dp),
        color = glass.glassSurfaceElevated,
        border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.chat_queue_title, queuedEntries.size),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.chat_queue_pending),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                FilterChip(
                    selected = steeringMode == SteeringMode.AH_AUTO,
                    onClick = onToggleSteeringMode,
                    label = {
                        Text(
                            text = stringResource(
                                if (steeringMode == SteeringMode.AH_AUTO) R.string.chat_steering_auto else R.string.chat_steering_after,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    modifier = Modifier.heightIn(min = 36.dp),
                )
                TextButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("queue_clear_button"),
                ) {
                    Text(stringResource(R.string.chat_queue_clear))
                }
            }
            queuedEntries.forEachIndexed { idx, entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = entry.prompt,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (idx > 0) {
                        IconButton(
                            onClick = { onReorder(entry.id, -1) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (idx < queuedEntries.lastIndex) {
                        IconButton(
                            onClick = { onReorder(entry.id, 1) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                    IconButton(
                        onClick = { onSendNow(entry.id) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.chat_queue_send_now),
                            tint = ViviCyan,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(
                        onClick = { onEdit(entry.id) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.chat_queue_edit),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(
                        onClick = { onRemove(idx) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.chat_queue_clear),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}
