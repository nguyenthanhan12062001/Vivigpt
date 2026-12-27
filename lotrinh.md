# Lộ Trình & Thiết Kế Dự Án ViviGpt

> **Quy tắc làm việc (Bắt buộc):** Ưu tiên đọc `docs/CODEBASE_MAP.md` trước khi bắt đầu mọi tác vụ. Hạn chế quét toàn cục codebase — chỉ tìm kiếm/quét mở rộng khi thông tin trong codebase map bị thiếu hoặc sai lệch so với thực tế.

> **Trạng thái hiện tại (Phase 3 — Hoàn tất phần Kotlin/Android):** Toàn bộ 13 module, các tính năng chat đa phương thức, xem trước artifact/toán/sơ đồ offline, nén ngữ cảnh tự động, sao lưu trí nhớ JSON, tính chi phí USD, đọc web sâu đa bước, kiểm tra `Safetensors` + benchmark I/O & RAM, scaffold C++/CMake, backup/ProGuard và unit test đã hoàn tất. *(Lưu ý: `libvivi_local.so` của `llama.cpp` cần biên dịch bằng Android NDK/CMake bên ngoài container).*

### Tiến Độ Thực Tế (Đối Chiếu Trên Ổ Đĩa)
- [x] **Firebase AI Logic & App Check:** Đã provision (`google-services.json`, `firebase_applet_config.xml`), hoàn thiện `AppCheckInitializer.kt` (`configureAppCheck`).
- [x] **Nhận diện & Typography:** Custom adaptive launcher icon (đã xóa `.webp` mặc định), font local `Plus Jakarta Sans`, `Space Grotesk`, `JetBrains Mono`.
- [x] **Cấu hình Gradle & Đa ngôn ngữ:** 13 module API/Impl, `libs.versions.toml`, `ENABLE_FIREBASE_AI_LOGIC`, `AndroidManifest.xml`, `locales_config.xml` (`en`, `vi`), `Theme.AppCompat.DayNight.NoActionBar`.
- [x] **`:core:common`:** `CommonUtils.kt`, `PublicHttpAddresses.kt`, `SearchPassages.kt`, `RichContentParser.kt`, `ModelPricing.kt`, `MemoryExportCodec.kt`, `MemoryAutoExtractor.kt`.
- [x] **`:core:model`:** `AiModels.kt`, `ChatModels.kt` (`PendingAttachment`), `SettingsModels.kt`.
- [x] **`:core:designsystem`:** `strings.xml` + `values-vi/strings.xml`, `ViviColors.kt` (Light Pearl / Dark Obsidian / AMOLED), `ViviType.kt`, `ViviTheme.kt`, `ViviBrandLogo.kt`, `ViviComponents.kt` (`ViviScallopShape`).
- [x] **`:core:data` (Phase 2):** `Repositories.kt`, `DataStoreSettingsRepository.kt`, `db/ViviDatabase.kt` (Room DB + FTS4 `message_fts`, `session_todos`, `usage_events`), `RoomRepositories.kt` (tự migrate từ JSON Phase 1).
- [x] **`:core:llm` (Phase 3):** `AppCheckInitializer.kt`, `RetryPolicy.kt`, `AnthropicCompatGateway.kt` (SSE + ảnh base64), `GroqWhisperClient.kt`, `ViviAiGateway.kt` *(đa phương thức ảnh/tài liệu trên Firebase AI Logic, Gemini BYOK, Kilo AI Gateway, OpenAI/Anthropic SSE & `ReasoningDelta`)*.
- [x] **4 module `:feature:*:api`:** `ChatRoutes.kt`, `LocalModelContract.kt`, `WebContract.kt`, `SettingsRoutes.kt`.
- [x] **`:feature:chat:impl` (Phase 3):** `AttachmentLoader.kt`, `RichArtifactPreview.kt` (WebView offline CSP cho `svg`/`html`/`mermaid`/`latex`), `SavedAnswersScreen.kt`, `WebPreviewSheet.kt`, `MessageQueueCard`, `TaskPlanBanner` (`/plan`, `/goal`, `/remind`), `CompactionBanner` (tự nén & LLM `/compact`), `ContextAndCostDialog` (`/cost`, `/context` kèm ước tính USD), tự lưu trí nhớ (`MemoryAutoExtractor`), đọc sâu web đa bước, fork session, per-turn token/cache/USD metrics, `GroqAudioRecorder`.
- [x] **`:feature:localmodel:impl` (Phase 3):** `GgufMetadata.kt`, `SafetensorsMetadata.kt`, `HuggingFaceSearchClient.kt`, `GgufDownloadWorker.kt`, `LocalInferenceBridgeImpl.kt`, kiểm tra I/O & RAM trong `LocalModelsScreen.kt`, và scaffold NDK/CMake có guard tại `src/main/cpp/` (`CMakeLists.txt`, `local_bridge_stub.cpp`, `README_NDK.md`).
- [x] **`:feature:web:impl` (Phase 2):** `WebGroundingBridgeImpl.kt` (keyless DuckDuckGo/Wikipedia/Bing + Tavily/Exa/Brave/Serper + BM25 + SSRF guard + LRU TTL cache + `fetchPage`), `WebAndVoiceViewModel.kt`, `WebAndVoiceSettingsScreen.kt`.
- [x] **`:feature:settings:impl` (Phase 3):** `SettingsViewModel.kt`, `SettingsScreen.kt`, `ProvidersScreen.kt`, `AppearanceAndLanguageScreen.kt`, `MemoryScreen.kt` (xuất/nhập sao lưu JSON qua SAF), `MemoryMapDialog.kt`, `StatsScreen.kt` (ước tính chi phí USD).
- [x] **`:app` shell (Phase 3):** `ViviApplication.kt`, `AppContainer.kt` (Room DB + FTS4), `AppDrawer.kt` (tìm kiếm FTS4 + Pin/Fork/Archive/Delete), `AppNavHost.kt`, `MainActivity.kt` (`configureAppCheck`, `ACTION_SEND`, `BiometricPrompt`), `backup_rules.xml`, `data_extraction_rules.xml`, `proguard-rules.pro`, `ViviCoreUnitTest.kt`.
- [x] **Tài liệu kỹ thuật:** Đã tạo & đồng bộ `docs/CODEBASE_MAP.md` và `docs/REFERENCE_AUDIT.md`.
- [x] **Ghi chú phát hành:** Đã tạo `ghichuphathanh.md`.
- [x] **Phase 3 (Toàn diện phần Kotlin/Android):** Đa phương thức ảnh/tài liệu, preview artifact/toán/sơ đồ offline, nén ngữ cảnh tự động & `/compact`, `/remind`, sao lưu trí nhớ JSON, ước tính chi phí USD, đọc sâu web, `SafetensorsMetadata`, benchmark I/O & RAM, scaffold NDK/CMake, hardening backup/ProGuard và unit test. *(Lưu ý: Native C++/JNI `libvivi_local.so` cần môi trường có NDK/CMake/`glslc` để biên dịch).*

