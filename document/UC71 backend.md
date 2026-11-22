# UC71 – API tỷ lệ lấp đầy

Host gọi cùng endpoint báo cáo phòng trống đang dùng. Các trường hiện tại của UC69 nằm ở cấp `data`. Phần UC71 nằm trong `data.occupancyAnalysis`.

```http
GET /api/v1/reports/occupancy?fromDate=2026-10-01&toDate=2026-10-21&page=0&size=20
```

Ví dụ dưới đây trích `data.occupancyAnalysis` khi KPI hiện tại xác minh được và tháng thiếu lịch sử.

```json
{
  "asOfDate": "2026-10-21",
  "generatedAt": "2026-10-21T00:00:00Z",
  "fromDate": "2026-10-01",
  "toDate": "2026-10-21",
  "totalRooms": 5,
  "activeRooms": 4,
  "occupiedRooms": 2,
  "roomsWithoutEffectiveLease": 2,
  "unavailableRooms": 1,
  "occupancyRate": 50.0,
  "dataStatus": "COMPLETE",
  "byBuilding": [
    {
      "buildingId": "1e1e6aff-ad93-47a4-b4dc-32b0dba95ef7",
      "buildingName": "Tòa A",
      "areaName": "Khu vực 1",
      "totalRooms": 5,
      "activeRooms": 4,
      "occupiedRooms": 2,
      "roomsWithoutEffectiveLease": 2,
      "unavailableRooms": 1,
      "rate": 50.0,
      "dataStatus": "COMPLETE"
    }
  ],
  "series": [
    {
      "month": "2026-10",
      "occupancyRate": null,
      "dataStatus": "MISSING_DATA",
      "partialMonth": true
    }
  ],
  "trendStatus": "MISSING_DATA",
  "trendMessage": "Chưa có đủ dữ liệu lịch sử để phân tích xu hướng tỷ lệ lấp đầy",
  "warnings": []
}
```

Lịch sử được tính theo ngày nghiệp vụ. Phòng đã tồn tại cần có bản ghi trạng thái tại hoặc trước ngày cần tính. Khu vực và tòa nhà cần có bản ghi hoạt động tương ứng. Một tháng thiếu dữ liệu trong phạm vi lọc sẽ có tỷ lệ `null`. Tháng có đủ bằng chứng và không có ngày-phòng hoạt động mang trạng thái `NO_ACTIVE_ROOM_DAYS`. Việc báo cáo sử dụng quan hệ sở hữu và phân cấp cố định trong các luồng quản lý của repo. Dữ liệu nhập tay hoặc chỉnh sửa ngoài các luồng đó cần có lịch sử tương ứng để kiểm chứng.

## Đối chiếu kiểm thử

| Luồng UC71 | Ca kiểm thử |
| --- | --- |
| 3a–3c, 3h, E1 | `scopesBothFiltersAndHandlesEmptyReports`, `occupancyAnalysisIsWeightedAndIndependentOfTheTrendFilter` |
| 3d–3f | `honorsContractWindowsTransfersReservationsAndConfirmedHandover`, `occupancyAnalysisUsesRecordedExtensionsAndTerminations` |
| 3g, 4a–4b, 5a–5b, E3 | `occupancyAnalysisIsWeightedAndIndependentOfTheTrendFilter`, `occupancyAnalysisIsolatesUnverifiableBuildingsAndKeepsNonBlockingWarnings` |
| 6a–6c, E2 | `occupancyTrendUsesActualRoomDaysAndReportsMissingCoverageAndQueryErrors`, `reportsInvalidNullRentAndDoesNotReturnZeroKpisOnQueryFailure` |
| 7, 9, 9a và tương thích UC69 | `aggregatesAllPagesAndUsesVietnamCalendarWithoutWriting`, `honorsContractWindowsTransfersReservationsAndConfirmedHandover` |

Các ca API dùng chung fixture cho H2 và PostgreSQL. Lệnh chạy nhóm báo cáo:

```powershell
mvn "-Dtest=OccupancyReportApiTest,ExpiringLeaseReportApiTest,PostgresOccupancyReportIT,PostgresExpiringLeaseReportIT" test
```

Hai lớp kiểm thử PostgreSQL tự khởi động Testcontainers khi có Docker. Khi dùng PostgreSQL cục bộ, cấu hình `UC69_TEST_JDBC_URL` và `UC70_TEST_JDBC_URL` trỏ tới hai cơ sở dữ liệu kiểm thử riêng có tiền tố lần lượt là `uc69_test` và `uc70_test`, cùng các biến `UC69_TEST_DB_USER`, `UC69_TEST_DB_PASSWORD`, `UC70_TEST_DB_USER`, `UC70_TEST_DB_PASSWORD` tương ứng.

### Kết quả kiểm chứng

48 lượt kiểm thử báo cáo đạt trên H2 và PostgreSQL, không có ca bỏ qua. Maven biên dịch với target Java 22 và chạy trên JDK 26.

Benchmark chạy trên PostgreSQL 18.3 cục bộ, Intel Core i5-1135G7, qua MockMvc, với 50 tòa nhà, 2.000 phòng, 50 hợp đồng hiệu lực và 50 phòng bảo trì. Dùng ba lượt làm nóng và năm lượt đo cho endpoint. Phần hiện trạng bao gồm chi phí xử lý HTTP và được đo bằng thời gian endpoint trừ thời gian xử lý lịch sử trong cùng lượt gọi.

| Phần đo | Mili giây | Số câu lệnh chuẩn bị |
| --- | --- | --- |
| Hiện trạng và xử lý HTTP | 254, 209, 250, 220, 177 | 10 mỗi lượt |
| Toàn bộ endpoint | 743, 978, 794, 716, 530 | 15 mỗi lượt |
| Lịch sử 30 ngày | 84 | 5 |
| Lịch sử 294 ngày | 416 | 5 |
| Lịch sử 367 ngày | 446 | 5 |

Kết quả hiện trạng cao nhất là 254 ms, đạt mục tiêu 1.500 ms trên cấu hình đã đo. Các phép đo lịch sử riêng là một mẫu cho mỗi khoảng ngày.
