# ViviGpt — Codebase Map

> Verified from workspace files and Gradle build output (`compile_applet` succeeded across all 13 modules). Update only affected sections when modules, entry points, contracts, or flows change.

## Tech Stack & Build
- **Language / UI:** Kotlin `2.4.21`, Jetpack Compose (BOM `2026.06.01`), Material 3 (custom `ViviScallopShape` replaces internal `MaterialShapes`).
- **Build System:** AGP `9.1.1`, Gradle Kotlin DSL, Version Catalog `gradle/libs.versions.toml`, `compileSdk = 37`, `minSdk = 24`, `targetSdk = 37`, `android.nonTransitiveRClass=true`.
- **App Identity:** `applicationId = "com.nexo.vivi.gpt"`, `:app` `namespace = "com.example"`.
- **Backend / AI:** Firebase BoM `35.1.0` (`firebase-ai`, `firebase-appcheck-debug`, `firebase-appcheck-recaptcha`), provisioned in `app/google-services.json` (`gen-lang-client-0545646447`). Feature flag: `BuildConfig.ENABLE_FIREBASE_AI_LOGIC = true`.
- **Other Libraries:** Navigation Compose `2.8.9`, DataStore Preferences `1.1.7`, Coil Compose `2.7.0`, AppCompat `1.7.0`, OkHttp `4.10.0`, `kotlinx-serialization-json` `1.8.0`.
- **Fonts & Locales:** Local `.ttf` (`plus_jakarta_sans`, `space_grotesk`, `jetbrains_mono`) in `:core:designsystem` and `:app`. Per-App Language `en` (`values/`) + `vi` (`values-vi/`), default `SYSTEM`, declared in `app/src/main/res/xml/locales_config.xml`.

## Module & Folder Map (13 Modules)
- **`:core:common`** (pure Kotlin JVM): `CommonUtils.kt`, `PublicHttpAddresses.kt`, `SearchPassages.kt`, `RichContentParser.kt` (zero-dep JSON parser for `vivigpt-ui` blocks, `::followups`, `stabilizeLiveTail`, `nextRevealBoundary`).
- **`:core:model`** (pure Kotlin JVM): `AiModels.kt`, `ChatModels.kt`, `SettingsModels.kt`.
- **`:core:designsystem`** (Android lib): `theme/{ViviColors, ViviType, ViviTheme}.kt`, `components/{ViviBrandLogo, ViviComponents}.kt`, bilingual `res/values{,-vi}/strings.xml`.
- **`:core:data`** (Android lib): `Repositories.kt` interfaces, `DataStoreSettingsRepository.kt`, `LocalRepositories.kt` (JSON-backed Phase 1 storage in `context.filesDir`).
- **`:core:llm`** (Android lib): `AppCheckInitializer.kt` (`configureAppCheck`), `RetryPolicy.kt` (`LlmRetryPolicy` transient classification + jittered backoff), `ViviAiGateway.kt` (`AiGateway`, Firebase AI Logic primary/fallback, Gemini BYOK with retry, Kilo AI Gateway / OpenAI SSE streaming).
- **`:feature:chat:api`**: `ChatRoutes.kt` (`ChatRoute`, `SavedAnswersRoute`).
- **`:feature:chat:impl`**: Done: `ChatContract.kt`, `ChatViewModel.kt`, `ChatHeaderAndEmptyState.kt`, `ChatMessagesAndRichCard.kt`, `ChatComposerAndSheets.kt`, `ChatOverlaySheets.kt`, `ChatRunTipBanner.kt`, `ChatEnhancements.kt`, `ChatStreamPacer.kt`, `ChatRichBlocks.kt`, `ChatAudioHelpers.kt`, `ChatScreen.kt`, `SavedAnswersScreen.kt`.
- **`:feature:localmodel:api`**: `LocalModelContract.kt` (`LocalModelsRoute`, `LocalInferenceBridge`).
- **`:feature:localmodel:impl`**: Done (Phase 1): `LocalInferenceBridgeImpl.kt`, `LocalModelsViewModel.kt`, `LocalModelsScreen.kt`.
- **`:feature:web:api`**: `WebContract.kt` (`WebVoiceSettingsRoute`, `WebGroundingBridge`).
- **`:feature:web:impl`**: Done (Phase 1): `WebGroundingBridgeImpl.kt`, `WebAndVoiceViewModel.kt`, `WebAndVoiceSettingsScreen.kt` (added `androidx.activity.compose` for `BackHandler`).
- **`:feature:settings:api`**: `SettingsRoutes.kt` (`SettingsHomeRoute`, `ProvidersRoute`, `AppearanceRoute`, `MemoryRoute`, `StatsRoute`).
- **`:feature:settings:impl`**: Done (Phase 1): `SettingsViewModel.kt`, `SettingsScreen.kt`, `ProvidersScreen.kt`, `AppearanceAndLanguageScreen.kt`, `MemoryScreen.kt`, `MemoryMapDialog.kt`, `StatsScreen.kt` (added `androidx.activity.compose` for `BackHandler`).
- **`:app`**: Done: `ViviApplication.kt`, `AppContainer.kt`, `AppDrawer.kt`, `AppNavHost.kt` (`ViviNavHost`), `MainActivity.kt` (`AppCompatActivity` + `configureAppCheck` + `enableEdgeToEdge` + `ViviTheme` + `ModalNavigationDrawer`). Also `google-services.json`, `firebase_applet_config.xml`, adaptive icons, `locales_config.xml`, `themes.xml`.

