# uifix.md: Rà soát lỗi UI dự án ViviGpt

- Nguồn: `vivigpt-dec-27-2026-11-26-20-am.zip`
- Ngày rà soát: 27/12/2026
- Phạm vi UI: `core/designsystem`, `feature/chat/impl`, `feature/settings/impl`, `feature/localmodel/impl`, `feature/web/impl`, và `app` (`AppNavHost.kt`, `AppDrawer.kt`, `ShareToChatSheet.kt`, `MainActivity.kt`).
- Bỏ qua: thư mục `aistudio` và các file `.md` phụ.
- Cách rà soát: quét tự động các mẫu lỗi Compose (khóa `items`, `LaunchedEffect`, `remember`, `contentDescription`, kích thước vùng chạm, inset, tài nguyên chuỗi) rồi đọc thủ công các đoạn liên quan.
- Mức độ:
  - **Cao**: không build được hoặc chức năng chính hỏng.
  - **Trung bình**: trải nghiệm sai hoặc dễ mất dữ liệu người dùng.
  - **Thấp**: khả dụng, hiệu năng nhẹ, hoặc cần kiểm tra trên thiết bị thật.

---

## 1. Bảng tóm tắt

| ID | Mức | Vấn đề | File chính |
|----|-----|--------|-----------|
| U1 | Cao | 12 khóa `R.string.quota_*` không tồn tại, module chat không build được | `feature/chat/impl/ChatQuotaSheet.kt` |
| U2 | Trung bình | Xóa phiên chat, xóa bộ nhớ, xóa/clear fallback không có xác nhận | `AppDrawer.kt`, `MemoryScreen.kt`, `ProvidersScreen.kt` |
| U3 | Trung bình | Tìm kiếm drawer hiển thị kết quả cũ khi gõ, và truy vấn lại mỗi lần danh sách phiên đổi | `app/AppDrawer.kt` |
| U4 | Trung bình | Ô API key che hoàn toàn, không có nút hiện/ẩn, bàn phím có autocorrect | `ProvidersScreen.kt` |
| U5 | Thấp | Điều hướng không chống đẩy trùng màn hình khi chạm nhanh | `AppNavHost.kt`, `ChatScreen.kt` |
| U6 | Thấp | Hiệu ứng gõ chữ (`rememberPacedResponseText`) gọi composable có điều kiện và ghi state trong composition, mất tiến trình khi cuộn | `ChatStreamPacer.kt` |
| U7 | Thấp | Chạm-giữ nút gửi có thể dừng câu trả lời đang sinh mà không hỏi | `ChatComposerLayoutAndVoice.kt` |
| U8 | Thấp | Cuộn đến cuối bằng `scrollOffset = 1_000_000` (hack) | `ChatScreen.kt` |
| U9 | Thấp | Có thể bị khoảng trống thừa khi bàn phím mở do `navigationBarsPadding()` và `imePadding()` cùng dùng | `ChatComposerAndSheets.kt`, `ChatOverlaySheets.kt` |
| U10 | Thấp | Chuỗi tiếng Anh hardcode, thiếu bản dịch `app_name` cho tiếng Việt | `ProvidersScreen.kt`, `values-vi/strings.xml` |
| U11 | Thấp | Icon thiếu mô tả cho trợ năng (TalkBack) | `ChatComposerLayoutAndVoice.kt` |
| U12 | Thấp | Tìm trong chat so khớp trên markdown thô (có `**`, backtick) | `ChatScreen.kt` |

---

## 2. Chi tiết

