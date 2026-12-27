# Building Native `libvivi_local.so` (Optional Android NDK)

This cloud build environment does not bundle Android NDK, CMake, or `glslc`, so `externalNativeBuild` is intentionally left disabled in `feature/localmodel/impl/build.gradle.kts` to keep standard APK builds green.

To enable on-device llama.cpp inference locally:

1. Install **Android NDK r26+**, **CMake 3.22.1+**, and **Vulkan shader compiler (`glslc`)** (optional for GPU acceleration).
2. Wire `externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }` inside `feature/localmodel/impl/build.gradle.kts`, guarded behind a Gradle property (e.g. `-Pvivi.enableNativeLlama=true`).
3. Implement the JNI model load and token streaming entrypoints in `src/main/cpp/` and bind them from `LocalInferenceBridgeImpl`.
4. Build with:
   ```bash
   ./gradlew :app:assembleDebug -Pvivi.enableNativeLlama=true
   ```

The `CMakeLists.txt` already includes Android 15/16 **16 KB page-size alignment** (`-Wl,-z,max-page-size=16384`), pinned `llama.cpp` revision, KleidiAI on `arm64-v8a`, and optional Vulkan header/SPIR-V setup.
