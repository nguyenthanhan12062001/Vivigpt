package com.nexo.vivigpt.feature.web.impl

import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.WebCitation
import com.nexo.vivigpt.feature.web.api.WebGroundingBridge

class WebGroundingBridgeImpl : WebGroundingBridge {

    override suspend fun search(
        query: String,
        depth: SearchDepth,
    ): Result<List<WebCitation>> {
        if (depth == SearchDepth.OFF || query.isBlank()) {
            return Result.success(emptyList())
        }
        return Result.failure(
            UnsupportedOperationException("Multi-engine web grounding runtime activates in Phase 2."),
        )
    }
}
