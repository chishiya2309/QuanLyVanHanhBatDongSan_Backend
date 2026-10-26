# UC06 – Báo cáo xác minh

Ngày chạy: **26/10/2026**, múi giờ Asia/Ho_Chi_Minh. Branch: `feature/uc06-password-reset`.

## Kết quả thực chạy

Các XML cuối trong `target/surefire-reports` ghi nhận **363 test case Java, 0 failures, 0 errors, 0 skipped**. Không cộng dồn các lần chạy lại cùng suite.

| Nhóm | Kết quả | Runtime |
|---|---|---|
| Bộ test mặc định (`mvn test`) | 238 pass | JDK 26, release 25 |
| Test bổ sung token hết hạn trong lúc BCrypt | 1 pass | JDK 25.0.2 |
| `PostgresPasswordResetIT` | 39 pass | JDK 25.0.2; cũng pass trước đó trên JDK 26 |
| `PostgresAuthIT` | 44 pass | JDK 26 |
| `PostgresProfileIT` | 41 pass | JDK 26 |
| JavaScript Swagger/CSRF | 4 pass | Node.js |
| Hai sơ đồ 01/02 PlantUML | `-checkonly` pass | JDK 26 |
| Maven package | Exit code 0; tạo `target/backend-service.jar` | JDK 25.0.2 |
| `git diff --check` | Pass | Git |

Riêng UC06 được chạy lại đầy đủ trên JDK **25.0.2**: `PasswordResetApiTest` 27, `PasswordResetServiceTest` 3, `PasswordResetTransactionTest` 1, `BrevoPasswordResetEmailTest` 9 và `PostgresPasswordResetIT` 39: **79 pass**. Các test này nằm trong tổng 363, không phải 79 test bổ sung vào tổng.

Bytecode của `PasswordResetController` có major version **69** (Java 25). POM giữ Java 25 và Spring Boot 4.1.1.

## Hành vi đã kiểm chứng

- Khôi phục khi chưa đăng nhập cho cả Admin/Host/Customer; đăng nhập bằng mật khẩu mới thành công, mật khẩu cũ hoặc bản đã trim bị từ chối.
- Chuẩn hóa email và chọn theo loginNameNorm; không dùng email liên hệ, không cho accountId/role do client gửi thay đổi tài khoản đích.
- Tài khoản không tồn tại/bị khóa, lỗi phát hành/commit và lỗi email nhận cùng thông báo tiếp nhận; không gửi email khi token chưa commit.
- Mật khẩu bắt buộc, tối thiểu 8 ký tự, 72/73 byte UTF-8 và xác nhận khớp; cho phép cùng mật khẩu cũ.
- Hash token, TTL 30 phút và hết hạn đúng biên; validate không tiêu thụ/gia hạn; yêu cầu mới giữ token cũ còn hiệu lực.
- Token đã dùng/bị vô hiệu hóa/giả mạo/hết hạn và tài khoản bị khóa sau khi mở form bị từ chối.
- Reset vô hiệu hóa mọi token còn lại, thu hồi các thiết bị, JWT và refresh token hiện tại/lịch sử; không tự tạo phiên.
- Cookie xóa đúng Path và HttpOnly/SameSite; hủy HttpSession sau commit; không xóa cookie auth khi transaction lỗi.
- Cookie JWT cũ không cản API public; thiếu/sai CSRF bị từ chối; JSON/body sai và lỗi không được cache.
- PostgreSQL: hai request cùng token hoặc hai token của một tài khoản chỉ có một lần reset thành công. Đăng nhập bằng mật khẩu cũ đồng thời không để lại phiên dùng được sau reset.
- PostgreSQL: lỗi tại accounts, token hoặc auth_sessions, cả flush lẫn deferred commit, rollback toàn bộ mật khẩu/token/phiên; có thể retry sau khi gỡ lỗi.
- Brevo HTTP giả: method/path, api-key, sender, recipient, fragment URL, nội dung hiệu lực, HTTP 201, lỗi HTTP, không theo redirect và read timeout.
- Token hết hạn trong quá trình BCrypt được kiểm tra lại trước mọi thay đổi dữ liệu.
- Hồi quy đăng ký, đăng nhập/OIDC, refresh/logout, hồ sơ, đổi mật khẩu và tài liệu Swagger.

## Lệnh chạy

