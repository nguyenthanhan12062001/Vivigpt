package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nexo.vivigpt.core.designsystem.theme.ViviTheme
import com.nexo.vivigpt.core.llm.configureAppCheck
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.feature.chat.api.ChatRoute
import com.nexo.vivigpt.feature.chat.api.SavedAnswersRoute
import com.nexo.vivigpt.feature.chat.impl.ChatUiEvent
import com.nexo.vivigpt.feature.chat.impl.ChatViewModel
import com.nexo.vivigpt.feature.localmodel.api.LocalModelsRoute
import com.nexo.vivigpt.feature.settings.api.MemoryRoute
import com.nexo.vivigpt.feature.settings.api.ProvidersRoute
import com.nexo.vivigpt.feature.settings.api.SettingsHomeRoute
import com.nexo.vivigpt.feature.settings.api.StatsRoute
import com.nexo.vivigpt.feature.settings.impl.SettingsEffect
import com.nexo.vivigpt.feature.settings.impl.SettingsViewModel
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must run before setContent, ViewModels, or any Firebase call.
        configureAppCheck(this, intent, BuildConfig.DEBUG)
        enableEdgeToEdge()

        val container = (application as ViviApplication).container

        setContent {
            val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(
                initialValue = AppSettingsState(),
            )
            val sessions by container.chatRepository.sessions.collectAsStateWithLifecycle(
                initialValue = emptyList(),
            )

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

            val chatState by chatViewModel.uiState.collectAsStateWithLifecycle()
            val context = LocalContext.current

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
                val navController = rememberNavController()
                val drawerState = rememberDrawerState(DrawerValue.Closed)
                val scope = rememberCoroutineScope()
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
            }
        }
    }
}
