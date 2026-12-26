package com.nexo.vivigpt.feature.chat.api

import kotlinx.serialization.Serializable

@Serializable
data class ChatRoute(val sessionId: String? = null)

@Serializable
data object SavedAnswersRoute
