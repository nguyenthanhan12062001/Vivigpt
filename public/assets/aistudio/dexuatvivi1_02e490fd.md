# Đề Xuất Tái Thiết Kế UI, Nâng Cấp Generative UI & Tính Năng Thông Minh Cho ViviGpt (`dexuatvivi1.md`)

> **Phạm vi tài liệu:** Chỉ phân tích mã nguồn hiện tại của ViviGpt (Kotlin / Jetpack Compose, đa module `app`, `core/*`, `feature/*`) và lập đề xuất chi tiết. Không chỉnh sửa bất kỳ dòng code nào.
>
> **Mục tiêu:** Đưa ViviGpt đạt trải nghiệm **thông minh, mạch lạc và đa dạng giao diện ngang tầm (hoặc vượt trội ở khả năng đa model) ChatGPT / Claude / Perplexity**, tối ưu tốt cho tiếng Việt trên thiết bị di động lẫn màn hình lớn (tablet/foldable).

---

## 0. Tóm tắt hiện trạng mã nguồn (đã khảo sát)

ViviGpt đang sở hữu nền tảng kỹ thuật khá mạnh:
- **Kiến trúc modular rõ ràng:** `core/model`, `core/common`, `core/data`, `core/llm`, `core/designsystem`, `feature/chat`, `feature/localmodel`, `feature/settings`, `feature/web`.
- **Đa nhà cung cấp LLM:** `ViviAiGateway`, `GeminiByokGateway`, `OpenAiResponsesGateway`, `AnthropicCompatGateway`, `KiloAndModelsDevCatalog`, hỗ trợ mô hình local GGUF (`feature/localmodel`).
- **Hệ thống Generative UI đã có sẵn khung nền rất tốt:**
  - Schema trong [`RichNodes.kt`](file:///home/antigravity/ViviGpt/core/common/src/main/kotlin/com/nexo/vivigpt/core/common/RichNodes.kt) (1.062 dòng) với hơn 30 loại node: Text, Layout (`box`, `row`, `column`, `grid`, `stack`, `card`, `carousel`, `popover`, `reveal`), Data (`metrics`, `table`, `chart`, `pie_chart`, `progress`), Media (`image`, `image_gallery`, `video`), Interactive (`button`, `text_input`, `textarea`, `checkbox`, `radio_group`, `select`, `slider`, `date_picker`, `form`), Specialized (`code_block`, `citation`, `entity_link`, `file_reference`).
  - Parser thuần Kotlin trong [`RichContentParser.kt`](file:///home/antigravity/ViviGpt/core/common/src/main/kotlin/com/nexo/vivigpt/core/common/RichContentParser.kt) hỗ trợ block `vivigpt-ui` / `harness-ui` / `genui`, `::followups`, `stabilizeLiveTail`.
  - Sandbox WebView offline cho `html`, `svg`, `mermaid`, `latex` trong [`RichArtifactPreview.kt`](file:///home/antigravity/ViviGpt/feature/chat/impl/src/main/kotlin/com/nexo/vivigpt/feature/chat/impl/RichArtifactPreview.kt).
  - Các tính năng phụ đã có: Side Question, Slash commands, Message Queue, Fork, Pin/Archive, Memory receipts, Answer versions, Find in chat, Context compaction, Saved answers, Custom Agents, Reminders (`ViviReminderScheduler`), Groq Whisper STT, TTS.

**Tuy nhiên**, về mặt **cảm nhận thị giác, bố cục màn hình chat và độ "thông minh" của Generative UI**, ứng dụng đang bị quá tải thông tin, thiếu phân cấp và chưa khai thác hết sức mạnh của kiến trúc sẵn có.

---

## 1. Chẩn đoán & Đề xuất tái thiết kế UI màn hình đoạn chat

### 1.1. Các vấn đề cốt lõi trong code hiện tại

| Khu vực | File / Vị trí | Vấn đề gây rối, mất cân đối |
| :--- | :--- | :--- |
| **Header (Top Bar)** | [`ChatHeaderAndEmptyState.kt`](file:///home/antigravity/ViviGpt/feature/chat/impl/src/main/kotlin/com/nexo/vivigpt/feature/chat/impl/ChatHeaderAndEmptyState.kt#L125-L404) | 4 khối kính nổi (`Menu`, `ModelCapsule`, `SearchDepth`, `MoreVert`) đặt ngang hàng với cùng màu nền + viền `1.dp` → **thiếu trọng tâm thị giác**. Đặc biệt `ModelCapsule` nhồi chuỗi `"${activeModelLabel} • ${activeBadgeLabel}"` VÀ lồng thêm **1 nút bấm chọn `thinkingLevel` (`LOW/MEDIUM/HIGH`) bên trong chính nút bấm mở ModelPicker** (nested clickable), dễ bấm nhầm và rất dễ bị cắt chữ (`Ellipsis`) trên màn hình hẹp 360dp. |
| **Card câu trả lời AI (Box-in-Box-in-Box)** | [`ChatMessagesAndRichCard.kt`](file:///home/antigravity/ViviGpt/feature/chat/impl/src/main/kotlin/com/nexo/vivigpt/feature/chat/impl/ChatMessagesAndRichCard.kt#L449-L759) | Toàn bộ câu trả lời AI bị nhốt trong `Surface(shape = 24.dp, border = 1.dp)` có lề ngoài `12.dp` + lề trong `16.dp` = **mất 56dp chiều ngang** (gần 16% chiều rộng màn hình điện thoại!). Khi bên trong lại có `RichChartCard`, `RichCalloutCard`, `ComparisonTableCard`, `ArtifactPreviewCard` (mỗi cái lại có `Surface` + `BorderStroke` + `padding` riêng), giao diện trở thành **hộp lồng hộp lồng hộp**, chật và nặng nề. |
| **Bong bóng User** | [`ChatMessagesAndRichCard.kt`](file:///home/antigravity/ViviGpt/feature/chat/impl/src/main/kotlin/com/nexo/vivigpt/feature/chat/impl/ChatMessagesAndRichCard.kt#L244-L326) | Đặt thêm vòng tròn avatar `32.dp` + `Spacer(8.dp)` bên phải tin nhắn User chiếm **40dp vô ích**, trong khi tin nhắn đã căn phải rất rõ. Màu nền `DarkUserBubble = 0xFFBDB5FF` ([`ViviColors.kt`](file:///home/antigravity/ViviGpt/core/designsystem/src/main/kotlin/com/nexo/vivigpt/core/designsystem/theme/ViviColors.kt#L20)) quá sáng và chói trên nền tối `0xFF0A0B18`, phá vỡ cảm giác êm dịu khi đọc lâu. |
| **Thanh hành động & Metrics dưới mỗi tin AI** | [`ChatMessagesAndRichCard.kt`](file:///home/antigravity/ViviGpt/feature/chat/impl/src/main/kotlin/com/nexo/vivigpt/feature/chat/impl/ChatMessagesAndRichCard.kt#L602-L756) | Luôn hiển thị dòng kỹ thuật (`inputTokens / outputTokens / cached / cost / Off-Peak / Fallback`) ngay trên `HorizontalDivider`, bên dưới là hàng `ActionPillButton` kích thước icon `30.dp` ép `minimumInteractiveComponentSize()` (48dp) nằm trong `horizontalScroll` → tạo cảm giác **lệch hàng, rối mắt, giống màn hình debug hơn là app chat cao cấp**. |
| **Xếp chồng banner & dock** | [`ChatScreen.kt`](file:///home/antigravity/ViviGpt/feature/chat/impl/src/main/kotlin/com/nexo/vivigpt/feature/chat/impl/ChatScreen.kt#L322-L375) | `FindInChatBar`, `CompactionBanner`, `FloatingTaskDock`, `ChatComposerDock`, `ChatThinkingAndActivityPill`, `AnswerOutlineDropdown`, `FollowUpActionStrip` đều có thể chồng lên nhau cùng lúc, ăn mất quá nhiều diện tích dọc (viewport). |
| **Màn hình trống (Empty State)** | [`ChatHeaderAndEmptyState.kt`](file:///home/antigravity/ViviGpt/feature/chat/impl/src/main/kotlin/com/nexo/vivigpt/feature/chat/impl/ChatHeaderAndEmptyState.kt#L454-L620) | Logo `84.dp` + title `36.sp` + tagline + 2 pill (`Personalize`, `Agent`) + 4 starter card làm mật độ dày, mất sự tối giản thanh lịch kiểu ChatGPT. Khi bàn phím mở, bố cục dễ bị nén. |
| **Typography tiếng Việt** | [`ViviType.kt`](file:///home/antigravity/ViviGpt/core/designsystem/src/main/kotlin/com/nexo/vivigpt/core/designsystem/theme/ViviType.kt#L69-L74) | `bodyLarge` dùng `15.5.sp` / `lineHeight = 22.sp` (tỉ lệ `1.42x`). Với **tiếng Việt có dấu kép** (`ậ, ệ, ổ, ữ, ắ`), khoảng cách dòng này hơi sít, đọc đoạn văn dài nhanh mỏi mắt. |
| **Lạm dụng Glassmorphism** | [`ViviColors.kt`](file:///home/antigravity/ViviGpt/core/designsystem/src/main/kotlin/com/nexo/vivigpt/core/designsystem/theme/ViviColors.kt#L47-L99) | Hầu như mọi control đều dùng `glassSurface` + `glassBorder` tím phát sáng → khi có nhiều card cùng màn hình, ánh sáng ambient + viền tím làm mất độ sạch sẽ, tương phản chữ kém đi. |

---

### 1.2. Triết lý thiết kế mới: **"Airy Editorial Canvas + Elevated Cards Only Where It Matters"**

1. **Câu trả lời AI không đóng hộp viền (Borderless Prose):** Giống ChatGPT / Claude / Gemini, nội dung văn bản AI chảy trực tiếp trên nền canvas sạch với lề ngang thoáng `16.dp` (`20–24.dp` trên tablet). Chỉ những khối có cấu trúc (bảng, biểu đồ, code, media, form tương tác, callout) mới được đặt trong card nền tonal phẳng (`surfaceContainerLow`), viền cực mảnh `0.5.dp` hoặc không viền.
2. **Phân cấp 3 tầng rõ rệt (Elevation & Contrast Hierarchy):**
   - **Tầng 0 (Canvas):** Màu nền tĩnh/chuyển sắc rất nhẹ (bỏ glow tím quá gắt).
   - **Tầng 1 (Inline Modules):** Card của bảng/biểu đồ/code/widget dùng màu tonal chênh nhẹ `+4–6%` so với canvas.
   - **Tầng 2 (Floating Controls):** Chỉ Top Bar (khi cuộn), Jump-to-bottom button, và Composer Dock ở đáy mới dùng hiệu ứng frosted glass thực sự.
3. **Ẩn độ phức tạp kỹ thuật (Progressive Disclosure):** Token count, chi phí USD, cache hit, fallback model… **không** hiển thị mặc định dưới mỗi câu trả lời — gom vào nút **"Chi tiết lượt trả lời" (i)** trong menu `...` hoặc tùy chọn bật "Chế độ Developer" trong Cài đặt.
4. **Giữ vững vùng chạm (Touch Target) nhưng gọn mắt:** Mọi nút trong action bar căn đều bằng `40.dp` visual box + `48.dp` min tap area, không cần `horizontalScroll` cho các hành động chính.

---

### 1.3. Wireframe đề xuất

#### A. Màn hình đoạn chat đang hoạt động (Active Chat)

```text
┌─────────────────────────────────────────────┐
│ [≡]      Vivi 2.5 Pro ▾              [+] [⋯]│  ← Header tối giản, trong suốt khi ở đỉnh
│─────────────────────────────────────────────│    (mờ kính nhẹ khi cuộn). Không lồng badge.
│                                             │
│                     ┌─────────────────────┐ │  ← Bỏ avatar User. Bubble bo góc mềm,
│                     │ So sánh chi phí mua │ │    màu tonal dịu mắt (không chói).
│                     │ xe điện và xe xăng  │ │    Max width 82% màn hình.
│                     └─────────────────────┘ │
│                                             │
│  [✦ Đã suy nghĩ · 4 nguồn ▾]                │  ← 1 pill gọn duy nhất (gộp thinking + web)
│                                             │
│  Sau 5 năm sử dụng, tổng chi phí sở hữu xe  │  ← Borderless prose full-bleed (lề 16dp)
│  điện thường **thấp hơn khoảng 18–24%**...  │    Line-height 25sp thoáng cho tiếng Việt.
│                                             │
│  ┌───────────────────────────────────────┐  │  ← Chỉ card Generative UI mới có khung tonal
│  │  Chi phí sở hữu 5 năm (triệu VNĐ)     │  │
│  │  [Tổng quan] [Biểu đồ] [Bảng số liệu] │  │  ← Segmented tab chuyển góc nhìn tại chỗ
│  │  ████████████░░░ Xe điện: 685 tr      │  │
│  │  ███████████████ Xe xăng: 860 tr      │  │
│  │  ⓘ Dữ liệu minh họa · Nhấn để xem     │  │
│  └───────────────────────────────────────┘  │
│                                             │
│  [⧉] [🔊] [🔖] [↻]   ‹ 1/2 ›           [⋯]  │  ← 1 hàng action bar gọn, căn 2 đầu trái/phải
│                                             │    (bỏ dòng token/cost mặc định)
│  Gợi ý tiếp theo:                           │
│  ( Tính theo số km tôi đi mỗi tháng )  →    │  ← Follow-up chip dạng pill mềm
│                                             │
│ ┌─────────────────────────────────────────┐ │  ← Floating Composer Dock kiểu ChatGPT
│ │ Hỏi ViviGpt...                          │ │    (bo 28dp, nền nổi, bóng nhẹ)
│ │ [⊕]  [🌐 Tìm web]  [⚡ Suy nghĩ] [🎤] [↑]│ │  ← 1 hàng tool chip gọn ở đáy composer
│ └─────────────────────────────────────────┘ │
└─────────────────────────────────────────────┘
```

#### B. Màn hình trống (Empty State)

```text
┌─────────────────────────────────────────────┐
│ [≡]      Vivi 2.5 Pro ▾                 [⋯] │
│                                             │
│                   ( ✦ )                     │  ← Logo nhỏ gọn hơn (48–56dp), tinh tế
│          Hôm nay bạn muốn làm gì?           │  ← Lời chào động theo ngữ cảnh/buổi trong ngày
│                                             │
│   ┌─────────────────┐ ┌─────────────────┐   │  ← Lưới 2×2 action ngắn gọn, icon sắc nét
│   │ ✎ Viết & chỉnh  │ │ ◔ Phân tích     │   │    (bỏ quá nhiều chữ/subtitle dài)
│   │   sửa văn bản   │ │   dữ liệu       │   │
│   ├─────────────────┤ ├─────────────────┤   │
│   │ </> Lập trình   │ │ ✦ Lên kế hoạch  │   │
│   │   & sửa lỗi     │ │   & ý tưởng     │   │
│   └─────────────────┘ └─────────────────┘   │
│                                             │
│   Tiếp tục với:  [Agent: Coder]  [Cá nhân▾] │  ← Chip nhỏ, nhạt, đặt ngay trên composer
│                                             │
│ ┌─────────────────────────────────────────┐ │
│ │ Nhắn tin cho ViviGpt...                 │ │
│ │ [⊕]  [🌐]  [⚡]               [🎤] [↑]  │ │
│ └─────────────────────────────────────────┘ │
└─────────────────────────────────────────────┘
```

---

### 1.4. Chi tiết cải tiến từng thành phần

#### 1. Top Header (`ViviChatHeader`)
- **Tách riêng chức năng:** Chỉ giữ tối đa **3 cụm**:
  - Trái: Nút Menu (`≡`) không nền (flat icon button) để giảm nhiễu.
  - Giữa: Nút chọn Model gọn (`ModelName ▾`). Bấm vào mở **Model Picker Sheet** có sẵn thanh chọn **Thinking Level** (`Tắt / Nhanh / Trung bình / Sâu`), danh sách Provider và chế độ **Auto Router**.
  - Phải: 1 nút **New Chat (`+`)** (cực kỳ hay dùng như ChatGPT, hiện tại đang thiếu trên header!) + nút **`⋯`** chứa Find, Sources Library, Fork, Pin, Archive, Export, Context, Developer Metrics.
- **Sticky Fade:** Nền header trong suốt khi ở đầu trang, chuyển dần sang frosted blur `alpha 0.88` + hairline divider `0.5.dp` khi `listState.firstVisibleItemIndex > 0`.

#### 2. Message Stream (`UserMessageRow` & `AssistantMessageRow`)
- **User Bubble:**
  - Bỏ avatar tròn `32.dp` bên phải.
  - Đổi màu Dark mode từ tím chói `0xFFBDB5FF` sang **`0xFF2B2F52` (chữ `#F3F5FF`)** hoặc indigo trầm `0xFF2A265E` — dịu mắt và sang trọng như ChatGPT/Claude.
  - Light mode: `#EEF0FA` hoặc `#ECE9FE` (chữ `#141628`).
  - Hỗ trợ **preview ảnh lưới gọn** (1 ảnh lớn bo 16dp; nhiều ảnh xếp lưới 2–3 cột), nhấn giữ hiện action sheet gọn (Sao chép, Sửa & gửi lại, Trích dẫn, Xóa).
- **Assistant Message:**
  - Bỏ `Surface` bo góc 24dp bao ngoài toàn bộ nội dung text → tăng chiều rộng hiển thị thêm **~40–56dp** trên mobile.
  - **Typing / Streaming indicator:** Dùng con trỏ phát sáng tinh tế ngay cuối dòng chữ hoặc hiệu ứng wave/shimmer nhẹ cho khối đang sinh.
  - **Gộp trạng thái hoạt động:** Hợp nhất `AgentStatusBar` và `ChatThinkingAndActivityPill` thành **1 header nhỏ có thể mở rộng** ngay trên đầu câu trả lời (`Đang phân tích… 3.2s` → `Đã suy nghĩ 4s · 5 nguồn ▾`).
  - **Action Bar chuẩn hóa:**
    - Trái (luôn hiện): `Copy` · `Read aloud (TTS)` · `Bookmark/Save` · `Regenerate` (có thể nhấn giữ để đổi model).
    - Giữa/Phải: Bộ chuyển version `‹ 1/2 ›` gọn gàng (chỉ hiện khi có ≥ 2 version).
    - Góc phải ngoài cùng: `⋯` (Quote, Retry with model, Xem token/chi phí, Xuất Markdown/PDF, Xóa).
  - **Nguồn trích dẫn (Citations):** Hiển thị dạng **số mũ inline `[1]` `[2]`** ngay cạnh câu có thông tin, và ở cuối gom thành 1 cụm pill chồng favicon gọn (`[G][V][T] 5 nguồn`) thay vì 1 dải chip dài bắt cuộn ngang.

#### 3. Floating Composer Dock (`ChatComposerDock`)
- Bố cục **2 tầng tối ưu khi mở rộng** (kiểu ChatGPT mới):
  - Tầng trên: Ô nhập liệu thoáng (`minHeight = 44.dp`, tự giãn tới 6 dòng, hỗ trợ dán ảnh và kéo thả).
  - Tầng dưới:
    - Trái: Nút `⊕` (Đính kèm ảnh/tệp/camera/Slash command/Context gauge dạng vòng tròn tiến trình tinh tế đã có) + **Tối đa 2 pill chế độ nhanh** (`Tìm web`, `Suy nghĩ sâu` / `Canvas`).
    - Phải: Nút **Cải thiện prompt (`✦`)** chỉ hiện khi có ≥ 15 ký tự + **Voice Mode / Mic** + nút **Send / Stop** nổi bật (hình tròn trắng/indigo tương phản rõ).
- Khi đang chạy tác vụ (Task/Todo), **thu gọn `FloatingTaskDock` thành 1 pill tiến trình** (`2/5 bước hoàn thành ▾`) thay vì mở rộng chiếm cả khung màn hình.

#### 4. Bảng Design Token đề xuất (Tinh chỉnh `ViviColors.kt` & `ViviType.kt`)

| Token | Hiện tại (Dark) | Đề xuất (Dark) | Lý do |
| :--- | :--- | :--- | :--- |
| `canvasBackground` | `#0A0B18` + glow tím mạnh | `#0B0D17` (glow rất nhẹ ≤ 12% alpha) | Sạch, đỡ mỏi mắt, nổi bật nội dung AI |
| `userBubbleContainer` | `#BDB5FF` (ink tối) | `#262A4A` (ink `#F2F4FF`) | Êm mắt, cân đối, không chói khi chat dài |
| `inlineCardSurface` | `#151835` + border `0x44818CF8` | `#14172A` + border `0x1FFFFFFF` | Tonal tinh tế, hết cảm giác "nhiều viền tím" |
| `assistantCardContainer` | Đóng hộp có viền | `Color.Transparent` (borderless) | Rộng thêm ~56dp, thoáng như ChatGPT |
| `accentPrimary` | `#5B4EF5` | `#6366F1` (indigo tinh khiết) | Hiện đại, đồng nhất light/dark |
| `bodyLarge` | `15.5.sp / 22.sp` (`1.42x`) | `15.5.sp / 25.sp` (`1.61x`) | Đọc tiếng Việt có dấu kép cực thoáng |
| `titleMedium` | `16.sp / 22.sp` | `17.sp / 24.sp` (SemiBold) | Phân tách section Markdown rõ ràng hơn |
| `messageGap` | `4.dp` đều nhau | `20.dp` giữa các lượt hỏi-đáp, `10.dp` giữa các block trong 1 câu trả lời | Nhịp thị giác (rhythm) dễ quét |

#### 5. Bố cục thích ứng Tablet / Foldable (Adaptive Layout)
- Khi `maxWidth >= 840.dp`:
  - Giữ độ rộng cột đọc chat tối ưu `max = 760.dp` (đã có `widthIn(max = 820.dp)` nhưng nên giảm nhẹ để số ký tự/dòng ở mức lý tưởng 65–75 ký tự).
  - Mở **Side Panel phải** cho: Artifact / HTML / Code Canvas, Sources Library, Context & Token inspector, hoặc Side Question thay vì modal bottom sheet che mất cuộc hội thoại.

---

## 2. Đề xuất nâng cấp hệ thống Generative UI (GenUI v2)

### 2.1. Phân tích khoảng cách giữa tiềm năng và thực tế

Mặc dù [`RichNodes.kt`](file:///home/antigravity/ViviGpt/core/common/src/main/kotlin/com/nexo/vivigpt/core/common/RichNodes.kt) đã định nghĩa hơn 30 loại component, trải nghiệm thực tế vẫn chưa đạt độ "ảo diệu" như ChatGPT vì **6 nút thắt lớn**:

1. **System prompt quá tải & thiếu "UI Recipes":** Trong [`ChatCommandHelper.kt`](file:///home/antigravity/ViviGpt/feature/chat/impl/src/main/kotlin/com/nexo/vivigpt/feature/chat/impl/ChatCommandHelper.kt#L138-L153), schema của 35+ node bị nén thành vài dòng văn bản khô khan với **chỉ 1 ví dụ chart**. Các model nhanh (hoặc local) rất dễ quên dùng layout kết hợp, hoặc xuất sai key JSON.
2. **Không có Streaming Skeleton cho khối UI:** Trong [`RichContentParser.kt`](file:///home/antigravity/ViviGpt/core/common/src/main/kotlin/com/nexo/vivigpt/core/common/RichContentParser.kt#L157-L160), khi fence ` ```vivigpt-ui ` chưa đóng, parser ẩn toàn bộ khối JSON → người dùng thấy AI "đứng hình" 3–6 giây rồi cả khối UI bất ngờ nhảy ra làm giật vị trí cuộn (`LazyColumn` jump).
3. **Biểu đồ còn cơ bản trên màn hình dọc:** [`RichChartCard`](file:///home/antigravity/ViviGpt/feature/chat/impl/src/main/kotlin/com/nexo/vivigpt/feature/chat/impl/ChatRichBlocks.kt#L328) mới có `bar`, `line`, `area`, `stacked_bar` với thao tác chạm đơn lẻ (`detectTapGestures`). Chưa có **Horizontal Bar** (rất hợp tên nhãn tiếng Việt dài!), **Radar**, **Scatter**, **Heatmap**, **Timeline/Gantt**, **Composed (Bar+Line)**, **Sparkline**, kéo rê (scrubbing crosshair) mượt mà, hay nhãn trục Y + gridline mảnh.
4. **Tương tác mới dừng ở "gửi lại prompt":** Các widget `slider`, `select`, `checkbox`, `form` trong [`ChatRichInteractiveBlocks.kt`](file:///home/antigravity/ViviGpt/feature/chat/impl/src/main/kotlin/com/nexo/vivigpt/feature/chat/impl/ChatRichInteractiveBlocks.kt) chưa có **cơ chế tính toán phản ứng tại chỗ (local reactive binding)** → chưa thể tạo các công cụ như máy tính trả góp, tính BMI, ước lượng ngân sách du lịch mà kéo slider là biểu đồ và con số nhảy ngay lập tức (0 token, 0 độ trễ).
5. **Thiếu liên kết Media thật:** `RichNode.Image` / `ImageGallery` chỉ render được nếu LLM tự đưa URL `https://`. LLM thường bịa link ảnh chết hoặc bỏ trống hoàn toàn → câu trả lời về du lịch, sản phẩm, ẩm thực, kiến trúc thiếu hẳn ảnh thực tế.
6. **Artifact WebView chiều cao cố định:** [`RichArtifactPreview.kt`](file:///home/antigravity/ViviGpt/feature/chat/impl/src/main/kotlin/com/nexo/vivigpt/feature/chat/impl/RichArtifactPreview.kt#L135) hardcode `height(210.dp)` (`108.dp` cho math) → dễ cắt cụt nội dung hoặc tạo thanh cuộn lồng bên trong `LazyColumn`.

---

### 2.2. Kiến trúc nâng cấp Generative UI v2

```text
User Prompt
   │
   ▼
Intent & Recipe Hints (nhẹ token, ghép vào dynamic context khi cần)
   │  (vd: câu hỏi so sánh → recipe "Comparison Matrix"; câu tài chính → "KPI + Chart + Calc")
   ▼
LLM Output (Text Markdown + ```vivigpt-ui JSON  /  Tool Call render_ui)
   │
   ▼
Streaming Partial Parser (RichContentParser v2)
   ├── Chưa đóng fence → đọc sớm "type"/"title" → hiển thị Shimmer Skeleton đúng chiều cao
   ├── Lỗi cú pháp nhỏ (dấu phẩy thừa, thiếu ngoặc) → Lenient JSON Repair trước khi fallback
   └── Hợp lệ → AST RichNode v2
   │
   ├── Reactive Formula Engine (thuần Kotlin, sandbox an toàn, NO JS eval)
   │      └── Bind: Slider/Select/Checkbox/NumberInput ──► KPI / Chart / Progress cập nhật tức thì
   │
   └── Native Compose Renderer (Theme-matched, flat tonal cards, Responsive width)
          ├── Media Resolver (Web Grounding image search / AI Image Gen / Placeholder đẹp)
          ├── Export Engine (lưu chart/table thành ảnh PNG, CSV, hoặc Markdown sạch cho Copy/TTS)
          └── Action Dispatcher (SendPrompt / OpenUrl / Copy / Pin Block / Save to Canvas)
```

---

### 2.3. Các component & khả năng mới nên bổ sung vào `RichNode`

#### A. Nhóm Biểu đồ & Trực quan hóa dữ liệu (`Chart v2`)
- **`horizontal_bar`:** Ưu tiên số 1 trên điện thoại cho nhãn tiếng Việt dài (xếp hạng, so sánh tính năng, cơ cấu chi tiêu).
- **`radar` (biểu đồ mạng nhện):** So sánh đa tiêu chí giữa 2–3 sản phẩm/lựa chọn (vd: camera, pin, hiệu năng, giá).
- **`scatter` / `bubble`:** Ma trận tương quan (vd: Chi phí vs Hiệu quả, Rủi ro vs Lợi nhuận).
- **`heatmap`:** Lịch thói quen (contribution graph), ma trận giờ cao điểm, điểm số.
- **`composed`:** Kết hợp cột + đường (vd: Doanh thu + Tỷ suất lợi nhuận %).
- **`sparkline`:** Biểu đồ mini nhúng ngay bên trong thẻ KPI (`metrics`) để xem xu hướng 7 ngày/12 tháng.
- **`gauge` / `radial`:** Đồng hồ đo điểm số sức khỏe, tỷ lệ đạt mục tiêu.
- **Nâng cấp UX chung cho mọi chart:**
  - Kéo ngón tay dọc theo biểu đồ (drag scrubbing) kèm haptic tick nhẹ + tooltip nổi theo ngón tay.
  - Tự động chia trục Y đẹp (nice ticks) + đường lưới ngang rất mảnh (`alpha = 0.08f`).
  - Nút **Tab `[Biểu đồ | Bảng]`** ngay góc phải card thay vì nút text `Show data`.
  - Nút **Xuất ảnh PNG** để người dùng chia sẻ biểu đồ đẹp qua Zalo/Telegram.

#### B. Nhóm Học tập, Lập kế hoạch & Sáng tạo (Native Interactive)
- **`quiz`:** Câu hỏi trắc nghiệm nhiều đáp án → bấm chọn **chấm điểm đúng/sai ngay tại chỗ**, giải thích vì sao, cộng điểm tổng kết cuối bài (rất ăn khách như ChatGPT Study Mode!).
- **`flashcard_deck`:** Bộ thẻ ghi nhớ lật mặt 3D (mặt trước từ vựng/câu hỏi, mặt sau nghĩa/ví dụ), vuốt trái/phải để đánh dấu "Đã nhớ / Cần ôn lại".
- **`timeline` / `gantt`:** Lịch trình du lịch theo ngày/giờ, roadmap dự án, tiến trình lịch sử (có thể bấm vào từng mốc để mở rộng chi tiết).
- **`tabs` / `segmented_panel`:** Cho phép AI gom nhiều góc nhìn vào 1 khung gọn (vd: `[Người mới | Trung cấp | Chuyên gia]` hoặc `[Python | Kotlin | TypeScript]`).
- **`diff_view`:** So sánh văn bản / code trước và sau khi sửa (dòng thêm màu xanh, dòng xóa màu đỏ, hỗ trợ copy bản mới).
- **`checklist`:** Danh sách việc cần làm / đồ mang đi du lịch có checkbox tương tác (lưu trạng thái bền vững vào Room DB thay vì mất khi đóng app!).
- **`callout_source` / `quote_card`:** Trích dẫn đẹp kèm ảnh tác giả/nguồn.

#### C. Nhóm Công cụ Tính toán Phản ứng tại chỗ (`reactive_calc`)
- Cho phép AI khai báo biến đầu vào (`inputs`: slider, select, number, checkbox) và công thức đầu ra (`outputs`: expression an toàn chỉ gồm `+ - * / ^ min max round pow`, ví dụ `loan * (rate/12) / (1 - pow(1 + rate/12, -months))`).
- Kéo thanh trượt → **KPI, Progress, Chart, PieChart cập nhật 60fps ngay trên máy** mà không phải gửi tin nhắn mới tới LLM.
- Hỗ trợ nút **"Phân tích kịch bản này với AI"** để khi cần mới gửi bộ số liệu đang chọn vào cuộc trò chuyện.

#### D. Nhóm Media & Bố cục "Tạp chí" (Editorial & Bento Layouts)
- **`bento_grid`:** Tự động sắp xếp ô rộng/hẹp cân đối trên cả mobile (2 cột) và tablet (3–4 cột), tránh lỗi chữ bị ép hẹp trong `Grid(columns = 3)` trên màn hình 360dp.
- **`entity_card`:** Thẻ sản phẩm / địa điểm / nhà hàng / phim gồm: ảnh tỉ lệ 16:9, tiêu đề, rating sao, badge giá/khoảng cách, 2–3 tag ngắn, nút hành động (`Hỏi thêm`, `Mở link`).
- **Image Grounding tự động:** Khi `feature/web` thực hiện tìm kiếm web, trích xuất luôn thumbnail/URL ảnh hợp lệ (`og:image`, Wikimedia, Unsplash...) để bơm vào context dưới dạng danh sách ảnh đã xác minh → AI có thể chèn đúng `image` / `image_gallery` thật, không bị hallucinate link chết!
- **Auto-resize `RichArtifactPreview`:** Bơm đoạn bridge nhỏ báo `document.documentElement.scrollHeight` về Compose để khung HTML/SVG/Mermaid/LaTeX tự co giãn vừa vặn, bỏ scrollbar lồng, và thêm nút **"Mở rộng Canvas" / "Sửa tiếp với AI"**.

#### E. Prompt Engineering theo "10 UI Recipes" (Thay vì dump schema dài)
Thay vì gửi toàn bộ danh sách schema mọi lượt (tốn token & loãng chú ý), tạo bộ **UI Recipe Registry** nhỏ gọn:
1. `Quick Fact / Q&A` → Chỉ Markdown + inline citation `[1]`.
2. `Comparison` → `metrics` tóm tắt + `chart(horizontal_bar/radar)` + `table` + `callout(kết luận)`.
3. `Trend / Stats` → `chart(line/area)` + 2–3 `metrics` có `delta` + bảng chi tiết.
4. `Breakdown / Budget` → `pie_chart(donut)` + `progress` + `reactive_calc` (nếu user muốn tự chỉnh).
5. `Travel / Itinerary` → `image_gallery` + `timeline` theo ngày + `checklist` hành lý.
6. `Tutorial / How-to` → `steps` + `code_block`/`tabs` + `callout(tip/warning)`.
7. `Study / Quiz` → Giải thích ngắn + `flashcard_deck` hoặc `quiz` chấm điểm ngay.
8. `Decision Helper` → `choices` / `form` thu thập nhu cầu khi thiếu dữ kiện.
9. `Code Refactor` → `diff_view` + `file_reference` + giải thích ngắn.
10. `Interactive Mini-App` → Sandbox HTML/SVG toàn phần (`ArtifactPreviewCard` → mở Canvas).

Ngoài ra, với các model hỗ trợ **Tool Calling / Structured Output** (Gemini, OpenAI Responses, Anthropic), đăng ký tool `render_ui_block` để đảm bảo JSON luôn đúng schema và tách bạch với luồng văn bản.

---

### 2.4. Trải nghiệm Streaming, Phục hồi lỗi & Khả năng tiếp cận
- **Skeleton Streaming:** Khi parser thấy mở fence ` ```vivigpt-ui `, đọc nhanh các field đầu (`"type":"chart"`, `"title":"..."`) để hiện ngay **placeholder skeleton đúng kích thước** và hiển thị tiêu đề trước khi dữ liệu về xong → không bị giật cuộn (CLS = 0).
- **Lenient JSON Repair:** Tự sửa các lỗi vặt LLM hay mắc (trailing comma `,}`, ngoặc kép cong `“ ”`, thiếu dấu `}` cuối cùng khi bị cắt token) thay vì nuốt mất cả block.
- **Persistent Interactive State:** Lưu trạng thái người dùng đã tích `checklist`, chọn đáp án `quiz`, hoặc kéo `slider` theo `messageId` vào Room DB (`chat_rich_state`) để thoát app mở lại vẫn giữ nguyên.
- **Pin từng khối UI:** Thêm icon nhỏ ở góc phải chart/table/code cho phép **"Lưu khối này"** vào `SavedAnswers` thay vì chỉ lưu được cả tin nhắn dài.
- **Tối ưu TTS & Copy:** Khi đọc thành tiếng, tự động chuyển `RichNode.Chart` / `Table` thành câu tóm tắt tự nhiên (dựa trên `summarizeRichNode` nâng cấp) thay vì đọc JSON hoặc bỏ sót nội dung chính.

---

## 3. Đề xuất các tính năng thông minh giống ChatGPT (và tận dụng lợi thế đa model của ViviGpt)

Những tính năng dưới đây tập trung vào khoảng trống **chưa có** trong mã nguồn hiện tại:

### 3.1. Canvas / Workspace (Soạn thảo văn bản & Code song song AI)
- Mở toàn màn hình (hoặc chia đôi trên tablet) cho các bài viết dài, code, HTML/SVG/Mermaid.
- Cho phép **bôi đen 1 đoạn** → popup nhanh: *"Viết ngắn hơn"*, *"Sửa lỗi"*, *"Chuyên nghiệp hơn"*, *"Giải thích đoạn này"*, *"Chuyển sang tiếng Anh"*.
- Hỗ trợ xem **lịch sử phiên bản (Diff)**, chạy thử HTML/SVG ngay bên cạnh, và tải xuống file `.md`, `.html`, `.kt`, `.py`, `.pdf`.

### 3.2. Voice Mode Realtime (Hội thoại giọng nói tự nhiên 2 chiều)
- Nâng cấp từ cơ chế Push-to-talk hiện tại (`ChatComposerLayoutAndVoice.kt` + `GroqWhisperClient`) lên **Voice Mode toàn màn hình**:
  - Visual orb động phản ứng theo âm lượng giọng người nói & giọng AI.
  - Phát hiện im lặng (VAD) tự gửi, hỗ trợ **ngắt lời (barge-in)** khi AI đang nói.
  - Chọn giọng đọc, tốc độ, ngôn ngữ tự nhiên (Whisper/Gemini Live/OpenAI Realtime khi có key, fallback Android STT/TTS khi offline).
  - Sau khi thoát Voice Mode, toàn bộ hội thoại tự động lưu lại thành văn bản kèm các thẻ GenUI minh họa.

### 3.3. Projects / Workspaces (Không gian làm việc có bối cảnh riêng)
- Nâng cấp từ `ChatAgentProfile` đơn lẻ thành **Project** gồm:
  - Thư mục các đoạn chat thuộc cùng dự án (vd: *"Luận văn"*, *"App Android"*, *"Kế hoạch Nhật Bản"*).
  - **Custom Instructions** riêng cho dự án.
  - **Kho tài liệu chung** (PDF, DOCX, TXT, MD, CSV) để mọi cuộc chat trong Project đều tra cứu được.

### 3.4. Local RAG & Đọc tài liệu lớn chính xác
- Hiện tại `PendingAttachment.extractedText` được đưa thẳng vào prompt → dễ tràn context với PDF/tài liệu dài.
- Đề xuất:
  - Chia nhỏ tài liệu thành chunk (theo đoạn/trang) lưu vào Room **FTS5** (tìm kiếm BM25 siêu nhanh, không cần nặng máy) hoặc kết hợp embedding nhẹ.
  - Khi user hỏi, chỉ lấy top-K đoạn liên quan kèm **trích dẫn đúng số trang/dòng** để bấm xem lại.

### 3.5. Smart Auto-Router (Tự động chọn model tối ưu)
- Vì ViviGpt đã kết nối sẵn rất nhiều provider (`Gemini Firebase`, `Gemini BYOK`, `OpenAI Compat`, `Anthropic Compat`, `Kilo Gateway`, `Local GGUF`):
  - Thêm chế độ **"Tự động (Auto)"** trong Model Picker:
    - Hỏi đáp nhanh / tóm tắt ngắn → model nhanh, rẻ (hoặc Local GGUF khi mất mạng).
    - Phân tích sâu / toán / lập trình → model reasoning mạnh (`thinkingLevel = HIGH`).
    - Có đính kèm ảnh → tự định tuyến sang model hỗ trợ Vision.
    - Người dùng luôn thấy chip nhỏ hiển thị model thực tế đã trả lời.

### 3.6. Multi-Model Arena (So sánh 2 model song song — điểm khác biệt lớn!)
- Tận dụng lợi thế đa model của ViviGpt: cho phép **gửi 1 prompt cho 2 model cùng lúc** (dạng 2 tab vuốt ngang trên mobile, hoặc 2 cột song song trên tablet).
- Người dùng chọn câu trả lời tốt hơn → câu đó được tiếp tục làm ngữ cảnh chính của hội thoại.

### 3.7. Temporary Chat (Chat tạm thời / Ẩn danh)
- Nút bật nhanh từ Header/Drawer: đoạn chat **không lưu lịch sử, không đọc và không ghi vào Memory**.
- Đổi màu nhẹ header/canvas (chấm nét đứt tinh tế) để người dùng nhận biết ngay đang ở chế độ riêng tư.

### 3.8. Image Generation & Editing inline
- Bổ sung tạo ảnh trực tiếp trong luồng chat (qua Imagen / OpenAI Image API khi có key hoặc endpoint tương thích).
- Hỗ trợ chọn tỉ lệ khung hình (`1:1`, `16:9`, `9:16`), phong cách nhanh, xem fullscreen zoom/lưu ảnh, và gửi lại câu *"Đổi nền sang buổi tối"* để sửa tiếp.

### 3.9. Deep Research Report Mode
- Nâng cấp `SearchDepth.DEEP_RESEARCH` / `MAX_RESEARCH`:
  - Bước 1: AI đề xuất **kế hoạch nghiên cứu ngắn (3–5 ý)** cho user duyệt hoặc chỉnh sửa.
  - Bước 2: Hiển thị **tiến trình đọc nguồn trực tiếp** (bao nhiêu trang đã đọc, truy vấn nào đang chạy).
  - Bước 3: Xuất báo cáo dạng **bài tạp chí có mục lục nổi**, trích dẫn inline `[1][2]`, bảng tổng hợp & biểu đồ GenUI, nút xuất **PDF / Markdown**.

### 3.10. Branching Conversation Tree (Sơ đồ nhánh hội thoại)
- Tận dụng `ForkCurrentSession` và `AnswerVersion` có sẵn: hiển thị chế độ xem **sơ đồ nhánh (tree view)** để nhảy qua lại giữa các hướng hỏi khác nhau mà không làm mất ý tưởng cũ.

### 3.11. Scheduled AI Tasks (Tự động hóa nhắc việc thông minh)
- Nâng cấp `ViviReminderScheduler` sẵn có từ nhắc nhở tĩnh thành **AI Tasks định kỳ**:
  - Ví dụ: *"7:30 sáng mỗi ngày tóm tắt tin tức AI & công nghệ thành dashboard"*, *"Tối thứ 6 gợi ý kế hoạch cuối tuần"*.
  - Kết quả tự động đẩy vào thông báo và tạo 1 phiên chat mới với bố cục Generative UI.

### 3.12. Memory Center thông minh hơn
- Hiện đã có `MemoryReceipt` và `MemoryScreen`. Đề xuất bổ sung:
  - Phân nhóm bộ nhớ rõ ràng (**Hồ sơ, Sở thích, Công việc, Dự án, Quy tắc trả lời**).
  - Nút **"Tại sao AI nhớ điều này?"** liên kết ngược về tin nhắn gốc.
  - Cho phép bật/tắt nhanh Memory theo từng phiên chat.

---

## 4. Lộ trình triển khai đề xuất (4 Phase)

| Phase | Mục tiêu | Hạng mục chính | File trọng tâm | Độ ưu tiên |
| :--- | :--- | :--- | :--- | :--- |
| **Phase 1: Dọn dẹp & Tái thiết kế UI lõi** | Nhìn gọn, cân đối, sang trọng ngay lập tức | Borderless AI prose; bỏ avatar User & dịu màu `userBubbleContainer`; tách `Header` (bỏ nested button, thêm nút New Chat); ẩn token/cost vào menu `⋯`; căn chỉnh action bar; tăng `lineHeight` cho tiếng Việt; tối giản Empty State & Composer Dock 2 tầng. | `ViviColors.kt`, `ViviType.kt`, `ChatHeaderAndEmptyState.kt`, `ChatMessagesAndRichCard.kt`, `ChatComposerAndSheets.kt`, `ChatScreen.kt` | **Rất cao** |
| **Phase 2: Nâng cấp GenUI v2** | AI tạo câu trả lời trực quan, không giật, tương tác thật | Skeleton streaming + JSON repair; thêm `horizontal_bar`, `radar`, `sparkline`, `quiz`, `flashcard_deck`, `timeline`, `tabs`, `diff_view`, `checklist`; Local Reactive Engine cho `reactive_calc`; Auto-height WebView artifact; nâng cấp Prompt theo **10 UI Recipes**; Image Grounding từ web search; lưu trạng thái tương tác vào Room. | `RichNodes.kt`, `RichContentParser.kt`, `ChatRichBlocks.kt`, `ChatRichLayoutAndMediaBlocks.kt`, `ChatRichInteractiveBlocks.kt`, `RichArtifactPreview.kt`, `ChatCommandHelper.kt` | **Rất cao** |
| **Phase 3: Tính năng thông minh cốt lõi** | Tiệm cận ChatGPT Plus/Pro | Canvas workspace; Temporary Chat; Smart Auto-Router; Projects + Local RAG (FTS5); Deep Research report viewer; Export chart PNG / report PDF; Pin từng khối GenUI. | `feature/chat`, `feature/web`, `core/data`, `core/llm`, `core/model` | **Cao** |
| **Phase 4: Khác biệt hóa & Realtime** | Trải nghiệm cao cấp vượt trội | Voice Mode Realtime (barge-in + orb); Multi-Model Arena (so sánh 2 model song song); Image Gen/Edit inline; Branch Tree UI; Scheduled AI Tasks. | `feature/chat`, `core/llm`, `core/data`, `feature/settings` | **Trung bình** |

---

## 5. Chỉ số đánh giá thành công (KPI) & Checklist chất lượng

### UI / UX
- **Chiều rộng nội dung đọc AI trên màn hình 360dp:** Tăng từ ~304dp lên **~328dp** (tăng ~8% không gian đọc ngang) nhờ bỏ viền/padding lồng nhau.
- **Độ cao Header + Composer khi nhàn rỗi:** Chiếm **≤ 20% chiều cao màn hình**, ưu tiên ≥ 80% cho nội dung hội thoại.
- **Không cắt chữ (overflow):** Tên model và badge trên màn hình `360dp` không bị chồng chéo hay đè vùng chạm `48.dp`.
- **Tương phản (WCAG):** Tỉ lệ tương phản chữ ≥ `4.5:1` ở cả Light, Dark và AMOLED.
- **Độ mượt cuộn (Frame time):** 60/120fps ổn định khi cuộn qua tin nhắn chứa chart + table + image (không giật nhảy `CLS` khi streaming GenUI).

### Generative UI
- **Tỉ lệ parse thành công block `vivigpt-ui`:** ≥ 98% (nhờ Lenient Repair + UI Recipes + Tool Calling).
- **Trải nghiệm phản hồi:** 100% block đang stream hiện skeleton đúng kích thước trước khi JSON đóng.
- **Tương tác cục bộ:** Các thẻ `reactive_calc`, `quiz`, `flashcard_deck`, `checklist` phản hồi `< 16ms` không tốn token.
- **Độ an toàn:** Giữ nguyên cơ chế whitelist `UiAction` và sandbox offline của `RichArtifactPreview` (không chạy JS tùy ý từ JSON).

---

*Tài liệu này có thể dùng trực tiếp làm spec đầu vào để lên task thiết kế Figma và triển khai theo từng Phase.*

---

## 6. Phân tích nguyên nhân Gemini BYOK hiện chưa dùng được & Đề xuất nâng cấp

> **Phạm vi:** Chỉ phân tích luồng **Gemini Developer API BYOK** (`AiProviderKind.GEMINI_BYOK`), không xét Firebase AI Logic.

### 6.1. Các nguyên nhân gốc rễ trong source code hiện tại

#### 1. Hardcode Model ID không tồn tại trên Gemini Developer API công khai (`HTTP 404`) — **NGUYÊN NHÂN CHÍNH**
- Trong [`AiModels.kt`](file:///home/antigravity/ViviGpt/core/model/src/main/kotlin/com/nexo/vivigpt/core/model/AiModels.kt#L167-L204), [`SettingsModels.kt`](file:///home/antigravity/ViviGpt/core/model/src/main/kotlin/com/nexo/vivigpt/core/model/SettingsModels.kt#L115), [`DataStoreSettingsRepository.kt`](file:///home/antigravity/ViviGpt/core/data/src/main/kotlin/com/nexo/vivigpt/core/data/DataStoreSettingsRepository.kt#L58) và [`GeminiByokGateway.kt`](file:///home/antigravity/ViviGpt/core/llm/src/main/kotlin/com/nexo/vivigpt/core/llm/GeminiByokGateway.kt#L97), danh sách model BYOK chỉ có đúng 3 mã:
  - `gemini-4-hydrogen`
  - `gemini-helium`
  - `gemini-3.5-flash-lite`
- [`GeminiByokGateway.kt`](file:///home/antigravity/ViviGpt/core/llm/src/main/kotlin/com/nexo/vivigpt/core/llm/GeminiByokGateway.kt#L160) gửi thẳng URL:
  `https://generativelanguage.googleapis.com/v1beta/models/$cleanModelId:streamGenerateContent?alt=sse`
- Với API key chuẩn lấy từ Google AI Studio, các model ID trên không phải là mã model công khai tiêu chuẩn trên `v1beta/models` → API trả về **HTTP 404 (`models/... is not found for API version v1beta`)** và không có cơ chế chọn model khả dụng khác.
- **Nghịch lý ở nút Verify:** Hàm [`verifyGeminiByokKey`](file:///home/antigravity/ViviGpt/core/llm/src/main/kotlin/com/nexo/vivigpt/core/llm/ViviAiGateway.kt#L475-L491) gọi `GET /v1beta/models` rồi **chỉ đếm `models.size`** để báo "thành công", hoàn toàn **không kiểm tra** xem model đang chọn có thực sự nằm trong danh sách trả về hay không, và cũng không lưu danh sách đó để cho người dùng chọn. Do đó, người dùng thấy Verify báo xanh nhưng gửi tin nhắn vẫn lỗi.

#### 2. Xử lý `thinkingConfig` và phân loại lỗi còn cứng nhắc
- [`ThinkingSpecs.kt`](file:///home/antigravity/ViviGpt/core/common/src/main/kotlin/com/nexo/vivigpt/core/common/ThinkingSpecs.kt#L107-L110) chọn API `thinkingLevel` bằng chuỗi cứng (`"gemini-3"`, `"gemini-4"`, `"hydrogen"`, `"helium"`). Với các model khác hoặc model không hỗ trợ thinking, request lần đầu gửi sai tham số `thinkingConfig` → bị `HTTP 400`, buộc phải retry.
- [`GeminiByokGateway.kt`](file:///home/antigravity/ViviGpt/core/llm/src/main/kotlin/com/nexo/vivigpt/core/llm/GeminiByokGateway.kt#L172-L214) chỉ gom hầu hết lỗi vào `AiGatewayException.ErrorCode.NETWORK_OR_API`:
  - Không phân biệt rõ: `INVALID_API_KEY` (401/403), `MODEL_NOT_FOUND` (404), `QUOTA_EXCEEDED` (429), `LOCATION_UNSUPPORTED` (400/403), `SAFETY_BLOCKED`.
  - Khi 404 xảy ra, **không tự fallback** sang model hợp lệ mà throw luôn.
  - Khi 403 xảy ra với **1 key**, không hướng dẫn rõ nguyên nhân (key sai, chưa bật Generative Language API, hay giới hạn billing/referrer/region).

#### 3. Bug UI & quản lý API Key trong `ProvidersScreen.kt`
- [`ProvidersScreen.kt`](file:///home/antigravity/ViviGpt/feature/settings/impl/src/main/kotlin/com/nexo/vivigpt/feature/settings/impl/ProvidersScreen.kt#L278) đặt `singleLine = true` cho ô nhập API Key, trong khi [`SseStreamHelpers.parsePooledKeys`](file:///home/antigravity/ViviGpt/core/llm/src/main/kotlin/com/nexo/vivigpt/core/llm/SseStreamHelpers.kt#L211-L218) hỗ trợ **nhiều key cách nhau bởi dấu phẩy hoặc xuống dòng (`\n`)** → dán nhiều key theo dòng bị hỏng định dạng.
- Không có **ô nhập Model ID tùy chỉnh (Custom Model ID)** và không có nút **Tải danh sách model thực tế từ API Key**.
- Ghi DataStore `SaveGeminiByokKey` ngay trong `onValueChange` trên từng phím gõ (chưa debounce).
- [`verifyGeminiByokKey`](file:///home/antigravity/ViviGpt/core/llm/src/main/kotlin/com/nexo/vivigpt/core/llm/ViviAiGateway.kt#L477) chỉ kiểm tra **key đầu tiên** trong pool, không báo sức khỏe từng key.
- Cờ `geminiByokEnabled` tồn tại trong model/DataStore nhưng [`executeSingleProviderStream`](file:///home/antigravity/ViviGpt/core/llm/src/main/kotlin/com/nexo/vivigpt/core/llm/ViviAiGateway.kt#L257-L269) không kiểm tra cờ này.

#### 4. Tiểu tiết định dạng payload có thể gây lỗi biên
- [`GeminiByokGateway.kt`](file:///home/antigravity/ViviGpt/core/llm/src/main/kotlin/com/nexo/vivigpt/core/llm/GeminiByokGateway.kt#L66): `cleanHistory.takeLast(18)` cắt mù không đảm bảo tin nhắn đầu tiên sau khi cắt phải có `role = "user"`.
- Khi gửi chỉ có ảnh (prompt rỗng), code vẫn thêm part `{"text": ""}`.
- Trộn lẫn snake_case (`inline_data`, `mime_type`) với camelCase (`systemInstruction`, `generationConfig`, `thinkingConfig`). Nên chuẩn hóa 100% camelCase (`inlineData`, `mimeType`).
- Chưa đọc `groundingMetadata` trong SSE stream và chưa hỗ trợ `thoughtSignature` cho multi-turn tool/thinking.

---

### 6.2. Đề xuất nâng cấp toàn diện Gemini BYOK

| Hạng mục | Giải pháp đề xuất | Giá trị mang lại |
| :--- | :--- | :--- |
| **1. Dynamic Model Discovery (`ListModels`)** | Khi Verify API Key, gọi `GET /v1beta/models` (có xử lý `nextPageToken`), **lọc những model có `supportedGenerationMethods` chứa `"generateContent"`**, cache vào DataStore/Room và đổ trực tiếp vào `ProvidersScreen` + `ModelPicker`. Giữ thêm **ô nhập Custom Model ID** để người dùng gõ model preview mới bất kỳ. | **Triệt tiêu hoàn toàn lỗi 404** khi Google đổi tên/ra mắt model mới. |
| **2. Verify thật & kiểm tra toàn bộ Key Pool** | Nâng cấp `verifyGeminiByokKey`: kiểm tra **từng key** trong pool (trả trạng thái riêng: Hợp lệ / Lỗi key / Hết quota / Lỗi mạng) và thực hiện 1 ping kiểm chứng nhẹ `supportedGenerationMethods` + thông báo rõ nếu model đang chọn không nằm trong danh sách khả dụng của key. | Không còn tình trạng "Verify xanh nhưng chat lỗi". |
| **3. Tự động sửa lỗi & phân loại Error Code rõ ràng** | Thêm các mã lỗi riêng trong `AiGatewayException`: `INVALID_API_KEY`, `MODEL_NOT_FOUND`, `QUOTA_EXCEEDED`, `SAFETY_BLOCKED`, `LOCATION_BLOCKED`. Khi gặp `404` và người dùng bật Auto-fallback, gợi ý/chuyển ngay sang model hợp lệ gần nhất trong danh sách đã fetch. | Dễ chẩn đoán, tự phục hồi mượt như ChatGPT. |
| **4. Chuẩn hóa Payload & `thinkingConfig`** | Thống nhất JSON camelCase (`inlineData`, `mimeType`); đảm bảo `contents` sau `takeLast(...)` luôn bắt đầu bằng `user`; bỏ part `text` nếu prompt rỗng; dựa vào metadata/capability của model (hoặc bảng rule mới) để quyết định `thinkingLevel` vs `thinkingBudget` vs bỏ `thinkingConfig` hoàn toàn. | Hết lỗi 400 do lệch tham số giữa các thế hệ Gemini. |
| **5. UX Key Pool chuyên nghiệp** | Đổi ô API Key sang multiline (hoặc danh sách thẻ từng key + nút thêm/xóa/bật/tắt + nút Paste), debounce lưu key, hiển thị quota/lần dùng gần nhất/trạng thái cooldown cho từng key, và đồng bộ `geminiByokEnabled` với `executeSingleProviderStream`. | Quản lý nhiều key an toàn, trực quan, không mất key khi dán. |
| **6. Khai thác đầy đủ năng lực Gemini Developer API** | Bổ sung tùy chọn theo phiên/model: **Google Search Grounding** (`tools: [{ googleSearch: {} }]`) + đọc `groundingMetadata` thành citation inline; **Function Calling / Structured Outputs** để gọi trực tiếp `render_ui_block` cho GenUI v2; **Generation Config** (`temperature`, `topP`, `maxOutputTokens`, `safetySettings`); **Files API** cho PDF/Audio/Video dài; **Explicit Context Caching** để giảm mạnh chi phí chat dài. | Biến Gemini BYOK thành backend mạnh nhất của ViviGpt. |
| **7. Chẩn đoán nhanh trong màn hình Providers** | Thêm nút **"Gửi tin test (Ping)"** và mục **"Chi tiết kỹ thuật"** hiển thị HTTP code, endpoint, model ID thực tế đã gửi và thông điệp lỗi gốc (đã che API key). | Người dùng và dev tìm ra lỗi trong 5 giây. |

### 6.3. Thứ tự ưu tiên sửa (khi bắt tay vào code)
1. **Ngay lập tức:** Dynamic `ListModels` + lọc `generateContent` + Custom Model ID + sửa `verifyGeminiByokKey` báo đúng danh sách model khả dụng.
2. **Tiếp theo:** Chuẩn hóa payload camelCase, đảm bảo history bắt đầu bằng `user`, bỏ `text: ""`, cập nhật phân loại lỗi & `thinkingConfig` an toàn.
3. **Nâng cao:** Key Pool UI (đa thẻ + trạng thái từng key), đồng bộ `geminiByokEnabled`, Google Search Grounding + `groundingMetadata`, Structured Outputs cho GenUI v2, Files API & Context Caching.
