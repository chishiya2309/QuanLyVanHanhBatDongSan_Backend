# UC19 — Quản lý danh mục dịch vụ

Backend dùng `CatalogService` để biểu diễn Entity `Service` trên sơ đồ 07. Tầng điều phối là `ServiceCatalogService` → `ServiceCatalogServiceImpl`. Các interface quản lý phòng/tòa nhà hiện có không phải Entity cấu hình dịch vụ.

## Điện/Nước và thiết lập giá

Mỗi Host được cấp `ELECTRICITY` (Điện, kWh, METERED) và `WATER` (Nước, m³, METERED). `HostAccountCreator` gọi provisioning trong cùng transaction, dùng chung cho đăng ký thường và Google. V9 bổ sung cho Host hiện hữu. Provisioning khóa Host và nhận diện bằng mã hệ thống; gọi lại không đặt lại tên/giá/trạng thái.

**Điều chỉnh đặc tả UC19:** dịch vụ cấp sẵn ban đầu có `pricingStatus=UNCONFIGURED`, `active=false`, không có revision. `defaultPrice`, `currentPriceRevisionId`, `effectiveFrom` là null. Host bắt buộc nhập giá tại danh mục trước khi dùng cho cấu hình mới. Không có giá mặc định 0, giá mẫu hay giá suy đoán.

PUT đầu tiên với đầy đủ tên/đơn vị/giá/version tạo revision, chuyển CONFIGURED và bật dịch vụ nguyên tử. Giá 0 là một mức miễn phí do Host chủ động nhập. CONFIGURED không quay về UNCONFIGURED; thiếu lịch sử khi đã CONFIGURED là lỗi dữ liệu. Dịch vụ tự thêm luôn có revision ban đầu và active=true. GET không provision hoặc sửa dữ liệu.

Nếu Host nhập giá đầu qua PATCH policy UC20 thì chỉ chuyển CONFIGURED, vẫn giữ active=false. Host phải bật qua endpoint trạng thái UC19 trước khi tạo cấu hình áp dụng mới. Hai cách nhập giá đầu dùng chung lịch sử, không có giá độc lập giữa hai use case.

## REST API

Tất cả endpoint chỉ dành cho HOST. Dịch vụ không tồn tại và dịch vụ Host khác cùng trả 404. Không nhận hostId/accountId từ client. Thành công dùng `{status,message,data}`; lỗi dùng `{timestamp,status,path,error,message,fieldErrors}`. Tất cả response có `Cache-Control: no-store`.

| Method | URL | Request | Thành công |
|---|---|---|---|
| GET | `/api/v1/services` | Không body | 200, toàn bộ danh mục name ASC/id ASC |
| GET | `/api/v1/services/{serviceId}` | Không body | 200, chi tiết |
| POST | `/api/v1/services` | name, unit, method, defaultPrice | 201, chi tiết và Location |
| PUT | `/api/v1/services/{serviceId}` | name, unit, defaultPrice, version | 200, chi tiết mới |
| PATCH | `/api/v1/services/{serviceId}/status` | active, version | 200, chi tiết mới |

Danh sách chưa phân trang, gồm đang bật, đã tắt và chưa thiết lập giá. Các lịch sử được đọc theo lô trong snapshot REPEATABLE_READ; không N+1.

`CatalogServiceResponse`: `id`, `systemCode` (nullable), `name`, `unit`, `method`, `active`, `pricingStatus`, `defaultPrice` (nullable), `currentPriceRevisionId` (nullable), `effectiveFrom` (nullable, ISO-8601 UTC), `version`.

Tên và đơn vị strip khoảng trắng, bắt buộc, tối đa 255/50 ký tự. Method: METERED/FIXED/QUANTITY/CUSTOM. Giá là JSON number nguyên VND, không âm, tối đa 19 chữ số, không làm tròn. CUSTOM cũng bắt buộc giá danh mục. Version là JSON integer không âm, active là JSON boolean. Thiếu/null không được hiểu thành 0/false. Trường ngoài hợp đồng bị từ chối riêng cho UC19; PUT không nhận method.

### Cookie và CSRF

Giữ cookie đăng nhập `crm_access`. Lấy CSRF bằng `GET /api/v1/auth/csrf` với cùng cookie jar; gửi cookie `crm_csrf` và header `X-CSRF-TOKEN` cho POST/PUT/PATCH. Dùng `credentials: 'include'` khi gọi từ frontend. GET không yêu cầu CSRF. Không dùng một token CSRF cũ sau khi luồng đăng nhập thay đổi token.

Ví dụ với cookie jar đã đăng nhập:

```powershell
curl.exe -b cookies.txt -c cookies.txt http://localhost:8080/api/v1/auth/csrf
# Lấy data.token của response, truyền vào X-CSRF-TOKEN cho các request ghi.
curl.exe -b cookies.txt http://localhost:8080/api/v1/services
```

