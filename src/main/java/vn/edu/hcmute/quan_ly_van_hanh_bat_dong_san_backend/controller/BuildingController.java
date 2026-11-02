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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ChangeBuildingAreaRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateBuildingRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateBuildingRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AreaResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.BuildingResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.BuildingService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/buildings")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@Tag(name = "Building Management", description = "APIs quản lý tòa nhà dành cho Host (UC11, UC12)")
public class BuildingController {

        private final BuildingService buildingService;

        @GetMapping("/active-areas")
        @Operation(summary = "Lấy danh sách khu vực đang hoạt động", description = "Lấy danh sách các khu vực đang hoạt động thuộc Host hiện tại để chọn khi tạo tòa nhà (UC11 - Bước 5)")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Lấy danh sách thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Chưa xác thực danh tính", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền Host", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể tải danh sách khu vực", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<List<AreaResponse>>> getActiveAreas() {
                List<AreaResponse> activeAreas = buildingService.getActiveAreasForBuildingCreation();
                String message = activeAreas.isEmpty()
                                ? BuildingMessages.NO_ACTIVE_AREAS
                                : "Lấy danh sách khu vực đang hoạt động thành công";
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), message, activeAreas));
        }

        @PostMapping
        @Operation(summary = "Tạo tòa nhà mới (FC-03-04)", description = "Kiểm tra giới hạn gói, xác minh khu vực, tạo tòa nhà mới và ghi nhận lịch sử trạng thái ban đầu trong cùng Transaction (UC11)")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Tạo tòa nhà thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ (bỏ trống trường bắt buộc)", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên đăng nhập không hợp lệ hoặc đã hết hạn", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền thực hiện chức năng này", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Khu vực không hợp lệ hoặc bạn không có quyền quản lý", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Khu vực đã ngừng hoạt động hoặc vượt giới hạn gói sử dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Lỗi hệ thống khi lưu tòa nhà hoặc kiểm tra giới hạn gói", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<BuildingResponse>> createBuilding(
                        @Valid @RequestBody CreateBuildingRequest request) {
                BuildingResponse building = buildingService.createBuilding(request);
                return ResponseEntity.status(HttpStatus.CREATED)
                                .body(new ApiResponse<>(HttpStatus.CREATED.value(), BuildingMessages.CREATE_SUCCESS,
                                                building));
        }

        @GetMapping
        @Operation(summary = "Lấy danh sách tòa nhà", description = "Lấy toàn bộ danh sách tòa nhà thuộc quyền quản lý của Host hiện tại (UC12)")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Lấy danh sách tòa nhà thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Chưa xác thực danh tính", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền Host", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<List<BuildingResponse>>> getAllBuildings() {
                List<BuildingResponse> buildings = buildingService.getBuildingsByCurrentHost();
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy danh sách tòa nhà thành công",
                                buildings));
        }

        @GetMapping("/{id}")
        @Operation(summary = "Lấy chi tiết tòa nhà", description = "Lấy thông tin chi tiết một tòa nhà theo ID thuộc quyền quản lý của Host (UC12)")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Lấy chi tiết tòa nhà thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Chưa xác thực danh tính", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền Host", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Tòa nhà không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<BuildingResponse>> getBuildingDetail(@PathVariable("id") UUID id) {
                BuildingResponse building = buildingService.getBuildingDetail(id);
                return ResponseEntity.ok(
                                new ApiResponse<>(HttpStatus.OK.value(), "Lấy chi tiết tòa nhà thành công", building));
        }

        @PutMapping("/{id}")
        @Operation(summary = "Cập nhật thông tin tòa nhà (FC-03-05)", description = "Cập nhật tên và địa chỉ tòa nhà, giữ nguyên trạng thái và khu vực (UC12 - Luồng chính)")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Cập nhật thông tin tòa nhà thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ (bỏ trống tên/địa chỉ)", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Chưa xác thực danh tính", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền Host", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Tòa nhà không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể hoàn tất thao tác. Vui lòng thử lại sau", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<BuildingResponse>> updateBuilding(
                        @PathVariable("id") UUID id,
                        @Valid @RequestBody UpdateBuildingRequest request) {
                BuildingResponse building = buildingService.updateBuildingInfo(id, request);
                return ResponseEntity.ok(
                                new ApiResponse<>(HttpStatus.OK.value(), BuildingMessages.UPDATE_SUCCESS, building));
        }

        @PatchMapping("/{id}/area")
        @Operation(summary = "Thay đổi khu vực trực thuộc (FC-03-05)", description = "Chuyển tòa nhà sang một khu vực mới thuộc Host (UC12 - Luồng thay thế A)")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Thay đổi khu vực tòa nhà thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ (chưa chọn khu vực đích)", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Chưa xác thực danh tính", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền Host", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Tòa nhà hoặc khu vực đích không khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Tòa nhà đang thuộc khu vực được chọn hoặc khu vực đích đã ngừng hoạt động", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể hoàn tất thao tác. Vui lòng thử lại sau", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<BuildingResponse>> changeBuildingArea(
                        @PathVariable("id") UUID id,
                        @Valid @RequestBody ChangeBuildingAreaRequest request) {
                BuildingResponse building = buildingService.changeBuildingArea(id, request);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), BuildingMessages.CHANGE_AREA_SUCCESS,
                                building));
        }

        @PatchMapping("/{id}/deactivate")
        @Operation(summary = "Ngừng hoạt động tòa nhà (FC-03-06)", description = "Chuyển trạng thái tòa nhà sang active = false và ghi nhận lịch sử trạng thái (UC12 - Luồng thay thế B)")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Ngừng hoạt động tòa nhà thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Chưa xác thực danh tính", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền Host", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Tòa nhà không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Tòa nhà đã ngừng hoạt động", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể hoàn tất thao tác. Vui lòng thử lại sau", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<BuildingResponse>> deactivateBuilding(@PathVariable("id") UUID id) {
                BuildingResponse building = buildingService.deactivateBuilding(id);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), BuildingMessages.DEACTIVATE_SUCCESS,
                                building));
        }

        @PatchMapping("/{id}/activate")
        @Operation(summary = "Kích hoạt lại tòa nhà (FC-03-06)", description = "Chuyển trạng thái tòa nhà sang active = true và ghi nhận lịch sử trạng thái (UC12 - Luồng thay thế C)")
        @ApiResponses(value = {
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Kích hoạt tòa nhà thành công"),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Chưa xác thực danh tính", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền Host", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Tòa nhà không tồn tại hoặc không còn khả dụng", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Tòa nhà đang hoạt động", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể hoàn tất thao tác. Vui lòng thử lại sau", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        public ResponseEntity<ApiResponse<BuildingResponse>> activateBuilding(@PathVariable("id") UUID id) {
                BuildingResponse building = buildingService.reactivateBuilding(id);
                return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), BuildingMessages.REACTIVATE_SUCCESS,
                                building));
        }
}
