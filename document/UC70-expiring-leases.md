# UC70 · Báo cáo phòng sắp trống

Các API yêu cầu Host đã xác thực. Với phiên trình duyệt, gửi cookie xác thực và dùng cơ chế CSRF của hệ thống cho PUT.

```http
GET /api/v1/reports/expiring-leases?fromDate=2026-10-21&toDate=2026-11-20&page=0&size=20&sort=daysRemaining,asc
```

Có thể lọc thêm theo `areaId` và `buildingId`. Khi lọc ngày, gửi đủ hai mốc ISO `yyyy-MM-dd`, chênh lệch tối đa 366 ngày và bao gồm cả hai đầu mút. Khi bỏ cả hai mốc, báo cáo dùng ngưỡng Host và lấy thêm các hợp đồng quá hạn. Ngày nghiệp vụ tính theo `Asia/Ho_Chi_Minh`.

Ví dụ response khi báo cáo rỗng

```json
{
  "status": 200,
  "message": "Đã tải báo cáo phòng sắp trống.",
  "data": {
    "asOfDate": "2026-10-21",
    "generatedAt": "2026-10-20T17:02:00Z",
    "filter": {
      "areaId": null,
      "buildingId": null,
      "fromDate": "2026-10-21",
      "toDate": "2026-11-20",
      "includesEarlierOverdue": false,
      "sort": "daysRemaining,asc"
    },
    "kpi": { "expiringContracts": 0, "expiringRooms": 0, "overdueContracts": 0 },
    "expiryGroups": [
      { "bucket": "OVERDUE", "total": 0, "items": [] },
      { "bucket": "DAYS_0_TO_7", "total": 0, "items": [] },
      { "bucket": "DAYS_8_TO_30", "total": 0, "items": [] },
      { "bucket": "OVER_30", "total": 0, "items": [] }
    ],
    "page": { "page": 0, "size": 20, "totalElements": 0, "totalPages": 0 },
    "warnings": []
  }
}
```

`total` của mỗi nhóm áp dụng cho toàn bộ kết quả. `items` chỉ gồm các hợp đồng thuộc trang hiện tại. `depositRequired` là tiền cọc theo hợp đồng. `depositHeld: null` biểu thị số thực giữ chưa xác định.

```http
GET /api/v1/host/settings/expiry-threshold

PUT /api/v1/host/settings/expiry-threshold
Content-Type: application/json

{"expiryThresholdDays": 45}
```

PUT thành công trả `{"status":200,"message":"Đã cập nhật ngưỡng theo dõi.","data":{"expiryThresholdDays":45,"source":"HOST_OVERRIDE"}}`. Host chưa thiết lập nhận `60` với nguồn `BACKEND_DEFAULT`.

## Kiểm thử

```powershell
.\mvnw.cmd '-Dtest=ExpiringLeaseReportApiTest,HostExpirySettingsServiceTest,RentalContractServiceTest' test
.\mvnw.cmd '-Dtest=PostgresExpiringLeaseReportIT' test
```

Integration test dùng PostgreSQL 18 qua Testcontainers. Để chạy trên PostgreSQL cục bộ, đặt `UC70_TEST_JDBC_URL`, `UC70_TEST_DB_USER` và `UC70_TEST_DB_PASSWORD` trỏ tới database thử nghiệm riêng có tên `uc70_test` hoặc `uc70_test_<hậu tố>`. Bài đo nạp 3.000 hợp đồng, chạy `ANALYZE`, làm nóng ba lần rồi đo năm request qua MockMvc. Số câu lệnh JDBC được so với một báo cáo rỗng.
