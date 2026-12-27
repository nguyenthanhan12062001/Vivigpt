package com.example

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.SpinningCookieIndicator
import com.nexo.vivigpt.core.designsystem.components.ViviBrandLogo
import com.nexo.vivigpt.core.designsystem.components.ViviGlassIconButton
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.ChatSessionSummary
import java.text.DateFormat
import java.util.Date

@Composable
fun ViviAppDrawerContent(
    sessions: List<ChatSessionSummary>,
    activeSessionId: String?,
    onClose: () -> Unit,
    onNewChat: () -> Unit,
    onOpenSession: (String) -> Unit,
    onOpenSaved: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenLocalModels: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenSettings: () -> Unit,
    onSearchSessions: (suspend (String) -> List<ChatSessionSummary>)? = null,
    onTogglePinSession: (String) -> Unit = {},
    onForkSession: (String) -> Unit = {},
    onArchiveSession: (String) -> Unit = {},
    onDeleteSession: (String) -> Unit = {},
) {
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    var searchQuery by remember { mutableStateOf("") }
    var ftsMatches by remember { mutableStateOf<List<ChatSessionSummary>?>(null) }
    var pinnedExpanded by remember { mutableStateOf(true) }
    var recentExpanded by remember { mutableStateOf(true) }
    var sessionPendingDelete by remember { mutableStateOf<ChatSessionSummary?>(null) }

    LaunchedEffect(searchQuery, onSearchSessions) {
        ftsMatches = null
        val q = searchQuery.trim()
        if (q.isEmpty() || onSearchSessions == null) {
            return@LaunchedEffect
        }
        delay(180L)
        ftsMatches = runCatching { onSearchSessions(q) }.getOrNull()
    }

    val visibleSessions = remember(sessions, searchQuery, ftsMatches) {
        val q = searchQuery.trim().lowercase()
        val fts = ftsMatches
        when {
            q.isEmpty() -> sessions.filter { !it.isArchived }
            fts != null -> fts.filter { !it.isArchived }
            else -> sessions.filter { !it.isArchived }.filter { s ->
                s.title.lowercase().contains(q) || s.preview.lowercase().contains(q)
            }
        }
    }
    val pinned = remember(visibleSessions) { visibleSessions.filter { it.isPinned } }
    val recent = remember(visibleSessions) { visibleSessions.filterNot { it.isPinned } }

    ModalDrawerSheet(
        modifier = Modifier
            .widthIn(max = 336.dp)
            .fillMaxHeight(),
        drawerContainerColor = glass.canvasBackground.copy(alpha = 0.96f),
        drawerContentColor = scheme.onBackground,
        windowInsets = WindowInsets(0),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Brand Header + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(glass.glassSurfaceElevated, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    ViviBrandLogo(size = 30.dp, showOrbit = false)
                }
                Text(
                    text = stringResource(R.string.brand_name),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                ViviGlassIconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("drawer_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.nav_close_drawer),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Search bar (FTS4 label)
            Surface(
                shape = RoundedCornerShape(50),
                color = glass.glassSurfaceElevated,
                border = BorderStroke(1.dp, glass.glassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            ftsMatches = null
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("drawer_search_input"),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.nav_search_fts),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            inner()
                        },
                    )
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable {
                                    searchQuery = ""
                                    ftsMatches = null
                                },
                        )
                    }
                }
            }

            // Full-width gradient New Chat button
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .background(
                        brush = Brush.horizontalGradient(listOf(ViviIndigo, ViviViolet)),
                        shape = RoundedCornerShape(50),
                    ),
            ) {
                Button(
                    onClick = onNewChat,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("drawer_new_chat_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.nav_new_chat),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // 2x2 Quick Action Grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DrawerQuickTile(
                        icon = Icons.Outlined.BookmarkBorder,
                        label = stringResource(R.string.nav_saved),
                        tint = ViviViolet,
                        testTag = "drawer_saved_tile",
                        onClick = onOpenSaved,
                        modifier = Modifier.weight(1f),
                    )
                    DrawerQuickTile(
                        icon = Icons.Outlined.Psychology,
                        label = stringResource(R.string.nav_memory),
                        tint = ViviCyan,
                        testTag = "drawer_memory_tile",
                        onClick = onOpenMemory,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DrawerQuickTile(
                        icon = Icons.Outlined.Memory,
                        label = stringResource(R.string.nav_offline_models),
                        tint = ViviIndigo,
                        testTag = "drawer_local_models_tile",
                        onClick = onOpenLocalModels,
                        modifier = Modifier.weight(1f),
                    )
                    DrawerQuickTile(
                        icon = Icons.Outlined.BarChart,
                        label = stringResource(R.string.nav_stats),
                        tint = Color(0xFF38BDF8),
                        testTag = "drawer_stats_tile",
                        onClick = onOpenStats,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Scrollable Pinned + Recent Sessions
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                if (pinned.isNotEmpty()) {
                    item {
                        DrawerSectionHeader(
                            icon = Icons.Outlined.PushPin,
                            title = stringResource(R.string.nav_pinned),
                            count = pinned.size,
                            expanded = pinnedExpanded,
                            onToggle = { pinnedExpanded = !pinnedExpanded },
                        )
                    }
                    if (pinnedExpanded) {
                        items(pinned, key = { "pin_${it.id}" }) { session ->
                            DrawerSessionCard(
                                session = session,
                                selected = session.id == activeSessionId,
                                onClick = { onOpenSession(session.id) },
                                onTogglePin = { onTogglePinSession(session.id) },
                                onFork = { onForkSession(session.id) },
                                onArchive = { onArchiveSession(session.id) },
                                onDelete = { sessionPendingDelete = session },
                            )
                        }
                    }
                }

                item {
                    DrawerSectionHeader(
                        icon = Icons.Outlined.History,
                        title = stringResource(R.string.nav_recent),
                        count = recent.size,
                        expanded = recentExpanded,
                        onToggle = { recentExpanded = !recentExpanded },
                    )
                }
                if (recentExpanded) {
                    if (recent.isEmpty() && pinned.isEmpty() && searchQuery.isNotBlank()) {
                        item {
                            Text(
                                text = stringResource(R.string.nav_no_chats_match),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            )
                        }
                    } else {
                        items(recent, key = { it.id }) { session ->
                            DrawerSessionCard(
                                session = session,
                                selected = session.id == activeSessionId,
                                onClick = { onOpenSession(session.id) },
                                onTogglePin = { onTogglePinSession(session.id) },
                                onFork = { onForkSession(session.id) },
                                onArchive = { onArchiveSession(session.id) },
                                onDelete = { sessionPendingDelete = session },
                            )
                        }
                    }
                }
            }

            // Bottom Footer: AI Providers | Settings
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DrawerFooterButton(
                    icon = Icons.Outlined.Cloud,
                    label = stringResource(R.string.nav_providers),
                    testTag = "drawer_providers_button",
                    onClick = onOpenProviders,
                    modifier = Modifier.weight(1f),
                )
                DrawerFooterButton(
                    icon = Icons.Outlined.Settings,
                    label = stringResource(R.string.nav_settings),
                    testTag = "drawer_settings_button",
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    val pendingSession = sessionPendingDelete
    if (pendingSession != null) {
        AlertDialog(
            onDismissRequest = { sessionPendingDelete = null },
            title = { Text(stringResource(R.string.nav_delete_chat_confirm_title)) },
            text = {
                Text(
                    text = stringResource(R.string.nav_delete_chat_confirm_msg, pendingSession.title),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSession(pendingSession.id)
                        sessionPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.error,
                        contentColor = scheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_delete_session_button"),
                ) {
                    Text(stringResource(R.string.chat_delete_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { sessionPendingDelete = null }) {
                    Text(stringResource(R.string.providers_custom_cancel))
                }
            },
        )
    }
}

