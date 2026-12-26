# ViviGpt — Codebase Map

> Verified from workspace files and Gradle build output (`compile_applet` succeeded on current modules). Update only affected sections when modules, entry points, contracts, or flows change.

## Tech Stack & Build
- **Language / UI:** Kotlin `2.4.21`, Jetpack Compose (BOM `2026.06.01`), Material 3 (custom `ViviScallopShape` replaces internal `MaterialShapes`).
- **Build System:** AGP `9.1.1`, Gradle Kotlin DSL, Version Catalog `gradle/libs.versions.toml`, `compileSdk = 37`, `minSdk = 24`, `targetSdk = 37`, `android.nonTransitiveRClass=true`.
- **App Identity:** `applicationId = "com.nexo.vivi.gpt"`, `:app` `namespace = "com.example"`.
- **Backend / AI:** Firebase BoM `35.1.0` (`firebase-ai`, `firebase-appcheck-debug`, `firebase-appcheck-recaptcha`), provisioned in `app/google-services.json` (`gen-lang-client-0545646447`). Feature flag: `BuildConfig.ENABLE_FIREBASE_AI_LOGIC = true`.
- **Other Libraries:** Navigation Compose `2.8.9`, DataStore Preferences `1.1.7`, Coil Compose `2.7.0`, AppCompat `1.7.0`, OkHttp `4.10.0`, `kotlinx-serialization-json` `1.8.0`.
- **Fonts & Locales:** Local `.ttf` (`plus_jakarta_sans`, `space_grotesk`, `jetbrains_mono`) in `:core:designsystem` and `:app`. Per-App Language `en` (`values/`) + `vi` (`values-vi/`), default `SYSTEM`, declared in `app/src/main/res/xml/locales_config.xml`.

## Module & Folder Map (13 Modules)
- **`:core:common`** (pure Kotlin JVM): `CommonUtils.kt`, `PublicHttpAddresses.kt`, `SearchPassages.kt`.
- **`:core:model`** (pure Kotlin JVM): `AiModels.kt`, `ChatModels.kt`, `SettingsModels.kt`.
- **`:core:designsystem`** (Android lib): `theme/{ViviColors, ViviType, ViviTheme}.kt`, `components/{ViviBrandLogo, ViviComponents}.kt`, bilingual `res/values{,-vi}/strings.xml`.
- **`:core:data`** (Android lib): `Repositories.kt` interfaces, `DataStoreSettingsRepository.kt`, `LocalRepositories.kt` (JSON-backed Phase 1 storage in `context.filesDir`).
- **`:core:llm`** (Android lib): `AppCheckInitializer.kt` (`configureAppCheck`), `ViviAiGateway.kt` (`AiGateway`, Firebase AI Logic primary/fallback, Gemini BYOK, Kilo AI Gateway).
- **`:feature:chat:api`**: `ChatRoutes.kt` (`ChatRoute`, `SavedAnswersRoute`).
- **`:feature:chat:impl`**: Done: `ChatContract.kt`, `ChatViewModel.kt`, `ChatHeaderAndEmptyState.kt`, `ChatMessagesAndRichCard.kt`, `ChatComposerAndSheets.kt`. Pending: `ChatScreen.kt`, `SavedAnswersScreen.kt`.
- **`:feature:localmodel:api`**: `LocalModelContract.kt` (`LocalModelsRoute`, `LocalInferenceBridge`).
- **`:feature:localmodel:impl`**: Gradle configured; Kotlin screens/bridge pending.
- **`:feature:web:api`**: `WebContract.kt` (`WebVoiceSettingsRoute`, `WebGroundingBridge`).
- **`:feature:web:impl`**: Gradle configured; Kotlin screens/bridge pending.
- **`:feature:settings:api`**: `SettingsRoutes.kt` (`SettingsHomeRoute`, `ProvidersRoute`, `AppearanceRoute`, `MemoryRoute`, `StatsRoute`).
- **`:feature:settings:impl`**: Gradle configured; Kotlin screens/ViewModel pending.
- **`:app`**: Configured `build.gradle.kts`, `AndroidManifest.xml`, adaptive icons, `locales_config.xml`, `themes.xml` (`Theme.AppCompat.DayNight.NoActionBar`). Still using template `MainActivity.kt` (needs `ViviApplication`, `AppContainer`, `AppDrawer`, `AppNavHost`, `configureAppCheck` + `enableEdgeToEdge`).

