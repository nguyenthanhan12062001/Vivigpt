# Lộ trình chia nhỏ file > 500 dòng (ViviGPT)

> Mục tiêu: Đưa các file source chính về dưới ~400–500 dòng, tách đúng theo trách nhiệm, giữ nguyên public API (`:api`, `RichNode`, `UiState`/`UiEvent`), không đổi hành vi, và xác minh bằng `compile_applet` + `./gradlew :app:testDebugUnitTest` sau mỗi giai đoạn.
>
> Tổng ban đầu: **37 file > 500 dòng** (**35 production** + **2 test**), loại trừ `build/`, `.gradle/`, `.git/`, `public/assets/aistudio/`.

## Giai đoạn 1 — Core dữ liệu & parser (`:core:common`) ✅
- [x] `RichContentParser.kt` (519 → 327 dòng) → tách `LenientJsonReader.kt` (193 dòng: `repairLenientJson`, `MiniJsonReader`)
- [x] `RichNodes.kt` (1.746 dòng → đã xoá) → tách thành:
  - [x] `RichNodeModels.kt` (467 dòng: `RichNode`, `UiAction`, data models, `sanitizeHttpUrl`)
  - [x] `RichNodeRegistry.kt` (280 dòng: `RichNodeRegistry`, `unwrapKeyedNode`, `decodeSingleRichNode`, `decodeUiBlockNodes`, `summarizeRichNode`)
  - [x] `RichNodeChartDecoders.kt` (235 dòng: `decodeChartNode`, `decodePieChartNode`, `decodeChartPoints`, `parseFlexibleNumber`, `parseSelectionOptions`, scalar helpers)
  - [x] `RichNodeDecodersCore.kt` (352 dòng: core, text, layout, media)
  - [x] `RichNodeDecodersInteractive.kt` (443 dòng: interactive, specialized, GenUI v2, `decodeUiAction`)
- [x] `ThinkingSpecs.kt` (574 → 309 dòng) → tách `ThinkingCatalogRules.kt` (300 dòng: catalog enrichment & heuristic matcher rules)
- [x] `AgentAndToolCore.kt` (543 → 213 dòng) → tách `AgentRecallAndMemoryEngines.kt` (136 dòng) & `ReminderAndPageHelpers.kt` (202 dòng)

## Giai đoạn 2 — LLM Gateway & Data layer (`:core:llm`, `:core:data`, `:feature:web:impl`) ✅
- [x] `ViviAiGateway.kt` (1.138 → 347 dòng) → `AiGatewayContract.kt` (94 dòng), `AiGatewayImageClient.kt` (104 dòng), `FirebaseStreamHelper.kt` (225 dòng), `OpenAiCompatStreamClient.kt` (444 dòng)
- [x] `GeminiByokGateway.kt` (892 → 340 dòng) → `GeminiByokProtocol.kt` (275 dòng), `GeminiByokImageAndDiscovery.kt` (338 dòng)
- [x] `RoomRepositories.kt` (752 dòng → đã xoá) → `RoomChatRepository.kt` (485 dòng), `RoomMemoryAndUsageRepositories.kt` (285 dòng)
- [x] `LocalRepositories.kt` (617 dòng → đã xoá) → `LocalChatRepository.kt` (267 dòng), `LocalAuxRepositories.kt` (370 dòng)
- [x] `WebGroundingBridgeImpl.kt` (750 → 324 dòng) → `WebSearchBackends.kt` (389 dòng), `WebPageParsingHelpers.kt` (69 dòng)

## Giai đoạn 3 — `ChatViewModel` (`:feature:chat:impl`) ✅
- [x] `ChatViewModel.kt` (2.381 → 494 dòng: state holder, `combine` init, `onEvent()` dispatcher, `factory()`) → tách thành:
  - [x] `ChatStreamingCoordinator.kt` (479 dòng: gửi prompt, queue steering, edit/regenerate, stop cleanup, `/imagine`)
  - [x] `ChatTurnStreamExecutor.kt` (360 dòng: `SmartAutoRouter`, streaming loop, metrics, cancel/error recovery, queue drain)
  - [x] `ChatWebGroundingRunner.kt` (199 dòng: web search, deep page reading, Local RAG lookup, gateway error mapping)
  - [x] `ChatSessionManager.kt` (331 dòng: CRUD/fork session, temporary chat, orphan cleanup, rich UI state persistence, find/todo)
  - [x] `ChatCatalogAndModelCoordinator.kt` (119 dòng: Kilo/`models.dev` catalog, thinking clamp, star/hide, agent profiles)
  - [x] `ChatCanvasAndArenaCoordinator.kt` (346 dòng: Canvas versions, Arena 2-model, research plan, realtime voice, side question, prompt improve)
  - [x] `ChatAttachmentAndMemoryHandler.kt` (427 dòng: slash commands, reminders, memory receipts/undo, RAG doc chunking, auto/manual compact)