---

## 1. Thông Tin Cơ Bản Dự Án
- **Tên ứng dụng:** `ViviGpt`
- **Package / Application ID:** `com.nexo.vivi.gpt` *(giữ `namespace = "com.example"` ở `:app` theo cấu hình template AI Studio)*
- **Ngôn ngữ giao diện (Đa ngôn ngữ mở rộng):** Hỗ trợ trước **Tiếng Anh (`values/`)** và **Tiếng Việt (`values-vi/`)**. **Lần đầu mở app mặc định theo ngôn ngữ hệ thống (`SYSTEM`)** qua `AppCompatDelegate` / Per-App Language; có thể đổi nóng trong Settings (*Theo hệ thống / Tiếng Việt / English*) và dễ dàng thêm ngôn ngữ mới về sau.
- **Giao diện (Light & Dark Neo-Glass + Material 3 Expressive):** Hỗ trợ cả **Chế độ Sáng (Light)** và **Chế độ Tối (Dark / AMOLED)** theo hệ thống, đồng bộ logo chữ `V` gradient Indigo–Cyan và hiệu ứng kính mờ Neo-Glass.
- **Mục đích phát hành:** App cá nhân tự dùng và share APK trực tiếp cho bạn bè (sideload).
  - Không ràng buộc phát hành CH Play; mọi điểm cần lưu ý về phân phối/quyền/App Check Release (reCAPTCHA Enterprise, quyền nhạy cảm nếu sau này muốn lên CH Play) sẽ được ghi rõ trong file **`ghichuphathanh.md`** khi triển khai.

---

## 2. Kiến Trúc AI Online (3 Đường) & Offline (1 Đường)

### A. 3 Đường Online (Hiển thị sẵn cả 3 trên giao diện)
1. **Gemini — Không API Key (Firebase AI Logic):**
   - Dùng `Firebase.ai` + App Check (`configureAppCheck(context, intent)` trong `MainActivity.onCreate()`).
   - Mặc định `gemini-4-hydrogen` (`ThinkingLevel.LOW`) tự failover (25s -> 35s) sang `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`).
   - Dễ bật/tắt bằng 1 cờ cấu hình khi build nếu muốn tắt đường Firebase trên bản share cho bạn bè.
