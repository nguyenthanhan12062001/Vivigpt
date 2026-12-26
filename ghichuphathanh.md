# Ghi Chú Phát Hành & Phân Phối APK — ViviGpt (Phase 1)

Tài liệu ngắn gọn phục vụ tự dùng và chia sẻ APK trực tiếp (sideload) cho bạn bè.

## 1. Cấu Hình Firebase AI Logic & Kiểm Soát Quota
- Dự án Firebase đã được cấu hình tại `app/google-services.json` (`gen-lang-client-0545646447`).
- Cờ bật/tắt nằm trong `app/build.gradle.kts`:
  ```kotlin
  buildConfigField("boolean", "ENABLE_FIREBASE_AI_LOGIC", "true")
  ```
- Khi chia sẻ APK cho bạn bè mà **không muốn dùng quota Firebase của bạn**: đổi giá trị thành `"false"` rồi build lại. Người dùng vẫn chat miễn phí qua:
  1. **Gemini BYOK** (tự dán API key miễn phí từ `aistudio.google.com` trong *Cài đặt → Nhà cung cấp AI*).
  2. **Kilo AI Gateway** (`kilo-auto/free`, không cần API key).

## 2. App Check (Debug vs Release)
- **Debug (`compile_applet` / emulator):** `configureAppCheck(this, intent, BuildConfig.DEBUG)` dùng `DebugAppCheckProviderFactory`.
- **Release (sideload / phân phối thật):** dùng `RecaptchaEnterpriseAppCheckProviderFactory` với `recaptcha_site_key` trong `app/src/main/res/values/firebase_applet_config.xml`.
  - Lưu ý: nếu build release ký bằng keystore khác debug, cần đăng ký SHA-1/SHA-256 mới trong Firebase Console và kiểm tra cấu hình reCAPTCHA Enterprise để tránh lỗi `403` từ App Check.

## 3. Quyền Android (Permissions)
App chỉ khai báo các quyền tối thiểu cần thiết (tuân thủ chính sách quyền tối thiểu):
- `INTERNET`, `ACCESS_NETWORK_STATE`: gọi API AI & tải dữ liệu web khi được yêu cầu.
- `RECORD_AUDIO`: chỉ xin quyền lúc người dùng bấm nút micro để nhập giọng nói (`SpeechRecognizer`).
- Chọn ảnh / tài liệu: dùng Android Photo Picker (`PickVisualMedia`) và SAF (`OpenDocument`) — **không** xin quyền đọc toàn bộ bộ nhớ (`READ_MEDIA_*` / `READ_EXTERNAL_STORAGE`).

## 4. Đa Ngôn Ngữ & Giao Diện
- Mặc định theo ngôn ngữ hệ thống (`SYSTEM`), hỗ trợ **Tiếng Việt (`vi`)** và **English (`en`)** qua `AppCompatDelegate.setApplicationLocales`.
- Hỗ trợ 3 chế độ giao diện (**System / Light / Dark**) cùng tùy chọn **Dynamic Color** và **Neo-Glass**.

## 5. Giới Hạn Hiện Tại (Phase 1) & Lộ Trình Phase 2
- Lưu trữ hội thoại, bộ nhớ và thống kê hiện dùng **JSON cục bộ** (`filesDir`) + **DataStore Preferences** (sẽ nâng cấp lên **Room DB + FTS4** ở Phase 2).
- `LocalInferenceBridgeImpl` (GGUF `llama.cpp` C++/JNI + tải HuggingFace nền bằng WorkManager) và `WebGroundingBridgeImpl` (trình duyệt ẩn WebView, KaTeX/Mermaid RichRenderView) đang ở hợp đồng `Result<T>` an toàn, chưa gắn native binary.
- **Lưu ý nếu sau này đưa lên CH Play:**
  - Ký bằng upload key riêng (không sửa `signingConfigs` debug của môi trường build).
  - Kiểm tra chính sách nội dung AI, công bố Data Safety (quyền micro & dữ liệu gửi tới nhà cung cấp AI người dùng chọn), và hoàn thiện xác thực App Check Release.