## Giai đoạn 4 — Compose UI Rich Blocks & các màn hình lớn
### 4A. GenUI Rich Blocks (`:feature:chat:impl`) ✅
- [x] `ChatRichLayoutAndMediaBlocks.kt` (1.235 dòng → đã xoá) → `ChatRichLayoutBlocks.kt` (443 dòng), `ChatRichPieAndProgress.kt` (331 dòng), `ChatRichMediaBlocks.kt` (369 dòng), `ChatRichLinksAndRefs.kt` (200 dòng)
- [x] `ChatRichChartsV2.kt` (1.014 dòng → đã xoá) → `ChatRichSkeleton.kt` (188 dòng), `ChatRichChartExport.kt` (104 dòng), `ChatRichChartCard.kt` (314 dòng), `ChatRichCartesianCharts.kt` (225 dòng), `ChatRichSpecialtyCharts.kt` (273 dòng)
- [x] `ChatRichInteractiveBlocks.kt` (768 dòng → đã xoá) → `RichUiInteractionState.kt` (268 dòng), `ChatRichFormInputs.kt` (368 dòng), `ChatRichActionAndForm.kt` (164 dòng)
- [x] `ChatRichLearningAndCalcBlocks.kt` (682 dòng → đã xoá) → `ChatRichLearningBlocks.kt` (323 dòng), `ChatRichEditorialAndCalcBlocks.kt` (393 dòng)
- [x] `ChatRichBlocks.kt` (623 → 230 dòng: `RichNodeBlock` + `RenderRichNode` dispatcher) → `ChatRichCoreCards.kt` (387 dòng: `callout`, `metrics`, `steps`, `details`, `choices`)

### 4B. Chat UI & Navigation (`:feature:chat:impl`, `:app`) ✅
- [x] `ChatComposerLayoutAndVoice.kt` (1.075 dòng → đã xoá) → `ChatComposerLayoutAndControls.kt` (379 dòng), `ChatComposerVoiceControls.kt` (400 dòng), `ChatComposerPrimaryButtonAndGlyphs.kt` (387 dòng)
- [x] `ChatMessagesAndRichCard.kt` (1.007 dòng → đã xoá) → `ChatUserAndFindRow.kt` (303 dòng), `ChatAssistantMessageRow.kt` (360 dòng), `ChatAssistantMessageFooter.kt` (471 dòng)
- [x] `ChatHeaderAndEmptyState.kt` (991 dòng → đã xoá) → `ChatHeader.kt` (472 dòng), `ChatEmptyState.kt` (484 dòng), `ChatPersonalizationDialog.kt` (99 dòng)
- [x] `ChatScreen.kt` (816 → 487 dòng) → `ChatScreenMessageList.kt` (245 dòng), `ChatScreenOverlays.kt` (191 dòng)
- [x] `AppDrawer.kt` (758 → 463 dòng) → `AppDrawerComponents.kt` (353 dòng)
- [x] `ChatComposerAndSheets.kt` (726 → 484 dòng) → `ChatComposerControlsAndMenus.kt` (332 dòng)
- [x] `ChatEnhancements.kt` (680 → 346 dòng) → `ChatMessageActionAndContextSheets.kt` (395 dòng)
- [x] `ModelPickerAndKiloCatalog.kt` (679 → 496 dòng) → `ModelPickerRows.kt` (213 dòng)
- [x] `ChatMarkdownBlocks.kt` (600 → 281 dòng) → `ChatMarkdownTableCard.kt` (380 dòng)
- [x] `ChatAgentAndPolishCards.kt` (585 → 340 dòng) → `ChatAgentToolAndPromptCards.kt` (303 dòng)
- [x] `ChatOverlaySheets.kt` (531 → 364 dòng) → `ChatPromptImproveSheet.kt` (224 dòng)
- [x] `ChatImageViewerAndActions.kt` (526 → 238 dòng) → `ChatImageViewerAndStorage.kt` (359 dòng)

### 4C. Settings / LocalModel / Web (`:feature:settings:impl`, `:feature:localmodel:impl`, `:feature:web:impl`) ✅
- [x] `LocalModelsScreen.kt` (956 → 373 dòng) → `LocalModelsCards.kt` (438 dòng), `LocalModelsBenchmark.kt` (197 dòng)
- [x] `MemoryScreen.kt` (832 → 460 dòng) → `MemoryScreenComponents.kt` (442 dòng)
- [x] `ProvidersScreen.kt` (715 → 419 dòng) → `ProviderDialogsAndFailover.kt` (374 dòng)
- [x] `SettingsScreen.kt` (709 → 465 dòng) → `SettingsHomeComponents.kt` (277 dòng)
- [x] `StatsScreen.kt` (613 → 479 dòng) → `StatsScreenComponents.kt` (160 dòng)
- [x] `ByokProviderCard.kt` (522 → 432 dòng) → `ByokDiagnosticsSection.kt` (146 dòng)
- [x] `WebAndVoiceSettingsScreen.kt` (518 → 430 dòng) → `WebAndVoiceSettingsComponents.kt` (109 dòng)
- [x] `SettingsViewModel.kt` (506 → 404 dòng) → `SettingsContract.kt` (106 dòng)

### 4D. Unit Tests (`:app`) ✅
- [x] `ViviGenUiUnitTest.kt` (694 → 294 dòng) → `ViviGenUiKeyedNodeTest.kt` (234 dòng), `ViviGenUiStreamingTest.kt` (191 dòng)
- [x] `ViviCoreUnitTest.kt` (651 → 465 dòng) → `ThinkingSpecsUnitTest.kt` (195 dòng)

> Hoàn tất: **37/37 file > 500 dòng**. Không còn file `.kt` nào > 500 dòng trong toàn bộ repository.
