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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateFloorRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateFloorRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.FloorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.FloorService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/buildings/{buildingId}/floors")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@Tag(name = "Floor Management", description = "APIs quản lý tầng của tòa nhà dành cho Host (UC13 - FC-03-07)")
public class BuildingFloorController {

    private final FloorService floorService;

    @DeleteMapping("/{floorId}")
    @Operation(summary = "Xóa tầng chưa có phòng")
    public ResponseEntity<Void> deleteFloor(@PathVariable("buildingId") UUID buildingId,
                                            @PathVariable("floorId") UUID floorId) {
        floorService.deleteFloor(buildingId, floorId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    @Operation(summary = "Lấy danh sách tầng của tòa nhà", description = "Lấy toàn bộ danh sách tầng thuộc tòa nhà, sắp xếp theo cấp tầng tăng dần (UC13 - Bước 3, 4)")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Lấy danh sách tầng thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Tòa nhà không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể tải danh sách tầng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<List<FloorResponse>>> getFloorsByBuilding(
            @PathVariable("buildingId") UUID buildingId) {
        List<FloorResponse> floors = floorService.getFloorsByBuilding(buildingId);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy danh sách tầng thành công", floors));
    }

    @PostMapping
    @Operation(summary = "Thêm tầng mới vào tòa nhà (FC-03-07)", description = "Thêm tầng mới và commit trong Transaction độc lập, kiểm tra trùng cấp tầng (UC13 - Luồng thay thế A)")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Thêm tầng thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ (bỏ trống tên tầng hoặc cấp tầng)", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Tòa nhà không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Cấp tầng đã tồn tại trong tòa nhà này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Thêm tầng không thành công. Vui lòng thử lại sau", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<FloorResponse>> createFloor(
            @PathVariable("buildingId") UUID buildingId,
            @Valid @RequestBody CreateFloorRequest request) {
        FloorResponse floor = floorService.createFloor(buildingId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>(HttpStatus.CREATED.value(), PropertyMessages.FLOOR_CREATE_SUCCESS, floor));
    }

    @PutMapping("/{floorId}")
    @Operation(summary = "Cập nhật thông tin tầng (FC-03-07)", description = "Cập nhật tên và cấp tầng, kiểm tra trùng cấp tầng với tầng khác trong cùng tòa nhà (UC13 - Luồng thay thế B)")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Cập nhật tầng thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Bạn không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Tòa nhà hoặc tầng được chọn không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Cấp tầng đã tồn tại trong tòa nhà này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Cập nhật tầng không thành công. Vui lòng thử lại sau", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<FloorResponse>> updateFloor(
            @PathVariable("buildingId") UUID buildingId,
            @PathVariable("floorId") UUID floorId,
            @Valid @RequestBody UpdateFloorRequest request) {
        FloorResponse floor = floorService.updateFloor(buildingId, floorId, request);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), PropertyMessages.FLOOR_UPDATE_SUCCESS, floor));
    }
}

