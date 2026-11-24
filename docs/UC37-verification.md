# Xác minh UC37 – 14/11/2026

Môi trường: Windows, JDK 25.0.2, Maven Wrapper, target Java 22 giữ nguyên; PostgreSQL 18.6 trên database kiểm thử riêng. Không áp dụng migration vào database vận hành.

| Nhóm kiểm tra | Số ca | Failure | Error | Skipped |
|---|---:|---:|---:|---:|
| Toàn bộ unit/API hiện có và PostgreSQL UC37, 50 lớp | 871 | 0 | 0 | 0 |
| Xác minh cuối UC37 sau bổ sung kiểm tra phiên không dùng cache JPA, 4 lớp | 145 | 0 | 0 | 0 |
| Hồi quy PostgreSQL UC19, UC20, UC36 | 226 | 0 | 0 | 0 |

Các nhóm có ca chạy lặp; không cộng các dòng thành số kiểm thử độc lập.

Nhóm xác minh cuối gồm MeterReadingApiTest (64), MeterBatchRecoveryTest (2), PostgresMeterReadingIT (78), FlywayMigrationDiscoveryTest (1).

Lệnh chạy:

~~~powershell
.\mvnw.cmd '-Dtest=*Test,*Tests,PostgresMeterReadingIT' test
.\mvnw.cmd '-Dtest=MeterReadingApiTest,MeterBatchRecoveryTest,PostgresMeterReadingIT,FlywayMigrationDiscoveryTest' test
.\mvnw.cmd '-Dtest=PostgresRoomServiceConfigurationIT,PostgresServiceCatalogIT,PostgresServicePolicyIT' test
~~~

Lượt hồi quy PostgreSQL thực tế chạy cùng PostgresMeterReadingIT; bảng trên chỉ tính 226 ca của ba lớp UC19/20/36 để tách khỏi nhóm UC37. Hạ tầng PostgreSQL bên ngoài dùng UC02_TEST_JDBC_URL với database tên uc02_test_uc37 hoặc uc02_test_uc37final. Các log cục bộ lưu tại thư mục output của workspace: uc37-full-suite.log, uc37-final-verification.log, uc37-postgres-regression.log.

Đã kiểm chứng:

- Bảo toàn số thập phân dài, chỉ số 0 và tiêu thụ 0; không chuyển ô trống thành 0.
- Baseline từ Host hoặc snapshot hợp lệ; thiếu reading trước không trở thành lần ghi đầu; snapshot xác nhận muộn không thay baseline đã lưu.
- Nhiều dịch vụ/phần kỳ vẫn chỉ đếm một phòng; sửa hoặc gửi lại không tăng sai tiến độ.
- Batch thành công một phần, toàn bộ lỗi, toàn bộ thành công; mục độc lập giữ version hợp lệ; thu hồi phiên dừng phần chưa xử lý và giữ kết quả đã commit.
- Hai request tạo/cập nhật đồng thời; kỳ hoặc invoice bị khóa sau GET; DRAFT vẫn cho sửa.
- Cập nhật root và start kế thừa của child nguyên tử; lỗi lúc ghi hoặc deferred commit rollback cả hai; database từ chối cập nhật riêng parent làm đứt chuỗi.
- GET lỗi sau lưu không hoàn tác dữ liệu hoặc giả tiến độ bằng 0.
- Trạng thái phiên được đọc trực tiếp từ DB ngay cả khi EntityManager đã cache session.
- Nâng cấp V15 → V16 giữ dữ liệu cũ, checksum V1–V15; không sinh kỳ hoặc reading giả.
- OpenAPI đủ các route và yêu cầu cookie + CSRF cho request ghi; git diff --check sạch.

Phạm vi xác minh: writer kỳ/invoice/bàn giao tương lai được mô phỏng bằng hợp đồng nội bộ và transaction/database. Chưa có tích hợp module phát hành hóa đơn hoặc tạo bàn giao hoàn chỉnh. Mất kết nối tại commit được mô phỏng bằng exception tại bộ điều phối để kiểm tra UNKNOWN và không retry, không phải thử nghiệm cắt mạng thật.

Giới hạn sử dụng: module kỳ phải cấp kỳ thật và tập nghĩa vụ đầy đủ qua PeriodRegistrationService. UC37 không tự tạo/chia kỳ từ hợp đồng. Xem [hợp đồng tích hợp và API](UC37.md).