2. **Gemini — BYOK (API Key cá nhân trong Settings):**
   - Bạn bè tự lấy key miễn phí tại `aistudio.google.com` và dán vào Settings để dùng hạn mức miễn phí của **chính tài khoản Google họ** (không tốn quota Firebase của chủ app).
   - Gọi trực tiếp `GeminiProvider` (`generativelanguage.googleapis.com/v1beta`), hỗ trợ `gemini-4-hydrogen`, `gemini-helium`, `gemini-3.5-flash-lite`, tự lấy danh sách `/models` thực tế của key.
3. **Kilo AI Gateway — Không API Key + OpenAI-Compatible tùy chọn:**
   - Gọi `https://api.kilo.ai/api/gateway` (`/models`, `/chat/completions`), mặc định `kilo-auto/free`, không cần API key và không tốn quota của chủ app.
   - Hỗ trợ thêm Provider OpenAI-compatible / Anthropic tùy biến trong `ProviderManager`.

### B. 1 Đường Offline (`llama.cpp` GGUF + C++/JNI)
- **Engine:** `llama.cpp` C++/JNI (build GGUF, mmap, hỗ trợ CPU `arm64-v8a` + KleidiAI, Vulkan GPU nếu môi trường có `glslc` và tự fallback CPU khi cần).
- **Quản lý model:** Tải nền qua `WorkManager` có resume, tìm kiếm HuggingFace, import file `.gguf` từ máy qua SAF (`OpenDocument`), hỗ trợ chuyển đổi Safetensors cơ bản, chỉnh giới hạn context/threads/output và benchmark.
- **Model đề xuất cho điện thoại (4GB–12GB RAM):** Qwen3 (1.7B / 4B), Gemma 3 (1B / 4B), Llama 3.2 (1B / 3B) định dạng GGUF `Q4_K_M`.
- **Công tắc Web Search riêng cho Model Offline:**
  - **Mặc định TẮT (OFF):** Chạy thuần offline 100%, không chèn tool schema vào prompt để tiết kiệm context window cho model nhỏ.
  - **Khi BẬT (ON):** Đặt nút gạt/chip ngay trên/dưới thanh nhập chat. Hỗ trợ 2 lớp: (1) Tool-calling trực tiếp (`web_search`, `web_fetch`, `browser_read`) cho model hỗ trợ function calling; (2) Pre-search RAG gọn (tự chạy `WebSearchTool` + `SearchPassages` BM25 lọc đoạn trích ngắn) nếu model nhỏ không gọi tool chuẩn, vẫn hiện đầy đủ nguồn web & `WebPreviewSheet`.

---

## 3. Tính Năng Giữ Lại & Lược Bỏ

### Giữ lại trọn vẹn cho Chatbot
- **Tích hợp Web đầy đủ:** `WebSearchTool` (keyless multi-engine + optional keyed backends như Tavily/Exa/Brave trong `WebSearchSettings`), `SearchPassages` (BM25), `HttpRequestTool`, `WebFetchTool`, `BrowserReadTool` (`OffscreenBrowserHost` WebView), `WebPreviewSheet`, `LiveSourceChips`, `ChatSources`, nút *Dig deeper*, `RemoteContentLoader` (có `PublicHttpAddresses` SSRF guard).
- **Voice Input & Read Aloud (TTS):**
  - Nhập giọng nói: `SpeechRecognizer` tích hợp sẵn trên Android + chế độ giữ trượt ghi âm (tùy chọn Groq Whisper nếu người dùng cấu hình).
  - Đọc to câu trả lời: Android `TextToSpeech` (kèm điều khiển phát/dừng ngay dưới tin nhắn).
- **Trí nhớ, Lịch sử & Trải nghiệm Chat:**
  - Room DB + **FTS4** tìm kiếm toàn bộ tin nhắn (`ChatRecallTools`, `ChatTools`).
  - Universal Memory (`MemoryRepository`, `MemoryTools`, `MemoryMap`, `MemoryOrganize`, `ChatMemoryReceipt`, `ChatPersonalizationDropdown`).
  - Phiên bản câu trả lời (`ChatAnswerVersions`), Lưu câu trả lời (`SavedAnswers`), Tách nhánh (`forkSession`), Quote Reply, Follow-up Chips, Answer Outline (`Jump to section`), Interactive Artifact Preview (`ArtifactCard`), Side Question `/btw` (`SideQuestionSheet`), Cải thiện prompt (`PromptImprover`), Floating Todo Progress (`FloatingTaskDock` + `TodoWriteTool` bật trong Chat mode), Hàng đợi tin nhắn (`MessageQueueCard`), Thống kê Token & Cache Hit (`StatsScreen`, `CacheUsage`).

