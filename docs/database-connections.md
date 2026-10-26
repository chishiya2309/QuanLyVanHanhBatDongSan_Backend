# Kết nối PostgreSQL trong môi trường phát triển

Profile `dev` mặc định dùng tối đa **3 kết nối** Hikari, giữ **1 kết nối idle** và trả các kết nối idle dư về PostgreSQL sau khoảng **60 giây**. Mỗi instance backend có pool riêng. Có thể cấu hình bằng `.env`:

```properties
DB_POOL_MAX_SIZE=3
DB_POOL_MIN_IDLE=1
DB_POOL_IDLE_TIMEOUT_MS=60000
DB_APPLICATION_NAME=crm-backend-dev
```

Giữ `DB_POOL_MIN_IDLE <= DB_POOL_MAX_SIZE`. Chọn giới hạn theo tổng ngân sách kết nối của database và số instance chạy đồng thời. Flyway PostgreSQL cần chỗ cho ít nhất hai kết nối trong quá trình khởi động; không hạ pool xuống 1 để xử lý lỗi hết slot.

## Lỗi SQLSTATE 53300

`remaining connection slots are reserved for roles with the SUPERUSER attribute` nghĩa là PostgreSQL không còn slot cho tài khoản ứng dụng. Tăng timeout không tạo thêm slot. Migration có thể đã validate xong nhưng chưa được áp dụng.

Kiểm tra bằng một kết nối SQL đang có, chỉ đọc:

```sql
SHOW max_connections;
SHOW reserved_connections;
SHOW superuser_reserved_connections;

SELECT application_name, state, count(*) AS connections
FROM pg_stat_activity
WHERE backend_type = 'client backend'
GROUP BY application_name, state
ORDER BY connections DESC;

SELECT version, success
FROM flyway_schema_history
ORDER BY installed_rank;
```

Đóng các backend hoặc kết nối công cụ SQL do mình quản lý khi không dùng; áp dụng pool nhỏ cho các instance cùng dùng database. Không ngắt hàng loạt phiên của người khác. Khi đủ slot, chạy lại `mvn spring-boot:run`; Flyway tiếp tục các migration còn thiếu. Kiểm tra dòng `Started ...` để xác nhận backend đã khởi động, kể cả khi Maven in `BUILD SUCCESS` sau lỗi Spring DevTools.

## Kết quả kiểm tra ngày 25/10/2026

Truy vấn chỉ đọc trên database được cấu hình cho thấy `max_connections=15`, `reserved_connections=0`, `superuser_reserved_connections=3`. Tại thời điểm kiểm tra có 10 kết nối idle mang tên `PostgreSQL JDBC Driver`, 1 kết nối idle `management-agent` và 1 kết nối chẩn đoán. Kết nối chẩn đoán đã đóng sau truy vấn. V1 và V2 đã áp dụng thành công; chưa có V3 trong lịch sử migration.

Không phát hiện tiến trình Java hoặc kết nối TCP đến cổng database trên máy chạy Codex tại thời điểm kiểm tra. Chưa xác định được chủ sở hữu của nhóm 10 kết nối JDBC; không ngắt các phiên đó. Cấu hình pool mới giảm mức tiêu thụ của các instance khởi động sau khi áp dụng, không tự giải phóng các kết nối do client khác giữ.

Sau thay đổi, Maven `package -DskipTests` thành công. Bản JAR chạy với profile `dev` trên PostgreSQL kiểm thử cục bộ (`max_connections=15`, 3 slot dành cho superuser), endpoint `/api/v1/auth/csrf` trả HTTP 200. Truy vấn trong lúc backend chạy thấy 2 kết nối idle mang tên `crm-backend-dev`; lịch sử migration cục bộ có V1–V3 thành công. Backend kiểm thử đã được dừng. Chưa xác nhận backend khởi động thành công trên Aiven sau khi giải phóng các kết nối bên ngoài; chưa chạy lại toàn bộ kiểm thử nghiệp vụ cho thay đổi cấu hình pool này.
