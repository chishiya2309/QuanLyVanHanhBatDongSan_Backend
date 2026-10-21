# Kết quả xác minh UC02

Ngày thực hiện: 21/10/2026, múi giờ Asia/Saigon. Branch: `feature/uc02-login`.

Tổng cộng **131 kiểm thử đạt**. Thay đổi trong repository gồm 9 file chỉnh sửa và 46 file mới; hai sơ đồ được cập nhật tại thư mục thiết kế bên ngoài repository Backend.

## Kết quả thực chạy

| Kiểm tra | Kết quả |
|---|---|
| Bộ test trước thay đổi | 66 test: 65 đạt, 1 lỗi có sẵn về JSON sai định dạng trả 500 |
| Surefire sau thay đổi | **106 test, 0 failures, 0 errors, 0 skipped** |
| Failsafe PostgreSQL | **25 test, 0 failures, 0 errors, 0 skipped** |
| Maven Wrapper `verify` | Exit code 0; tạo được `target/backend-service.jar` |
| Migration trên PostgreSQL mới | V1 và V2 áp dụng thành công; Hibernate validate schema thành công |
| Refresh đồng thời | Một HTTP 200, một HTTP 401; session bị thu hồi và lịch sử lưu đúng |
| Xác nhận Google đồng thời | Cùng pending: một 200, một 401; pending khác nhưng cùng định danh: một 200, một 409 |
| Unique của Google | PostgreSQL từ chối trùng provider/subject và account/provider |
| Lỗi insert Account session/liên kết | HTTP 500, không phát hành cookie đăng nhập, không còn liên kết/phiên tạo dở |
| Lỗi update khi rotation | Rollback token hash và lịch sử; token cũ dùng lại được sau khi gỡ lỗi DB |
| Cleanup | Pending hết hạn được xóa; lịch sử còn trước ngày 30, xóa sau hết hạn tuyệt đối |
| Cấu hình production | Cookie có Secure/HttpOnly/SameSite; không cho tắt Secure khi prod cùng active hoặc dev dùng Frontend ngoài localhost |
| PlantUML | Hai sơ đồ đạt kiểm tra cú pháp bằng PlantUML 1.2026.9 |
| OIDC | Luồng code → token endpoint → JWKS thật qua HTTP loopback; kiểm tra PKCE/nonce/state, sai chữ ký/issuer/audience/hết hạn, hủy đăng nhập |
| Phạm vi | Host/Customer bị từ chối khi đọc hồ sơ ngoài phạm vi; hoạt động polling/403 không gia hạn phiên |

Các dòng ERROR `JpaSystemException` trong log kiểm thử rollback là lỗi được chủ động tạo bằng PostgreSQL trigger. Chúng không phải failures của bộ test.

## Môi trường và lệnh

- Windows, Maven Wrapper 3.9.16 của repository.
- Runtime kiểm thử: JDK 26 tại `D:/.jdks/openjdk-26`. POM vẫn giữ `java.version=25`; mã được biên dịch với release 25. Chưa chạy runtime test bằng JDK 25 vì các bản JDK 25 trên ổ C không khởi chạy ổn định trong môi trường này.
- PostgreSQL **18.6** portable, chỉ lắng nghe `127.0.0.1:65432`, database riêng `uc02_test`; không dùng database ứng dụng.
- Cache Maven, tệp tạm, binary PostgreSQL và log đặt tại `D:/Workspace/TLCN/tmp/uc02-runtime` do ổ C hết dung lượng.

Lệnh xác minh cuối, với PostgreSQL kiểm thử đang chạy:

```powershell
$env:JAVA_HOME = 'D:\.jdks\openjdk-26'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
$env:TEMP = 'D:\Workspace\TLCN\tmp\uc02-runtime'
$env:TMP = $env:TEMP
$env:MAVEN_USER_HOME = $env:TEMP
$env:UC02_TEST_JDBC_URL = 'jdbc:postgresql://127.0.0.1:65432/uc02_test'
$env:UC02_TEST_DB_USER = 'uc02_test'
$env:UC02_TEST_DB_PASSWORD = ''
.\mvnw.cmd '-Dmaven.repo.local=D:\Workspace\TLCN\tmp\uc02-runtime\repository' '-DforkCount=0' '-Dnet.bytebuddy.experimental=true' -Puc02-integration verify -q
```

Các flag forkCount/Byte Buddy và đường dẫn cache là điều chỉnh riêng cho môi trường kiểm thử hiện tại. Lệnh sử dụng thông thường với JDK 25 và Docker được ghi tại `UC02.md`.

