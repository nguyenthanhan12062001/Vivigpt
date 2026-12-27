# Reference File Audit (`/public/assets/aistudio/`)

> **Inventory accuracy:** Verified directly from `list_dir("/public/assets/aistudio")` — **211 curated files total** (`182 .kt`, `12 .md`, `6 .png`, `5 .cpp`, `4 .xml`, `2 .txt`).
> This document transparently separates files **directly opened & adapted into Phase 1**, files **deferred to Phase 2 runtime/backend**, and files **catalogued for optional future polish**. It does not claim uninspected files were read line-by-line.

## 1. Mockup Images Inspected (6 / 6 PNGs)
- `file_00000000aedc920698e04250b1b8179e_611c3704.png` — Empty State (starter cards, Neo-Glass header, composer)
- `file_00000000fc6c920694028acdd8c1e4a6_4484e14f.png` — Active Chat (comparison table, citation chips, action pill bar, offline web toggle)
- `file_00000000bc189206807048dfa1520f49_0a9b70d8.png` — Model Picker Bottom Sheet & Local GGUF Models screen
- `file_000000002ac892a79ff95de1f699a271_563286eb.png` — Navigation Drawer Neo-Glass
- `file_0000000087a892a7972e972c92a0b94b_77dddc27.png` — Settings Home
- `file_000000000d0492068f9304f3b4b4d55f_c0611897.png` — Providers BYOK & Web/Voice Settings

## 2. Directly Opened & Adapted into Phase 1 (24 `.kt` files)
All adapted as clean, original ViviGpt Kotlin/Compose implementations:
- `AnswerOutline_481ae595.kt` → `AnswerOutlineDropdown` (`ChatEnhancements.kt`)
- `AnswerTableChrome_49b8b69f.kt` → `TableScrollIndicator` & table grid chrome (`ChatEnhancements.kt`, `ChatMessagesAndRichCard.kt`)
- `FollowUpChips_ab5c11dc.kt` → `FollowUpActionStrip` (`ChatEnhancements.kt`)
- `SlashMenu_d6885eb1.kt` → `ComposerSlashMenu` (`ChatEnhancements.kt`)
- `MessageActionsSheet_3cc97cba.kt` → `UserMessageOptionsSheet` (`ChatEnhancements.kt`)
- `EditMessageSheet_d7a30a5d.kt` → Edit-in-composer flow (`ChatEnhancements.kt`, `ChatScreen.kt`)
- `ContextWindowButton_05e508f4.kt` → Inspected reference for compact indicator sizing
- `ThinkingBlock_ef261cf2.kt` → Vertical hairline rail + italic reasoning transcript (`ChatMessagesAndRichCard.kt`)
- `Memory__...MemoryMap_b958c8d5.kt` → Interactive `MemoryMapDialog` (`:feature:settings:impl`)
- `main__java__com__androidharness__app__ui__stats__StatsScreen_c253a0a3.kt` → Upgraded `StatsScreen` (`:feature:settings:impl`)
- `RichResponse_665dc782.kt` → Pure-Kotlin `RichContentParser` (`:core:common`) for `vivigpt-ui` / `harness-ui` blocks
- `ResponseChart_e966410d.kt` → Native `Canvas` interactive `RichChartCard` (`ChatRichBlocks.kt`)
- `ResponseDataComponents_3916d952.kt` → `RichCalloutCard`, `RichMetricsRow`, `RichStepsCard`, `RichDetailsCard`, `RichChoicesCard` (`ChatRichBlocks.kt`)
- `StreamFade_8d22f9fb.kt` → Word-boundary reveal & height hold (`ChatStreamPacer.kt`, `nextRevealBoundary`)
- `MarkdownStreaming_d6fbea49.kt` → `stabilizeLiveTail` (`RichContentParser.kt`)
- `ChatExperience_7df5ad3d.kt` → `::followups` extraction (`RichContentParser.kt`) & `buildSystemInstruction()` (`ChatViewModel.kt`)
- `SideQuestionSheet_34a6da16.kt` → `SideQuestionSheet` modal sheet (`ChatOverlaySheets.kt`)
- `PromptImprovementSheet_624bc456.kt` → `PromptImproveSheet` modal sheet (`ChatOverlaySheets.kt`)
- `ChatAnswerVersions_938030ce.kt` → One-tap `< 1/2 >` answer version pager (`ChatMessagesAndRichCard.kt`)
- `MemoryOrganize_aa5133c9.kt` → Golden-angle HSV category headers & `MemoryMapBanner` (`MemoryScreen.kt`)
- `RetryPolicy_5b05788c.kt` → `LlmRetryPolicy` (`:core:llm/RetryPolicy.kt`) + retry & SSE streaming (`ViviAiGateway.kt`)
- `RunTipCard_2b3214ed.kt` & `RunTips_5f781116.kt` → `ChatRunTipHost` (`ChatRunTipBanner.kt` hosted in `ChatComposerDock`)
- `ChatPersonalizationDropdown_eaf2f1e4.kt` → Animated chevron, preset descriptions & highlighted selection pills (`ChatHeaderAndEmptyState.kt`)

