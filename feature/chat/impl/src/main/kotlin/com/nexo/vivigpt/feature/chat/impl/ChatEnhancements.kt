package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DataSaverOn
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import kotlinx.coroutines.delay

/**
 * Slim scroll progress cue shown underneath horizontally overflowing Markdown tables.
 */
@Composable
internal fun TableScrollIndicator(scroll: ScrollState, inkColor: Color) {
    if (scroll.maxValue <= 0 || scroll.maxValue == Int.MAX_VALUE) return
    val scheme = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp),
        ) {
            val visibleRatio = size.width / (size.width + scroll.maxValue)
            val thumbW = (size.width * visibleRatio).coerceIn(20.dp.toPx().coerceAtMost(size.width), size.width)
            val frac = scroll.value.toFloat() / scroll.maxValue
            val startX = (size.width - thumbW) * if (rtl) 1f - frac else frac
            drawRoundRect(
                color = inkColor.copy(alpha = 0.14f),
                cornerRadius = CornerRadius(size.height),
            )
            drawRoundRect(
                color = scheme.primary.copy(alpha = 0.85f),
                topLeft = Offset(startX, 0f),
                size = Size(thumbW, size.height),
                cornerRadius = CornerRadius(size.height),
            )
        }
        Text(
            text = stringResource(R.string.msg_table_swipe_hint),
            style = MaterialTheme.typography.labelSmall,
            color = inkColor.copy(alpha = 0.62f),
        )
    }
}

/**
 * Compact "Sections" jump menu shown when an assistant reply contains 3+ Markdown headings.
 */
@Composable
internal fun AnswerOutlineDropdown(
    headings: List<String>,
    inkColor: Color,
    modifier: Modifier = Modifier,
) {
    if (headings.size < 3) return
    var expanded by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme

    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(50),
            color = inkColor.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, inkColor.copy(alpha = 0.14f)),
            modifier = Modifier
                .heightIn(min = 36.dp)
                .clip(RoundedCornerShape(50))
                .clickable { expanded = true }
                .testTag("answer_outline_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.FormatListBulleted,
                    contentDescription = null,
                    tint = ViviViolet,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "${stringResource(R.string.msg_answer_outline)} (${headings.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = inkColor,
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = scheme.surfaceContainerHigh,
            shape = RoundedCornerShape(18.dp),
        ) {
            headings.forEachIndexed { idx, heading ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "${idx + 1}. $heading",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    onClick = { expanded = false },
                )
            }
        }
    }
}

/**
 * Staggered spring-animated follow-up row shown under the latest finished answer.
 */
@Composable
internal fun FollowUpActionStrip(
    messageKey: String,
    followUps: List<String> = emptyList(),
    onSendFollowUp: (String) -> Unit = {},
    onDigDeeper: () -> Unit,
    onQuickQuote: () -> Unit,
) {
    val rise = remember(messageKey) { Animatable(0f) }
    LaunchedEffect(messageKey) {
        delay(80L)
        rise.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 420f))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .graphicsLayer {
                alpha = rise.value.coerceIn(0f, 1f)
                translationY = (1f - rise.value) * 12.dp.toPx()
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (followUps.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.rich_followups_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                followUps.forEach { question ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = LocalViviGlass.current.glassSurfaceElevated,
                        border = BorderStroke(1.dp, ViviViolet.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSendFollowUp(question) }
                            .testTag("follow_up_chip"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = ViviViolet,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = question,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = onDigDeeper,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("follow_up_dig_deeper"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.TravelExplore,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.chat_dig_deeper),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = LocalViviGlass.current.glassSurfaceElevated,
                border = BorderStroke(1.dp, LocalViviGlass.current.glassBorder),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onQuickQuote),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FormatQuote,
                        contentDescription = null,
                        tint = ViviCyan,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.msg_quote_reply),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

/**
 * Long-press sheet for sent user messages (Copy, Quote reply, Edit in composer).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UserMessageOptionsSheet(
    text: String,
    onCopy: () -> Unit,
    onQuote: () -> Unit,
    onEditInComposer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.msg_actions_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            if (text.isNotBlank()) {
                Text(
                    text = text.take(180),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            SheetActionRow(Icons.Outlined.ContentCopy, stringResource(R.string.msg_copy)) {
                onDismiss(); onCopy()
            }
            SheetActionRow(Icons.Outlined.FormatQuote, stringResource(R.string.msg_quote_reply)) {
                onDismiss(); onQuote()
            }
            SheetActionRow(Icons.Outlined.Edit, stringResource(R.string.msg_edit_and_resend)) {
                onDismiss(); onEditInComposer()
            }
        }
    }
}

@Composable
private fun SheetActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val glass = LocalViviGlass.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = glass.glassSurfaceElevated,
        border = BorderStroke(1.dp, glass.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(ViviIndigo.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = ViviViolet, modifier = Modifier.size(18.dp))
            }
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
        }
    }
}

internal enum class QuickSlashCommand(val command: String, val icon: ImageVector) {
    BTW("/btw", Icons.Outlined.Forum),
    DEEP("/deep", Icons.Outlined.TravelExplore),
    IMPROVE("/improve", Icons.Outlined.AutoAwesome),
    COMPACT("/compact", Icons.Outlined.Compress),
    QUOTA("/quota", Icons.Outlined.DataSaverOn),
    MODELS("/models", Icons.Outlined.SmartToy),
    CLEAR("/clear", Icons.Outlined.DeleteOutline),
}

/**
 * Animated floating command card displayed when the composer starts with `/`.
 */
@Composable
internal fun ComposerSlashMenu(
    rawInput: String,
    onSelect: (QuickSlashCommand) -> Unit,
) {
    val visible = rawInput.startsWith("/") && !rawInput.contains(' ')
    val filter = rawInput.removePrefix("/").lowercase()
    val matches = remember(filter) {
        QuickSlashCommand.entries.filter {
            filter.isEmpty() || it.command.removePrefix("/").startsWith(filter)
        }
    }
    AnimatedVisibility(
        visible = visible && matches.isNotEmpty(),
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
                matches.forEach { cmd ->
                    val subtitle = when (cmd) {
                        QuickSlashCommand.BTW -> stringResource(R.string.slash_btw_sub)
                        QuickSlashCommand.DEEP -> stringResource(R.string.slash_deep_sub)
                        QuickSlashCommand.IMPROVE -> stringResource(R.string.slash_improve_sub)
                        QuickSlashCommand.COMPACT -> stringResource(R.string.slash_compact_sub)
                        QuickSlashCommand.QUOTA -> stringResource(R.string.slash_quota_sub)
                        QuickSlashCommand.MODELS -> stringResource(R.string.slash_models_sub)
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
