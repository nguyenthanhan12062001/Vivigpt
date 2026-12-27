package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviAmbientBackground
import com.nexo.vivigpt.core.designsystem.theme.ViviTheme
import com.nexo.vivigpt.core.llm.configureAppCheck
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.feature.chat.api.ChatRoute
import com.nexo.vivigpt.feature.chat.api.SavedAnswersRoute
import com.nexo.vivigpt.feature.chat.impl.AttachmentLoader
import com.nexo.vivigpt.feature.chat.impl.ChatUiEvent
import com.nexo.vivigpt.feature.chat.impl.ChatViewModel
import com.nexo.vivigpt.feature.localmodel.api.LocalModelsRoute
import com.nexo.vivigpt.feature.settings.api.MemoryRoute
import com.nexo.vivigpt.feature.settings.api.ProvidersRoute
import com.nexo.vivigpt.feature.settings.api.SettingsHomeRoute
import com.nexo.vivigpt.feature.settings.api.StatsRoute
import com.nexo.vivigpt.feature.settings.impl.SettingsEffect
import com.nexo.vivigpt.feature.settings.impl.SettingsViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private data class ReminderPromptPayload(
        val prompt: String,
        val reminderText: String,
    )

    private val sharedPayloadFlow = MutableStateFlow<SharedPayload?>(null)
    private val reminderPromptFlow = MutableStateFlow<ReminderPromptPayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must run before setContent, ViewModels, or any Firebase call.
        if (BuildConfig.ENABLE_FIREBASE_AI_LOGIC) {
            configureAppCheck(this, intent, BuildConfig.DEBUG)
        }
        enableEdgeToEdge()
        captureSharedContent(intent)

        val container = (application as ViviApplication).container

        setContent {
            val loadedSettings by container.settingsRepository.settings.collectAsStateWithLifecycle(
                initialValue = null,
            )
            val sessions by container.chatRepository.sessions.collectAsStateWithLifecycle(
                initialValue = emptyList(),
            )
            val pendingSharedPayload by sharedPayloadFlow.collectAsStateWithLifecycle()
            val pendingReminderPrompt by reminderPromptFlow.collectAsStateWithLifecycle()

            val chatViewModel: ChatViewModel = viewModel(
                factory = ChatViewModel.factory(
                    initialSessionId = null,
                    firebaseBuildEnabled = container.firebaseBuildEnabled,
                    chatRepository = container.chatRepository,
                    settingsRepository = container.settingsRepository,
                    memoryRepository = container.memoryRepository,
                    usageRepository = container.usageRepository,
                    localModelRepository = container.localModelRepository,
                    aiGateway = container.aiGateway,
                    webGroundingBridge = container.webGroundingBridge,
                    appContext = applicationContext,
                ),
            )
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.factory(
                    firebaseBuildEnabled = container.firebaseBuildEnabled,
                    settingsRepository = container.settingsRepository,
                    memoryRepository = container.memoryRepository,
                    usageRepository = container.usageRepository,
                    aiGateway = container.aiGateway,
                ),
            )

            val settings = loadedSettings
            if (settings == null) {
                ViviTheme {
                    ViviAmbientBackground {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }
                return@setContent
            }

            val chatState by chatViewModel.uiState.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val lifecycleOwner = LocalLifecycleOwner.current
            val scope = rememberCoroutineScope()
            val shareToastText = stringResource(R.string.share_to_chat_received)
            var isUnlocked by remember { mutableStateOf(!settings.biometricLockEnabled) }
            var lastBackgroundElapsedMs by remember { mutableStateOf<Long?>(null) }

            androidx.compose.runtime.LaunchedEffect(settings.remindersJson) {
                val reminders = com.nexo.vivigpt.core.common.SettingsJsonCodecs.decodeReminders(settings.remindersJson)
                if (reminders.isNotEmpty()) {
                    com.nexo.vivigpt.core.data.ViviReminderScheduler.syncAll(context.applicationContext, reminders)
                }
            }

            DisposableEffect(lifecycleOwner, settings.biometricLockEnabled, settings.biometricRelockMinutes) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            lastBackgroundElapsedMs = SystemClock.elapsedRealtime()
                        }
                        Lifecycle.Event.ON_START -> {
                            val bgAt = lastBackgroundElapsedMs
                            if (bgAt != null && settings.biometricLockEnabled) {
                                val elapsed = SystemClock.elapsedRealtime() - bgAt
                                val relockWindowMs = settings.biometricRelockMinutes.coerceAtLeast(0) * 60_000L
                                if (settings.biometricRelockMinutes <= 0 || elapsed >= relockWindowMs) {
                                    isUnlocked = false
                                }
                            }
                            lastBackgroundElapsedMs = null
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            LaunchedEffect(settings.biometricLockEnabled, isUnlocked) {
                if (settings.biometricLockEnabled && !isUnlocked) {
                    promptBiometricUnlock(
                        onSuccess = { isUnlocked = true },
                        onFallbackUnlock = { isUnlocked = true },
                    )
                } else if (!settings.biometricLockEnabled) {
                    isUnlocked = true
                }
            }

            LaunchedEffect(settingsViewModel) {
                settingsViewModel.effects.collect { effect ->
                    when (effect) {
                        is SettingsEffect.ApplyLocale -> {
                            AppCompatDelegate.setApplicationLocales(
                                LocaleListCompat.forLanguageTags(effect.tag),
                            )
                        }
                        is SettingsEffect.Toast -> {
                            Toast.makeText(context, effect.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            ViviTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
                glassEnabled = settings.glassEnabled,
            ) {
                if (settings.biometricLockEnabled && !isUnlocked) {
                    BiometricLockScreen(
                        onUnlockClick = {
                            promptBiometricUnlock(
                                onSuccess = { isUnlocked = true },
                                onFallbackUnlock = { isUnlocked = true },
                            )
                        },
                    )
                } else {
                    val navController = rememberNavController()
                    val drawerState = rememberDrawerState(DrawerValue.Closed)
                    val currentEntry by navController.currentBackStackEntryAsState()
                    val onChatDestination = currentEntry?.destination?.hasRoute<ChatRoute>() != false

                    fun navigateFromDrawer(destination: Any) {
                        scope.launch { drawerState.close() }
                        navController.navigate(destination) {
                            popUpTo<ChatRoute> { saveState = true }
                            launchSingleTop = true
                        }
                    }

                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        gesturesEnabled = onChatDestination || drawerState.isOpen,
                        drawerContent = {
                            ViviAppDrawerContent(
                                sessions = sessions,
                                activeSessionId = chatState.sessionId,
                                onClose = { scope.launch { drawerState.close() } },
                                onNewChat = {
                                    scope.launch { drawerState.close() }
                                    chatViewModel.onEvent(ChatUiEvent.StartNewChat)
                                    navController.popBackStack<ChatRoute>(inclusive = false)
                                },
                                onOpenSession = { sessionId ->
                                    scope.launch { drawerState.close() }
                                    chatViewModel.onEvent(ChatUiEvent.OpenSession(sessionId))
                                    navController.popBackStack<ChatRoute>(inclusive = false)
                                },
                                onOpenSaved = { navigateFromDrawer(SavedAnswersRoute) },
                                onOpenMemory = { navigateFromDrawer(MemoryRoute) },
                                onOpenLocalModels = { navigateFromDrawer(LocalModelsRoute) },
                                onOpenStats = { navigateFromDrawer(StatsRoute) },
                                onOpenProviders = { navigateFromDrawer(ProvidersRoute) },
                                onOpenSettings = { navigateFromDrawer(SettingsHomeRoute) },
                                onSearchSessions = { query ->
                                    container.chatRepository.searchMessages(query)
                                },
                                onTogglePinSession = { sessionId ->
                                    scope.launch { container.chatRepository.togglePinSession(sessionId) }
                                },
                                onForkSession = { sessionId ->
                                    scope.launch { drawerState.close() }
                                    chatViewModel.onEvent(ChatUiEvent.ForkSession(sessionId))
                                    navController.popBackStack<ChatRoute>(inclusive = false)
                                },
                                onArchiveSession = { sessionId ->
                                    scope.launch {
                                        container.chatRepository.archiveSession(sessionId)
                                        if (chatState.sessionId == sessionId) {
                                            chatViewModel.onEvent(ChatUiEvent.StartNewChat)
                                        }
                                    }
                                },
                                onDeleteSession = { sessionId ->
                                    scope.launch {
                                        container.chatRepository.deleteSession(sessionId)
                                        if (chatState.sessionId == sessionId) {
                                            chatViewModel.onEvent(ChatUiEvent.StartNewChat)
                                        }
                                    }
                                },
                            )
                        },
                    ) {
                        ViviNavHost(
                            navController = navController,
                            container = container,
                            chatViewModel = chatViewModel,
                            settingsViewModel = settingsViewModel,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                        )
                    }

                    LaunchedEffect(pendingReminderPrompt) {
                        val payload = pendingReminderPrompt ?: return@LaunchedEffect
                        reminderPromptFlow.value = null
                        chatViewModel.onEvent(
                            ChatUiEvent.RunScheduledReminderPrompt(
                                prompt = payload.prompt,
                                reminderText = payload.reminderText,
                            ),
                        )
                        navController.popBackStack<ChatRoute>(inclusive = false)
                    }

                    pendingSharedPayload?.let { payload ->
                        ShareToChatSheet(
                            payload = payload,
                            onDismiss = { sharedPayloadFlow.value = null },
                            onConfirm = { promptPrefix, startNewChat ->
                                scope.launch {
                                    val attachment = payload.imageUri?.let { uri ->
                                        AttachmentLoader.loadImage(context, uri).onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.attachment_load_failed, err.localizedMessage ?: "error"),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }.getOrNull()
                                    }
                                    val finalText = listOfNotNull(
                                        promptPrefix.takeIf { it.isNotBlank() },
                                        payload.text.takeIf { it.isNotBlank() },
                                    ).joinToString("\n\n")
                                    chatViewModel.onEvent(
                                        ChatUiEvent.ReceiveSharedContent(
                                            text = finalText,
                                            attachment = attachment,
                                            startNewChat = startNewChat,
                                        ),
                                    )
                                    sharedPayloadFlow.value = null
                                    navController.popBackStack<ChatRoute>(inclusive = false)
                                    Toast.makeText(context, shareToastText, Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureSharedContent(intent)
    }

    private fun captureSharedContent(intent: Intent?) {
        val aiPrompt = intent?.getStringExtra(
            com.nexo.vivigpt.core.data.ViviReminderScheduler.EXTRA_REMINDER_AI_PROMPT,
        )?.trim().orEmpty()
        if (aiPrompt.isNotEmpty()) {
            val reminderText = intent?.getStringExtra(
                com.nexo.vivigpt.core.data.ViviReminderScheduler.EXTRA_REMINDER_TEXT,
            )?.trim().orEmpty()
            reminderPromptFlow.value = ReminderPromptPayload(prompt = aiPrompt, reminderText = reminderText)
        }
        val action = intent?.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return
        val mimeType = intent.type.orEmpty()
        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (action == Intent.ACTION_SEND_MULTIPLE) {
            val uris = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            val firstUri = uris.firstOrNull()
            if (sharedText.isNotEmpty() || firstUri != null) {
                sharedPayloadFlow.value = SharedPayload(
                    text = sharedText,
                    imageUri = firstUri,
                    extraImageCount = (uris.size - 1).coerceAtLeast(0),
                )
            }
            return
        }
        val imageUri = if (mimeType.startsWith("image/")) {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            null
        }
        if (sharedText.isNotEmpty() || imageUri != null) {
            sharedPayloadFlow.value = SharedPayload(text = sharedText, imageUri = imageUri)
        }
    }

    private fun promptBiometricUnlock(
        onSuccess: () -> Unit,
        onFallbackUnlock: () -> Unit,
    ) {
        val manager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onFallbackUnlock()
            return
        }
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.biometric_unlock_title))
            .setSubtitle(getString(R.string.biometric_unlock_subtitle))
            .setAllowedAuthenticators(authenticators)
            .build()
        runCatching { prompt.authenticate(info) }.onFailure { onFallbackUnlock() }
    }
}

@Composable
private fun BiometricLockScreen(onUnlockClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    ViviAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(56.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.biometric_unlock_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.biometric_unlock_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onUnlockClick,
                modifier = Modifier.testTag("biometric_unlock_button"),
            ) {
                Text(stringResource(R.string.biometric_unlock_button))
            }
        }
    }
}
