# Khôi phục lịch sử Flyway UC21 bị thiếu

> Sự cố sau merge UC24: nếu gặp `Found more than one migration with version 11`,
> xem [bản sửa trùng version V11](flyway-version-collision.md). Tài liệu dưới đây
> ghi nhận lần khôi phục trước đó; sau bản sửa mới, SQL đặt cọc dùng V11.1.

## Nguyên nhân

Ngày 11/11/2026, `mvn spring-boot:run` dừng tại `flywayInitializer` với lỗi
`Detected resolved migration not applied to database: 11`.

Database được cấu hình có V1–V10, sau đó là SQL V11 `deposit_contracts` ở
`installed_rank=12`, SQL V12 ở rank 13 và SQL V13 ở rank 14. Rank 11 trống;
không có bản ghi cho Java migration UC21
`db.migration.V11__customer_vehicle_management` (`type=JDBC`).

Hai cột `version`, toàn bộ bảy CHECK và index `ix_customers_host_name` do UC21
tạo đều đã tồn tại, đúng định nghĩa. Kiểm tra bằng JVM cũng xác nhận giấy tờ đã
được chuẩn hóa theo `ModelValues.optionalText` và `Locale.ROOT`. Đây là lịch sử
không còn đồng bộ với schema; chưa xác định ai hoặc thao tác nào đã làm mất
bản ghi. Khoảng trống rank không đủ để tự kết luận lịch sử bị xóa bởi người nào.

Flyway 12.4.0 đối chiếu migration theo cặp version/type: SQL V11 không thay thế
Java V11. Java V11 vẫn là `IGNORED` vì database đã lên V13 và `outOfOrder=false`.
Lỗi Spring Session/JPA/Tomcat là hậu quả khi Flyway không khởi tạo được.
`BUILD SUCCESS` của Maven trong log không có nghĩa ứng dụng đã khởi động.

## Phạm vi bản sửa

[Script khôi phục](sql/restore-uc21-flyway-history.sql) chỉ bổ sung bản ghi
Java UC21 bị thiếu vào rank 11. Không chạy lại V11, sửa migration đã phát hành,
thay đổi bản ghi SQL V11–V13, hoặc sửa dữ liệu Customer/Vehicle.

Script khóa lịch sử trong transaction, kiểm tra đúng lịch sử của sự cố, kiểu/
default/nullability của cột version, định nghĩa và trạng thái validated của bảy
CHECK, cùng cấu trúc index. Sai điều kiện thì toàn bộ transaction thất bại.
Chạy lại khi bản ghi Java đúng đã tồn tại là no-op. `installed_on` là thời điểm
khôi phục; không giả định thời điểm chạy migration ban đầu. `execution_time=0`
vì lần khôi phục chỉ ghi metadata.

Không dùng script để đánh dấu thành công một migration chưa chạy. Trước khi
tái sử dụng trên database khác, phải kiểm tra cả dữ liệu đã chuẩn hóa bằng JVM,
schema và lịch sử; `ddl-auto=update` riêng lẻ không tạo đủ CHECK/index của UC21.

Ví dụ chạy từ thư mục backend, với kết nối PostgreSQL đã cấu hình qua các biến
`PGHOST`, `PGPORT`, `PGDATABASE`, `PGUSER`, `PGPASSWORD`, `PGSSLMODE`:

```powershell
psql -X --single-transaction --set=ON_ERROR_STOP=1 --file=docs/sql/restore-uc21-flyway-history.sql
mvn spring-boot:run
```

Trong SQL editor, dùng `BEGIN`, toàn bộ nội dung script, rồi `COMMIT` trong cùng
phiên. Nếu lỗi, `ROLLBACK`; không tiếp tục ghi metadata bằng tay.

## Tránh tái diễn

Đồng bộ migration giữa các nhánh và cấp version duy nhất cho migration mới.
Giữ nguyên migration đã áp dụng và các bản ghi lịch sử hiện có. Khi chuyển
nhánh dùng chung database, đối chiếu cả `version`, `type`, `script`, không chỉ
version. Database phát triển riêng giúp tránh schema của nhánh khác đi trước.

Không bật `out-of-order` hoặc bỏ qua validation để xử lý sự cố này: V11 đã tạo
các cột/ràng buộc, chạy lại sẽ vấp lỗi đối tượng đã tồn tại. `flyway repair` cũng
không tự phục hồi bản ghi thành công bị thiếu cho migration đang `IGNORED`.

## Kết quả xác minh ngày 11/11/2026

- 7 tình huống trên PostgreSQL thật trong schema kiểm thử tạm, luôn rollback:
  khôi phục/chạy lặp lại giữ dữ liệu; từ chối thiếu cột, thiếu CHECK, CHECK yếu
  hơn, index sai, rank bị chiếm, và lịch sử JDBC không tương thích.
- Dry-run trên schema ứng dụng và kiểm tra chuẩn hóa JVM cho cả 11 Customer
  thành công; transaction dry-run đã rollback trước khi áp dụng chính thức.
- Đã khôi phục duy nhất bản ghi Java UC21 ở rank 11. Flyway validate thành công
  14 migration; không có migration cần chạy thêm.
- `mvn spring-boot:run` với profile dev, cổng kiểm thử 18080,
  `spring.jpa.hibernate.ddl-auto=validate` và tắt DevTools restart đã báo
  `Started QuanLyVanHanhBatDongSanBackendApplication`. Endpoint
  `/api/v1/auth/csrf` trả HTTP 200. Tiến trình kiểm thử đã dừng sau xác minh.
- 26 kiểm thử `CustomerModelTest`, `VehicleModelTest`,
  `DatabasePoolConfigurationTest` đạt; `git diff --check` đạt. Chưa chạy lại
  toàn bộ bộ kiểm thử API/PostgreSQL nghiệp vụ trong lần xử lý này.

Flyway vẫn cảnh báo database V13 mới hơn migration mới nhất trong nhánh hiện
tại (V11). Đây là cảnh báo do dùng database đã được nhánh khác nâng cấp; không
chặn khởi động sau khi khôi phục. Không sao chép hoặc giả tạo các SQL migration
V11–V13 đang thiếu trong nhánh này.

Log xác minh nằm trong `target/flyway-recovery-startup.log` và
`target/flyway-recovery-tests.log` (thư mục build, không commit).

Tham khảo chính thức: [Flyway validation error codes](https://documentation.red-gate.com/flyway/reference/exit-codes-and-error-codes/validate-error-codes)
và [out-of-order](https://documentation.red-gate.com/fd/flyway-out-of-order-setting-277579015.html).
