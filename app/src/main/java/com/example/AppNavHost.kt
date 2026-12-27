package com.example

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.nexo.vivigpt.feature.chat.api.ChatRoute
import com.nexo.vivigpt.feature.chat.api.SavedAnswersRoute
import com.nexo.vivigpt.feature.chat.impl.ChatScreen
import com.nexo.vivigpt.feature.chat.impl.ChatUiEvent
import com.nexo.vivigpt.feature.chat.impl.ChatViewModel
import com.nexo.vivigpt.feature.chat.impl.SavedAnswersScreen
import com.nexo.vivigpt.feature.localmodel.api.LocalModelsRoute
import com.nexo.vivigpt.feature.localmodel.impl.LocalModelsScreen
import com.nexo.vivigpt.feature.localmodel.impl.LocalModelsViewModel
import com.nexo.vivigpt.feature.settings.api.AgentBehaviorRoute
import com.nexo.vivigpt.feature.settings.api.AppearanceRoute
import com.nexo.vivigpt.feature.settings.api.MemoryRoute
import com.nexo.vivigpt.feature.settings.api.ProvidersRoute
import com.nexo.vivigpt.feature.settings.api.RemindersRoute
import com.nexo.vivigpt.feature.settings.api.SettingsHomeRoute
import com.nexo.vivigpt.feature.settings.api.StatsRoute
import com.nexo.vivigpt.feature.settings.api.StorageRoute
import com.nexo.vivigpt.feature.settings.impl.AgentBehaviorScreen
import com.nexo.vivigpt.feature.settings.impl.AppearanceAndLanguageScreen
import com.nexo.vivigpt.feature.settings.impl.MemoryScreen
import com.nexo.vivigpt.feature.settings.impl.ProvidersScreen
import com.nexo.vivigpt.feature.settings.impl.RemindersScreen
import com.nexo.vivigpt.feature.settings.impl.SettingsScreen
import com.nexo.vivigpt.feature.settings.impl.SettingsViewModel
import com.nexo.vivigpt.feature.settings.impl.StatsScreen
import com.nexo.vivigpt.feature.settings.impl.StorageScreen
import com.nexo.vivigpt.feature.web.api.WebVoiceSettingsRoute
import com.nexo.vivigpt.feature.web.impl.WebAndVoiceSettingsScreen
import com.nexo.vivigpt.feature.web.impl.WebAndVoiceViewModel

@Composable
fun ViviNavHost(
    navController: NavHostController,
    container: AppContainer,
    chatViewModel: ChatViewModel,
    settingsViewModel: SettingsViewModel,
    onOpenDrawer: () -> Unit,
) {
    NavHost(
        navController = navController,
        startDestination = ChatRoute(),
    ) {
        composable<ChatRoute> {
            ChatScreen(
                viewModel = chatViewModel,
                onOpenDrawer = onOpenDrawer,
                onNavigateToLocalModels = { navController.navigateSingleTop(LocalModelsRoute) },
                onNavigateToProviders = { navController.navigateSingleTop(ProvidersRoute) },
            )
        }

        composable<SavedAnswersRoute> {
            SavedAnswersScreen(
                chatRepository = container.chatRepository,
                onBack = { navController.popBackStack() },
                onOpenSession = { sessionId ->
                    chatViewModel.onEvent(ChatUiEvent.OpenSession(sessionId))
                    navController.popBackStack(route = ChatRoute(), inclusive = false)
                },
            )
        }

        composable<LocalModelsRoute> {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val localVm: LocalModelsViewModel = viewModel(
                factory = LocalModelsViewModel.factory(
                    localModelRepository = container.localModelRepository,
                    appContext = ctx.applicationContext,
                ),
            )
            LocalModelsScreen(
                viewModel = localVm,
                onBack = { navController.popBackStack() },
            )
        }

        composable<WebVoiceSettingsRoute> {
            val webVm: WebAndVoiceViewModel = viewModel(
                factory = WebAndVoiceViewModel.factory(
                    settingsRepository = container.settingsRepository,
                    webGroundingBridge = container.webGroundingBridge,
                ),
            )
            WebAndVoiceSettingsScreen(
                viewModel = webVm,
                onBack = { navController.popBackStack() },
            )
        }

        composable<SettingsHomeRoute> {
            SettingsScreen(
                viewModel = settingsViewModel,
                onBack = { navController.popBackStack() },
                onOpenProviders = { navController.navigateSingleTop(ProvidersRoute) },
                onOpenWebVoice = { navController.navigateSingleTop(WebVoiceSettingsRoute) },
                onOpenAppearance = { navController.navigateSingleTop(AppearanceRoute) },
                onOpenMemory = { navController.navigateSingleTop(MemoryRoute) },
                onOpenStats = { navController.navigateSingleTop(StatsRoute) },
                onOpenLocalModels = { navController.navigateSingleTop(LocalModelsRoute) },
                onOpenAgentBehavior = { navController.navigateSingleTop(AgentBehaviorRoute) },
                onOpenReminders = { navController.navigateSingleTop(RemindersRoute) },
                onOpenStorage = { navController.navigateSingleTop(StorageRoute) },
            )
        }

        composable<ProvidersRoute> {
            ProvidersScreen(
                viewModel = settingsViewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable<AppearanceRoute> {
            AppearanceAndLanguageScreen(
                viewModel = settingsViewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable<MemoryRoute> {
            MemoryScreen(
                viewModel = settingsViewModel,
                onBack = { navController.popBackStack() },
                onOpenSession = { sessionId ->
                    chatViewModel.onEvent(ChatUiEvent.OpenSession(sessionId))
                    navController.popBackStack(route = ChatRoute(), inclusive = false)
                },
            )
        }

        composable<StatsRoute> {
            StatsScreen(
                viewModel = settingsViewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable<AgentBehaviorRoute> {
            AgentBehaviorScreen(
                viewModel = settingsViewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable<RemindersRoute> {
            RemindersScreen(
                viewModel = settingsViewModel,
                onBack = { navController.popBackStack() },
            )
        }

        composable<StorageRoute> {
            StorageScreen(
                webCacheRepository = container.webCacheRepository,
                onBack = { navController.popBackStack() },
            )
        }
    }
}

private fun NavHostController.navigateSingleTop(route: Any) {
    navigate(route) {
        launchSingleTop = true
    }
}
