# HD Player (Android)

Trình phát video & nhạc đa định dạng cho Android (Kotlin + Jetpack Compose + Media3 + FFmpeg `nextlib-media3ext`).

## Tính năng chính
- **Phát đa định dạng Video & Nhạc** nhờ nhân giải mã phần cứng kết hợp bộ codec phần mềm **FFmpeg (`libavcodec`, `libavformat`, `libswscale`, `libswresample`, `libass`)**:
  - Video: MP4, MKV, WebM, AVI, DivX/Xvid, FLV, MOV, 3GP, TS, M2TS/MTS, MPG/MPEG/VOB, WMV/ASF, RM/RMVB, OGV/OGM, MXF, DV, SWF, BIK, WTV, H.264/HEVC/AV1/VP9/MPEG-2...
  - Nhạc: MP3, FLAC, M4A, ALAC, AAC, WAV, OGG, Opus, WMA, AMR, AIFF, MKA, AC3, E-AC3, DTS, TrueHD, APE, WavPack, DSF, CAF, MIDI...
  - Streaming: HLS (`.m3u8`), DASH (`.mpd`), SmoothStreaming (`.ism`), RTSP.
- **Tự động nhận diện định dạng thật** bằng magic-bytes khi tệp bị đổi sai đuôi và tự động chuyển sang FFmpeg khi gặp lỗi giải mã hoặc đóng gói.
- **Nghe nhạc khi tắt màn hình** có thể bật/tắt ngay trên màn hình phát nhạc, bảng tùy chọn hoặc trong Cài đặt.
- **Phụ đề & Dịch Offline** (ML Kit On-Device), mạng LAN (SMB / DLNA / WebDAV / HTTP) hỗ trợ sao chép về thiết bị, PiP, làm nét & mịn video.

## Đẩy dự án lên GitHub
Mở terminal tại thư mục dự án và chạy:

```bash
git init
git add .
git commit -m "Initial commit: HD Player with FFmpeg codecs"
git branch -M main
git remote add origin https://github.com/<tai-khoan>/<ten-repo>.git
git push -u origin main
```

> Lưu ý: Các tệp bí mật và keystore (`debug.keystore`, `debug.keystore.base64`, `*.jks`, `.env`) đã được đưa vào `.gitignore` để không bị đẩy lên GitHub.

## Đóng gói & Cài đặt APK

### Cách 1: Tự động qua GitHub Actions
Sau khi đẩy code lên GitHub:
1. Vào tab **Actions** trên repo GitHub.
2. Chọn lần chạy mới nhất của **Build Android APK**.
3. Tải file **HD-Player-debug-apks** về và cài đặt file APK phù hợp (`arm64-v8a` cho hầu hết điện thoại hiện nay, hoặc `armeabi-v7a` cho máy 32-bit cũ).

#### Cài đè như bản cập nhật (tự động, không cần cấu hình Secrets)
- Workflow đã tự động tăng `versionCode` (`100 + số lần chạy`) và `versionName` (`1.0.<số lần chạy>`) sau mỗi lần build.
- Workflow tự động lưu và dùng lại cùng một `debug.keystore` qua **GitHub Actions cache**, nên bạn không cần nhập Secrets thủ công mà vẫn cài đè các bản cập nhật từ GitHub lên nhau dễ dàng. *(Lưu ý: nếu hơn 7 ngày không có lần build nào, GitHub có thể tự xóa cache cũ; nếu muốn giữ cố định vĩnh viễn không bao giờ hết hạn, tùy chọn nâng cao là dán nội dung chuỗi base64 bên trong file `debug.keystore.base64` vào Secret `DEBUG_KEYSTORE_BASE64`.)*
- Lần đầu tiên chuyển sang dùng khóa mới trên điện thoại, bạn chỉ cần gỡ bản cũ **1 lần duy nhất**; từ các bản sau sẽ cài đè trực tiếp và giữ nguyên dữ liệu.

*(Tùy chọn build bản Release đã ký)*: Thêm 3 Secrets trong **Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64`: nội dung base64 của file `.jks`
- `STORE_PASSWORD`: mật khẩu keystore
- `KEY_PASSWORD`: mật khẩu khóa (key alias: `upload`)

### Cách 2: Build trực tiếp trên máy tính
- Bản gọn nhẹ tách riêng cho từng dòng CPU điện thoại (khuyên dùng `arm64-v8a`):
```bash
./gradlew :app:assembleDebug -PsplitAbi=true
```
- Bản gộp chung (điện thoại + giả lập 64-bit):
```bash
./gradlew :app:assembleDebug
```
File APK xuất ra tại: `app/build/outputs/apk/debug/`

Hoặc mở dự án trong **Android Studio → Build → Build Bundle(s) / APK(s) → Build APK(s)**.
