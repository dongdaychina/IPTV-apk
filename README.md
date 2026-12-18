# IPTV Player (Android TV + Điện thoại Android)

Ứng dụng phát IPTV dùng chung một mã nguồn cho cả TV Android (điều khiển bằng remote) và điện thoại Android (cảm ứng).
Ứng dụng **chỉ là trình phát**: không kèm sẵn kênh nào. Hãy dùng danh sách M3U/M3U8 của bạn hoặc nguồn bạn có quyền xem.

## Tính năng
- **Nhiều danh sách phát**: thêm / sửa / xóa / chuyển đổi (biểu tượng thư viện ở góc trên). Mỗi danh sách có tên, link (hoặc file .m3u) và link EPG riêng. Danh sách cũ từ bản trước được tự chuyển sang.
- **EPG (XMLTV)**: nhập link EPG (hỗ trợ `.xml` và `.xml.gz`) hoặc để trống để tự dùng `url-tvg` / `x-tvg-url` trong dòng `#EXTM3U`.
  - Thẻ kênh hiện chương trình **đang chiếu** + thanh tiến độ.
  - Khi xem: tiêu đề hiện đang chiếu / kế tiếp, nút đồng hồ mở **lịch phát sóng** của kênh.
  - Khớp kênh theo `tvg-id`, nếu không có thì theo tên kênh. EPG được cache 6 giờ.
- Nạp danh sách từ link M3U/M3U8 hoặc file trong máy; nhóm theo `group-title`, logo `tvg-logo`, tìm kiếm
- **Yêu thích**: nhấn giữ (OK giữ lâu trên remote) vào kênh, hoặc bấm ★ khi đang xem
- Phát HLS, DASH, TS/MP4 qua Media3 ExoPlayer; tự thử lại khi lỗi live window
- Đổi kênh: nút ⏮ ⏭, phím **CH+/CH-** hoặc **Page Up/Down** trên remote
- Cache danh sách gần nhất, dùng lại khi mất mạng

## Build APK

**Cách 1 – trên máy bạn** (cần JDK 17 + Android SDK, ví dụ qua Android Studio):
```
./gradlew assembleDebug
```
APK nằm ở `app/build/outputs/apk/debug/app-debug.apk`. Hoặc dùng Android Studio: `Build > Build APK(s)`.

**Cách 2 – GitHub Actions** (không cần cài gì): đưa thư mục này lên một repo GitHub, vào tab *Actions* → *Build APK* → *Run workflow*.
Khi xong, tải file `IPTVPlayer-debug-apk` ở phần Artifacts.

## Cài lên điện thoại / TV
- Điện thoại: chép APK vào máy, mở và cho phép cài từ nguồn không xác định.
- TV: `adb connect <IP-TV>:5555` rồi `adb install -r app-debug.apk`, hoặc dùng ứng dụng gửi file (Send Files to TV).

APK debug đã ký bằng khóa debug nên cài được ngay. Nếu muốn đưa lên Google Play cần tạo bản release có keystore riêng.

## Cấu trúc
```
app/src/main/java/vn/iptv/player/
  MainActivity.kt        Activity, nhận diện TV, phím CH+/CH-
  Screens.kt             Danh sách kênh, quản lý danh sách phát, lịch phát sóng
  PlayerScreen.kt        Màn hình phát (ExoPlayer)
  MainViewModel.kt       Trạng thái, lọc, yêu thích, đổi kênh, EPG
  PlaylistRepository.kt  Lưu nhiều danh sách, tải/cache M3U và EPG
  M3uParser.kt           Phân tích M3U
  Epg.kt                 Phân tích XMLTV, khớp kênh, đang chiếu/kế tiếp
  Playlist.kt            Mô hình dữ liệu
```
