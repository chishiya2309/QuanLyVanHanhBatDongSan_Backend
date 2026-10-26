# Kết quả xác minh UC04

Ngày thực hiện: **25/10/2026**, múi giờ Asia/Saigon. Branch: `feature/uc04-QuanLyHoSoCaNhan`.

## Kết quả thực chạy

**266 lượt kiểm thử đạt:** 177 kiểm thử mặc định, 85 kiểm thử trên PostgreSQL và 4 kiểm thử JavaScript. Các suite cuối có 0 failures, 0 errors, 0 skipped. Kiểm thử HTTP chung được chạy lại trên PostgreSQL để kiểm tra cùng hợp đồng trên database thật.

| Nhóm | Kết quả |
|---|---|
| Maven `test` | **177 tests pass**; gồm UC01–UC04, model, OIDC, CSRF và OpenAPI |
| `PostgresAuthIT` | **44 tests pass**; migration V1/V2/V3, xác thực, refresh/logout đồng thời và rollback UC02/UC03 |
| `PostgresProfileIT` | **41 tests pass**; kế thừa 36 tình huống HTTP UC04, thêm migration, flush/commit failure và tranh chấp dữ liệu |
| JavaScript Swagger CSRF | **4 tests pass**, không thay đổi mã interceptor |
| Maven `-DskipTests package` | Exit code 0; tạo `target/backend-service.jar` |
| Bytecode ServiceImpl | Major version **69**, tương ứng Java release **25** |
| PlantUML | `01.puml`, `02.puml` qua `--check-syntax`, exit code 0 |
| Whitespace | `git diff --check` và kiểm tra các file mới không có lỗi |

Các script lint/type coverage của skill báo không có công cụ/source Node/Python phù hợp cho backend Java. Việc kiểm tra Java thực tế dựa vào compiler, test suite và diff check; không coi kết quả “không tìm thấy linter” là một lượt Java lint.

## Những hành vi được xác minh

- Ba vai trò đọc đúng trường của hồ sơ mình; Admin không có địa chỉ/avatar, Customer không có ảnh hoặc quyền sửa.
- Admin/Host PATCH từng trường, giữ nguyên trường vắng mặt; null xóa trường tùy chọn; không đổi email, Account hoặc mật khẩu.
- Email, trường bảo vệ, ID trong body/query/header và yêu cầu Customer bị từ chối trước khi ghi dữ liệu.
- E.164, tên/điện thoại bắt buộc, số điện thoại Host không trùng và không trùng với chính mình. Admin không bị áp dụng unique điện thoại Host.
- Phiên thiếu/sai/hết hạn/thu hồi trả đúng 401 UC04; hồ sơ thiếu trả 404, không tự tạo. `/auth/me` vẫn giữ hành vi UC02 đối với hồ sơ Host/Customer thiếu.
- PATCH có access cookie vẫn phải có CSRF. Kiểm thử phát hiện và sửa việc Resource Server tự miễn CSRF cho token resolver đọc JWT từ cookie; ngoại lệ POST đăng ký Host được giữ nguyên.
- Nội dung PNG/JPEG thực quyết định MIME/extension. File rỗng, SVG giả PNG, PNG hỏng và file vượt 5 MiB bị từ chối. Upload và removeLogo đồng thời bị từ chối.
- Logo được lưu bằng key mới, không ghi URL có chữ ký vào database; thay/xóa tham chiếu không xóa object cũ đã commit.
- Lỗi S3 hoặc lỗi ký URL giữ nguyên dữ liệu. Việc ký URL của kết quả PATCH diễn ra trước commit để lỗi dựng URL cũng rollback được.
- PostgreSQL trigger gây lỗi lúc flush và constraint trigger `DEFERRABLE INITIALLY DEFERRED` gây lỗi lúc commit: HTTP 500 đúng thông báo, dữ liệu rollback, object mới được bù trừ; gỡ lỗi rồi thử lại thành công.
- Kết quả commit không rõ: chỉ xóa object mới nếu database xác nhận không có tham chiếu; giữ object khi đã tham chiếu hoặc không kiểm tra được. Cleanup failure không che mất lỗi gốc và không làm lộ chi tiết exception.
- Hai Host tranh chấp một số điện thoại: một 200, một 409. Hai PATCH khác trường của cùng Host giữ được cả hai thay đổi.
- Controller inject Service interface; cả ba Service UC04 có interface trong `service` và implementation gắn `@Service` trong `service.impl`.
- OpenAPI hiển thị cả JSON và multipart, part profile có encoding JSON, cookie và CSRF là điều kiện đồng thời cho PATCH.

## Phân biệt kiểm thử S3

`S3ProfileStorageTest` dùng **S3Client mock** để kiểm tra PutObject/DeleteObject, key theo Host, MIME và việc không gửi public ACL. Phần tạo presigned URL dùng **AWS S3Presigner thật**, region và credentials fixture, ký cục bộ; kiểm tra host/path, thời hạn 600 giây và chữ ký. Không gọi AWS.

Các test HTTP/transaction dùng mock `ProfileImageStorageService` để tạo lỗi và kiểm tra xử lý bù. HTTP smoke từ JAR bật cấu hình S3, khởi tạo **S3Client/S3Presigner thật**, nhưng dùng endpoint override loopback và credential fixture; không upload hoặc đọc bucket AWS thật.

Do chưa có bucket/credentials triển khai, chưa xác minh IAM, Block Public Access, SSE hoặc truyền file với Amazon S3 thật. Cần cấu hình theo [UC04-s3.env.example](UC04-s3.env.example) và [UC04.md](UC04.md) trước khi bật tính năng logo trong môi trường triển khai.

## HTTP thật từ JAR

