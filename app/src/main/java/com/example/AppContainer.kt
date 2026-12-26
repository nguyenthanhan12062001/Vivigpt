package com.example

import android.content.Context
import com.nexo.vivigpt.core.data.ChatRepository
import com.nexo.vivigpt.core.data.DataStoreSettingsRepository
import com.nexo.vivigpt.core.data.LocalChatRepository
import com.nexo.vivigpt.core.data.LocalMemoryRepository
import com.nexo.vivigpt.core.data.LocalModelCatalogRepository
import com.nexo.vivigpt.core.data.LocalModelRepository
import com.nexo.vivigpt.core.data.LocalUsageRepository
import com.nexo.vivigpt.core.data.MemoryRepository
import com.nexo.vivigpt.core.data.SettingsRepository
import com.nexo.vivigpt.core.data.UsageRepository
import com.nexo.vivigpt.core.llm.AiGateway
import com.nexo.vivigpt.core.llm.ViviAiGateway
import com.nexo.vivigpt.feature.localmodel.api.LocalInferenceBridge
import com.nexo.vivigpt.feature.localmodel.impl.LocalInferenceBridgeImpl
import com.nexo.vivigpt.feature.web.api.WebGroundingBridge
import com.nexo.vivigpt.feature.web.impl.WebGroundingBridgeImpl

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val firebaseBuildEnabled: Boolean = BuildConfig.ENABLE_FIREBASE_AI_LOGIC
    val settingsRepository: SettingsRepository = DataStoreSettingsRepository(appContext)
    val chatRepository: ChatRepository = LocalChatRepository(appContext)
    val memoryRepository: MemoryRepository = LocalMemoryRepository(appContext)
    val usageRepository: UsageRepository = LocalUsageRepository(appContext)
    val localModelRepository: LocalModelRepository = LocalModelCatalogRepository(appContext)
    val aiGateway: AiGateway = ViviAiGateway(firebaseBuildEnabled = firebaseBuildEnabled)
    val localInferenceBridge: LocalInferenceBridge = LocalInferenceBridgeImpl()
    val webGroundingBridge: WebGroundingBridge = WebGroundingBridgeImpl()
}
