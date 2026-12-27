package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole

object CompatHistory {
    /**
     * Normalizes stored chat history before sending to upstream LLM APIs:
     * - Normalizes CRLF line endings
     * - Drops failed/streaming/blank assistant messages that would break strict alternating schemas
     * - Merges consecutive messages sharing the same role
     */
    fun normalize(history: List<ChatMessage>): List<ChatMessage> {
        val cleaned = history.filter { msg ->
            if (msg.isStreaming || msg.isError) return@filter false
            msg.text.isNotBlank() || msg.attachments.isNotEmpty()
        }.map { msg ->
            msg.copy(text = msg.text.replace("\r\n", "\n").replace("\r", "\n").trim())
        }
        if (cleaned.isEmpty()) return emptyList()

        val merged = mutableListOf<ChatMessage>()
        for (msg in cleaned) {
            val prev = merged.lastOrNull()
            if (prev != null && prev.role == msg.role && msg.role != MessageRole.SYSTEM) {
                val combinedText = buildString {
                    if (prev.text.isNotBlank()) append(prev.text)
                    if (prev.text.isNotBlank() && msg.text.isNotBlank()) append("\n\n")
                    if (msg.text.isNotBlank()) append(msg.text)
                }
                merged[merged.lastIndex] = prev.copy(
                    text = combinedText,
                    attachments = (prev.attachments + msg.attachments).distinct(),
                )
            } else {
                merged += msg
            }
        }
        return merged
    }
}