## 3. Phase 2 & Phase 3 Runtime/Backend Status
- **Offline `llama.cpp` Native Engine (5 `.cpp` + 1 `.txt` + 1 `.kt`):**
  - *Kotlin & Guarded Scaffold Implemented:* `GgufMetadata.kt`, `SafetensorsMetadata.kt`, `HuggingFaceSearchClient.kt`, `GgufDownloadWorker.kt`, `LocalInferenceBridgeImpl.kt`, I/O & RAM check in `LocalModelsScreen.kt`, and guarded `feature/localmodel/impl/src/main/cpp/{CMakeLists.txt,local_bridge_stub.cpp,README_NDK.md}` (adapted from `CMakeLists_f8308fb1.txt` / `local_unavailable_7b1dec20.cpp`).
  - *External NDK Build Required:* Full `llama.cpp` / Vulkan compilation (`local_chat_f7d346d1.cpp`, `local_model_5336bc78.cpp`, `safetensors_import_dfa0ddae.cpp`, `gpu_unavailable_cb882722.cpp`) requires local NDK r26+ / CMake / `glslc`.
- **Room DB + FTS4 & Storage (Implemented):** `ViviDatabase.kt`, `RoomRepositories.kt`, `DataStoreSettingsRepository.kt`, SAF `MemoryExportCodec.kt` JSON backup/restore.
- **Web / Browser Grounding Engine (Implemented):** `WebGroundingBridgeImpl.kt` (keyless DuckDuckGo/Wikipedia/Bing + Tavily/Exa/Brave/Serper + BM25 `SearchPassages` + SSRF `PublicHttpAddresses` + LRU TTL cache + `fetchPage`), multi-step deep web reading in `ChatViewModel.kt`, `WebPreviewSheet.kt` (Reader + sandboxed WebView).
- **Multi-Provider, Multimodal, Retry & Pricing (Implemented):** `ViviAiGateway.kt`, `AnthropicCompatGateway.kt`, `RetryPolicy.kt`, `ModelPricing.kt` (per-turn & Stats USD cost breakdown), `AttachmentLoader.kt` (`PendingAttachment` image/document support).
- **Sandboxed Artifact / Diagram / Math Preview (Implemented):** `RichArtifactPreview.kt` (strict offline CSP WebView for `svg`, `html`, `htm`, `mermaid`, `latex`/`math`/`tex` with fullscreen sheet).
- **Context, Compaction, Memory Auto-Extract & Task/Todo (Implemented):** `ChatViewModel.kt` auto-compaction + LLM `/compact`, `MemoryAutoExtractor.kt` bilingual (`vi`/`en`) auto-save, `/remind` / `/plan` / `/goal` in `TaskPlanBanner`, `MessageQueueCard`, `ChatEnhancements.kt`.