## Entry Points & Core Flows
- **App Entry:** `MainActivity` (`AppCompatActivity`) calls `configureAppCheck(this, intent, BuildConfig.DEBUG)` right after `super.onCreate()` before `enableEdgeToEdge()` / `setContent`. Scoped `ChatViewModel` & `SettingsViewModel` synchronize drawer actions (`+ New Chat`, session switching, active highlight) and `SettingsEffect.ApplyLocale` (`AppCompatDelegate.setApplicationLocales`).
- **AI Gateway (`ViviAiGateway.kt`):**
  1. `GEMINI_FREE_FIREBASE`: `gemini-4-hydrogen` (`ThinkingLevel.LOW`..`HIGH`, 25s timeout) -> transient failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`, 35s timeout).
  2. `GEMINI_BYOK`: REST `generativelanguage.googleapis.com/v1beta` with `LlmRetryPolicy` retries + `verifyGeminiByokKey(apiKey)`.
  3. `KILO_GATEWAY` / `OPENAI_COMPAT`: `https://api.kilo.ai/api/gateway/chat/completions` (`kilo-auto/free`) or custom OpenAI endpoint with live SSE streaming (`stream = true`) + JSON fallback and `LlmRetryPolicy` retries.
  4. `LOCAL_GGUF` / `ANTHROPIC_COMPAT`: returns typed `AiGatewayException` pending Phase 2 runtime.
- **Chat MVI (`ChatViewModel.kt`):** Single `StateFlow<ChatUiState>`, `onEvent(ChatUiEvent)`, `Channel<ChatEffect>`.

## Key Contracts & Interfaces
- `SettingsRepository`, `ChatRepository`, `MemoryRepository`, `UsageRepository`, `LocalModelRepository` (`:core:data`)
- `AiGateway`, `LlmStreamEvent`, `AiGatewayException` (`:core:llm`)
- `LocalInferenceBridge` (`:feature:localmodel:api`) — returns `Result<String>`
- `WebGroundingBridge` (`:feature:web:api`) — returns `Result<List<WebCitation>>`
- Navigation routes (`@Serializable`) live strictly in `:feature:*:api`.

## Current State & Gaps
- **Verified compiling (Phase 1 complete):** All 13 modules (`:core:*`, all 4 `:feature:*:api`, all 4 `:feature:*:impl`, and `:app` shell/drawer/nav) plus `docs/CODEBASE_MAP.md` and `ghichuphathanh.md`.
- **Deferred Phase 2:** Room DB + FTS4, native C++/JNI `llama.cpp`, WorkManager HuggingFace downloads, full WebView/Browser grounding & RichRenderView (KaTeX/Mermaid).
- **Release config note:** `signingConfigs` in `app/build.gradle.kts` and `debug.keystore*` must not be modified.

## Conventions & Gotchas
- `android.nonTransitiveRClass=true`: shared strings/fonts use `com.nexo.vivigpt.core.designsystem.R`.
- Do NOT use `ExperimentalMaterial3ExpressiveApi`, `MaterialShapes`, or `.toShape()` in Compose BOM `2026.06.01` (`internal` visibility) — use `ViviScallopShape` from `:core:designsystem`.
- Font family identifier in `ViviType.kt` is `JetBrainsMonoFontFamily` (also `SpaceGroteskFontFamily`, `PlusJakartaFontFamily`).
- `LocalRepositories.kt` suspend methods must return `Unit` (use block bodies or explicit `Unit` instead of returning `withContext { runCatching { ... } }`).
- Zero `android.*` imports in `:core:common` and `:core:model`; zero `:impl -> :impl` imports.
- All clickable controls keep >= `48.dp` touch target, `Modifier.testTag("snake_case")`, and bilingual strings in `:core:designsystem`.
