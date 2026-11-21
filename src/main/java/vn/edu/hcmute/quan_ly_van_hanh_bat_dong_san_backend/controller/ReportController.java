package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ReportFilter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.OccupancyDto;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ReportService;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/occupancy")
    @Operation(summary = "Phân tích phòng trống và giá thuê tiềm năng (UC69)", description = """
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
                                "warnings": []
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
            @Parameter(description = "Chỉ số trang, bắt đầu từ 0") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Số dòng từ 1 đến 100") @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "defaultRent hoặc daysVacant, theo sau bởi asc hoặc desc", example = "daysVacant,desc")
            @RequestParam(defaultValue = "daysVacant,desc") String sort) {
        var report = reportService.occupancy(identity, new ReportFilter(areaId, buildingId, page, size, sort));
        return new ApiResponse<>(200, "Đã tải báo cáo phòng trống.", report);
    }
}
