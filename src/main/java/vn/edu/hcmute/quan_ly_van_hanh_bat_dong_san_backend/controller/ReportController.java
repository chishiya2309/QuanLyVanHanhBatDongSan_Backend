package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpenseBreakdownReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExpenseBreakdownFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProfitLossFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ProfitLossReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.FinanceFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FinanceReport;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExportReportRequest;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ExpiringLeaseFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ReportFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ExpiringLeaseReport;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyDto;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ReportService;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.BadRequestException;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/expense-breakdown")
    @Operation(summary = "Phân tích cơ cấu chi phí (UC75)", description = """
            Kỳ mặc định từ đầu tháng đến hôm nay theo giờ Việt Nam. Giữ bộ lọc báo cáo trong URL
            để khôi phục trạng thái khi quay lại từ Sổ thu chi. Dùng tham số truy vết trả về
            cùng ngày thực tế của kỳ đã chọn khi gọi API Sổ thu chi.
            """)
    public ResponseEntity<ApiResponse<ExpenseBreakdownReport>> expenseBreakdown(
            @AuthenticationPrincipal SessionIdentity identity, @ModelAttribute ExpenseBreakdownFilter filter) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Đã tải báo cáo cơ cấu chi phí.",
                        reportService.expenseBreakdown(identity, filter)));
    }

    @GetMapping("/profit-loss")
    @Operation(summary = "Phân tích doanh thu, chi phí và lời lỗ (UC74)")
    public ResponseEntity<ApiResponse<ProfitLossReport>> profitLoss(
            @AuthenticationPrincipal SessionIdentity identity, @ModelAttribute ProfitLossFilter filter) {
        var report = reportService.profitLoss(identity, filter);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponse<>(200,
                report.emptyMessage() == null ? "Đã tải báo cáo doanh thu và lời lỗ." : report.emptyMessage(), report));
    }

    @GetMapping("/profit-loss/details")
    @Operation(summary = "Đối chiếu dữ liệu cấu thành báo cáo lời lỗ (UC74)")
    public ResponseEntity<ApiResponse<ProfitLossReport.Details>> profitLossDetails(
            @AuthenticationPrincipal SessionIdentity identity, @ModelAttribute ProfitLossFilter filter,
            @RequestParam(defaultValue = "PROFIT") ProfitLossFilter.Metric metric,
            @RequestParam(required = false) String categoryCode,
            @RequestParam(defaultValue = "false") boolean unallocated,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var report = reportService.profitLossDetails(identity, filter, metric, categoryCode, unallocated, page, size);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Đã tải dữ liệu đối chiếu.", report));
    }

    @GetMapping("/finance")
    public ResponseEntity<ApiResponse<FinanceReport>> finance(
            @AuthenticationPrincipal SessionIdentity identity,
            @ModelAttribute
            FinanceFilter filter) {
        var report = reportService.finance(identity, filter);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponse<>(200, report.emptyMessage() == null
                ? "Đã tải báo cáo thu chi và dòng tiền." : report.emptyMessage(), report));
    }

    @PostMapping(value = "/export", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Xuất báo cáo bất động sản (UC72)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Tệp báo cáo",
                    content = {
                            @Content(mediaType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    schema = @Schema(type = "string", format = "binary")),
                            @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary"))
                    }),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Bộ lọc không hợp lệ"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Chưa xác thực"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Thiếu quyền Host"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Phạm vi không khả dụng"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "422", description = "Vượt giới hạn xuất"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể tạo báo cáo")
    })
    public ResponseEntity<byte[]> exportReport(
            @Parameter(hidden = true) @AuthenticationPrincipal SessionIdentity identity,
            @RequestBody ExportReportRequest request) {
        var report = reportService.exportReport(identity, request);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(report.format().mediaType))
                .headers(headers -> headers.setContentDisposition(
                        ContentDisposition.attachment().filename(report.filename()).build()))
                .cacheControl(CacheControl.noStore())
                .contentLength(report.bytes().length)
                .body(report.bytes());
    }

    @GetMapping("/expiring-leases")
    @Operation(summary = "Theo dõi và phân nhóm phòng sắp trống (UC70)", description = """
            Bỏ cả hai mốc ngày để dùng ngưỡng của Host và lấy riêng hợp đồng quá hạn.
            Khoảng tùy chỉnh yêu cầu đủ hai ngày ISO (yyyy-MM-dd), không đảo thứ tự,
            chênh lệch tối đa 366 ngày lịch, tính cả hai đầu mút khi lọc ngày hết hạn.
            KPI và tổng nhóm tính trên toàn tập, chi tiết nhóm chỉ gồm các hợp đồng trên trang.
            """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Đã tải báo cáo", useReturnTypeSchema = true),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Bộ lọc không hợp lệ"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Chưa xác thực"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Thiếu quyền Host"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Khu vực hoặc tòa nhà không tìm thấy trong phạm vi"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể tải báo cáo")
    })
    public ApiResponse<ExpiringLeaseReport> expiringLeases(
            @Parameter(hidden = true) @AuthenticationPrincipal SessionIdentity identity,
            @RequestParam(required = false) UUID areaId,
            @RequestParam(required = false) UUID buildingId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "daysRemaining,asc hoặc daysRemaining,desc", example = "daysRemaining,asc")
            @RequestParam(defaultValue = "daysRemaining,asc") String sort) {
        var filter = new ExpiringLeaseFilter(areaId, buildingId, fromDate, toDate, page, size, sort);
        return new ApiResponse<>(200, "Đã tải báo cáo phòng sắp trống.", reportService.expiringLeases(identity, filter));
    }

    @GetMapping("/occupancy")
    @Operation(summary = "Báo cáo phòng trống (UC69) và phân tích tỷ lệ lấp đầy (UC71)", description = """
            fromDate và toDate chỉ lọc xu hướng UC71. Ngày chốt do server xác định theo giờ Việt Nam.
            KPI và thống kê tòa nhà tính trên toàn bộ phạm vi lọc. Chỉ danh sách phòng được phân trang.
            Ví dụ: GET /api/v1/reports/occupancy?page=0&size=20&sort=daysVacant,desc
            """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Đã tải báo cáo",
                    useReturnTypeSchema = true, content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(name = "Phạm vi chưa có phòng", value = """
                            {
                              "status": 200,
                              "message": "Đã tải báo cáo phòng trống.",
                              "data": {
                                "generatedAt": "2026-10-21T00:00:00Z",
                                "totalRooms": 0,
                                "occupiedRooms": 0,
                                "availableVacantRooms": 0,
                                "unavailableRooms": 0,
                                "vacancyRate": null,
                                "vacantRentPotential": 0,
                                "byBuilding": [],
                                "availableRooms": {
                                  "items": [], "page": 0, "size": 20, "totalElements": 0, "totalPages": 0
                                },
                                "warnings": [],
                                "occupancyAnalysis": {
                                  "asOfDate": "2026-10-21", "generatedAt": "2026-10-21T00:00:00Z",
                                  "activeRooms": 0, "occupiedRooms": 0, "occupancyRate": null
                                }
                              }
                            }
                            """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Tham số hoặc bộ lọc không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Chưa xác thực", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Thiếu quyền Host", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Khu vực hoặc tòa nhà không tìm thấy trong phạm vi", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể tải báo cáo", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<OccupancyDto> occupancy(
            @Parameter(hidden = true) @AuthenticationPrincipal SessionIdentity identity,
            @Parameter(description = "ID khu vực thuộc phạm vi Host") @RequestParam(required = false) UUID areaId,
            @Parameter(description = "ID tòa nhà thuộc phạm vi Host") @RequestParam(required = false) UUID buildingId,
            @Parameter(schema = @Schema(type = "string", format = "date")) @RequestParam(required = false) String fromDate,
            @Parameter(schema = @Schema(type = "string", format = "date")) @RequestParam(required = false) String toDate,
            @Parameter(description = "Chỉ số trang, bắt đầu từ 0") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Số dòng từ 1 đến 100") @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "defaultRent hoặc daysVacant, theo sau bởi asc hoặc desc", example = "daysVacant,desc")
            @RequestParam(defaultValue = "daysVacant,desc") String sort) {
        var report = reportService.occupancy(identity, new ReportFilter(areaId, buildingId, page, size, sort,
                parseOccupancyDate(fromDate), parseOccupancyDate(toDate)));
        return new ApiResponse<>(200, "Đã tải báo cáo phòng trống.", report);
    }
    private static LocalDate parseOccupancyDate(String value) {
        if (value == null) {
            return null;
        }
        try {
            if (!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                throw new BadRequestException(ReportFilter.INVALID_FILTER);
            }
            return LocalDate.parse(value);
        } catch (DateTimeParseException failure) {
            throw new BadRequestException(ReportFilter.INVALID_FILTER);
        }
    }
}
