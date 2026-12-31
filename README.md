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

#### Cài đè như bản cập nhật (không cần gỡ bản cũ)
Android yêu cầu 2 điều kiện để cho phép cài đè bản mới lên bản cũ: **cùng chữ ký (keystore)** và **`versionCode` lớn hơn**.
- Workflow đã tự động tăng `versionCode` (`100 + số lần chạy`) và `versionName` (`1.0.<số lần chạy>`) sau mỗi lần build.
- Để giữ **cùng 1 chữ ký cố định** cho mọi lần build (bao gồm trùng khớp với bản build từ AI Studio), vào **GitHub Repo → Settings → Secrets and variables → Actions → New repository secret** và thêm:
  - Name: `DEBUG_KEYSTORE_BASE64`
  - Value: toàn bộ nội dung file `debug.keystore.base64` trong máy bạn (hoặc tạo 1 file `debug.keystore` duy nhất với `alias=androiddebugkey`, `storepass=android`, `keypass=android` rồi mã hóa base64).
- *(Lưu ý)*: Nếu bản cũ trên điện thoại trước đó được ký bằng 1 keystore ngẫu nhiên khác, bạn chỉ cần gỡ bản cũ **đúng 1 lần đầu** khi chuyển sang bản dùng `DEBUG_KEYSTORE_BASE64`; từ các bản update sau sẽ cài đè trực tiếp và giữ nguyên dữ liệu.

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
