# Khắc phục UC36 trùng version migration với UC29

Log khởi động ngày 14/11/2026 báo `Migration checksum mismatch for migration version 14`: database có checksum `2066763689`, bản UC36 cục bộ có checksum `1006642772`.

Kiểm tra chỉ đọc lịch sử database xác nhận V14 đã chạy thành công là `V14__rental_contract_amendments.sql` của UC29, không phải migration cấu hình dịch vụ phòng. Database chưa có cột `room_service_configs.application_source`. Lỗi Spring Session/JPA/Tomcat là hậu quả khi Flyway validation thất bại; `BUILD SUCCESS` cuối log không xác nhận ứng dụng đang chạy.

## Bản sửa

- Khôi phục nguyên bản `V14__rental_contract_amendments.sql` từ commit `2af2beb` trên `origin/feature/uc29_giahanhopdongthue`; checksum đúng `2066763689` đã áp dụng trong database.
- Chuyển migration UC36 sang `V15__room_service_configuration.sql`, giữ nguyên nội dung và checksum `1006642772`.
- Giữ nguyên lịch sử V14 và dữ liệu phụ lục hợp đồng. V15 chỉ bổ sung nguồn dịch vụ tại phòng theo quy tắc UC36.
- Kiểm thử discovery cố định tên/checksum của cả hai migration, đồng thời kiểm thử nâng cấp từ V14 lên V15 bảo toàn nguyên bản lịch sử V14.

Không chạy `flyway repair`, sửa checksum trong lịch sử, bỏ validation hoặc bật out-of-order để xử lý xung đột này.

Bản sửa này dành cho trạng thái đã xác minh trong log: V14 của UC29 đã thành công và UC36 chưa chạy. Database khác từng áp dụng V14 của UC36 cần được đối chiếu riêng trước khi chuyển phiên bản; không sửa lịch sử của database đó theo suy đoán.

## Khởi động lại

Chạy từ thư mục backend:

```powershell
.\mvnw.cmd clean spring-boot:run
```

`clean` cần thiết một lần sau khi đổi tên resource: `spring-boot:run` riêng lẻ không xóa file cũ `target/classes/db/migration/V14__room_service_configuration.sql`. Sau clean, classpath phải chỉ còn V14 của UC29 và V15 của UC36.

Xác nhận có dòng `Started QuanLyVanHanhBatDongSanBackendApplication` và HTTP response từ `/api/v1/auth/csrf`. Migration V15 kiểm tra dữ liệu cũ trước khi gán nguồn; nếu không đủ bằng chứng thì rollback và báo lỗi cụ thể, không tự sửa lịch sử.

## Kết quả xác minh ngày 14/11/2026

- `mvnw.cmd clean test -Dtest=FlywayMigrationDiscoveryTest` thành công. Classpath chỉ có V14 gốc UC29 và V15 UC36; không còn resource V14 UC36 cũ.
- `PostgresRoomServiceConfigurationIT` và `FlywayMigrationDiscoveryTest`: 75 ca, 0 failure/error/skipped trên PostgreSQL 18.6 riêng. Đã kiểm tra database trống, nâng cấp V14→V15, giữ nguyên metadata V14 và từ chối nguồn dịch vụ không chứng minh được.
- Database ứng dụng: kiểm tra chỉ đọc trước nâng cấp xác nhận cả hai cấu hình phòng đủ điều kiện backfill. Flyway validate đủ 16 migration, áp dụng V15 thành công; hai cấu hình được ghi nguồn `BUILDING_INHERITED`.
- Đối chiếu số lượng và dấu vân tay dữ liệu trước/sau xác nhận hai phụ lục hợp đồng, sáu revision giá, dữ liệu cũ của hai cấu hình phòng và toàn bộ 15 bản ghi lịch sử đến V14 giữ nguyên.
- Khởi động profile dev bằng JDK 25.0.2, `ddl-auto=validate`, tắt DevTools restart và dùng cổng kiểm tra 18080: có dòng `Started ...`; `GET /api/v1/auth/csrf` trả HTTP 200. Tiến trình xác minh đã dừng sau kiểm tra.
- `git diff --check` đạt. Chưa chạy lại toàn bộ suite backend trong lần sửa số migration này; số liệu lần triển khai ban đầu nằm trong tài liệu UC36.

Log: `target/uc36-migration-discovery.log`, `target/uc36-migration-postgres.log`, `target/uc36-migration-startup.log`; đối chiếu dữ liệu: `target/uc36-migration-database-before.tsv` và `target/uc36-migration-database-after.tsv`. Đây là artifact build cục bộ, sẽ mất khi `mvn clean`.