### Lược bỏ (không thuộc phạm vi Chatbot)
- Môi trường Linux/Termux, Terminal PTY, ADB/Shizuku/Root/Phone Control, SSH workspace, File diffs/Checkpoints/Undo workspace files (`WorkspaceFileHistory`, `FileHistoryTools`), RepoMap, CodeGraph, Build/Test runner, GitHub PR/Workspace, `WorkProjects`.

---

## 4. Kiến Trúc Source Code (Tuân thủ System Instructions)
- **Feature-first + API/Impl separation:**
  - `:core:common` *(pure Kotlin, 0 `android.*`)*: `Result<T>`, token/text utils, BM25 `SearchPassages`, `PublicHttpAddresses`.
  - `:core:model` *(pure Kotlin, 0 `android.*`)*: `ChatMessage`, `Role`, `ToolCallData`, `ProviderConfig`, `ModelEntry`, `LocalModelSpec`, `SearchDepth`, `TaskRecord`, `TodoItem`.
  - `:core:llm`: `LlmProvider`, `GeminiProvider` (Firebase AI Logic + BYOK), `HarnessProvider` (Kilo Free), `OpenAiCompatProvider`, `AnthropicProvider`, `RetryPolicy`, `PromptCachePolicy`, `ModelCatalog`.
  - `:core:data`: Room Database (FTS4, sessions, messages, memories, answer versions, saved answers, usage events), `SessionRepository`, `MemoryRepository`, `DataStore` settings.
  - `:core:designsystem`: Material 3 Theme, Typography, Shapes, Glass/Backdrop helpers, Expressive components.
  - `:feature:chat:api` & `:feature:chat:impl`: MVI `ChatViewModel` (`UiState`, `UiEvent`, `Effect`), `ChatScreen`, `MessageComposer`, `MarkdownStreaming`, `SideQuestionSheet`, `PromptImprover`, `FloatingTaskDock`, `VoiceInputController`, `TtsController`.
  - `:feature:web:api` & `:feature:web:impl`: `WebSearchTool`, `WebFetchTool`, `BrowserReadTool`, `OffscreenBrowserHost` (hợp đồng `Result<T>`), `WebPreviewSheet`, `RemoteContentLoader`, `WebSearchSettings`.
  - `:feature:localmodel:api` & `:feature:localmodel:impl`: `LocalModelManager`, `LocalNative` JNI + C++ `llama.cpp` (hợp đồng `Result<T>`), `LocalModelStore`, `HuggingFaceSearch`, `LocalModelsScreen`, công tắc Web Search offline.
  - `:feature:settings:api` & `:feature:settings:impl`: `SettingsScreen`, `ProviderManagerSheet`, `MemorySection`/`MemoryMap`/`MemoryOrganize`, `StatsScreen`, `CacheUsage`.
  - `:app`: `MainActivity` (`enableEdgeToEdge()`, `configureAppCheck(this, intent)`), Navigation Compose `@Serializable`, `AppContainer` DI thủ công.
- **Tài liệu dự án:** Tạo và đồng bộ `docs/CODEBASE_MAP.md` cùng `ghichuphathanh.md`.

---

## 5. Danh Mục File Tham Khảo (`/public/assets/aistudio/` — 205 file sạch, đã lọc trùng & bỏ file coding-only)

### Nhóm 1: Offline `llama.cpp` GGUF & C++/CMake
- `CMakeLists_f8308fb1.txt` *(chỉ giữ `harness_local` + `ggml-vulkan`, bỏ `device_info`/`pty`/`adb_pairing`; tự tạo `local_request.h`)*
- `local_chat_f7d346d1.cpp`
- `local_model_5336bc78.cpp`
- `safetensors_import_dfa0ddae.cpp`
- `local_unavailable_7b1dec20.cpp`
- `gpu_unavailable_cb882722.cpp`
- `local__LocalModelManager_68fa0d80.kt`