### U1. Thiếu tài nguyên chuỗi làm module chat không build được (Cao)
- **File**: `feature/chat/impl/src/main/kotlin/com/nexo/vivigpt/feature/chat/impl/ChatQuotaSheet.kt`
- **Vấn đề**: File dùng `R.string` từ `com.nexo.vivigpt.core.designsystem.R` (dòng 55) với 12 khóa không được định nghĩa ở bất kỳ `strings.xml` nào, cả `values/` lẫn `values-vi/`:
  - `quota_chip_tokens` (dòng 112), `quota_chip_cache` (123), `quota_chip_compacted` (148)
  - `quota_sheet_title` (220), `quota_sheet_input` (239), `quota_sheet_output` (245), `quota_sheet_cached` (251), `quota_sheet_savings` (275)
  - `quota_saver_title` (322), `quota_saver_desc` (327), `quota_sheet_summary_title` (351), `quota_sheet_compact_btn` (390)
- **Tác động**: Kotlin báo `Unresolved reference`, nên APK không build được. CI sẽ thất bại ở bước `assembleRelease`.
- **Xác nhận**: Đã tìm trên toàn bộ dự án (ngoại trừ `aistudio`): chỉ có tham chiếu trong `ChatQuotaSheet.kt`, không có định nghĩa.
- **Cách sửa**: Thêm 12 khóa vào `core/designsystem/src/main/res/values/strings.xml` và bản tiếng Việt vào `values-vi/strings.xml`. Ví dụ `quota_chip_tokens` có tham số `%1$s` vì được gọi với `totalText`, và `quota_chip_cache` có tham số `%1$s` cho `cachePct`. Cần đọc lại từng chỗ gọi để đặt đúng số tham số.

### U2. Thao tác xóa không có xác nhận (Trung bình)
- **File**:
  - `app/src/main/java/com/example/AppDrawer.kt`: menu của từng phiên chat gọi `onDelete = { onDeleteSession(session.id) }` (khoảng dòng 354, 388), và hàm menu gọi `onDelete()` trực tiếp (khoảng dòng 660).
  - `feature/settings/impl/.../MemoryScreen.kt`: `IconButton(onClick = onDelete)` (khoảng dòng 625) xóa một mục bộ nhớ ngay.
  - `feature/settings/impl/.../ProvidersScreen.kt`: xóa một fallback (dòng 570) và xóa tất cả fallback `ClearFallbackTargets` (dòng 607) không hỏi.
- **Vấn đề**: Xóa một cuộc trò chuyện (kèm toàn bộ tin nhắn) hoặc xóa một mục bộ nhớ chỉ cần một lần chạm, không có hộp thoại và không hoàn tác. Trong khi đó, xóa một tin nhắn trong `ChatMessagesAndRichCard.kt` đã có `confirmDeleteDialog`, nên hành vi không nhất quán.
- **Cách sửa**: Thêm `AlertDialog` xác nhận cho xóa phiên và xóa bộ nhớ. Với xóa tất cả fallback, nên xác nhận hoặc có nút hoàn tác qua Snackbar.

### U3. Tìm kiếm drawer hiển thị kết quả cũ và truy vấn lại quá nhiều (Trung bình)
- **File**: `app/src/main/java/com/example/AppDrawer.kt`, `LaunchedEffect(searchQuery, sessions, onSearchSessions)` (dòng 119-127) và `visibleSessions` (dòng 129-139).
- **Vấn đề**:
  1. `ftsMatches` chỉ được đặt lại khi ô tìm kiếm rỗng. Khi người dùng gõ thêm, `visibleSessions` vẫn dùng kết quả của truy vấn trước trong 180ms debounce và thời gian truy vấn DB. Danh sách hiển thị không khớp với nội dung ô tìm kiếm.
  2. Effect có khóa `sessions`. Mỗi lần danh sách phiên thay đổi (ví dụ khi tin nhắn được lưu và `preview` cập nhật), truy vấn DB lại được chạy, kể cả khi người dùng không gõ gì.
- **Liên quan**: Do lỗi C2 trong `canfixloi.md` (FTS không được đồng bộ), kết quả tìm kiếm nội dung hiện chỉ khớp tiêu đề và preview.
- **Cách sửa**: Đặt `ftsMatches = null` ngay khi `searchQuery` thay đổi. Tách khóa effect chỉ theo `searchQuery`, dùng `snapshotFlow` hoặc `debounce`, và không để `sessions` là khóa.

