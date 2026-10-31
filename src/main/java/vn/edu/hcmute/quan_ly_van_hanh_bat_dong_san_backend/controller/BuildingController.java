package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.BuildingMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateBuildingRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AreaResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BuildingResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.BuildingService;

import java.util.List;

@RestController
@RequestMapping("/api/v1/buildings")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@Tag(name = "Building Management", description = "APIs quản lý tòa nhà dành cho Host (UC11)")
public class BuildingController {

    private final BuildingService buildingService;

    @GetMapping("/active-areas")
    @Operation(summary = "Lấy danh sách khu vực đang hoạt động", description = "Lấy danh sách các khu vực đang hoạt động thuộc Host hiện tại để chọn khi tạo tòa nhà (Bước 5)")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Lấy danh sách thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Chưa xác thực danh tính",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền Host",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể tải danh sách khu vực",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<List<AreaResponse>>> getActiveAreas() {
        List<AreaResponse> activeAreas = buildingService.getActiveAreasForBuildingCreation();
        String message = activeAreas.isEmpty()
                ? BuildingMessages.NO_ACTIVE_AREAS
                : "Lấy danh sách khu vực đang hoạt động thành công";
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), message, activeAreas));
    }

    @PostMapping
    @Operation(summary = "Tạo tòa nhà mới (FC-03-04)", description = "Kiểm tra giới hạn gói, xác minh khu vực, tạo tòa nhà mới và ghi nhận lịch sử trạng thái ban đầu trong cùng Transaction")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Tạo tòa nhà thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ (bỏ trống trường bắt buộc)",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền thực hiện chức năng này",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Khu vực không hợp lệ hoặc bạn không có quyền quản lý",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Khu vực đã ngừng hoạt động hoặc vượt giới hạn gói sử dụng",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Lỗi hệ thống khi lưu tòa nhà hoặc kiểm tra giới hạn gói",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<BuildingResponse>> createBuilding(@Valid @RequestBody CreateBuildingRequest request) {
        BuildingResponse building = buildingService.createBuilding(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>(HttpStatus.CREATED.value(), BuildingMessages.CREATE_SUCCESS, building));
    }
}