### Nhóm 2: LLM Core, Kilo Free & Retry/Cache
- `Llm_03865263.kt`
- `HarnessProvider_4a365acb.kt`, `HarnessFreeLimit_98d5ba2e.kt`, `README_Kilo_Free_Integration_f794b1aa.txt`, `27-harness-keyless-provider_84a18fb1.md`
- `llm__GeminiProvider_db70c6a3.kt` *(dùng cho Gemini BYOK; kết hợp Firebase AI Logic `Firebase.ai` cho chế độ No-key)*
- `OpenAiCompatProvider_f91eba46.kt`, `llm__OpenAiResponsesProvider_1ef97d27.kt`, `llm__AnthropicProvider_d31595cb.kt`
- `ModelCatalog_bd3f4ac8.kt`, `ModelsDev_792df22c.kt`, `app__src__main__java__com__androidharness__app__llm__ModelCapabilities_8af8b9e5.kt`
- `ProviderRepository_4402652c.kt`
- `RetryPolicy_5b05788c.kt`, `app__src__main__java__com__androidharness__app__agent__StreamRetrier_320ec906.kt`, `repowiki__18-streaming-retries-and-fallback_65f5cfde.md`
- `llm__PromptCachePolicy_fd14fae6.kt`, `llm__ModelPrices_e84a4279.kt`, `17-reasoning-and-thinking-levels_c642b8a4.md`, `25-openai-compatible-and-responses-providers_d4790b8e.md`, `repowiki__28-model-catalog-and-capabilities_7448cda9.md`

### Nhóm 3: Agent Engine, Context, Memory, History & Task/Todo
- `Core_Context__app__src__main__java__com__androidharness__app__agent__AgentEngine_332afdc9.kt`
- `Core_Context__app__src__main__java__com__androidharness__app__agent__RunManager_b7c8e2a6.kt`
- `Core_Context__app__src__main__java__com__androidharness__app__tools__Tool_3dfb98ab.kt`
- `agent__AutoCompaction_59826d2e.kt`, `agent__ChatContextPolicy_1664ee00.kt`, `agent__ChatImageContext_edb8fc61.kt`, `agent__ContextBreakdown_ce04b72e.kt`, `agent__ContextHygiene_acd7de33.kt`, `agent__ContextOverflow_5ce55622.kt`, `agent__DeferredTools_f79264ca.kt`, `agent__HarnessEnvironmentPrompt_5ca6d7d8.kt`
- `app__src__main__java__com__androidharness__app__agent__PromptImprover_13b2fa8d.kt`, `agent__SideQuestions_682187f1.kt`, `app__src__main__java__com__androidharness__app__agent__Steering_a18e8302.kt`, `tools__ToolSearchTool_8f7a328b.kt`
- `ChatExperience_7df5ad3d.kt` *(đổi danh xưng sang `ViviGpt`, bỏ `offer_code_handoff`)*, `RichResponse_665dc782.kt` *(parser + `INSTRUCTIONS` cho thẻ UI/chart/calculator/HTML/SVG)*
- `History__app__src__main__java__com__androidharness__app__agent__HistoryCompactor_4c0b5adc.kt`, `History__app__src__main__java__com__androidharness__app__core__ChatHistoryReceipt_ac3ed4a1.kt`, `History__app__src__main__java__com__androidharness__app__data__ChatHistoryPolicy_76cabb05.kt`, `History__app__src__main__java__com__androidharness__app__llm__CompatHistory_58a7f7ef.kt`, `History__app__src__main__java__com__androidharness__app__tools__ChatRecallTools_4c636a02.kt`, `History__app__src__main__java__com__androidharness__app__tools__ChatTools_5583aac8.kt`
- `Memory__app__src__main__java__com__androidharness__app__agent__MemoryNotes_86e11c0c.kt`, `Memory__app__src__main__java__com__androidharness__app__agent__MemoryTopics_072a131c.kt`, `Memory__app__src__main__java__com__androidharness__app__data__MemoryBackup_bb771c85.kt`, `Memory__app__src__main__java__com__androidharness__app__data__MemoryGraph_2a84af1b.kt`, `Memory__app__src__main__java__com__androidharness__app__data__MemoryOrganization_a5f59c39.kt`, `Memory__app__src__main__java__com__androidharness__app__data__MemoryPolicy_6d9eaa8d.kt`, `Memory__app__src__main__java__com__androidharness__app__data__MemoryRepository_07f16641.kt`, `Memory__app__src__main__java__com__androidharness__app__tools__MemoryTools_cd963bfb.kt`, `Memory__app__src__main__java__com__androidharness__app__tools__UniversalMemoryTools_16ba68cc.kt`
- `Task_Todo__app__src__main__java__com__androidharness__app__agent__TaskControl_61156279.kt`, `Task_Todo__app__src__main__java__com__androidharness__app__agent__TodoPrompt_96f68e2e.kt`, `Task_Todo__app__src__main__java__com__androidharness__app__agent__TodoStore_1f64568e.kt`, `Task_Todo__app__src__main__java__com__androidharness__app__tools__AutomationTools_529ff2d9.kt`, `Task_Todo__app__src__main__java__com__androidharness__app__tools__ReminderTools_721a4ffb.kt` *(cùng `TodoWriteTool.kt.txt` gửi inline)*
- `data__db__Database_43a5f59c.kt` *(giữ phần Chat/FTS4/Memory/Usage/AnswerVersions/SavedAnswers; bỏ bảng Coding/RepoMap)*
- `data__SessionRepository_82a66e7d.kt`, `data__storage__StorageManager_ed808b7a.kt`, `data__storage__StorageScanner_4b91af55.kt`