### U4. Ô API key không có nút hiện/ẩn và có thể bị bàn phím học (Trung bình)
- **File**: `feature/settings/impl/.../ProvidersScreen.kt`, khoảng dòng 686-694.
- **Vấn đề**:
  - Ô nhập key dùng `PasswordVisualTransformation()` nhưng không có nút hiện/ẩn, nên người dùng không kiểm tra được đã dán đúng key chưa.
  - Không có `KeyboardOptions` tắt autocorrect và gợi ý từ. Bàn phím có thể lưu key vào từ điển học của người dùng.
  - Cùng mẫu này cũng xuất hiện ở `WebAndVoiceSettingsScreen.kt` (dòng 195, 313).
- **Cách sửa**: Thêm `trailingIcon` nút hiện/ẩn (bật/tắt `visualTransformation`), và đặt `KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password)`.

### U5. Điều hướng có thể đẩy trùng màn hình khi chạm nhanh (Thấp)
- **File**:
  - `app/src/main/java/com/example/AppNavHost.kt`: `navController.navigate(LocalModelsRoute)` (dòng 48), `navigate(ProvidersRoute)` (dòng 49, 95), và các `navigate` ở dòng 96-100 đều không có `launchSingleTop = true`.
  - `ChatScreen.kt`: `ChatEffect.NavigateToLocalModels` và `NavigateToProviders` (dòng 189-190) gọi trực tiếp các callback này.
- **Vấn đề**: Chạm hai lần liên tiếp có thể đẩy hai bản sao cùng màn hình vào back stack. Nút Back khi đó phải bấm nhiều lần.
- **Cách sửa**: Thêm `navOptions { launchSingleTop = true }` hoặc helper `navigateSingleTop(route)` dùng chung cho mọi điều hướng.

### U6. Hiệu ứng gõ chữ gọi composable có điều kiện và ghi state trong composition (Thấp)
- **File**: `feature/chat/impl/.../ChatStreamPacer.kt`, hàm `rememberPacedResponseText` (dòng 27-42).
- **Vấn đề**:
  1. `if (!live) return target` (dòng 28) và `if (!animationsOn) return target` (dòng 37) đều nằm trước `remember(context)` và `remember { mutableIntStateOf(0) }`. Số lượng nhóm composable thay đổi khi `live` đổi, nên slot của `remember` và `LaunchedEffect` bị lệch.
  2. `revealed.intValue = clamped` (dòng 42) ghi state trong lúc composition, có thể gây recomposition thừa.
  3. `revealed` nằm trong `remember` không có khóa theo message. Khi item bị LazyColumn tái sử dụng hoặc cuộn ra khỏi màn hình rồi quay lại, tiến trình gõ chữ bị đặt lại và tin đang stream chạy lại từ đầu.
- **Cách sửa**: Đưa tất cả `remember` và `LaunchedEffect` lên trước các `return`, và thêm `key(message.id)` ở nơi gọi. Chỉ ghi state trong callback, không ghi trong composition.

### U7. Chạm-giữ nút gửi có thể dừng câu trả lời đang sinh (Thấp)
- **File**: `feature/chat/impl/.../ChatComposerLayoutAndVoice.kt`, `combinedClickable` của nút gửi (dòng 796-815) và menu steering (dòng 860-878).
- **Vấn đề**: Khi đang sinh và đã có chữ trong composer, chạm-giữ mở menu. Tùy chọn "gửi và dừng" (`SteeringMode.AH_AUTO`) gọi `stopGeneration()` ngay, không hỏi. Người dùng dễ chạm nhầm và mất luồng trả lời đang chạy.
- **Cách sửa**: Hiển thị mô tả hành vi rõ hơn trong menu, hoặc thêm xác nhận khi lựa chọn sẽ dừng câu trả lời đang sinh.

