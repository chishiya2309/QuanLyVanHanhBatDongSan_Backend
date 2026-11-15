# Chạy UC40 với database riêng và xử lý xung đột V18

Ngày kiểm chứng: 15/11/2026.

## Nguyên nhân lỗi khởi động

Kiểm tra database được cấu hình trong `.env` bằng transaction `READ ONLY` xác nhận:

| Nguồn | Version | Script | Checksum |
|---|---|---|---|
| Database dùng chung, success=true | 18 | V18__room_tenancy_handover.sql | -1976289853 |
| Migration UC40 trước khi sửa | 18 | V18__funding_sources.sql | 595878392 |
| Migration UC40 hiện tại | 19 | V19__funding_sources.sql | 595878392 |

Hai chức năng đã dùng trùng version 18. Database dùng chung chưa có các bảng UC40: supported_banks, funding_sources, payments, cash_entries, bank_transfers, room_payment_policies. Đã đổi tên file UC40 sang V19 và giữ nguyên nội dung/checksum. Đã clean resource cũ khỏi target, cập nhật test phát hiện migration và các test kiểm tra version mới nhất.

Lỗi Spring Session/JPA/Tomcat trong log ban đầu là hậu quả của Flyway validation. Dòng Maven BUILD SUCCESS không đủ xác nhận ứng dụng đã khởi động; cần kiểm tra log Started và HTTP.

## Chạy độc lập trên máy này

Trong thư mục backend, dùng PowerShell:

```powershell
.\scripts\LocalDatabase.ps1
mvn -Plocal spring-boot:run
```

Script tạo cluster nếu chưa có, khởi động PostgreSQL tại `127.0.0.1:55440` và tạo database `rentops_uc40_local` nếu chưa có. Không xóa dữ liệu khi chạy lại. Script kiểm tra data_directory để không tạo database nhầm vào server khác đang chiếm cổng. Profile Maven `local` kích hoạt các Spring profile `dev,local`; application-local.yaml cố định datasource localhost thay cho DB_URL trong `.env`. Backend dùng cổng mặc định của dự án, trừ khi truyền server.port riêng.

Trên máy hiện tại, script dùng PostgreSQL 18.6 đã có ở `../output/uc36-tests/runtime/pgsql/bin`. Máy khác cần PostgreSQL 18; có thể chỉ định thư mục binary:

```powershell
.\scripts\LocalDatabase.ps1 -PostgresBin 'C:\Program Files\PostgreSQL\18\bin'
```

Cluster được lưu tại `../output/uc40-migration-check/pgdata`, user `uc40_test`, xác thực trust và chỉ lắng nghe loopback. Cấu hình này dành cho phát triển cục bộ. Database riêng không có tài khoản hoặc dữ liệu từ database dùng chung; cần đăng ký Host thử nghiệm để sử dụng giao diện.

Kiểm tra hoặc dừng PostgreSQL sau khi đã dừng backend:

```powershell
.\scripts\LocalDatabase.ps1 -Action Status
.\scripts\LocalDatabase.ps1 -Action Stop
```

Lệnh `mvn spring-boot:run` không có `-Plocal` vẫn dùng cấu hình dev hiện có và DB_URL trong `.env`. Vì thiếu migration V18 gốc, lệnh đó chưa được xác nhận chạy với database dùng chung.

## Đồng bộ database dùng chung

Chưa tìm thấy bản gốc V18 bàn giao phòng trong working tree, target/JAR, các nhánh Git cục bộ/remote sau fetch, reflog, commit chưa được tham chiếu hoặc lịch sử editor đã kiểm tra. Người đã áp dụng migration cần đưa nguyên file `V18__room_tenancy_handover.sql` vào Git. Không dựng lại SQL dựa vào checksum.

Khi có file gốc:

1. Khôi phục đúng tên file V18 vào db/migration. Test discovery đã kiểm tra tên và checksum `-1976289853` khi file xuất hiện; V19 UC40 được cố định checksum `595878392`.
2. Chạy `mvn clean test` và integration test trên PostgreSQL riêng. Kiểm chứng cả database trống và nâng cấp từ bản sao V18 có dữ liệu bàn giao, đối chiếu lịch sử và dữ liệu trước/sau.
3. Chỉ sau khi kiểm chứng, chạy migration V19 trên môi trường dùng chung theo quy trình triển khai của nhóm. Flyway phải giữ nguyên bản ghi V18 đã áp dụng.

Database local hiện tại được tạo từ source đang có: V1–V17, V11.1 và V19, chưa có V18. Khi nhận được V18, cần dùng một database phát triển mới để kiểm tra thứ tự đầy đủ từ đầu; việc bỏ hoặc thay database cũ phải xử lý dữ liệu cần giữ trước. Không bật outOfOrder hoặc tắt validation để che sự thiếu hụt lịch sử.

Trong lần xử lý này không chạy repair/clean/migrate trên database dùng chung, không sửa schema history và không tắt validation. Chưa kiểm chứng đường nâng cấp thực tế V18→V19 vì thiếu SQL V18 gốc; các kiểm thử local không xác nhận tính đúng đắn của chức năng bàn giao phòng đó.

Để hạn chế lặp lại: commit migration cùng mã nguồn trước khi áp dụng lên database chung, không sửa migration đã áp dụng, thống nhất version với các nhánh đang phát triển và chạy migration trên database trống cùng bản sao dữ liệu của phiên bản trước khi tích hợp.

## Kết quả kiểm chứng thực tế

Runtime JDK 25.0.2, vẫn biên dịch Java release 22 trong pom; PostgreSQL 18.6 riêng. Không thay phiên bản Java hoặc Spring Boot.

| Kiểm tra sau khi chuyển V19 | Kết quả |
|---|---|
| FlywayMigrationDiscoveryTest, FundingRequestsTest, FundingSourceApiTest | 47 test, 0 failures/errors/skipped |
| FundingSourcePostgresIT | 26 test, 0 failures/errors/skipped |
| ProvisionalChargeServiceIntegrationTest | 31 test, 0 failures/errors/skipped |
| Backend thực với `-Plocal`, server.port=18080 | Started; Flyway đến V19; Hibernate schema validation đạt |
| GET /api/v1/auth/csrf | HTTP 200 |
| GET /api/v1/funding-sources không đăng nhập | HTTP 401 |
| Database ứng dụng local | V19 checksum 595878392, success=true; danh mục 12 ngân hàng |
| Script LocalDatabase Stop → Start → Status | Thành công |

Lệnh đã chạy cho các nhóm test:

```powershell
mvn clean test '-Dtest=FlywayMigrationDiscoveryTest,FundingRequestsTest,FundingSourceApiTest'
mvn -Puc40-postgres-it test-compile failsafe:integration-test failsafe:verify
mvn -Puc39-postgres-it test-compile failsafe:integration-test failsafe:verify
```

Các integration test dùng database riêng `uc40_test_migrationfix` và `uc39_test_migrationfix`, qua biến UC40_TEST_JDBC_URL/UC39_TEST_JDBC_URL và DB_USER/DB_PASSWORD tương ứng, không dùng database ứng dụng. Fixture có thao tác xóa dữ liệu; không trỏ các profile test vào database đang sử dụng.

Log tại `../output/uc40-migration-check/`: unit.log, postgres-it.log, uc39-regression.log, startup-local.log. Lượt này không chạy lại toàn bộ unit suite, Docker/Testcontainers hoặc runtime JDK 22. Backend kiểm chứng cổng 18080 đã được dừng sau kiểm tra; PostgreSQL local được giữ sẵn để chạy lệnh phát triển ở trên.
