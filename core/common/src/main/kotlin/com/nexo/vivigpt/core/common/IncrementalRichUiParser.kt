package com.nexo.vivigpt.core.common

/**
 * Stateful, string/escape/Unicode-aware incremental scanner for streaming
 * `vivigpt-ui` / `harness-ui` / `genui` JSON payloads.
 *
 * Pure Kotlin (zero `android.*` imports). Completed nodes are decoded once
 * and cached so subsequent streaming chunks never re-decode earlier nodes.
 */
class IncrementalRichUiStream(
    private val blockPrefix: String = "n",
    private val nodeCache: RichNodeDecodeCache? = null,
    private val maxNodes: Int = 16,
) {
    private enum class RootMode { UNKNOWN, ROOT_ARRAY, ROOT_OBJECT, ARRAY_PROPERTY }

    private var lastText: String = ""
    private var scanPos: Int = 0
    private var rootMode: RootMode = RootMode.UNKNOWN

    // Lexical state outside/inside string literals
    private var inString: Boolean = false
    private var escaped: Boolean = false
    private var depth: Int = 0

    // Root-object key tracking (at depth == 1 when expecting a key)
    private var capturingKey: Boolean = false
    private var expectingKey: Boolean = false
    private var awaitingValueForKey: String? = null
    private var rootHasComponentKey: Boolean = false
    private val keyBuffer = StringBuilder()

    // Current node object capture inside array mode
    private var capturingNode: Boolean = false
    private var nodeStartIndex: Int = -1
    private var nodeDepthBase: Int = 0
    private var arrayEnded: Boolean = false

    private val completedList = ArrayList<RichNode>()
    private val completedSliceKeys = ArrayList<String>()
    private var finalizedNodeList: List<RichNode>? = null
    private var rootObjectCompleted: Boolean = false
    private var parseFailed: Boolean = false

    var decodeCount: Int = 0
        private set
    var cacheHitCount: Int = 0
        private set
    var rawNodesSeen: Int = 0
        private set

    var pendingTypeHint: String = ""
        private set
    var pendingTitleHint: String = ""
        private set
    var hasPendingContent: Boolean = false
        private set

    fun completedNodes(): List<RichNode> = finalizedNodeList ?: completedList.toList()

    /**
     * Feeds the accumulated JSON body of a UI fence. If the new text extends
     * the previous text, scanning resumes strictly from [scanPos]. If the text
     * shrank or diverged (e.g. edited/regenerated message), state resets safely.
     */
    fun update(fullBody: String): List<RichNode> {
        if (finalizedNodeList != null && fullBody == lastText) {
            return finalizedNodeList.orEmpty()
        }
        if (fullBody == lastText) {
            return completedNodes()
        }
        if (!fullBody.startsWith(lastText)) {
            val onlyTrailingWsRemoved = !inString &&
                lastText.startsWith(fullBody) &&
                fullBody.length >= scanPos - (lastText.length - fullBody.length) &&
                lastText.substring(fullBody.length).all { it.isWhitespace() }
            if (onlyTrailingWsRemoved) {
                lastText = fullBody
                scanPos = fullBody.length
                return completedList.toList()
            }
            resetState()
        }
        lastText = fullBody
        finalizedNodeList = null
        advanceScan(fullBody)
        refreshPendingHints(fullBody)
        return completedList.toList()
    }

    /**
     * Finalizes parsing at closing fence or abrupt stream EOF.
     * Already-completed nodes remain untouched; any unfinished trailing payload
     * is repaired leniently and appended if valid.
     */
    fun finalize(fullBody: String): List<RichNode> {
        if (fullBody != lastText) {
            update(fullBody)
        }
        finalizedNodeList?.let { return it }

        if (rootMode == RootMode.ARRAY_PROPERTY || rootMode == RootMode.ROOT_ARRAY) {
            if (capturingNode && nodeStartIndex in fullBody.indices && completedList.size < maxNodes) {
                val trailingSlice = fullBody.substring(nodeStartIndex).trim()
                if (trailingSlice.isNotEmpty() && trailingSlice.startsWith("{")) {
                    decodeAndAppendNode(trailingSlice)
                }
                capturingNode = false
                nodeStartIndex = -1
            } else if (completedList.isEmpty() && fullBody.isNotBlank()) {
                val recovered = decodeUiBlockNodes(fullBody)
                if (recovered.isNotEmpty()) {
                    completedList.addAll(recovered.take(maxNodes))
                    decodeCount += recovered.size
                }
            }
        } else if (!rootObjectCompleted && fullBody.isNotBlank()) {
            val recovered = decodeUiBlockNodes(fullBody)
            if (recovered.isNotEmpty()) {
                completedList.clear()
                completedList.addAll(recovered.take(maxNodes))
                decodeCount += recovered.size
                rootObjectCompleted = true
            }
        }

        hasPendingContent = false
        pendingTypeHint = ""
        pendingTitleHint = ""
        val snapshot = completedList.toList()
        finalizedNodeList = snapshot
        return snapshot
    }

    private fun resetState() {
        scanPos = 0
        rootMode = RootMode.UNKNOWN
        inString = false
        escaped = false
        depth = 0
        capturingKey = false
        expectingKey = false
        awaitingValueForKey = null
        rootHasComponentKey = false
        keyBuffer.setLength(0)
        capturingNode = false
        nodeStartIndex = -1
        nodeDepthBase = 0
        arrayEnded = false
        completedList.clear()
        completedSliceKeys.clear()
        finalizedNodeList = null
        rootObjectCompleted = false
        parseFailed = false
        decodeCount = 0
        cacheHitCount = 0
        rawNodesSeen = 0
        pendingTypeHint = ""
        pendingTitleHint = ""
        hasPendingContent = false
    }

    private fun advanceScan(text: String) {
        val len = text.length
        while (scanPos < len) {
            val ch = text[scanPos]

            if (inString) {
                if (escaped) {
                    if (capturingKey) keyBuffer.append(ch)
                    escaped = false
                    scanPos++
                    continue
                }
                when (ch) {
                    '\\' -> {
                        if (capturingKey) keyBuffer.append(ch)
                        escaped = true
                    }
                    '"' -> {
                        inString = false
                        if (capturingKey) {
                            capturingKey = false
                            val key = keyBuffer.toString()
                            awaitingValueForKey = key
                            val norm = key.trim().lowercase().replace('-', '_')
                            if (norm == "type" || norm in RichNodeRegistry.supportedKeys) {
                                rootHasComponentKey = true
                            }
                            keyBuffer.setLength(0)
                        }
                    }
                    else -> if (capturingKey) keyBuffer.append(ch)
                }
                scanPos++
                continue
            }

            if (ch.isWhitespace()) {
                scanPos++
                continue
            }

            if (rootMode == RootMode.UNKNOWN) {
                when (ch) {
                    '[' -> {
                        rootMode = RootMode.ROOT_ARRAY
                        depth = 1
                        nodeDepthBase = 1
                    }
                    '{' -> {
                        rootMode = RootMode.ROOT_OBJECT
                        depth = 1
                        expectingKey = true
                    }
                    else -> {
                        // Leading garbage before JSON root; keep scanning only a small prefix
                        if (scanPos > 32) {
                            parseFailed = true
                        }
                    }
                }
                scanPos++
                continue
            }

            if (capturingNode) {
                when (ch) {
                    '"' -> inString = true
                    '{', '[' -> depth++
                    '}', ']' -> {
                        depth--
                        if (depth == nodeDepthBase && ch == '}') {
                            val rawSlice = text.substring(nodeStartIndex, scanPos + 1)
                            capturingNode = false
                            nodeStartIndex = -1
                            rawNodesSeen++
                            if (completedList.size < maxNodes) {
                                decodeAndAppendNode(rawSlice)
                            }
                        }
                    }
                }
                scanPos++
                continue
            }

            when (rootMode) {
                RootMode.ROOT_ARRAY, RootMode.ARRAY_PROPERTY -> {
                    when (ch) {
                        '"' -> inString = true
                        '{' -> {
                            if (!arrayEnded && depth == nodeDepthBase) {
                                capturingNode = true
                                nodeStartIndex = scanPos
                            }
                            depth++
                        }
                        '[' -> depth++
                        ']' -> {
                            depth--
                            if (depth < nodeDepthBase) {
                                arrayEnded = true
                                if (rootMode == RootMode.ROOT_ARRAY) {
                                    rootObjectCompleted = true
                                }
                            }
                        }
                        '}' -> {
                            depth--
                            if (depth <= 0) {
                                rootObjectCompleted = true
                            }
                        }
                        else -> Unit
                    }
                }
                RootMode.ROOT_OBJECT -> {
                    when (ch) {
                        '"' -> {
                            inString = true
                            if (depth == 1 && expectingKey) {
                                keyBuffer.setLength(0)
                                capturingKey = true
                                expectingKey = false
                            }
                        }
                        ':' -> Unit
                        '[' -> {
                            depth++
                            val key = awaitingValueForKey?.lowercase()
                            val isWrapperArrayKey = key == "nodes" || (!rootHasComponentKey && (key == "items" || key == "children"))
                            if (depth == 2 && isWrapperArrayKey) {
                                rootMode = RootMode.ARRAY_PROPERTY
                                nodeDepthBase = 2
                                awaitingValueForKey = null
                            }
                        }
                        '{' -> {
                            depth++
                            if (depth == 2) {
                                awaitingValueForKey = null
                            }
                        }
                        '}' -> {
                            depth--
                            if (depth == 0) {
                                rootObjectCompleted = true
                                val whole = text.trim()
                                val single = decodeSingleRichNode(whole, "${blockPrefix}_0")
                                if (single != null) {
                                    completedList.clear()
                                    completedList.add(single)
                                    completedSliceKeys.clear()
                                    completedSliceKeys.add(whole)
                                    decodeCount++
                                } else {
                                    val fallback = decodeUiBlockNodes(whole)
                                    if (fallback.isNotEmpty()) {
                                        completedList.clear()
                                        completedList.addAll(fallback.take(maxNodes))
                                        decodeCount += fallback.size
                                    }
                                }
                            }
                        }
                        ']' -> depth = (depth - 1).coerceAtLeast(0)
                        ',' -> {
                            if (depth == 1) {
                                expectingKey = true
                                awaitingValueForKey = null
                            }
                        }
                    }
                }
                RootMode.UNKNOWN -> Unit
            }
            scanPos++
        }
    }

    private fun decodeAndAppendNode(rawSlice: String) {
        val cached = nodeCache?.get(rawSlice)
        if (cached != null) {
            cacheHitCount++
            completedList.add(cached)
            completedSliceKeys.add(rawSlice)
            return
        }
        val autoKey = "${blockPrefix}_${completedList.size}"
        decodeCount++
        val node = decodeSingleRichNode(rawSlice, autoKey) ?: return
        nodeCache?.put(rawSlice, node)
        completedList.add(node)
        completedSliceKeys.add(rawSlice)
    }

    private fun refreshPendingHints(fullBody: String) {
        if (parseFailed || rootObjectCompleted || arrayEnded) {
            hasPendingContent = false
            pendingTypeHint = ""
            pendingTitleHint = ""
            return
        }

        val tailSlice = when {
            capturingNode && nodeStartIndex in fullBody.indices -> fullBody.substring(nodeStartIndex)
            rootMode == RootMode.ROOT_OBJECT -> fullBody
            else -> ""
        }

        hasPendingContent = tailSlice.isNotBlank() || !rootObjectCompleted
        if (tailSlice.isBlank()) {
            pendingTypeHint = ""
            pendingTitleHint = ""
            return
        }
        pendingTypeHint = HINT_TYPE_REGEX.find(tailSlice)?.groupValues?.getOrNull(1)
            ?: HINT_KEYED_TYPE_REGEX.find(tailSlice)?.groupValues?.getOrNull(1).orEmpty()
        pendingTitleHint = HINT_TITLE_REGEX.find(tailSlice)?.groupValues?.getOrNull(1).orEmpty()
    }

    companion object {
        private val HINT_TYPE_REGEX = Regex(""""type"\s*:\s*"([A-Za-z0-9_-]+)""")
        private val HINT_KEYED_TYPE_REGEX = Regex("""^\s*\{\s*"([A-Za-z0-9_-]+)"\s*:\s*\{""")
        private val HINT_TITLE_REGEX = Regex(""""title"\s*:\s*"([^"\\\n]{1,64})""")
    }
}

