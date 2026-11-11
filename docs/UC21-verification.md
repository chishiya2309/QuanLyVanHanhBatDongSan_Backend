# UC21 — Báo cáo triển khai và kiểm chứng

Ngày kiểm chứng: 08/11/2026, Asia/Saigon.

## Source và thay đổi

Source ban đầu đã có Customer, Vehicle, DTO domain và schema V1, nhưng CustomerService chưa có implementation/API, repository Customer chỉ hỗ trợ tìm theo Account và hai Entity chưa có version.

Đã triển khai đủ tám endpoint dưới /api/v1/customers theo Controller → CustomerService → CustomerServiceImpl → Repository → Entity. Request/response riêng, tái sử dụng ApiResponse, PageResponse và ErrorResponse.

Bao gồm phân trang/tìm kiếm theo Host, giấy tờ chuẩn hóa và duy nhất trong Host, PUT thay thế trường tùy chọn, phương tiện bắt buộc biển số cho cả bốn loại, kiểm tra phạm vi đầy đủ, cookie/CSRF/no-store và xử lý lỗi theo từng thao tác.

Customer và Vehicle có @Version riêng. Thao tác xe khóa Customer trước và kiểm tra customerVersion; cập nhật xe khóa tiếp đúng Vehicle. Collection vehicles được loại khỏi optimistic locking của Customer. Đã kiểm chứng sửa hai xe khác nhau và thêm hai xe độc lập không làm tăng version hồ sơ.

V11 dùng Java Flyway migration để chuẩn hóa dữ liệu bằng đúng ModelValues và Locale.ROOT, bao gồm trường hợp Unicode ß → SS. Thêm version, CHECK và index; giữ unique/FK hiện hữu. Dữ liệu cũ không hợp lệ hoặc trùng sau chuẩn hóa làm toàn bộ migration rollback; không tự hợp nhất/xóa dữ liệu.

Bổ sung OpenAPI cho cả tám endpoint. CustomerOpenApiConfig mô tả cookie và CSRF trong cùng security object (AND), áp dụng cả tài liệu mặc định và tài liệu nhóm. DTO thể hiện additionalProperties=false. Kiểm tra trang Integer.MAX_VALUE phát hiện rủi ro tràn phép tính hasNext của PageImpl; nhánh offset lớn tính metadata bằng long.

Sáu kiểm thử cũ cố định danh sách Flyway được cập nhật để nhận V11. Không nâng thư viện hoặc thay đổi luồng Account/phòng/hợp đồng.

## Môi trường thực tế

- Windows, JDK 25.0.2; pom.xml giữ Java release 25.
- PostgreSQL 18.0 thật, chạy tạm tại 127.0.0.1:55441.
- Database chuyên dụng uc02_test_uc21, user uc02_test; locale provider builtin, C.UTF-8.
- PostgreSQL dùng Flyway và Hibernate ddl-auto=validate. H2 dùng cho kiểm thử API/hồi quy, không dùng làm bằng chứng về constraint/khóa PostgreSQL.
- Binary PostgreSQL và dữ liệu thử nằm trong target, không thuộc thay đổi Git.

## Kết quả trên source cuối

| Lệnh | Kết quả thực tế |
|---|---|
| mvn -q test | 603 tests / 41 suites, 0 failure, 0 error, 0 skipped |
| Lệnh PostgreSQL bên dưới | 479 tests / 9 suites, 0 failure, 0 error, 0 skipped |
| mvn -q -DskipTests package | Thành công |
| git diff --check | Thành công |

Bộ PostgreSQL bao gồm PostgresCustomerIT với 72 ca, gồm các kiểm thử hợp đồng REST kế thừa từ CustomerApiTest. Không cộng các lần chạy trên H2/PostgreSQL để coi là các tình huống nghiệp vụ khác nhau.

~~~powershell
$env:JAVA_HOME='C:\Users\lequa\.jdks\openjdk-25.0.2'
$env:PATH=$env:JAVA_HOME+'\bin;'+$env:PATH
mvn -q test

$env:UC02_TEST_JDBC_URL='jdbc:postgresql://127.0.0.1:55441/uc02_test_uc21'
$env:UC02_TEST_DB_USER='uc02_test'
$env:UC02_TEST_DB_PASSWORD=''
mvn -q '-Dtest=PostgresCustomerIT,PostgresServicePolicyIT,PostgresServiceCatalogIT,PostgresAssetManagementIT,PostgresAssetPlacementIT,PostgresAuthIT,PostgresHostAccountManagementIT,PostgresPasswordResetIT,PostgresProfileIT' test
mvn -q -DskipTests package
git diff --check
~~~

Các ca PostgreSQL đã xác minh migration V1–V11 trên database mới; nâng cấp V10→V11 giữ hồ sơ, ghi chú và chuẩn hóa giấy tờ; từ chối dữ liệu cũ trùng/thiếu/sai mà không để lại thay đổi một phần.

Đã xác minh tranh chấp cùng version, hai xe độc lập, thêm xe đồng thời, hai tạo/cập nhật thành giấy tờ trùng, constraint unique thực tế, không fetch collection xe khi lấy danh sách Customer và rollback cả lỗi tức thời lẫn deferred commit cho bốn thao tác ghi.

Đã chạy hồi quy xác thực/đăng ký, Google onboarding, hồ sơ cá nhân, quản lý tài khoản Host, tài sản/bố trí tài sản và danh mục/chính sách dịch vụ. Các kiểm thử OpenAPI xác nhận schema lỗi, quyền, cookie và CSRF trên tám endpoint; nhóm Swagger kiểm tra cùng security object.

## Phạm vi kiểm chứng và lưu ý vận hành

Đã kiểm chứng trên PostgreSQL chuyên dụng thực; chưa chạy nhánh Testcontainers/Docker hoặc áp dụng migration lên database ứng dụng. PostgreSQL tạm được dừng sau kiểm thử. Để chạy lại bộ PostgreSQL cần khởi động database thử tương ứng hoặc dùng Testcontainers.

Khi triển khai lên dữ liệu hiện hữu, V11 có thể dừng nếu giấy tờ trùng sau chuẩn hóa hoặc dữ liệu cũ vi phạm bất biến. Cần xử lý dữ liệu nguồn có kiểm soát rồi chạy lại; không sửa migration đã triển khai hoặc bỏ qua kiểm tra.

Không có frontend trong phạm vi này. Hướng dẫn frontend giữ nội dung chỉnh sửa và tải lại dữ liệu khi nhận 409 nằm trong [hợp đồng UC21](UC21.md).

Log và tổng hợp kết quả lần chạy nằm trong target/uc21-regression-final.log, target/uc21-postgres-regression.log, target/uc21-package.log và các báo cáo Surefire.

