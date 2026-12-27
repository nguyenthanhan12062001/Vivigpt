package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet

@Composable
internal fun RichQuizCard(
    node: RichNode.Quiz,
    inkColor: Color,
    state: RichUiInteractionState,
) {
    val scheme = MaterialTheme.colorScheme
    val answeredCount = node.questions.count { q ->
        state.textValues["${node.id}__${q.id}"]?.toIntOrNull() != null
    }
    val correctCount = node.questions.count { q ->
        state.textValues["${node.id}__${q.id}"]?.toIntOrNull() == q.correctIndex
    }

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("rich_quiz_${node.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, inkColor.copy(alpha = 0.09f)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(node.title.ifBlank { "Quiz" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = inkColor, modifier = Modifier.weight(1f))
                Text(
                    text = if (answeredCount == node.questions.size && node.questions.isNotEmpty()) {
                        stringResource(R.string.rich_quiz_score, correctCount, node.questions.size)
                    } else {
                        stringResource(R.string.rich_quiz_progress, answeredCount, node.questions.size)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = ViviViolet,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            node.questions.forEachIndexed { qIdx, q ->
                val stateKey = "${node.id}__${q.id}"
                val picked = state.textValues[stateKey]?.toIntOrNull()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${qIdx + 1}. ${q.prompt}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = inkColor)
                    q.options.forEachIndexed { optIdx, opt ->
                        val isPicked = picked == optIdx
                        val isCorrect = optIdx == q.correctIndex
                        val borderCol = when {
                            picked == null -> inkColor.copy(alpha = 0.14f)
                            isCorrect -> Color(0xFF10B981)
                            isPicked -> scheme.error
                            else -> inkColor.copy(alpha = 0.08f)
                        }
                        val bgCol = when {
                            picked == null -> Color.Transparent
                            isCorrect -> Color(0xFF10B981).copy(alpha = 0.12f)
                            isPicked -> scheme.error.copy(alpha = 0.12f)
                            else -> Color.Transparent
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = bgCol,
                            border = BorderStroke(1.dp, borderCol),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = picked == null) {
                                    state.setPersistedText(stateKey, optIdx.toString())
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(opt, style = MaterialTheme.typography.bodyMedium, color = inkColor, modifier = Modifier.weight(1f))
                                if (picked != null && isCorrect) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                                } else if (picked != null && isPicked && !isCorrect) {
                                    Icon(Icons.Outlined.Close, contentDescription = null, tint = scheme.error, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    if (picked != null && q.explanation.isNotBlank()) {
                        Text(q.explanation, style = MaterialTheme.typography.bodySmall, color = inkColor.copy(alpha = 0.75f))
                    }
                }
            }
            if (answeredCount > 0) {
                TextButton(
                    onClick = {
                        node.questions.forEach { q -> state.removePersistedText("${node.id}__${q.id}") }
                    },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.rich_quiz_retry))
                }
            }
        }
    }
}

