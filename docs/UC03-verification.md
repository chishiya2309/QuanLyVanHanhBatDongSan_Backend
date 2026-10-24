# Kết quả xác minh UC03

Ngày thực hiện: **24/10/2026**, múi giờ Asia/Saigon. Branch: `feat/DangXuat`.

## Kết quả

**180 kiểm thử đạt:** 132 kiểm thử backend mặc định, 44 kiểm thử trên PostgreSQL và 4 kiểm thử JavaScript. Không có failure, error hoặc skipped trong các lượt cuối. Ngoài ra đã kiểm tra JAR qua HTTP thật với cookie jar.

| Kiểm tra | Kết quả thực chạy |
|---|---|
| Maven `test` | 132 tests, 0 failures/errors/skipped; gồm UC01, UC02, UC03, model, OIDC và OpenAPI |
| Maven `-Dtest=PostgresAuthIT test` | 44 tests, 0 failures/errors/skipped; chạy lại toàn bộ AuthApiTest trên PostgreSQL và các tình huống database riêng |
| Logout và refresh đồng thời | 3 lượt tranh chấp đạt; sau khi cả hai hoàn tất, không token nào của phiên còn được chấp nhận |
| Lỗi update/flush khi logout | HTTP 500 đúng thông báo UC03; rollback metadata; không xóa cookie hoặc HttpSession; gỡ trigger rồi thử lại thành công |
| Lỗi deferred commit khi logout | Constraint trigger phát lỗi khi commit; HTTP 500; database rollback; không trả success hoặc dọn cookie trước commit |
| Lỗi truy vấn, timeout, integrity và transaction | Kiểm thử HTTP xác nhận thông báo UC03, giữ credential, không lộ chi tiết exception trong response/log |
| Cookie access và refresh trỏ khác phiên/tài khoản | Chỉ phiên refresh được thu hồi |
| Phiên hết hạn/đã thu hồi và yêu cầu gửi lại | HTTP 200 idempotent, không cập nhật lại metadata |
| Google OIDC | Logout giữ ExternalIdentity và phiên thiết bị khác; đăng nhập Google tiếp theo vẫn thành công qua provider giả lập |
| OpenAPI | Không có request body; CSRF và response 200/403/500 đúng, có ví dụ JSON |
| JavaScript Swagger CSRF | `node --test src/test/js/swagger-csrf.test.cjs`: 4 tests pass |
| Maven `-DskipTests package` | Exit code 0, tạo `target/backend-service.jar` |
| `git diff --check` | Không có lỗi whitespace |

Lượt kiểm thử đầu phát hiện assertion SameSite của cookie CSRF trong MockMvc và media type của ví dụ lỗi OpenAPI. Đã giữ kiểm tra thuộc tính cookie auth, kiểm tra reset CSRF theo biểu diễn thực tế của MockMvc và khai báo `application/json` cho ví dụ lỗi. Toàn bộ các lượt cuối nêu trên đã chạy sau điều chỉnh.

Các dòng ERROR do PostgreSQL trigger và `Logout failed: exceptionType=...` là lỗi được chủ động tạo để kiểm tra rollback; không phải lỗi của bộ kiểm thử.

## HTTP thật từ JAR

Ứng dụng thử chạy trên `127.0.0.1:18081`, profile `isolated-test`, key fixture của test, database PostgreSQL kiểm thử riêng và cookie jar của HTTP client. Không dùng database ứng dụng.

| Thao tác | Kết quả |
|---|---|
| Đăng ký fixture Host UC01 | 201 |
| Đăng nhập trên hai cookie jar độc lập | 200, 200 |
| GET me trước logout | 200 |
| POST logout thiếu CSRF | 403 |
| POST logout với CSRF | 200, đúng JSON và thông báo `Đăng xuất thành công` |
| Cookie xác thực | Được xóa bằng Set-Cookie đúng Path, Max-Age=0, HttpOnly, SameSite=Lax |
| GET me bằng cookie jar đã logout | 401 |
| GET me của thiết bị khác | 200 |
| Gửi lại JWT cũ bằng Cookie header | 401 |
| Gửi lại Refresh Token cũ với CSRF hợp lệ | 401 |
| Gửi lại logout bằng cookie auth cũ | 200 |
| Gửi lại logout không còn cookie auth | 200 |
| Log ứng dụng thử | Không chứa mật khẩu fixture, token hoặc giá trị cookie/CSRF được sử dụng trong lượt thử |

