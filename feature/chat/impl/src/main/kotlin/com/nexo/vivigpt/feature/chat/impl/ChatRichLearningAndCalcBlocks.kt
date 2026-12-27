package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.nexo.vivigpt.core.common.ReactiveFormulaEvaluator
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import java.util.Locale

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

@Composable
internal fun RichDiffViewCard(
    node: RichNode.DiffView,
    inkColor: Color,
    onCopy: (String) -> Unit,
) {
    val lines = remember(node.before, node.after) { computeSimpleLineDiff(node.before, node.after) }
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("rich_diff_card"),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF101322),
        border = BorderStroke(0.5.dp, inkColor.copy(alpha = 0.14f)),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    if (node.title.isNotBlank()) Text(node.title, style = MaterialTheme.typography.labelLarge, color = Color(0xFFF3F5FF), fontWeight = FontWeight.Bold)
                    if (node.filename.isNotBlank()) Text(node.filename, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = Color(0xFFA7B0D6))
                }
                TextButton(onClick = { onCopy(node.after) }) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = ViviCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.rich_diff_copy_after), color = ViviCyan)
                }
            }
            Column(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                lines.forEach { (prefix, text) ->
                    val bg = when (prefix) {
                        '+' -> Color(0x3310B981)
                        '-' -> Color(0x33EF4444)
                        else -> Color.Transparent
                    }
                    val fg = when (prefix) {
                        '+' -> Color(0xFF6EE7B7)
                        '-' -> Color(0xFFFCA5A5)
                        else -> Color(0xFFD1D5DB)
                    }
                    Text(
                        text = "$prefix $text",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = fg,
                        modifier = Modifier.background(bg).padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun RichChecklistCard(
    node: RichNode.Checklist,
    inkColor: Color,
    state: RichUiInteractionState,
) {
    val doneCount = node.items.count { state.ensureBool("${node.id}__${it.id}", it.text, it.done) }
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("rich_checklist_${node.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, inkColor.copy(alpha = 0.08f)),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(node.title.ifBlank { "Checklist" }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = inkColor)
                Text(stringResource(R.string.rich_checklist_progress, doneCount, node.items.size), style = MaterialTheme.typography.labelSmall, color = ViviViolet)
            }
            LinearProgressIndicator(
                progress = { if (node.items.isEmpty()) 0f else doneCount.toFloat() / node.items.size },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                color = ViviViolet,
                trackColor = inkColor.copy(alpha = 0.1f),
            )
            node.items.forEach { item ->
                val key = "${node.id}__${item.id}"
                val checked = state.ensureBool(key, item.text, item.done)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Checkbox) { state.setPersistedBool(key, !checked) }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(checked = checked, onCheckedChange = null)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.text, style = MaterialTheme.typography.bodyMedium, color = inkColor.copy(alpha = if (checked) 0.55f else 1f), textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None)
                        if (item.note.isNotBlank()) Text(item.note, style = MaterialTheme.typography.bodySmall, color = inkColor.copy(alpha = 0.65f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun RichQuoteCard(node: RichNode.QuoteCard, inkColor: Color) {
    val accent = toneColor(node.tone, ViviViolet)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(0.5.dp, accent.copy(alpha = 0.28f)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Outlined.FormatQuote, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Text(node.quote, style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic, color = inkColor)
            val attr = listOf(node.author, node.source).filter { it.isNotBlank() }.joinToString(" · ")
            if (attr.isNotBlank()) {
                Text("— $attr", style = MaterialTheme.typography.labelMedium, color = inkColor.copy(alpha = 0.72f))
            }
        }
    }
}

@Composable
internal fun RichBentoGridCard(
    node: RichNode.BentoGrid,
    inkColor: Color,
    renderChild: @Composable (RichNode) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (node.title.isNotBlank()) Text(node.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = inkColor)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val cols = if (maxWidth >= 600.dp) 3 else 2
            val rows = remember(node.items, cols) { packBentoRows(node.items, cols) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { item ->
                            Box(modifier = Modifier.weight(item.colSpan.coerceIn(1, cols).toFloat())) {
                                renderChild(item.node)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RichEntityCard(
    node: RichNode.EntityCard,
    inkColor: Color,
    state: RichUiInteractionState,
    callbacks: RichUiActionCallbacks,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("rich_entity_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, inkColor.copy(alpha = 0.1f)),
    ) {
        Column {
            if (node.imageUrl.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = node.imageUrl,
                    contentDescription = node.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)),
                )
            }
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(node.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = inkColor)
                        if (node.subtitle.isNotBlank()) Text(node.subtitle, style = MaterialTheme.typography.bodySmall, color = inkColor.copy(alpha = 0.72f))
                    }
                    if (node.badge.isNotBlank()) RichBadgeNode(RichNode.Badge(node.badge, "primary"), inkColor)
                    if (node.rating.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Outlined.Star, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp))
                            Text(node.rating, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = inkColor)
                        }
                    }
                }
                if (node.tags.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        node.tags.forEach { tag -> RichBadgeNode(RichNode.Badge(tag, "neutral"), inkColor) }
                    }
                }
                if (node.specs.isNotEmpty()) {
                    HorizontalDivider(color = inkColor.copy(alpha = 0.08f))
                    node.specs.forEach { (k, v) ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(k, style = MaterialTheme.typography.bodySmall, color = inkColor.copy(alpha = 0.65f))
                            Text(v, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = inkColor)
                        }
                    }
                }
                if (node.actions.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        node.actions.forEach { btn -> RichButtonNode(btn, state, callbacks) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RichReactiveCalcCard(
    node: RichNode.ReactiveCalc,
    inkColor: Color,
    state: RichUiInteractionState,
    callbacks: RichUiActionCallbacks,
    renderChild: @Composable (RichNode) -> Unit,
) {
    val vars = buildMap<String, Double> {
        node.inputs.forEach { input ->
            when (input) {
                is RichNode.Slider -> put(input.id, state.ensureNumber(input.id, input.label, input.defaultValue))
                is RichNode.Checkbox -> put(input.id, if (state.ensureBool(input.id, input.label, input.defaultChecked)) 1.0 else 0.0)
                is RichNode.TextInput -> put(input.id, state.ensureText(input.id, input.label, input.defaultValue).toDoubleOrNull() ?: 0.0)
                is RichNode.Select -> put(input.id, state.ensureText(input.id, input.label, input.defaultSelected).toDoubleOrNull() ?: 0.0)
                is RichNode.RadioGroup -> put(input.id, state.ensureText(input.id, input.label, input.defaultSelected).toDoubleOrNull() ?: 0.0)
                else -> Unit
            }
        }
    }
    val evaluated = node.outputs.map { out -> out to ReactiveFormulaEvaluator.evaluate(out.formula, vars) }

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("rich_reactive_calc_${node.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, ViviViolet.copy(alpha = 0.25f)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(node.title.ifBlank { stringResource(R.string.rich_calc_outputs) }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = inkColor)
            if (node.description.isNotBlank()) Text(node.description, style = MaterialTheme.typography.bodySmall, color = inkColor.copy(alpha = 0.72f))
            Text(stringResource(R.string.rich_calc_inputs), style = MaterialTheme.typography.labelMedium, color = ViviViolet, fontWeight = FontWeight.SemiBold)
            node.inputs.forEach { renderChild(it) }
            HorizontalDivider(color = inkColor.copy(alpha = 0.1f))
            Text(stringResource(R.string.rich_calc_outputs), style = MaterialTheme.typography.labelMedium, color = ViviViolet, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                evaluated.forEach { (out, value) ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ViviViolet.copy(alpha = 0.1f),
                        border = BorderStroke(0.5.dp, ViviViolet.copy(alpha = 0.28f)),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(out.label, style = MaterialTheme.typography.labelSmall, color = inkColor.copy(alpha = 0.7f))
                            Text(formatCalcValue(value, out.format, out.unit), style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily), fontWeight = FontWeight.Bold, color = inkColor)
                            out.max?.takeIf { it > 0.0 }?.let { maxVal ->
                                LinearProgressIndicator(
                                    progress = { (value / maxVal).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier.width(120.dp).height(4.dp).clip(RoundedCornerShape(50)),
                                    color = ViviViolet,
                                )
                            }
                        }
                    }
                }
            }
            FilledTonalButton(
                onClick = {
                    val summary = buildString {
                        appendLine("Analyze calculation '${node.title}':")
                        vars.forEach { (k, v) -> appendLine("- $k = ${formatRichNumber(v)}") }
                        evaluated.forEach { (o, v) -> appendLine("- ${o.label} = ${formatCalcValue(v, o.format, o.unit)}") }
                    }
                    callbacks.onSendPrompt(summary.trim())
                },
                modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp),
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.rich_calc_analyze))
            }
        }
    }
}