Tạo Internet — `POST /api/v1/services`:

```json
{"name":"Internet","unit":"tháng","method":"FIXED","defaultPrice":100000}
```

Nhập giá Điện lần đầu — `PUT /api/v1/services/{electricityId}`:

```json
{"name":"Điện","unit":"kWh","defaultPrice":3500,"version":0}
```

Chỉ sửa thông tin: gửi lại giá hiện có với tên/đơn vị mới và version mới nhất. Sửa giá: gửi cùng request với giá mới. PUT có dữ liệu hoàn toàn giống hiện tại trả 200, không đổi version/revision.

Tắt — `PATCH /api/v1/services/{serviceId}/status`:

```json
{"active":false,"version":1}
```

Bật lại: gửi `active=true` và version mới nhất. Tải lại dữ liệu sau thành công. Khi nhận 409, hiển thị thông tin mới để Host xem xét; không tự retry request bằng version mới.

### Mã lỗi

| HTTP | Trường hợp / message |
|---|---|
| 400 | Dữ liệu không hợp lệ; fieldErrors chỉ trường cần sửa |
| 401 | Phiên đăng nhập không hợp lệ. Vui lòng đăng nhập lại |
| 403 | Bạn không có quyền thực hiện chức năng này; CSRF dùng hợp đồng hiện có |
| 404 | Không thể truy cập dịch vụ được yêu cầu |
| 409 | Dữ liệu dịch vụ đã thay đổi. Vui lòng tải lại dữ liệu |
| 409 | Trạng thái dịch vụ không còn phù hợp. Vui lòng tải lại dữ liệu; fieldErrors.active chứa trạng thái hiện tại |
| 409 | Vui lòng thiết lập đơn giá trước khi bật dịch vụ |
| 409 | Không thể cập nhật đơn giá tại thời điểm được xác định |
| 500 | Không thể tải danh mục dịch vụ / Không thể tải thông tin dịch vụ |
| 500 | Thêm dịch vụ không thành công / Cập nhật dịch vụ không thành công / Thay đổi trạng thái dịch vụ không thành công |

Lỗi không gắn với trường có fieldErrors={}. Không trả SQL/stack trace. Lỗi truy vấn không được coi là danh mục rỗng hoặc giá chưa thiết lập.

## Lịch sử, version và transaction

UC20 mở rộng lịch sử bằng migration V10 và dùng chung PriceRevisionService. API UC19 giữ nguyên hợp đồng; phương pháp tính chỉ sửa qua UC20 khi chưa có dấu khóa sử dụng. Khi UC19 sửa giá, cờ ngày lẻ đã thiết lập qua UC20 được giữ nguyên. Revision cấp dưới dùng owner riêng, không bị truy vấn giá danh mục chọn nhầm. Xem [UC20](UC20.md).

Giá chỉ nằm trong `PriceRevision`, không có cột defaultPrice sửa độc lập. Khoảng `[effectiveFrom,effectiveTo)` liên tiếp từ revision đầu, đúng một khoảng mở. Mốc price_initialized_at lưu lần thiết lập đầu để phát hiện mất revision đầu kể cả khi giá hiện tại còn tồn tại. Sửa tên/đơn vị không tạo revision. Đổi giá khép và flush revision cũ trước khi insert revision mới trong cùng transaction. Nội dung giá và điều kiện cũ bất biến. Revision đầu qua UC19 có enabled=true/prorate=false; UC20 có thể chọn prorate hợp lệ ngay khi nhập giá đầu. UC19 đổi giá luôn giữ enabled/prorate của revision trước.

Mọi mutation khóa PESSIMISTIC_WRITE trên dịch vụ thuộc Host, kiểm tra version, sau đó lấy Clock UTC chuẩn hóa microsecond. `@Version` tăng khi aggregate thực sự thay đổi; mutation_counter nội bộ bảo đảm tăng cả với thay đổi chỉ ở revision hoặc cùng timestamp. DTO trả version sau flush. Hai request cùng version chỉ một request thành công. Từ chối đồng hồ lùi và mốc đổi giá không lớn hơn effectiveFrom hiện tại, không cộng thời gian giả.

Tắt/bật danh mục chỉ đổi active, không sửa/khép/tạo giá, không đổi revision.enabled. Sửa giá khi đang tắt vẫn giữ tắt. Không cascade delete lịch sử. Mọi lỗi, kể cả flush/commit, rollback toàn bộ; chỉ ràng buộc xung đột đã biết được ánh xạ sang 409.

`ServiceCatalogService.resolveRateAt(serviceId, basisAt)` là truy vấn nội bộ có kiểm tra Host, trả CatalogRate bất biến gồm basisAt, revisionId, Money, prorate, enabled. Không loại giá vì active hiện tại=false. Thiếu/gap lịch sử hoặc không có revision tại basisAt trả lỗi, không lấy giá hiện tại thay thế.