Môi trường này dùng Maven cache và PostgreSQL portable sẵn có; không cài thêm dependency hoặc dịch vụ.

```powershell
$env:JAVA_HOME = 'D:\.jdks\openjdk-26'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
$env:TEMP = 'D:\Workspace\TLCN\tmp\uc02-runtime'
$env:TMP = $env:TEMP
$env:MAVEN_USER_HOME = $env:TEMP
$env:MAVEN_OPTS = '-Xmx384m -XX:MaxMetaspaceSize=256m -XX:ReservedCodeCacheSize=64m -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1 -Xss512k'

.\mvnw.cmd -o '-Dmaven.repo.local=D:\Workspace\TLCN\tmp\uc02-runtime\repository' '-DforkCount=0' '-Dnet.bytebuddy.experimental=true' '-Dspring.test.context.cache.maxSize=1' test -q

$env:UC02_TEST_JDBC_URL = 'jdbc:postgresql://127.0.0.1:65432/uc02_test'
$env:UC02_TEST_DB_USER = 'uc02_test'
$env:UC02_TEST_DB_PASSWORD = ''
.\mvnw.cmd -o '-Dmaven.repo.local=D:\Workspace\TLCN\tmp\uc02-runtime\repository' '-DforkCount=0' '-Dnet.bytebuddy.experimental=true' '-Dspring.test.context.cache.maxSize=1' '-Dtest=PostgresAuthIT' test -q
.\mvnw.cmd -o '-Dmaven.repo.local=D:\Workspace\TLCN\tmp\uc02-runtime\repository' '-DforkCount=0' '-Dnet.bytebuddy.experimental=true' '-Dspring.test.context.cache.maxSize=1' '-Dtest=PostgresProfileIT' test -q

$env:JAVA_HOME = 'C:\Users\lequa\.jdks\openjdk-25.0.2'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
.\mvnw.cmd -o '-Dmaven.repo.local=D:\Workspace\TLCN\tmp\uc02-runtime\repository' '-DforkCount=0' '-Dnet.bytebuddy.experimental=true' '-Dspring.test.context.cache.maxSize=1' '-Dtest=PasswordResetApiTest,PasswordResetServiceTest,PasswordResetTransactionTest,BrevoPasswordResetEmailTest,PostgresPasswordResetIT' test -q
.\mvnw.cmd -o '-Dmaven.repo.local=D:\Workspace\TLCN\tmp\uc02-runtime\repository' '-DskipTests' package -q
node --test src/test/js/swagger-csrf.test.cjs
git diff --check
```

Các tham số heap/cache/JDK path là điều chỉnh môi trường xác minh, không được đưa vào cấu hình production.

Log nằm tại `D:/Workspace/TLCN/tmp/uc02-runtime/`:

- `uc06-regression.log`: bộ test mặc định.
- `uc06-postgres-auth.log`, `uc06-postgres-profile.log`: hồi quy PostgreSQL.
- `uc06-java25-tests.log`: 79 kiểm thử UC06 trên JDK 25.0.2.
- `uc06-package.log`: đóng gói thành công.

## Giới hạn và lưu ý

- PostgreSQL thực chạy là **18.6** trên loopback, database kiểm thử riêng; chưa chạy nhánh Docker/Testcontainers vì Docker daemon không hoạt động.
- Lượt PostgreSQL đầu tiên phát hiện các entity legacy Area/Building/PropertyActivityRecord chưa có migration, khiến JPA validate thiếu bảng. Harness test đã bổ sung schema legacy chỉ trong test, sau khi Flyway chạy. V4 vẫn do Flyway tạo và được JPA validate; không thêm migration ngoài UC06 để sửa phân hệ khác.
- API Brevo được kiểm tra bằng HTTP server giả và lỗi email bằng mock. Chưa gửi email thật hoặc kiểm chứng khả năng phát thư tới hộp thư; cần cấu hình API key và sender/domain đã xác minh để vận hành.
- Các script lint/type/i18n chung được chạy nhưng không áp dụng: không có linter Java được cấu hình trong script, không có TypeScript/Python hoặc bộ locale. Kết quả Java dựa trên Maven compile/test/package; không coi các lần skip script này là kiểm chứng Java.
- Các ERROR/WARN trong log kiểm thử lỗi DB là lỗi được chủ động tiêm để kiểm tra rollback; báo cáo XML xác nhận không có test failure/error.
