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

## 3. Phase 2 Runtime & Backend (Deferred — Catalogued, Not Yet Implemented)
- **Offline `llama.cpp` Native Engine (5 `.cpp` + 1 `.txt` + 1 `.kt`):**
  `CMakeLists_f8308fb1.txt`, `local_chat_f7d346d1.cpp`, `local_model_5336bc78.cpp`, `local_unavailable_7b1dec20.cpp`, `gpu_unavailable_cb882722.cpp`, `safetensors_import_dfa0ddae.cpp`, `local__LocalModelManager_68fa0d80.kt`
- **Room DB + FTS4 & Storage (4 `.kt`):**
  `data__db__Database_43a5f59c.kt`, `data__SessionRepository_82a66e7d.kt`, `data__storage__StorageManager_ed808b7a.kt`, `data__storage__StorageScanner_4b91af55.kt`
- **Full Web / Browser Grounding Engine (25 `.kt`):**
  `Web_Browser__...BrowserController_e61b4558.kt`, `BrowserToolActivity_ea384f40.kt`, `HistoryStep_389184e8.kt`, `OffscreenBrowserHost_cd93c3dd.kt`, `PageLoadTracker_62c4c136.kt`, `PreviewSelection_4c9088ef.kt`, `WebResourceExtractor_a1b375c9.kt`, `BrowserOpenExternalTool_6f30a2fb.kt`, `BrowserTools_64698fdf.kt`, `NetTls_a8000689.kt`, `NetTools_d5d31d80.kt`, `PublicHttpAddresses_58d1bcc8.kt` *(SSRF utility already in `:core:common`)*, `ResearchHttp_a496a0a4.kt`, `SearchApiBackends_511454ad.kt`, `SearchBackends_0302feee.kt`, `SearchBudget_e87b29a3.kt`, `SearchKeyCheck_d4c0d2ef.kt`, `SearchPassages_68f6c83d.kt` *(BM25 already in `:core:common`)*, `SearchProviders_3fa62d99.kt`, `StructuredPageText_e2a7eb83.kt`, `TavilyPageReader_d01a774b.kt`, `WebSearchText_d4e3a255.kt`, `WebPreviewAvailability_354647d2.kt`, `BrowserToolCard_747020de.kt`, `WebPreviewSheet_8b0b8892.kt`, `WebSearchSettings_77216c71.kt`
- **Multi-Provider, Catalog, Retry & Prompt Cache (13 `.kt` + 1 `.txt`):**
  `Llm_03865263.kt`, `HarnessProvider_4a365acb.kt`, `HarnessFreeLimit_98d5ba2e.kt`, `README_Kilo_Free_Integration_f794b1aa.txt`, `OpenAiCompatProvider_f91eba46.kt`, `llm__OpenAiResponsesProvider_1ef97d27.kt`, `llm__AnthropicProvider_d31595cb.kt`, `llm__GeminiProvider_db70c6a3.kt`, `ModelCatalog_bd3f4ac8.kt`, `ModelsDev_792df22c.kt`, `ModelCapabilities_8af8b9e5.kt`, `ProviderRepository_4402652c.kt`, `StreamRetrier_320ec906.kt`, `PromptCachePolicy_fd14fae6.kt`, `llm__ModelPrices_e84a4279.kt`
- **KaTeX / Mermaid WebView & Media Components (5 `.kt`):**
  `RichRenderView_7f992deb.kt`, `RichResponseContent_447aedc9.kt`, `ResponseMediaComponents_6f353446.kt`, `ArtifactCard_ffe20db9.kt`, `ArtifactThemeState_523a68bd.kt`
- **Agent Engine, Context Compaction, History, Memory Tools & Task/Todo (35 `.kt`):**
  `AgentEngine_332afdc9.kt`, `RunManager_b7c8e2a6.kt`, `Tool_3dfb98ab.kt`, `AutoCompaction_59826d2e.kt`, `ChatContextPolicy_1664ee00.kt`, `ChatImageContext_edb8fc61.kt`, `ContextBreakdown_ce04b72e.kt`, `ContextHygiene_acd7de33.kt`, `ContextOverflow_5ce55622.kt`, `DeferredTools_f79264ca.kt`, `HarnessEnvironmentPrompt_5ca6d7d8.kt`, `SideQuestions_682187f1.kt`, `PromptImprover_13b2fa8d.kt`, `Steering_a18e8302.kt`, `ToolSearchTool_8f7a328b.kt`, `HistoryCompactor_4c0b5adc.kt`, `ChatHistoryReceipt_ac3ed4a1.kt`, `ChatHistoryPolicy_76cabb05.kt`, `CompatHistory_58a7f7ef.kt`, `ChatRecallTools_4c636a02.kt`, `ChatTools_5583aac8.kt`, `ChatMemoryReceipt_fa38a346.kt`, `MemoryNotes_86e11c0c.kt`, `MemoryTopics_072a131c.kt`, `MemoryBackup_bb771c85.kt`, `MemoryGraph_2a84af1b.kt`, `MemoryOrganization_a5f59c39.kt`, `MemoryPolicy_6d9eaa8d.kt`, `MemoryRepository_07f16641.kt`, `MemoryTools_cd963bfb.kt`, `UniversalMemoryTools_16ba68cc.kt`, `TaskControl_61156279.kt`, `TodoPrompt_96f68e2e.kt`, `TodoStore_1f64568e.kt`, `AutomationTools_529ff2d9.kt`, `ReminderTools_721a4ffb.kt`

