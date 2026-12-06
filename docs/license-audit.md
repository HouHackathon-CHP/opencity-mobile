<!-- Copyright 2026 HouHackathon-CHP

 Licensed under the Apache License, Version 2.0 (the "License");
 you may not use this file except in compliance with the License.
 You may obtain a copy of the License at

     http://www.apache.org/licenses/LICENSE-2.0

 Unless required by applicable law or agreed to in writing, software
 distributed under the License is distributed on an "AS IS" BASIS,
 WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 See the License for the specific language governing permissions and
 limitations under the License. -->

# Kiểm tra giấy phép nguồn mở (License Review)

Ngày rà soát: 2026-12-04.

Mã nguồn gốc của `opencity-mobile` được phát hành theo giấy phép **Apache License 2.0** (xem tệp [`LICENSE`](../LICENSE) và [`NOTICE`](../NOTICE) ở thư mục gốc). Các tệp nguồn Kotlin, cấu hình Gradle và tài nguyên của dự án đều do đội phát triển tự xây dựng và không đóng gói mã nguồn, logo, tài sản hay API độc quyền của bất kỳ ứng dụng thương mại nào.

## 1. Công cụ build & Nền tảng

| Thành phần | Phiên bản | Giấy phép | Đối chiếu OSI |
| :--- | :--- | :--- | :--- |
| Mã nguồn `opencity-mobile` | Commit hiện tại | Apache-2.0 (`LICENSE`) | Có |
| Gradle Wrapper | 8.11.1 | Apache-2.0 | Có |
| Android Gradle Plugin (`com.android.application`) | 8.9.1 | Apache-2.0 | Có |
| Kotlin & Compose Compiler Plugin | 2.0.21 | Apache-2.0 | Có |

## 2. Thư viện phụ thuộc trực tiếp (`app/build.gradle.kts`)

| Thư viện | Artifact / Phiên bản | Giấy phép | Đối chiếu OSI |
| :--- | :--- | :--- | :--- |
| Jetpack Compose BOM | `androidx.compose:compose-bom:2024.11.00` | Apache-2.0 | Có |
| Compose UI, Foundation, Material 3, Icons Extended | Theo Compose BOM | Apache-2.0 | Có |
| AndroidX Activity Compose | `androidx.activity:activity-compose:1.9.3` | Apache-2.0 | Có |
| AndroidX Lifecycle (`runtime-ktx`, `runtime-compose`) | `2.8.7` | Apache-2.0 | Có |
| AndroidX Core KTX | `androidx.core:core-ktx:1.15.0` | Apache-2.0 | Có |
| OkHttp | `com.squareup.okhttp3:okhttp:4.12.0` | Apache-2.0 | Có |
| AppAuth for Android | `net.openid:appauth:0.11.1` | Apache-2.0 | Có |
| MapLibre Native Android SDK | `org.maplibre.gl:android-sdk:11.6.1` | BSD-2-Clause | Có |

## 3. Lưu ý tuân thủ & dữ liệu bản đồ

- **Không phụ thuộc Google Play Services độc quyền**: Ứng dụng dùng `AppAuth` (OIDC chuẩn mở) kết nối Keycloak và `MapLibre Native` cho bản đồ, không dùng Google Maps SDK hay Firebase SDK.
- **Dữ liệu bản đồ**: Khi cấu hình tile server từ OpenStreetMap, cần hiển thị ghi công `© OpenStreetMap contributors` theo giấy phép dữ liệu mở **ODbL**.
- **Dịch vụ bên thứ ba**: Chỉ đường dùng máy chủ demo cộng đồng `routing.openstreetmap.de` (OSRM, dữ liệu © OpenStreetMap contributors, ODbL). Máy chủ này không có cam kết dịch vụ cho sản phẩm vận hành thật; khi triển khai chính thức cần tự dựng OSRM/Valhalla hoặc dùng nhà cung cấp có SLA. Nền bản đồ dùng OpenFreeMap/OpenStreetMap và hiển thị ghi công theo điều khoản của họ.
- **Rà soát khi nâng cấp**: Khi thêm mới hoặc nâng cấp dependency trong `app/build.gradle.kts`, cần kiểm tra lại giấy phép trước khi hợp nhất PR.