Khi tích hợp tính phí, basisAt là đầu chu kỳ hợp đồng gốc. Giá đổi giữa kỳ chỉ được chọn từ chu kỳ tiếp theo của từng hợp đồng; ngày lập hóa đơn không quyết định đơn giá. UC20 đã bổ sung Entity cấu hình và resolver kế thừa phòng → tòa nhà → danh mục. Ngoại lệ cấu hình mới giữa kỳ và calculator/hóa đơn vẫn thuộc phạm vi triển khai sau.

## Migration và kiểm thử

V9 tạo catalog_services/service_price_revisions, FK không cascade, UNIQUE(host_id,system_code), CHECK giá/thời gian/trạng thái và exclusion constraint với btree_gist chống chồng khoảng. V10 mở rộng owner của revision mà không đổi lịch sử UC19. PostgreSQL phải cho phép tạo extension. UNCONFIGURED chỉ hợp lệ cho mã hệ thống, active=false; tính đầy đủ/tiếp nối lịch sử được kiểm tra trong Service. Các API UC19 không sửa/xóa lịch sử, không đặt giá quá khứ/tương lai hoặc đổi method; thay đổi method được kiểm soát qua UC20.

Chạy tại thư mục backend:

```powershell
.\mvnw.cmd test
# Dùng Testcontainers nếu có Docker; hoặc cấu hình database PostgreSQL kiểm thử chuyên dụng:
$env:UC02_TEST_JDBC_URL='jdbc:postgresql://localhost:5432/uc02_test_uc19'
$env:UC02_TEST_DB_USER='uc02_test'
$env:UC02_TEST_DB_PASSWORD='<test-password>'
.\mvnw.cmd '-Dtest=PostgresServiceCatalogIT' test
```

Integration test xóa dữ liệu trong database kiểm thử; chỉ chấp nhận tên database uc02_test hoặc uc02_test_<suffix>. Test PostgreSQL bao gồm toàn bộ API suite, migration mới/nâng cấp, cạnh tranh cùng version, lỗi flush/deferred commit, rollback khởi tạo Host và các ràng buộc thật. H2 chỉ dùng cho API/validation, không chứng minh hành vi PostgreSQL.

## Kết quả kiểm chứng ngày 06/11/2026

Toolchain thực tế: JDK 26, biên dịch với target Java 25 theo pom; PostgreSQL 18.0 chạy tạm trên loopback, không dùng database ứng dụng. Chưa chạy bằng JDK 25 riêng hoặc triển khai lên môi trường ứng dụng.

| Nhóm | Số ca đạt | Failure / error / skip cuối cùng |
|---|---:|---|
| Toàn bộ kiểm thử thường, gồm API/validation/OpenAPI/đăng ký/Google và hồi quy | 457 | 0 / 0 / 0 |
| PostgreSQL UC19, gồm 36 ca API và 16 ca migration/cạnh tranh/rollback | 52 | 0 / 0 / 0 |
| PostgreSQL các module xác thực, tài khoản Host, tài sản, bố trí, mật khẩu và hồ sơ | 255 | 0 / 0 / 0 |
| Tổng PostgreSQL | 307 | 0 / 0 / 0 |

Các lệnh thực tế đã chạy:

```powershell
.\mvnw.cmd -q test
.\mvnw.cmd -q '-Dtest=PostgresServiceCatalogIT,PostgresAuthIT,PostgresAssetManagementIT,PostgresAssetPlacementIT,PostgresHostAccountManagementIT,PostgresPasswordResetIT,PostgresProfileIT' test
.\mvnw.cmd -q '-Dtest=PostgresAssetManagementIT,PostgresAssetPlacementIT' test
git diff --check
```

Lượt gom PostgreSQL ban đầu có hai lỗi tìm kiếm tiếng Việt ở bộ tài sản vì database tạm dùng LC_CTYPE=C, không lower chữ hoa có dấu. Đã xác nhận bằng truy vấn trực tiếp và chạy lại toàn bộ 99 ca tài sản/bố trí trên database mới với locale provider builtin/C.UTF-8; cả 99 ca đạt. Bảng trên tổng hợp kết quả mới nhất của từng suite. Không sửa nghiệp vụ tìm kiếm tài sản để xử lý cấu hình môi trường kiểm thử này.

Log trong target: uc19-final-tests.log (457 ca), uc19-postgres-final.log (lượt gom PostgreSQL), uc19-postgres-unicode.log (99 ca chạy lại). Báo cáo chi tiết cuối cùng nằm trong target/surefire-reports. PostgreSQL tạm được dừng sau kiểm thử.