Ứng dụng thử được dừng trong khối finally của script. Cluster PostgreSQL kiểm thử được dừng sau xác minh. Fixture chỉ nằm trong database kiểm thử.

## Môi trường và lệnh

- Giữ nguyên Java release **25**, Spring Boot **4.1.1**, dependency và schema của repository.
- Runtime thực chạy: JDK **26** sẵn có tại `D:/.jdks/openjdk-26`, biên dịch với release 25. Chưa xác minh runtime bằng JDK 25: các runtime trên ổ C không khởi chạy được trong môi trường này.
- Lượt baseline chưa hoàn tất do JVM không giới hạn bộ nhớ gặp lỗi cấp phát native memory. Các lượt cuối dùng giới hạn heap/metaspace và context cache như bên dưới, đều thành công.
- PostgreSQL portable **18.6**, lắng nghe loopback `127.0.0.1:65432`, database riêng `uc02_test`. Không có Docker trên máy; không chạy nhánh Testcontainers.
- Cache Maven, tệp tạm và log: `D:/Workspace/TLCN/tmp/uc02-runtime`.
- Script lint/type coverage của skill chỉ hỗ trợ Node/Python; báo không có linter hoặc source phù hợp cho Java. Kiểm tra Java thực tế dùng Maven compiler, bộ test và `git diff --check`.

```powershell
$env:JAVA_HOME = 'D:\.jdks\openjdk-26'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
$env:TEMP = 'D:\Workspace\TLCN\tmp\uc02-runtime'
$env:TMP = $env:TEMP
$env:MAVEN_USER_HOME = $env:TEMP
$env:MAVEN_OPTS = '-Xmx384m -XX:MaxMetaspaceSize=192m -XX:ReservedCodeCacheSize=64m -XX:ActiveProcessorCount=2'

.\mvnw.cmd -o '-Dmaven.repo.local=D:\Workspace\TLCN\tmp\uc02-runtime\repository' '-DforkCount=0' '-Dnet.bytebuddy.experimental=true' '-Dspring.test.context.cache.maxSize=2' test -q

$env:UC02_TEST_JDBC_URL = 'jdbc:postgresql://127.0.0.1:65432/uc02_test'
$env:UC02_TEST_DB_USER = 'uc02_test'
$env:UC02_TEST_DB_PASSWORD = ''
.\mvnw.cmd -o '-Dmaven.repo.local=D:\Workspace\TLCN\tmp\uc02-runtime\repository' '-DforkCount=0' '-Dnet.bytebuddy.experimental=true' '-Dspring.test.context.cache.maxSize=2' '-Dtest=PostgresAuthIT' test -q

node --test src/test/js/swagger-csrf.test.cjs
.\mvnw.cmd -o '-Dmaven.repo.local=D:\Workspace\TLCN\tmp\uc02-runtime\repository' '-DskipTests' package -q
```

Các flag runtime/cache này chỉ phục vụ môi trường xác minh hiện tại; không được thêm vào cấu hình production hoặc thay đổi POM.

## Bằng chứng và giới hạn

- Báo cáo test: `target/surefire-reports/TEST-*.xml`, gồm `TEST-...PostgresAuthIT.xml` cho PostgreSQL.
- Log: `uc03-regression.log`, `uc03-postgres-tests.log`, `uc03-package.log` trong thư mục runtime.
- HTTP smoke: `uc03-smoke.py`, `uc03-smoke-results.json`, `uc03-smoke-app.log` trong thư mục runtime. JSON kết quả không lưu credential.
- Không xây dựng hoặc chạy giao diện frontend. Luồng thông báo, điều hướng, mất mạng thật và điều phối các tab được mô tả trong [UC03.md](UC03.md).
- Google được kiểm tra qua provider OIDC giả lập đi qua Spring Security thật; chưa gọi Google thật do không có OAuth credentials.
- Mất phản hồi được mô phỏng bằng cách bỏ kết quả lần logout đầu và gửi lại với cookie cũ hoặc không còn cookie; chưa ngắt kết nối vật lý tại thời điểm commit.
- Không thay đổi schema nên không thêm migration.