## 4. Remaining Curated UI, Strings & Docs (Catalogued for Optional Polish)
- **Chat & Navigation Polish:** `MainActivity_76df1ecd.kt`, `ChatViewModel_95b4320f.kt`, `ChatScreen_9ae4b55c.kt`, `ChatAppearance_3135492a.kt`, `ChatDetailScroll_bafc8070.kt`, `ChatEmptyState_f29542d5.kt`, `EmptyState_2447bda1.kt`, `ChatHistoryCards_f4f07517.kt`, `ChatImageActions_f8d6810c.kt`, `ChatResponseImage_126e0266.kt`, `ChatListState_70bd5c66.kt`, `ChatRetryDialog_d652ee0d.kt`, `ChatSelectionUi_cde0884a.kt`, `ChatThinkingMetrics_2821f69f.kt`, `ChatTurnIntro_f226a6ee.kt`, `ChatActivity_6d5e2566.kt`, `InlineActivity_a912529d.kt`, `InlineResponsePreview_a387489c.kt`, `ActivityReader_93a7d78d.kt`, `ClaimCheckMarker_5148db15.kt`, `PausedReason_7d351695.kt`, `PreviewReveal_d36051cf.kt`, `Bubbles_28d2a635.kt`, `MarkdownText_ef36e265.kt`, `MarkdownTableLayout_d85e7285.kt`, `SaveAnswerButton_f48f21f6.kt`, `QuoteReplySelection_02cb8832.kt`, `MessageComposer_d0fe6754.kt`, `ComposerAttachmentTray_14b74b05.kt`, `SlashCommands_01b66c24.kt`, `PromptImprovement_6debf469.kt`, `SideQuestionState_781bcd87.kt`, `FindInChatBar_75a6520c.kt`, `ShareToChatSheet_cc5d5035.kt` *(inspected; sharing sheet pending `:app` Intent wiring)*, `FloatingTaskPill_e5f2737c.kt`, `FloatingPanelPopup_6bd81c03.kt`, `TaskControls_aeed47fd.kt`, `ActionCards_f91d0f6c.kt`, `QuestionCard_7b134813.kt`, `ContextPanel_5cf6e768.kt`, `CacheUsage_74e78c4e.kt`, `CardHistory_30cdd8ed.kt`, `StatusBars_937bfb02.kt`, `ToolActivityState_19f47a2e.kt`, `ToolCallCard_792e63c4.kt`, `TurnActivity_1295e90e.kt`, `Shared_5b3c32dc.kt`, `RemoteContentLoader_e901953c.kt`, `MainHeader_cd76aaea.kt`, `AppHeader_05159c74.kt`, `AppNav_4a8bf6d4.kt`, `NavigationGestures_09848572.kt`, `SidebarBrand_5b47d917.kt`, `SidebarExpressive_23915e03.kt`, `DesktopUi_502062ba.kt`, `DesktopPointer_a27d8264.kt`, `UserScrollObserver_1786ad10.kt`
- **Expressive UI / Settings / Memory UI / Stats Data:** `AnimatedAgentIcon_f6eb57b6.kt`, `ExpressiveButtons_66c38171.kt`, `ExpressiveControls_b89b6943.kt`, `ExpressiveList_66616734.kt`, `ExpressiveMenu_c84ad78f.kt`, `Loaders_85fca67d.kt`, `LeftToRightContent_b3f535c8.kt`, `ModelReasoningIcon_92fa5d6f.kt`, `ShimmerOutline_ad949cea.kt`, `SwipeDismissibleSnackbarHost_c2b70717.kt`, `UiFormat_500b88c8.kt`, `MemorySection_01ed7efd.kt`, `AgentBehaviorSection_2ded1482.kt`, `AgentSettingsCatalog_e8f45e9a.kt`, `StatsData_205ad87d.kt`
- **Strings XML (4 `.xml`):** `ui_strings` (`values`, `values-vi`), `code_activity_strings` (`values`, `values-vi`)
- **Architecture & RepoWiki Docs (12 `.md`):** `17-reasoning-and-thinking-levels`, `25-openai-compatible-and-responses-providers`, `27-harness-keyless-provider`, `repowiki__05`, `11`, `14`, `16`, `18`, `20`, `21`, `23`, `28`
