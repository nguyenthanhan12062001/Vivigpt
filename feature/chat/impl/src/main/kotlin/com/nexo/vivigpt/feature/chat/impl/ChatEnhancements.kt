package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.ModelPricing
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.TodoItem
import com.nexo.vivigpt.core.model.TodoStatus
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
    onJumpToHeading: (Int) -> Unit = {},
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
                    onClick = {
                        expanded = false
                        onJumpToHeading(idx)
                    },
                )
            }
        }
    }
}

private object ShownFollowUps {
    val keys = HashSet<String>()
}

private val FollowUpChipPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)

@Composable
internal fun FollowUpActionStrip(
    messageKey: String,
    followUps: List<String> = emptyList(),
    onSendFollowUp: (String) -> Unit = {},
    onDigDeeper: () -> Unit,
    onQuickQuote: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val setKey = remember(messageKey, followUps) {
        (listOf(messageKey) + followUps).joinToString("\u0000")
    }
    val animate = remember(setKey) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f && ShownFollowUps.keys.add(setKey)
    }

    var order = 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalButton(
            onClick = onDigDeeper,
            contentPadding = FollowUpChipPadding,
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .hopIn(order++, animate)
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
                maxLines = 1,
            )
        }
        followUps.forEach { question ->
            OutlinedButton(
                onClick = { onSendFollowUp(question) },
                contentPadding = FollowUpChipPadding,
                shape = RoundedCornerShape(50),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (glass.isDark) glass.glassBorder else scheme.outlineVariant,
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = glass.glassSurfaceElevated,
                    contentColor = scheme.onSurface,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(max = 280.dp)
                    .hopIn(order++, animate)
                    .testTag("follow_up_chip"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = question,
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        OutlinedButton(
            onClick = onQuickQuote,
            contentPadding = FollowUpChipPadding,
            shape = RoundedCornerShape(50),
            border = BorderStroke(
                width = 1.dp,
                color = if (glass.isDark) glass.glassBorder else scheme.outlineVariant,
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = glass.glassSurfaceElevated,
                contentColor = scheme.onSurface,
            ),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .hopIn(order, animate),
        ) {
            Icon(
                imageVector = Icons.Outlined.FormatQuote,
                contentDescription = null,
                tint = ViviCyan,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.msg_quote_reply),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Modifier.hopIn(order: Int, animate: Boolean): Modifier {
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    if (animate) {
        LaunchedEffect(Unit) {
            delay(order * 90L)
            progress.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 480f))
        }
    }
    return graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 14.dp.toPx()
        scaleX = 0.85f + 0.15f * p
        scaleY = 0.85f + 0.15f * p
    }
}