### Nhóm 4: Tích Hợp Web Đầy Đủ (`Web_Browser`)
- `Web_Browser__app__src__main__java__com__androidharness__app__browser__BrowserController_e61b4558.kt`, `BrowserToolActivity_ea384f40.kt`, `HistoryStep_389184e8.kt`, `OffscreenBrowserHost_cd93c3dd.kt`, `PageLoadTracker_62c4c136.kt`, `PreviewSelection_4c9088ef.kt`, `WebResourceExtractor_a1b375c9.kt`
- `Web_Browser__app__src__main__java__com__androidharness__app__tools__BrowserOpenExternalTool_6f30a2fb.kt`, `BrowserTools_64698fdf.kt`, `NetTls_a8000689.kt`, `NetTools_d5d31d80.kt`, `PublicHttpAddresses_58d1bcc8.kt`, `ResearchHttp_a496a0a4.kt`
- `Web_Browser__app__src__main__java__com__androidharness__app__tools__SearchApiBackends_511454ad.kt`, `SearchBackends_0302feee.kt`, `SearchBudget_e87b29a3.kt`, `SearchKeyCheck_d4c0d2ef.kt`, `SearchPassages_68f6c83d.kt`, `SearchProviders_3fa62d99.kt`, `StructuredPageText_e2a7eb83.kt`, `TavilyPageReader_d01a774b.kt`, `WebSearchText_d4e3a255.kt`
- `Web_Browser__app__src__main__java__com__androidharness__app__ui__chat__WebPreviewAvailability_354647d2.kt`, `BrowserToolCard_747020de.kt`, `WebPreviewSheet_8b0b8892.kt`, `WebSearchSettings_77216c71.kt`

### Nhóm 5: Giao Diện (UI), ViewModel, Expressive Controls, Strings & Docs
- **Activity, Màn hình Chat, ViewModel & Điều hướng chính:**
  - `MainActivity_76df1ecd.kt` *(thêm `configureAppCheck` cho Firebase AI Logic, bỏ phần Shizuku/MCP/Update nếu không dùng)*
  - `ChatViewModel_95b4320f.kt` *(refactor sang MVI `UiState`/`UiEvent`/`Effect`, bỏ phần workspace/coding/Linux/Shizuku)*
  - `ChatScreen_9ae4b55c.kt`, `ChatAppearance_3135492a.kt`, `ChatListState_70bd5c66.kt`, `ChatDetailScroll_bafc8070.kt`, `UserScrollObserver_1786ad10.kt`, `ChatEmptyState_f29542d5.kt`, `EmptyState_2447bda1.kt` *(lọc link donate ngoài)*, `ChatSelectionUi_cde0884a.kt`, `FindInChatBar_75a6520c.kt`
  - `MainHeader_cd76aaea.kt`, `AppHeader_05159c74.kt`, `AppNav_4a8bf6d4.kt`, `NavigationGestures_09848572.kt`, `SidebarBrand_5b47d917.kt` *(chuyển sang monogram/tên `ViviGpt`)*, `SidebarExpressive_23915e03.kt`, `ShareToChatSheet_cc5d5035.kt` *(Drawer, tìm kiếm FTS4, pin/archive/batch, SavedAnswerSheet, ShareToChatSheet — lược bỏ route Coding/Terminal/Files/SSH)*
  - `DesktopUi_502062ba.kt`, `DesktopPointer_a27d8264.kt` *(hỗ trợ adaptive tablet/ChromeOS; lược bỏ `LocalWorkspaceHeaderTools` & `EditorNavigationGuard`)*
- **Expressive UI Components, Loaders & Glass Controls:**
  - `ExpressiveButtons_66c38171.kt`, `ExpressiveControls_b89b6943.kt`, `ExpressiveList_66616734.kt` *(bỏ `workspaceKindIcon`)*, `ExpressiveMenu_c84ad78f.kt`, `Loaders_85fca67d.kt`, `LeftToRightContent_b3f535c8.kt`, `ModelReasoningIcon_92fa5d6f.kt`, `ShimmerOutline_ad949cea.kt`, `SwipeDismissibleSnackbarHost_c2b70717.kt`, `UiFormat_500b88c8.kt`