/**
 * Bounded LRU cache mapping raw node JSON slices to decoded [RichNode]s.
 */
class RichNodeDecodeCache(private val maxEntries: Int = 64) {
    private val map = object : LinkedHashMap<String, RichNode>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, RichNode>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun get(rawNodeJson: String): RichNode? = map[rawNodeJson]

    @Synchronized
    fun put(rawNodeJson: String, node: RichNode) {
        map[rawNodeJson] = node
    }

    @Synchronized
    fun clear() {
        map.clear()
    }
}

/**
 * Holds per-message incremental stream scanners and a shared node decode cache
 * so live streaming ticks never re-decode completed UI nodes.
 */
class IncrementalRichUiSession(
    maxCachedNodes: Int = 64,
) {
    val nodeCache = RichNodeDecodeCache(maxCachedNodes)
    private val streamsByFenceLine = LinkedHashMap<Int, IncrementalRichUiStream>()

    @Synchronized
    fun streamForFence(fenceLineIndex: Int): IncrementalRichUiStream =
        streamsByFenceLine.getOrPut(fenceLineIndex) {
            IncrementalRichUiStream(blockPrefix = "b${fenceLineIndex}_n", nodeCache = nodeCache)
        }

    @Synchronized
    fun totalDecodeCount(): Int = streamsByFenceLine.values.sumOf { it.decodeCount }

    @Synchronized
    fun totalCacheHitCount(): Int = streamsByFenceLine.values.sumOf { it.cacheHitCount }

    @Synchronized
    fun clear() {
        streamsByFenceLine.clear()
        nodeCache.clear()
    }
}
