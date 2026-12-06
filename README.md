# OpenCity Mobile

Ứng dụng **Android Kotlin + Jetpack Compose** cho người dân. Đây là client giao diện: đăng nhập bằng Keycloak của [DX-OS Core](https://github.com/HouHackathon-CHP/dxos-core) và gọi API của [OpenCity Backend](https://github.com/HouHackathon-CHP/opencity-backend) qua gateway. Không có backend hoặc Metro riêng trong repo này.

## Chức năng

- Đăng nhập OAuth 2.0 Authorization Code + PKCE bằng AppAuth; phiên được mã hóa với Android Keystore, làm mới token khi cần.
- Tạo phản ánh có ảnh/vị trí tùy chọn, lưu bản nháp trên máy, xem danh sách, chi tiết và tiến trình.
- Xem thông báo tiến độ phản ánh trong app, đánh dấu đã đọc và mở thẳng hồ sơ liên quan.
- Đọc tin/cảnh báo và trả lời khảo sát một lần.
- Đăng ký khung giờ tiếp công dân thử nghiệm, theo dõi trạng thái và hủy yêu cầu của chính mình.
- Gửi phản ánh thủ tục hành chính, xem câu trả lời, yêu cầu làm rõ hoặc kết thúc hồ sơ.
- Xem phản ánh/cảnh báo có tọa độ trên MapLibre Native; lọc phản ánh theo trạng thái.
- Xem danh mục dịch vụ với trạng thái tích hợp thực tế. Các mục chưa có API không mở trang giả.
- Tra cứu đường dây nóng theo tên, đơn vị, khu vực và mở ứng dụng gọi bằng số đã công bố.

App chưa tích hợp dịch vụ chính thức của Hà Nội. Dữ liệu `[DEMO]` chỉ để thử nghiệm.
Thông báo hiện là hộp thư trong app; app tải lại khi mở màn thông báo. Chưa có push notification khi app đang đóng.
Quy trình kiến nghị doanh nghiệp hiện ở cổng web; app Android này chỉ dành cho người dân.

## Mở và chạy trong Android Studio

Project dùng Gradle 8.11.1; trong **Settings → Build, Execution, Deployment → Build Tools → Gradle**, chọn **Gradle JDK 21** (ví dụ Temurin 21). JDK 25 không tương thích với phiên bản Gradle này. `.idea` là cấu hình riêng của máy, không được commit.

1. Mở **thư mục gốc repo `D:\MNM2026\opencity-mobile`** bằng Android Studio. Chọn Gradle project `OpenCity`, cấu hình chạy `app` và Android emulator.
2. Đảm bảo Docker Desktop đã chạy, rồi khởi động backend từ `D:\MNM2026\opencity-backend`:

   ```powershell
   docker compose --env-file ..\dxos-core\.env -f ..\dxos-core\compose.yaml -f compose.stack.yaml up --build -d
   python ..\dxos-core\scripts\smoke.py
   python scripts\smoke_app.py
   ```

3. Kết nối các cổng localhost của máy với emulator (mỗi lần emulator khởi động lại):

   ```powershell
   $adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
   & $adb reverse tcp:8081 tcp:8081
   & $adb reverse tcp:8000 tcp:8000
   ```

4. Bấm **Run ▶** trong Android Studio. App được build và cài trực tiếp; không cần `npm`, `npx`, Expo hoặc Metro. Đăng nhập bằng tài khoản thử `dxos-citizen`; mật khẩu nằm trong `DEMO_CITIZEN_PASSWORD` ở `..\dxos-core\.env`.

Chạy bằng PowerShell cũng được: `./gradlew.bat :app:installDebug`. Android Studio tự tạo `local.properties` chứa đường dẫn SDK. Nếu dùng CLI trước khi mở Android Studio, tạo `local.properties` với `sdk.dir=C:/Users/<user>/AppData/Local/Android/Sdk`.

Nếu Run báo `Requested internal only, but not enough space`, emulator đã thiếu bộ nhớ trong. Hãy tạo một AVD mới trong **Device Manager** và chọn AVD đó để chạy; thao tác này không xóa dữ liệu của AVD cũ.

## Cấu hình

Mặc định bản `debug` gọi `http://localhost:8081` (Keycloak) và `http://127.0.0.1:8000` (gateway) qua `adb reverse`. Giữ URL Keycloak là `localhost`: trang đăng nhập và form của Keycloak phải dùng cùng một hostname để trình duyệt gửi cookie phiên. Có thể ghi đè trong `local.properties`:

```properties
IDENTITY_URL=https://identity.example.org
GATEWAY_URL=https://api.example.org
```

`local.properties` không được commit. Bản `release` chặn HTTP cleartext; trước khi phát hành phải cấu hình HTTPS công khai và redirect OIDC cho môi trường đó. Bản demo cần Chrome hoặc trình duyệt hỗ trợ Custom Tabs trên emulator. Nếu lấy GPS không được, đặt vị trí trong **Extended controls → Location** hoặc nhập địa chỉ bằng tay.

Bản đồ hiển thị các phản ánh của tài khoản đang đăng nhập và cảnh báo có tọa độ, cho phép lọc phản ánh theo trạng thái. Bản đồ demo dùng raster tiles OpenStreetMap và ghi nguồn ngay dưới bản đồ. Khi triển khai thật cần style/tile server có quyền và đủ năng lực phục vụ lưu lượng của mình.

## Công nghệ và giấy phép

[MIT](LICENSE) là giấy phép của mã Android do nhóm viết. Các tệp ghi Apache-2.0 và Gradle Wrapper 8.11.1 có [toàn văn Apache-2.0](LICENSES/Apache-2.0.txt) kèm theo. Kotlin, AndroidX/Jetpack Compose, AppAuth và OkHttp dùng Apache-2.0. MapLibre Native dùng BSD-2-Clause và giữ thông báo riêng của các thư viện nhúng. Các phiên bản trực tiếp nằm trong Gradle. [Khai báo build](app/build.gradle.kts) · [Thông báo MapLibre Native Android](https://github.com/maplibre/maplibre-native/blob/android-v11.6.1/platform/android/LICENSE.md).

Các màn hình bản đồ dùng style OpenFreeMap Positron, với ghi công OpenMapTiles và dữ liệu OpenStreetMap. [OpenFreeMap](https://openfreemap.org/#attribution) · [Điều kiện OpenStreetMap](https://www.openstreetmap.org/copyright).