- **Thành phần Tin nhắn, Markdown, Rich Response, Timeline & Phụ trợ:**
  - `ChatTurnIntro_f226a6ee.kt` *(chuyển wordmark sang `ViviGpt`)*, `ChatActivity_6d5e2566.kt`, `InlineActivity_a912529d.kt`, `ThinkingBlock_ef261cf2.kt`, `ChatThinkingMetrics_2821f69f.kt`, `ActivityReader_93a7d78d.kt`, `ClaimCheckMarker_5148db15.kt`, `PausedReason_7d351695.kt`, `PreviewReveal_d36051cf.kt`, `Shared_5b3c32dc.kt` *(giữ map icon chat/web/todo/memory, `MonoBlock`, `prettyArgs`)*, `ToolActivityState_19f47a2e.kt`, `ToolCallCard_792e63c4.kt` *(giữ web/browser/todo/memory; bỏ `pkg_install`/`github_create_pull_request`/`LiveCodeCard`)*, `TurnActivity_1295e90e.kt`, `StatusBars_937bfb02.kt` *(giữ `AgentStatusBar`, `QueuedMessageChip`, `Compaction*`; bỏ `@path` coding)*
  - `Bubbles_28d2a635.kt`, `MarkdownText_ef36e265.kt`, `MarkdownStreaming_d6fbea49.kt`, `StreamFade_8d22f9fb.kt`, `MarkdownTableLayout_d85e7285.kt`, `AnswerOutline_481ae595.kt`, `AnswerTableChrome_49b8b69f.kt`, `FollowUpChips_ab5c11dc.kt`, `SaveAnswerButton_f48f21f6.kt`, `QuoteReplySelection_02cb8832.kt`
  - `RichResponseContent_447aedc9.kt`, `ResponseChart_e966410d.kt`, `ResponseDataComponents_3916d952.kt`, `ResponseMediaComponents_6f353446.kt`, `RichRenderView_7f992deb.kt` *(KaTeX/Mermaid WebView sandboxed; fallback text sạch nếu chưa bundle `/assets/richtext/`)*
  - `ArtifactCard_ffe20db9.kt`, `ArtifactThemeState_523a68bd.kt`, `InlineResponsePreview_a387489c.kt`
  - `ChatAnswerVersions_938030ce.kt`, `ChatRetryDialog_d652ee0d.kt`, `EditMessageSheet_d7a30a5d.kt`, `MessageActionsSheet_3cc97cba.kt`, `ChatResponseImage_126e0266.kt`, `ChatImageActions_f8d6810c.kt`
  - `MessageComposer_d0fe6754.kt`, `ComposerAttachmentTray_14b74b05.kt`, `SlashCommands_01b66c24.kt`, `SlashMenu_d6885eb1.kt` *(giữ `/btw`, `/plan`, `/goal`, `/clear`, `/compact`, `/cost`, `/context`; bỏ `/doctor`, `/init`, `/env`, `/review`)*, `PromptImprovement_6debf469.kt`, `PromptImprovementSheet_624bc456.kt`, `app__src__main__java__com__androidharness__app__ui__chat__components__ChatPersonalizationDropdown_eaf2f1e4.kt`, `AnimatedAgentIcon_f6eb57b6.kt`
  - `SideQuestionSheet_34a6da16.kt`, `SideQuestionState_781bcd87.kt`
  - `ActionCards_f91d0f6c.kt` *(giữ `PlanApprovalCard` & `ApprovalCard` cho reminder/automation; bỏ thẻ Linux/SDK/PR/PhoneControl)*, `QuestionCard_7b134813.kt`
  - `RunTipCard_2b3214ed.kt`, `RunTips_5f781116.kt` *(chỉ giữ mẹo thuộc Chatbot/Voice/Web/LocalModel/Memory/Appearance)*
  - `ContextPanel_5cf6e768.kt`, `ContextWindowButton_05e508f4.kt`, `main__java__com__androidharness__app__ui__chat__CacheUsage_74e78c4e.kt`, `ui__chat__RemoteContentLoader_e901953c.kt`
  - `CardHistory_30cdd8ed.kt`, `ChatHistoryCards_f4f07517.kt`, `History__app__src__main__java__com__androidharness__app__ui__chat__components__ChatMemoryReceipt_fa38a346.kt`
  - `FloatingTaskPill_e5f2737c.kt`, `FloatingPanelPopup_6bd81c03.kt`, `Task_Todo__app__src__main__java__com__androidharness__app__ui__chat__TaskControls_aeed47fd.kt`
