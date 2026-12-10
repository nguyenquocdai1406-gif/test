# PopUp AI Friend

Ứng dụng Android riêng hỗ trợ tạo câu trả lời gợi ý cho nội dung đang hiển thị trong PopUp. Người dùng luôn kiểm tra, sửa và tự gửi tin nhắn.

## Tính năng trong bản thử nghiệm
- AccessibilityService đọc các nội dung mà giao diện PopUp cung cấp cho Android Accessibility.
- Gửi đoạn hội thoại đọc được tới Gemini để tạo một câu trả lời tiếng Việt tự nhiên.
- Người dùng có thể sửa, nghe bằng Text-to-Speech hoặc sao chép câu trả lời.
- Nhận giọng nói tiếng Việt khi người dùng chủ động bấm nút micro.
- Không có chức năng tự động gửi tin nhắn.

## Giới hạn quan trọng
- Đây là ứng dụng đồng hành riêng, không phải bản sửa đổi của PopUp.
- Package PopUp cấu hình mặc định: `cn.gem.android` (cần xác nhận lại trên thiết bị nếu không nhận nội dung).
- Accessibility chỉ đọc được nội dung mà PopUp công khai trong cây giao diện trợ năng. Không đảm bảo đọc được mọi phòng chat.
- Không thu âm voice room hoặc âm thanh nội bộ của PopUp.
- Cần Gemini API key do người dùng tự nhập. Không nhúng API key vào APK.
- Chưa được kiểm thử thực tế trên điện thoại PopUp phiên bản 1.1.82.1.

## Tạo APK tự động bằng GitHub Actions
1. Mở repository và vào tab **Actions**.
2. Chọn **Build PopUp AI Friend APK**.
3. Nhấn **Run workflow** (hoặc đợi workflow tự chạy sau khi push).
4. Mở lần chạy thành công, tải artifact **PopUp-AI-Friend-debug-APK**. Bên trong có `app-debug.apk`.

Workflow dùng Java 17 và Gradle 8.9. APK chưa được biên dịch hoặc kiểm thử trên thiết bị cho đến khi workflow chạy thành công.

## Cấu hình khi cài
1. Mở PopUp AI Friend.
2. Nhập Gemini API key, giữ model mặc định `gemini-2.5-flash-lite`, package `cn.gem.android`.
3. Lưu cấu hình.
4. Bật quyền Trợ năng cho PopUp AI Friend.
5. Mở PopUp, vào phòng chat rồi quay lại app AI và bấm **Lấy nội dung mới nhất**.
6. Bấm **Tạo câu trả lời gợi ý bằng AI**. Kiểm tra/sửa rồi sao chép để tự gửi trong PopUp.

## Build cục bộ
Yêu cầu JDK 17, Android SDK Platform 35 và Gradle 8.9:
```bash
gradle --no-daemon assembleDebug
```
APK đầu ra: `app/build/outputs/apk/debug/app-debug.apk`.