## 4. Remaining Curated UI, Strings & Docs (Catalogued for Optional Polish)
- **Chat & Navigation Polish:** `MainActivity_76df1ecd.kt`, `ChatViewModel_95b4320f.kt`, `ChatScreen_9ae4b55c.kt`, `ChatAppearance_3135492a.kt`, `ChatDetailScroll_bafc8070.kt`, `ChatEmptyState_f29542d5.kt`, `EmptyState_2447bda1.kt`, `ChatHistoryCards_f4f07517.kt`, `ChatImageActions_f8d6810c.kt`, `ChatResponseImage_126e0266.kt`, `ChatListState_70bd5c66.kt`, `ChatRetryDialog_d652ee0d.kt`, `ChatSelectionUi_cde0884a.kt`, `ChatThinkingMetrics_2821f69f.kt`, `ChatTurnIntro_f226a6ee.kt`, `ChatActivity_6d5e2566.kt`, `InlineActivity_a912529d.kt`, `InlineResponsePreview_a387489c.kt`, `ActivityReader_93a7d78d.kt`, `ClaimCheckMarker_5148db15.kt`, `PausedReason_7d351695.kt`, `PreviewReveal_d36051cf.kt`, `Bubbles_28d2a635.kt`, `MarkdownText_ef36e265.kt`, `MarkdownTableLayout_d85e7285.kt`, `SaveAnswerButton_f48f21f6.kt`, `QuoteReplySelection_02cb8832.kt`, `MessageComposer_d0fe6754.kt`, `ComposerAttachmentTray_14b74b05.kt`, `SlashCommands_01b66c24.kt`, `PromptImprovement_6debf469.kt`, `SideQuestionState_781bcd87.kt`, `FindInChatBar_75a6520c.kt`, `ShareToChatSheet_cc5d5035.kt` *(inspected; sharing sheet pending `:app` Intent wiring)*, `FloatingTaskPill_e5f2737c.kt`, `FloatingPanelPopup_6bd81c03.kt`, `TaskControls_aeed47fd.kt`, `ActionCards_f91d0f6c.kt`, `QuestionCard_7b134813.kt`, `ContextPanel_5cf6e768.kt`, `CacheUsage_74e78c4e.kt`, `CardHistory_30cdd8ed.kt`, `StatusBars_937bfb02.kt`, `ToolActivityState_19f47a2e.kt`, `ToolCallCard_792e63c4.kt`, `TurnActivity_1295e90e.kt`, `Shared_5b3c32dc.kt`, `RemoteContentLoader_e901953c.kt`, `MainHeader_cd76aaea.kt`, `AppHeader_05159c74.kt`, `AppNav_4a8bf6d4.kt`, `NavigationGestures_09848572.kt`, `SidebarBrand_5b47d917.kt`, `SidebarExpressive_23915e03.kt`, `DesktopUi_502062ba.kt`, `DesktopPointer_a27d8264.kt`, `UserScrollObserver_1786ad10.kt`
- **Expressive UI / Settings / Memory UI / Stats Data:** `AnimatedAgentIcon_f6eb57b6.kt`, `ExpressiveButtons_66c38171.kt`, `ExpressiveControls_b89b6943.kt`, `ExpressiveList_66616734.kt`, `ExpressiveMenu_c84ad78f.kt`, `Loaders_85fca67d.kt`, `LeftToRightContent_b3f535c8.kt`, `ModelReasoningIcon_92fa5d6f.kt`, `ShimmerOutline_ad949cea.kt`, `SwipeDismissibleSnackbarHost_c2b70717.kt`, `UiFormat_500b88c8.kt`, `MemorySection_01ed7efd.kt`, `AgentBehaviorSection_2ded1482.kt`, `AgentSettingsCatalog_e8f45e9a.kt`, `StatsData_205ad87d.kt`
- **Strings XML (4 `.xml`):** `ui_strings` (`values`, `values-vi`), `code_activity_strings` (`values`, `values-vi`)
- **Architecture & RepoWiki Docs (12 `.md`):** `17-reasoning-and-thinking-levels`, `25-openai-compatible-and-responses-providers`, `27-harness-keyless-provider`, `repowiki__05`, `11`, `14`, `16`, `18`, `20`, `21`, `23`, `28`