- **Memory, Settings, Stats, Strings & Docs:**
  - `Memory__app__src__main__java__com__androidharness__app__ui__settings__MemoryMap_b958c8d5.kt`, `MemoryOrganize_aa5133c9.kt`, `MemorySection_01ed7efd.kt`
  - `ui__settings__AgentBehaviorSection_2ded1482.kt`, `ui__settings__AgentSettingsCatalog_e8f45e9a.kt`
  - `main__java__com__androidharness__app__ui__stats__StatsData_205ad87d.kt`, `main__java__com__androidharness__app__ui__stats__StatsScreen_c253a0a3.kt`
  - `main__res__values__ui_strings_6f32cf8d.xml`, `main__res__values-vi__ui_strings_2dc8e270.xml`, `main__res__values__code_activity_strings_9693b0eb.xml`, `main__res__values-vi__code_activity_strings_f011e49e.xml` *(chỉ trích phần `browser_steps_*` & `context_*`)*
  - Tài liệu RepoWiki: `repowiki__05`, `11`, `14`, `16`, `18`, `20`, `21`, `23`, `28`

### Nhóm 6: Các Phần Cần Viết Mới / Bổ Sung Khi Triển Khai
- **Native / Local bridge:** `local_request.h`, `LocalNative.kt`, `LocalModelStore.kt`, `LocalModelCatalog.kt`, `LocalChatCodec.kt`, `GgufMetadata.kt`, `HuggingFaceSearch.kt`, `LocalModelsScreen.kt`.
- **Web:** `WebFetchTool.kt`.
- **Voice & TTS:** `VoiceInputController.kt` (`SpeechRecognizer` + tùy chọn Groq Whisper) & `TtsController.kt` (`TextToSpeech`).
- **Core / Helpers nhỏ bổ sung:** `CalculatorMath`, `ResponseDiff`, `UserMessageContent` *(các helper cho `RichResponse` & `ChatExperience`)*.
- **UI & Theme còn thiếu (hoặc chờ bác gửi thêm nếu có):** `ui/theme/` (`Theme.kt`, `HarnessGlass`, `Motion`), `LiveSourceChips`, `ModelPickerSheet`, `ProviderManagerSheet`, `SettingsScreen`, `RemoteLinkCard`, `AppContainer` *(và asset `/assets/richtext/` KaTeX/Mermaid nếu muốn render biểu thức toán/sơ đồ WebView)*.
- *(Đã cập nhật thêm ở lượt này: `ChatExperience_7df5ad3d.kt` & `RichResponse_665dc782.kt` — đủ bộ System Prompt gốc cho Chat).*

---

## 6. Kiểm Tra Kỹ Thuật & Lưu Ý Build
1. **NDK / CMake / `glslc`:** Container build hiện chưa cài sẵn `ndk`, `cmake`, `glslc` ở `/opt/android/sdk` (có `sdkmanager` để tải NDK/CMake). `CMakeLists.txt` sẽ tìm `glslc` trong NDK nếu có và fallback CPU/KleidiAI sạch nếu thiếu thành phần Vulkan.
2. **Dependencies dự kiến thêm/bật** *(kiểm tra `restricted_check` trước khi sửa `libs.versions.toml`)*: `kotlinx-serialization-json`, `androidx-work-runtime-ktx`, `androidx-navigation-compose`, `androidx-datastore-preferences`, `coil-compose`, `firebase-ai` + App Check.
- **Mockup UI đã duyệt (6 ảnh PNG trong `/public/assets/aistudio/`):**
  - `file_00000000aedc920698e04250b1b8179e_611c3704.png` (Empty State), `file_00000000fc6c920694028acdd8c1e4a6_4484e14f.png` (Active Chat + Rich Table + Citations + Offline Toggle), `file_00000000bc189206807048dfa1520f49_0a9b70d8.png` (Model Picker + Local GGUF), `file_000000002ac892a79ff95de1f699a271_563286eb.png` (Navigation Drawer Neo-Glass), `file_0000000087a892a7972e972c92a0b94b_77dddc27.png` (Settings Home), `file_000000000d0492068f9304f3b4b4d55f_c0611897.png` (Providers BYOK & Web/Voice Subpages).
  - *Ghi chú tinh chỉnh khi code:* Dùng cùng bảng màu Indigo–Cyan + Neo-Glass cho cả Dark Mode và Light Mode; đảm bảo độ tương phản cao cho thẻ Rich Response ở cả 2 theme.
- **Bước kế tiếp:**
  - Hoàn thiện nốt UI Phase 1 theo từng nhóm file nhỏ (`ChatScreen.kt` + `SavedAnswersScreen.kt` -> `localmodel:impl` -> `web:impl` -> `settings:impl` -> `:app` shell), sau đó tạo `docs/CODEBASE_MAP.md` và `ghichuphathanh.md`, rồi chạy `compile_applet` xác nhận toàn bộ app chạy trên emulator.
