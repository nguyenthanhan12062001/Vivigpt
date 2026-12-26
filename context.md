# ViviGpt Project Context & Working Rules

- **App Name / ID:** ViviGpt (`com.nexo.vivi.gpt`, namespace `com.example`)
- **Current Milestone:** Phase 2 Implementation & Integration
- **Timestamp:** 2026-12-26T09:14:00-08:00

---

## Project Working Rules & Operating Procedures (Non-Negotiable)

1. **Codebase Map Prioritization:**
   - Always prioritize reading `docs/CODEBASE_MAP.md` (and related `docs/` files) to understand module structure, entry points, and interfaces instead of scanning or guessing across the entire project.

2. **Autonomous Roadmap Execution:**
   - Execute the development tasks automatically and continuously following the steps in `lotrinh.md` without unnecessary conversational pauses or intermediate report stops.

3. **Reference Files & Mockup Cross-Checking:**
   - Meticulously cross-check and inspect all selected reference files and the 6 mockup images located in `/public/assets/aistudio/` (and related folders) while building features to ensure zero missing UI pieces, navigation flows, or capabilities.

4. **Architecture & Compliance:**
   - Strictly adhere to `:feature:<name>:api` vs `:impl` isolation.
   - `:core:model` and `:core:common` must remain 100% pure Kotlin JVM modules (zero `android.*` imports).
   - Use MVI / Unidirectional Data Flow (`StateFlow<UiState>`, sealed `UiEvent`, `Channel<Effect>`).
   - Enforce `>= 48.dp` touch targets and `Modifier.testTag("snake_case")` on all primary interactive elements.