Ứng dụng thử chạy trên `127.0.0.1:18082`, profile `isolated-test`, PostgreSQL `uc02_test`, signing key fixture và cookie jar thật của HTTP client. Không dùng database ứng dụng.

| Thao tác | Kết quả |
|---|---|
| Khởi động với S3 client đồng bộ được cấu hình | Thành công |
| Đăng ký fixture Host / đăng nhập | 201 / 200 |
| GET hồ sơ | 200, dữ liệu Host đúng |
| PATCH có cookie nhưng thiếu CSRF | 403 |
| PATCH JSON có CSRF | 200, đúng thông báo và dữ liệu mới, giữ email/điện thoại |
| PATCH email kèm đổi tên | 400, `Email không được phép thay đổi`, không lưu tên mới |
| PATCH có target Account khác | 403 |
| Multipart logo SVG giả PNG | 400, đúng thông báo hình ảnh |
| Multipart file 5 MiB + 1 byte | 400 từ giới hạn multipart thật của server, đúng thông báo hình ảnh |
| Đọc lại sau các lỗi | Hồ sơ giữ dữ liệu đã commit trước đó |
| GET hồ sơ sau logout | 401, đúng thông báo phiên UC04 |
| Log ứng dụng thử | Không chứa mật khẩu, token, giá trị cookie/CSRF hoặc credentials fixture |

Ứng dụng thử được dừng trong finally của script. Cluster PostgreSQL thử được dừng sau khi hoàn tất xác minh; không để lại server ứng dụng thử chạy nền.

## Môi trường, lệnh và bằng chứng

- Giữ Java release **25**, Spring Boot **4.1.1**. Runtime thực chạy là JDK **26** tại `D:/.jdks/openjdk-26`; chưa chạy kiểm thử trên runtime JDK 25.
- AWS SDK S3 **2.31.15**; client đồng bộ Apache, HttpClient **4.5.14**. Loại Netty client bất đồng bộ khỏi dependency S3 vì không sử dụng trong UC04.
- PostgreSQL portable **18.6**, loopback `127.0.0.1:65432`, database kiểm thử riêng `uc02_test`. Không chạy nhánh Docker/Testcontainers trên máy này.
- Cache Maven, temp và log đặt tại `D:/Workspace/TLCN/tmp/uc02-runtime`.

Lượt PostgreSQL chạy hai suite chung bị JVM dừng do thiếu native memory sau khi suite Auth hoàn tất. Hai suite cuối được chạy riêng với C1 compiler, heap/connection pool giới hạn và đều exit code 0; không dùng kết quả của lượt dừng giữa chừng làm bằng chứng hoàn tất.

Cấu hình chung cho môi trường hiện tại:

```powershell
$env:JAVA_HOME = 'D:\.jdks\openjdk-26'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
$env:TEMP = 'D:\Workspace\TLCN\tmp\uc02-runtime'
$env:TMP = $env:TEMP
$env:MAVEN_USER_HOME = $env:TEMP
$env:MAVEN_OPTS = '-Xmx384m -XX:MaxMetaspaceSize=256m -XX:ReservedCodeCacheSize=64m -XX:ActiveProcessorCount=2'
.\mvnw.cmd -o '-Dmaven.repo.local=D:\Workspace\TLCN\tmp\uc02-runtime\repository' '-DforkCount=0' '-Dnet.bytebuddy.experimental=true' '-Dspring.test.context.cache.maxSize=2' test -q

$env:UC02_TEST_JDBC_URL = 'jdbc:postgresql://127.0.0.1:65432/uc02_test'
$env:UC02_TEST_DB_USER = 'uc02_test'
$env:UC02_TEST_DB_PASSWORD = ''
$env:MAVEN_OPTS = '-Xmx256m -XX:MaxMetaspaceSize=192m -XX:ReservedCodeCacheSize=48m -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 -Xss512k'
.\mvnw.cmd -o '-Dmaven.repo.local=D:\Workspace\TLCN\tmp\uc02-runtime\repository' '-DforkCount=0' '-Dnet.bytebuddy.experimental=true' '-Dspring.test.context.cache.maxSize=1' '-Dspring.datasource.hikari.maximum-pool-size=3' '-Dtest=PostgresProfileIT' test -q
.\mvnw.cmd -o '-Dmaven.repo.local=D:\Workspace\TLCN\tmp\uc02-runtime\repository' '-DforkCount=0' '-Dnet.bytebuddy.experimental=true' '-Dspring.test.context.cache.maxSize=1' '-Dspring.datasource.hikari.maximum-pool-size=3' '-Dtest=PostgresAuthIT' test -q
.\mvnw.cmd -o '-Dmaven.repo.local=D:\Workspace\TLCN\tmp\uc02-runtime\repository' '-DskipTests' package -q
node --test src/test/js/swagger-csrf.test.cjs
```

Các flag JVM/cache là điều chỉnh của môi trường xác minh, không được ghi vào cấu hình production.

Bằng chứng:

- XML: `target/surefire-reports/TEST-*.xml`.
- Log cuối: `uc04-regression.log`, `uc04-postgres-profile-tests.log`, `uc04-postgres-auth-tests.log`, `uc04-package.log` trong thư mục runtime.
- HTTP: `uc04-smoke.py`, `uc04-smoke-results.json`, `uc04-smoke-app.log` trong thư mục runtime; JSON kết quả không lưu credential.
- Sơ đồ cập nhật nằm tại `D:/Workspace/TLCN/output/design-v3/puml/01.puml`, bên ngoài Git repository backend. `02.puml` giữ các bất biến phiên và cũng được kiểm tra cú pháp.
- Chưa xây dựng hoặc chạy giao diện frontend; điều hướng, biểu mẫu và thông báo được mô tả trong hợp đồng tích hợp.