@Composable
internal fun RichFlashcardDeckCard(
    node: RichNode.FlashcardDeck,
    inkColor: Color,
    state: RichUiInteractionState,
) {
    if (node.cards.isEmpty()) return
    var index by rememberSaveable(node.id) { mutableIntStateOf(0) }
    var flipped by rememberSaveable(node.id, index) { mutableStateOf(false) }
    val safeIndex = index.coerceIn(0, node.cards.lastIndex)
    val card = node.cards[safeIndex]
    val rotation by animateFloatAsState(targetValue = if (flipped) 180f else 0f, animationSpec = tween(320), label = "card_flip")
    val knownCount = node.cards.count { state.boolValues["${node.id}__known_${it.id}"] == true }

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("rich_flashcards_${node.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, inkColor.copy(alpha = 0.09f)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(node.title.ifBlank { "Flashcards" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = inkColor)
                Text("${safeIndex + 1}/${node.cards.size} · $knownCount ✓", style = MaterialTheme.typography.labelSmall, color = ViviViolet)
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (flipped) ViviViolet.copy(alpha = 0.12f) else inkColor.copy(alpha = 0.04f),
                border = BorderStroke(1.dp, ViviViolet.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 132.dp)
                    .graphicsLayer {
                        rotationY = rotation
                        cameraDistance = 12f * density
                    }
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { flipped = !flipped },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .graphicsLayer { rotationY = if (rotation > 90f) 180f else 0f },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (rotation <= 90f) card.front else card.back,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = inkColor,
                            textAlign = TextAlign.Center,
                        )
                        val hintText = if (rotation <= 90f) card.hint.ifBlank { stringResource(R.string.rich_flashcard_tap_flip) } else stringResource(R.string.rich_flashcard_tap_flip)
                        Text(hintText, style = MaterialTheme.typography.labelSmall, color = inkColor.copy(alpha = 0.55f))
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { index = (safeIndex - 1 + node.cards.size) % node.cards.size; flipped = false }) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = null)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            state.setPersistedBool("${node.id}__known_${card.id}", false)
                            index = (safeIndex + 1) % node.cards.size
                            flipped = false
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.rich_flashcard_review)) }
                    FilledTonalButton(
                        onClick = {
                            state.setPersistedBool("${node.id}__known_${card.id}", true)
                            index = (safeIndex + 1) % node.cards.size
                            flipped = false
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.rich_flashcard_remembered)) }
                }
                IconButton(onClick = { index = (safeIndex + 1) % node.cards.size; flipped = false }) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
                }
            }
        }
    }
}

@Composable
internal fun RichTimelineCard(node: RichNode.Timeline, inkColor: Color) {
    val expandedMap = remember(node) { mutableStateMapOf<Int, Boolean>() }
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("rich_timeline_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, inkColor.copy(alpha = 0.09f)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (node.title.isNotBlank()) {
                Text(node.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = inkColor)
            }
            node.items.forEachIndexed { idx, item ->
                val dotColor = when (item.status.lowercase()) {
                    "done", "completed" -> Color(0xFF10B981)
                    "current", "active" -> ViviViolet
                    else -> inkColor.copy(alpha = 0.35f)
                }
                val isExpanded = expandedMap[idx] == true
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = item.detail.isNotBlank()) { expandedMap[idx] = !isExpanded }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(modifier = Modifier.padding(top = 4.dp).size(10.dp).background(dotColor, CircleShape))
                        if (idx < node.items.lastIndex) {
                            Box(modifier = Modifier.width(2.dp).height(28.dp).background(inkColor.copy(alpha = 0.14f)))
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (item.date.isNotBlank()) {
                            Text(item.date, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = ViviViolet, fontWeight = FontWeight.SemiBold)
                        }
                        Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = inkColor)
                        if (item.subtitle.isNotBlank()) {
                            Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = inkColor.copy(alpha = 0.72f))
                        }
                        AnimatedVisibility(visible = isExpanded && item.detail.isNotBlank()) {
                            Text(item.detail, style = MaterialTheme.typography.bodySmall, color = inkColor.copy(alpha = 0.85f), modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RichTabsCard(
    node: RichNode.Tabs,
    renderChild: @Composable (RichNode) -> Unit,
) {
    if (node.tabs.isEmpty()) return
    var selected by rememberSaveable(node.id) { mutableIntStateOf(0) }
    val safeTab = selected.coerceIn(0, node.tabs.lastIndex)
    Column(modifier = Modifier.fillMaxWidth().testTag("rich_tabs_${node.id}"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryScrollableTabRow(selectedTabIndex = safeTab, edgePadding = 0.dp) {
            node.tabs.forEachIndexed { idx, tab ->
                Tab(selected = idx == safeTab, onClick = { selected = idx }, text = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) })
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            node.tabs[safeTab].children.forEach { renderChild(it) }
        }
    }
}