## Entry Points & Core Flows
- **App Entry (planned wiring):** `MainActivity` (`AppCompatActivity`) must call `configureAppCheck(this, intent, BuildConfig.DEBUG)` right after `super.onCreate()` before `enableEdgeToEdge()` / `setContent`.
- **AI Gateway (`ViviAiGateway.kt`):**
  1. `GEMINI_FREE_FIREBASE`: `gemini-4-hydrogen` (`ThinkingLevel.LOW`..`HIGH`, 25s timeout) -> transient failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`, 35s timeout).
  2. `GEMINI_BYOK`: REST `generativelanguage.googleapis.com/v1beta` + `verifyGeminiByokKey(apiKey)`.
  3. `KILO_GATEWAY` / `OPENAI_COMPAT`: `https://api.kilo.ai/api/gateway/chat/completions` (`kilo-auto/free`) or custom OpenAI endpoint.
  4. `LOCAL_GGUF` / `ANTHROPIC_COMPAT`: returns typed `AiGatewayException` pending Phase 2 runtime.
- **Chat MVI (`ChatViewModel.kt`):** Single `StateFlow<ChatUiState>`, `onEvent(ChatUiEvent)`, `Channel<ChatEffect>`.

## Key Contracts & Interfaces
- `SettingsRepository`, `ChatRepository`, `MemoryRepository`, `UsageRepository`, `LocalModelRepository` (`:core:data`)
- `AiGateway`, `LlmStreamEvent`, `AiGatewayException` (`:core:llm`)
- `LocalInferenceBridge` (`:feature:localmodel:api`) — returns `Result<String>`
- `WebGroundingBridge` (`:feature:web:api`) — returns `Result<List<WebCitation>>`
- Navigation routes (`@Serializable`) live strictly in `:feature:*:api`.

## Current State & Gaps
- **Verified compiling:** `:core:*`, all 4 `:feature:*:api`, and the 5 written files in `:feature:chat:impl`.
- **Pending Phase 1:** `ChatScreen.kt`, `SavedAnswersScreen.kt`, `:feature:localmodel:impl`, `:feature:web:impl`, `:feature:settings:impl`, `:app` shell/drawer/nav, `ghichuphathanh.md`.
- **Deferred Phase 2:** Room DB + FTS4, native C++/JNI `llama.cpp`, WorkManager HuggingFace downloads, full WebView/Browser grounding & RichRenderView (KaTeX/Mermaid).
- **Release config note:** `signingConfigs` in `app/build.gradle.kts` and `debug.keystore*` must not be modified.

## Conventions & Gotchas
- `android.nonTransitiveRClass=true`: shared strings/fonts use `com.nexo.vivigpt.core.designsystem.R`.
- Do NOT use `ExperimentalMaterial3ExpressiveApi`, `MaterialShapes`, or `.toShape()` in Compose BOM `2026.06.01` (`internal` visibility) — use `ViviScallopShape` from `:core:designsystem`.
- Font family identifier in `ViviType.kt` is `JetBrainsMonoFontFamily` (also `SpaceGroteskFontFamily`, `PlusJakartaFontFamily`).
- `LocalRepositories.kt` suspend methods must return `Unit` (use block bodies or explicit `Unit` instead of returning `withContext { runCatching { ... } }`).
- Zero `android.*` imports in `:core:common` and `:core:model`; zero `:impl -> :impl` imports.
- All clickable controls keep >= `48.dp` touch target, `Modifier.testTag("snake_case")`, and bilingual strings in `:core:designsystem`.