### U8. Cuộn đến cuối bằng offset cố định 1.000.000 (Thấp)
- **File**: `feature/chat/impl/.../ChatScreen.kt`, dòng 238 và 246: `listState.scrollToItem(state.messages.lastIndex, scrollOffset = 1_000_000)`.
- **Vấn đề**: Đây là cách làm gián tiếp: offset rất lớn được LazyColumn kẹp về cuối. Hoạt động trong thực tế nhưng khó hiểu và phụ thuộc vào cách LazyColumn kẹp giá trị.
- **Cách sửa**: Dùng `scrollToItem(lastIndex)` kèm `scrollBy` tới cuối item, hoặc tính offset từ `layoutInfo`.

### U9. Có thể có khoảng trống thừa khi bàn phím mở (Thấp, cần kiểm tra trên máy)
- **File**:
  - `ChatComposerAndSheets.kt`, dòng 203-205: `windowInsetsPadding(safeDrawing horizontal).navigationBarsPadding().imePadding()`.
  - `ChatOverlaySheets.kt`, dòng 130-131: `navigationBarsPadding().imePadding()`.
- **Vấn đề**: Khi bàn phím mở, `imePadding()` đã bao gồm vùng thanh điều hướng, nên `navigationBarsPadding()` có thể cộng thêm một khoảng trống. Không thể xác nhận bằng cách đọc code; cần kiểm tra trên thiết bị có thanh điều hướng 3 nút và gesture.
- **Cách sửa**: Thử bỏ `navigationBarsPadding()` khi `WindowInsets.isImeVisible` là true, hoặc dùng `Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))`.

### U10. Chuỗi hardcode và thiếu bản dịch (Thấp)
- **File**:
  - `ProvidersScreen.kt`, dòng 696: `Text("Anthropic API (/v1/messages)", ...)` không qua `stringResource`.
  - `core/designsystem/src/main/res/values-vi/strings.xml`: thiếu bản dịch `app_name` (có trong `app/src/main/res/values/strings.xml`). Đây chỉ là tên app, nên có thể giữ nguyên là "ViviGpt".
- **Cách sửa**: Đưa chuỗi ở `ProvidersScreen.kt` vào `strings.xml` (kèm bản tiếng Việt). Nếu muốn, thêm `values-vi/strings.xml` ở module `app` để đồng bộ.

### U11. Icon thiếu mô tả trợ năng (Thấp)
- **File**: `feature/chat/impl/.../ChatComposerLayoutAndVoice.kt`, dòng 872 và 900 (hai `Icon` trong menu steering, không có `contentDescription`).
- **Tác động**: TalkBack không đọc được nội dung icon. Đây là hai icon trang trí đi kèm chữ, nên ảnh hưởng thấp, nhưng nên đặt `contentDescription = null` một cách tường minh hoặc gắn `semantics` cho cả hàng.
- **Ghi chú**: Quét tự động còn có 163 chỗ dùng `contentDescription = null`. Hầu hết là icon trang trí cạnh chữ, nên không báo riêng. Nên rà lại các `IconButton` không có nhãn.

### U12. Tìm trong chat so khớp trên markdown thô (Thấp)
- **File**: `ChatScreen.kt`, dòng 196-201: `state.messages[it].text.contains(findNeedle, ignoreCase = true)`.
- **Vấn đề**: Văn bản so khớp là markdown gốc, gồm cả ký hiệu `**`, backtick, và tiêu đề `#`. Người dùng tìm một từ có thể không thấy kết quả nếu từ đó nằm trong cú pháp markdown, hoặc tìm `**` lại khớp ngoài ý muốn. Số lượng "kết quả" cũng không khớp với những gì hiển thị.
- **Cách sửa**: Loại bỏ ký hiệu markdown trước khi so khớp, hoặc so khớp trên văn bản đã được render.