## Thử JAR qua HTTP thật

Khởi chạy `target/backend-service.jar` trên `127.0.0.1:18080`, profile isolated-test, PostgreSQL kiểm thử riêng và key fixture của test. Dùng cookie jar thật của HTTP client, không mock CSRF hoặc SecurityFilterChain.

| Thao tác | HTTP thực nhận |
|---|---|
| GET CSRF bootstrap | 200 |
| POST đăng ký Host UC01 | 201 |
| POST login bằng mật khẩu có khoảng trắng đầu/cuối | 200 |
| GET me | 200, role HOST |
| POST refresh qua cookie | 200 |
| POST logout | 200 |
| GET me sau logout | 401 |

Ứng dụng thử và cluster PostgreSQL kiểm thử đã được dừng sau khi hoàn tất. Fixture tài khoản chỉ được tạo trong cluster PostgreSQL kiểm thử.

## Bằng chứng và giới hạn

- Surefire XML: `target/surefire-reports/TEST-*.xml`.
- Failsafe XML: `target/failsafe-reports/TEST-*.xml`.
- Log cuối: `D:/Workspace/TLCN/tmp/uc02-runtime/final-verify.log`.
- Tóm tắt máy đọc được: `test-results.json`, `smoke-results.json` trong thư mục runtime trên; không chứa token hoặc mật khẩu.
- `git diff --check` được kiểm tra theo cấu hình line ending của repository. Dự án chưa cấu hình Checkstyle/Spotless; trình lint chung của skill chỉ hỗ trợ Node/Python, nên kiểm tra Java sử dụng Maven compiler và test suite.
- Hai sơ đồ đã qua `PlantUML 1.2026.9 --check-syntax`, exit code 0; chỉ xử lý tại máy, không tải nội dung sơ đồ lên server.
- Kiểm tra log ứng dụng thử không thấy mật khẩu smoke hoặc giá trị cookie xác thực.
- Chưa gọi Google thật vì chưa có OAuth credentials; provider OIDC giả lập đi qua cơ chế Spring Security OIDC thật. Cần thiết lập Google Cloud Console và signing key riêng trước khi triển khai.
- Đường chạy Testcontainers/Docker được cung cấp nhưng chưa chạy trên máy này vì không có Docker. Các kiểm thử database thực tế dùng PostgreSQL 18.6, không thay bằng H2.
- Phạm vi tài nguyên được kiểm tra qua endpoint chỉ có trong test, vì dự án hiện chưa triển khai API nghiệp vụ. Các API nghiệp vụ được bổ sung sau phải tích hợp AuthorizationService và chỉ gắn UserActivity cho thao tác phù hợp.

## Bổ sung sửa Swagger/CSRF ngày 21/10/2026

Request login trong Swagger thiếu `X-CSRF-TOKEN` nên bị filter chặn trước controller; handler cũ không ghi log và trả thông báo chung. Đã bổ sung interceptor trong profile dev để lấy CSRF mới trước mỗi request thay đổi dữ liệu cùng origin, thông báo lỗi CSRF rõ ràng và log WARN theo loại lỗi. Token không được đọc từ cookie HttpOnly hoặc lưu trong Web Storage.

- Toàn bộ `mvnw.cmd test`: **110 tests, 0 failures/errors/skipped**, gồm UC01, OIDC, API và 3 kiểm thử tích hợp cấu hình Swagger. Dùng JDK 26 với release 25, cache và flag môi trường đã nêu ở trên. Log: `D:/Workspace/TLCN/tmp/uc02-runtime/csrf-full-tests.log`.
- `node --test src/test/js/swagger-csrf.test.cjs`: **4 tests pass**. Kiểm tra lấy token mới cho login/refresh/logout, thay header cũ, không gửi token sang origin khác, servlet context path và dừng request khi bootstrap lỗi.
- Kiểm thử xác nhận 403 khi thiếu/sai CSRF, thông báo lỗi có nguyên nhân, log không chứa body mật khẩu, query string, cookie hoặc token. Request có CSRF đi qua filter và tới validation login.
- `node --check src/main/resources/swagger/csrf-interceptor.js` và `git diff --check`: exit code 0.
- Lần sửa này kiểm tra Swagger qua MockMvc và JavaScript qua Node; chưa thao tác trên trang Swagger đang chạy tại cổng 8080. Cần khởi động lại Backend và Ctrl+F5 trên Swagger để tải initializer mới. Không chạy lại Failsafe/PostgreSQL trong lần sửa này.
