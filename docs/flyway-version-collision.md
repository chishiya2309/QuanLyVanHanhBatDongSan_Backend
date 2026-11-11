# Sửa hai migration trùng version 11

Sau khi merge UC24, Flyway phát hiện cả Java
`V11__customer_vehicle_management` và SQL `V11__deposit_contracts.sql`.
Mỗi version phải duy nhất, kể cả khi hai migration khác loại.
Spring Session/JPA/Tomcat không khởi tạo được là lỗi kéo theo.

Giữ Java UC21 ở V11 và đổi **tên** SQL đặt cọc thành
`V11_1__deposit_contracts.sql` (version `11.1`). Nội dung SQL và checksum
`-1352188603` giữ nguyên. V11.1 nằm sau V11 và trước V12/V13 đã có trong
database dùng chung; không chiếm version của migration nhánh khác.

## Database đã áp dụng SQL V11

Chỉ đổi tên file sẽ khiến lịch sử SQL V11 không khớp và V11.1 bị xem là chưa
chạy. Chạy [script đồng bộ lịch sử](sql/renumber-deposit-contracts-flyway-history.sql)
một lần trước khi khởi động bản code mới. Script khóa bảng lịch sử, yêu cầu
Java UC21 V11 đã thành công, kiểm tra loại/tên/checksum/trạng thái của SQL V11
và từ chối nếu V11.1 đã bị chiếm. Nó chỉ đổi `version` và `script` của bản ghi
SQL đặt cọc; các metadata khác, SQL V12/V13, schema và dữ liệu giữ nguyên.
Chạy lặp lại sau khi đồng bộ đúng là no-op. Một câu lệnh `DO` đảm bảo tính
nguyên tử cả khi SQL client bật autocommit.

Không chạy script này trên database chưa áp dụng SQL V11. Database mới chỉ cần
chạy Flyway bình thường theo thứ tự V1–V11–V11.1. Nếu checksum hoặc lịch sử
khác điều kiện, đối chiếu migration gốc trước khi xử lý; không bỏ validation,
không dùng `repair` hàng loạt hoặc bật `out-of-order` để chạy lại SQL.

Với các biến kết nối `PGHOST`, `PGPORT`, `PGDATABASE`, `PGUSER`, `PGPASSWORD`,
`PGSSLMODE` đã cấu hình:

```powershell
psql -X --set=ON_ERROR_STOP=1 --file=docs/sql/renumber-deposit-contracts-flyway-history.sql
mvn clean spring-boot:run
```

Lệnh `clean` loại file `target/classes/db/migration/V11__deposit_contracts.sql`
cũ; `spring-boot:run` riêng lẻ không dọn resource đã đổi tên. Khi xác nhận khởi
động, kiểm tra dòng `Started QuanLyVanHanhBatDongSanBackendApplication` và HTTP
response; Maven có thể vẫn báo `BUILD SUCCESS` sau lỗi DevTools.

Database dùng chung đang ở V13, mới hơn V11.1 của nhánh này. Cảnh báo đó không
chặn khởi động; không tạo file V12/V13 giả để che cảnh báo.

## Kiểm thử

`FlywayMigrationDiscoveryTest` resolve SQL lẫn Java từ classpath thực, nên bắt
được lỗi trùng version ngay trong bộ test thường dù các API test dùng H2 và tắt
Flyway. Các bài PostgreSQL đã cập nhật danh sách version mong đợi để nhận V11.1.

```powershell
mvn clean test '-Dtest=FlywayMigrationDiscoveryTest,DepositContractServiceTest'
```

Kết quả xác minh ngày 11/11/2026:

- 16 kiểm thử discovery/nghiệp vụ đặt cọc đạt; không failure/error/skipped.
- PostgreSQL thật trong schema tạm: cả 12 migration chạy trên schema trống;
  bản sao lịch sử V1–V13 chỉ thay đổi đúng hai trường của một bản ghi, chạy lặp
  lại không đổi; từ chối checksum sai, V11.1 bị chiếm, thiếu Java UC21 hoặc có
  thêm Java V11 khác. Schema tạm đã được dọn.
- Database ứng dụng đã đồng bộ đúng một bản ghi SQL đặt cọc. Flyway validate
  thành công 14 migration, không có migration cần chạy thêm. Snapshot metadata
  trước/sau ở `target/flyway-history-before.tsv` và `target/flyway-history-after.tsv`.
- Khởi động profile dev trên cổng 18080, giữ pool mặc định, tắt DevTools restart
  và dùng `spring.jpa.hibernate.ddl-auto=validate`: có dòng `Started ...`;
  `GET /api/v1/auth/csrf` trả HTTP 200. Phiên kiểm tra đã dừng sau xác minh.
- `git diff --check` đạt. Chưa chạy toàn bộ API/PostgreSQL IT nghiệp vụ trong
  lần sửa này; bảy bài IT cố định danh sách version đã được cập nhật và biên dịch.

Log: `target/flyway-fix-tests.log`, `target/flyway-fix-postgres.log`,
`target/flyway-fix-apply.log`, `target/flyway-fix-startup.log`. Đây là dữ liệu
kiểm tra cục bộ trong thư mục build, sẽ mất khi chạy `mvn clean`.

Tham khảo: [Flyway versioned migrations](https://documentation.red-gate.com/fd/versioned-migrations-273973333.html).