---

## 3. Điểm đã kiểm tra và KHÔNG phải lỗi

- **Khóa `items` trong `LocalModelsScreen.kt`** (dòng 364-378): có `key`. Quét đa dòng xác nhận điều này, và kết quả quét một dòng trước đó là sai.
- **Vùng chạm**: không có `IconButton` nào được đặt kích thước dưới 48dp.
- **Xử lý inset**: các màn hình chính dùng `contentWindowInsets = WindowInsets(0)` kết hợp `windowInsetsPadding`/`statusBarsPadding` đúng chỗ. Header dùng `safeDrawing` phía trên.
- **Đồng bộ composer**: `ComposerTextChanged` cập nhật `_uiState` đồng bộ (không dùng `launch`), nên không gây nhảy con trỏ hay mất ký tự khi gõ nhanh.
- **Parse markdown**: `parseRichMessage` và `parseMarkdownBlocks` được bọc trong `remember(displayText, isStreaming)`, nên không parse lại mỗi lần recomposition không cần thiết.
- **Ô nhập composer**: `keyboardOptions` đặt viết hoa câu, không có lỗi cấu hình.
- **Gửi / dừng / giọng nói**: `active`, `showStopOnly`, `isVoiceLocked` được tính rõ ràng, không có nhánh nút chết.
- **Trạng thái nút Back**: các màn hình con đều có `BackHandler` gọi `popBackStack`.
- **Xóa tin nhắn**: có `confirmDeleteDialog` (xem U2 để so sánh với các thao tác khác).
- **Hàm `rememberSaveable`** trong `ShareToChatSheet`, `ChatRunTipBanner`, `StatsScreen`, `ChatRichBlocks`: giữ được trạng thái khi xoay màn hình.

---

## 4. Phạm vi chưa rà soát sâu

Các phần sau chỉ quét tự động hoặc đọc lướt, nên vẫn có thể còn lỗi:
- `ChatHeaderAndEmptyState.kt` (952 dòng), `ChatMessagesAndRichCard.kt` (851 dòng, mới đọc phần đầu), `ChatRichBlocks.kt`, `ChatEnhancements.kt`, `ChatOverlaySheets.kt` (phần lớn), `ChatActivityStatusAndThinking.kt`, `ChatImageViewerAndActions.kt`, `ChatSourcesLibrarySheet.kt`, `ChatContextPanelSheet.kt`, `ChatQuotaSheet.kt` (ngoài U1), `ChatDialogsAndAgents.kt`, `ChatRunTipBanner.kt`.
- `feature/settings/impl`: `SettingsScreen.kt`, `StatsScreen.kt`, `AppearanceAndLanguageScreen.kt`, `MemoryMapDialog.kt`.
- `feature/localmodel/impl/LocalModelsScreen.kt`: phần tải xuống và hiển thị tiến trình.
- `core/designsystem`: `ViviComponents.kt` (360 dòng), `ViviTheme.kt`, `ViviColors.kt`, `ViviType.kt`. Chưa kiểm tra độ tương phản màu ở dark mode và chế độ glass, vì cần render thật.
- Chưa kiểm tra bằng TalkBack, cỡ chữ lớn, hoặc các ngôn ngữ dài hơn tiếng Việt/Anh.

---

## 5. Thứ tự ưu tiên sửa

1. **U1**: sửa ngay, nếu không build sẽ thất bại.
2. **U2, U4**: an toàn dữ liệu và trải nghiệm nhập key.
3. **U3, U5**: tìm kiếm drawer và điều hướng.
4. **U6, U7, U9**: hiệu năng và thao tác dễ chạm nhầm.
5. Các mục Thấp còn lại.

Sau khi sửa U1, nên chạy `./gradlew :feature:chat:impl:compileDebugKotlin` để xác nhận không còn lỗi tham chiếu tài nguyên.