private fun formatCalcValue(value: Double, format: String, unit: String): String {
    if (value.isNaN() || value.isInfinite()) return "—"
    val num = when (format.lowercase()) {
        "currency" -> String.format(Locale.US, "%,.0f", value)
        "percent" -> String.format(Locale.US, "%.1f%%", value)
        else -> formatRichNumber(value)
    }
    return if (unit.isBlank() || format.equals("percent", ignoreCase = true)) num else "$num $unit"
}

private fun packBentoRows(items: List<com.nexo.vivigpt.core.common.BentoItem>, cols: Int): List<List<com.nexo.vivigpt.core.common.BentoItem>> {
    val rows = mutableListOf<MutableList<com.nexo.vivigpt.core.common.BentoItem>>()
    var current = mutableListOf<com.nexo.vivigpt.core.common.BentoItem>()
    var used = 0
    items.forEach { item ->
        val span = item.colSpan.coerceIn(1, cols)
        if (used + span > cols && current.isNotEmpty()) {
            rows += current
            current = mutableListOf()
            used = 0
        }
        current += item
        used += span
    }
    if (current.isNotEmpty()) rows += current
    return rows
}

private fun computeSimpleLineDiff(before: String, after: String): List<Pair<Char, String>> {
    val a = before.lines()
    val b = after.lines()
    val n = a.size
    val m = b.size
    val dp = Array(n + 1) { IntArray(m + 1) }
    for (i in n - 1 downTo 0) {
        for (j in m - 1 downTo 0) {
            dp[i][j] = if (a[i] == b[j]) 1 + dp[i + 1][j + 1] else maxOf(dp[i + 1][j], dp[i][j + 1])
        }
    }
    val result = mutableListOf<Pair<Char, String>>()
    var i = 0; var j = 0
    while (i < n && j < m) {
        when {
            a[i] == b[j] -> { result += ' ' to a[i]; i++; j++ }
            dp[i + 1][j] >= dp[i][j + 1] -> { result += '-' to a[i]; i++ }
            else -> { result += '+' to b[j]; j++ }
        }
    }
    while (i < n) { result += '-' to a[i]; i++ }
    while (j < m) { result += '+' to b[j]; j++ }
    return result
}
