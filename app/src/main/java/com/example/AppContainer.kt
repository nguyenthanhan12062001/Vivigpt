package com.example

import android.content.Context
import com.nexo.vivigpt.core.data.ChatRepository
import com.nexo.vivigpt.core.data.DataStoreSettingsRepository
import com.nexo.vivigpt.core.data.LocalModelCatalogRepository
import com.nexo.vivigpt.core.data.LocalModelRepository
import com.nexo.vivigpt.core.data.MemoryRepository
import com.nexo.vivigpt.core.data.RoomChatRepository
import com.nexo.vivigpt.core.data.RoomMemoryRepository
import com.nexo.vivigpt.core.data.RoomUsageRepository
import com.nexo.vivigpt.core.data.RoomWebCacheRepository
import com.nexo.vivigpt.core.data.SettingsRepository
import com.nexo.vivigpt.core.data.UsageRepository
import com.nexo.vivigpt.core.data.WebCacheRepository
import com.nexo.vivigpt.core.data.db.ViviDatabase
import com.nexo.vivigpt.core.llm.AiGateway
import com.nexo.vivigpt.core.llm.ViviAiGateway
import com.nexo.vivigpt.feature.localmodel.api.LocalInferenceBridge
import com.nexo.vivigpt.feature.localmodel.impl.LocalInferenceBridgeImpl
import com.nexo.vivigpt.feature.localmodel.impl.LocalModelWorkerHost
import com.nexo.vivigpt.feature.web.api.WebGroundingBridge
import com.nexo.vivigpt.feature.web.impl.WebGroundingBridgeImpl

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database: ViviDatabase = ViviDatabase.getInstance(appContext)
    private val dao = database.dao()

    val firebaseBuildEnabled: Boolean = BuildConfig.ENABLE_FIREBASE_AI_LOGIC
    val settingsRepository: SettingsRepository = DataStoreSettingsRepository(appContext)
    val chatRepository: ChatRepository = RoomChatRepository(appContext, dao)
    val memoryRepository: MemoryRepository = RoomMemoryRepository(appContext, dao)
    val usageRepository: UsageRepository = RoomUsageRepository(appContext, dao)
    val webCacheRepository: WebCacheRepository = RoomWebCacheRepository(dao)
    val localModelRepository: LocalModelRepository = LocalModelCatalogRepository(appContext).also {
        LocalModelWorkerHost.repository = it
    }
    val aiGateway: AiGateway = ViviAiGateway(firebaseBuildEnabled = firebaseBuildEnabled)
    val localInferenceBridge: LocalInferenceBridge = LocalInferenceBridgeImpl(appContext)
    val webGroundingBridge: WebGroundingBridge = WebGroundingBridgeImpl(webCacheRepository)
}
