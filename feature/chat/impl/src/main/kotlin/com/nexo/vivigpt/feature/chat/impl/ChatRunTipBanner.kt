package com.nexo.vivigpt.feature.chat.impl

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviScallopShape
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.model.AppSettingsState
import kotlinx.coroutines.delay

private const val TIP_APPEAR_DELAY_MS = 3_500L
private const val TIP_COOLDOWN_MS = 120_000L
private const val TIP_LINGER_MS = 7_500L

private var lastTipShownRealtimeMs = Long.MIN_VALUE / 2

private data class ChatRunTip(@StringRes val textRes: Int)

private fun relevantChatTips(settings: AppSettingsState): List<ChatRunTip> = buildList {
    add(ChatRunTip(R.string.tip_btw))
    add(ChatRunTip(R.string.tip_search_depth))
    if (!settings.memoryEnabled) add(ChatRunTip(R.string.tip_memory))
    add(ChatRunTip(R.string.tip_versions))
    add(ChatRunTip(R.string.tip_improve_prompt))
    add(ChatRunTip(R.string.tip_voice_tts))
}

/**
 * Shows an occasional unobtrusive tip card while the assistant works on a
 * longer reply, lingering briefly afterwards and never interrupting short answers.
 */
@Composable
internal fun ChatRunTipHost(
    isGenerating: Boolean,
    settings: AppSettingsState,
) {
    var hiddenForSession by rememberSaveable { mutableStateOf(false) }
    var visibleTipRes by rememberSaveable { mutableStateOf<Int?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var tipCursor by rememberSaveable { mutableIntStateOf(0) }
    val pool = remember(settings.memoryEnabled) { relevantChatTips(settings) }

    LaunchedEffect(isGenerating, hiddenForSession, expanded) {
        if (hiddenForSession) {
            visibleTipRes = null
            return@LaunchedEffect
        }
        if (isGenerating) {
            if (visibleTipRes != null) return@LaunchedEffect
            delay(TIP_APPEAR_DELAY_MS)
            val now = SystemClock.elapsedRealtime()
            if (now - lastTipShownRealtimeMs < TIP_COOLDOWN_MS) return@LaunchedEffect
            val pick = pool[tipCursor % pool.size]
            tipCursor++
            lastTipShownRealtimeMs = now
            expanded = false
            visibleTipRes = pick.textRes
        } else if (visibleTipRes != null && !expanded) {
            delay(TIP_LINGER_MS)
            visibleTipRes = null
        }
    }

    AnimatedVisibility(
        visible = visibleTipRes != null && !hiddenForSession,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
    ) {
        val textRes = visibleTipRes ?: return@AnimatedVisibility
        val glass = LocalViviGlass.current
        val scheme = MaterialTheme.colorScheme
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 2.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = glass.glassSurfaceElevated,
                border = BorderStroke(0.75.dp, glass.glassBorder),
                modifier = Modifier
                    .fillMaxWidth(0.67f)
                    .testTag("run_tip_card"),
            ) {
                Column(modifier = Modifier.animateContentSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { expanded = !expanded }
                            .padding(start = 10.dp, top = 5.dp, bottom = 5.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(ViviCyan.copy(alpha = 0.16f), ViviScallopShape()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lightbulb,
                                contentDescription = null,
                                tint = ViviCyan,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        ) {
                            Text(
                                text = stringResource(R.string.tips_label),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ViviCyan,
                            )
                            Text(
                                text = stringResource(textRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = if (expanded) Int.MAX_VALUE else 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { visibleTipRes = null }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.tips_dismiss),
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                if (expanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 48.dp, end = 12.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = {
                            hiddenForSession = true
                            visibleTipRes = null
                        }) {
                            Text(stringResource(R.string.tips_hide_session))
                        }
                    }
                }
            }
        }
    }
}
}
