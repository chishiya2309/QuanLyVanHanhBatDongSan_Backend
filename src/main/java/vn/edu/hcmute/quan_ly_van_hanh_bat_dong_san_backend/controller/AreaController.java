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
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AreaMessages;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.CreateAreaRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateAreaRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AreaResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AreaService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/areas")
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@Tag(name = "Area Management", description = "APIs quản lý khu vực dành cho Host (UC10)")
public class AreaController {

    private final AreaService areaService;

    @GetMapping
    @Operation(summary = "Lấy danh sách khu vực", description = "Trả về toàn bộ khu vực thuộc quyền quản lý của Host hiện tại")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Lấy danh sách thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Chưa xác thực danh tính",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Không có quyền Host",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<List<AreaResponse>>> getAllAreas() {
        List<AreaResponse> areas = areaService.getAreasByCurrentHost();
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), "Lấy danh sách khu vực thành công", areas));
    }

    @PostMapping
    @Operation(summary = "Thêm mới khu vực (FC-03-01)", description = "Tạo mới một khu vực thuộc quyền quản lý của Host và ghi nhận lịch sử trạng thái")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Thêm khu vực thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ (ví dụ bỏ trống tên)",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Lỗi hệ thống khi lưu Database",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<AreaResponse>> createArea(@Valid @RequestBody CreateAreaRequest request) {
        AreaResponse area = areaService.createArea(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>(HttpStatus.CREATED.value(), AreaMessages.CREATE_SUCCESS, area));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Cập nhật khu vực (FC-03-02)", description = "Cập nhật tên và mô tả của khu vực mà không thay đổi trạng thái hoạt động")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Cập nhật khu vực thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Không tìm thấy khu vực hoặc không có quyền",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Lỗi hệ thống khi cập nhật",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<AreaResponse>> updateArea(
            @PathVariable("id") UUID id,
            @Valid @RequestBody UpdateAreaRequest request) {
        AreaResponse updated = areaService.updateArea(id, request);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), AreaMessages.UPDATE_SUCCESS, updated));
    }

    @PatchMapping("/{id}/deactivate")
    @Operation(summary = "Ngừng hoạt động khu vực (FC-03-03)", description = "Chuyển trạng thái khu vực sang ngừng hoạt động và lưu vết lịch sử")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Ngừng hoạt động khu vực thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Không tìm thấy khu vực hoặc không có quyền",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Khu vực vốn đã ngừng hoạt động",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Lỗi hệ thống khi ngừng hoạt động",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<Void>> deactivateArea(@PathVariable("id") UUID id) {
        areaService.deactivateArea(id);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), AreaMessages.DEACTIVATE_SUCCESS, null));
    }

    @PatchMapping("/{id}/activate")
    @Operation(summary = "Kích hoạt lại khu vực (FC-03-03)", description = "Kích hoạt lại khu vực đang ngừng hoạt động và lưu vết lịch sử")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Kích hoạt khu vực thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Không tìm thấy khu vực hoặc không có quyền",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Khu vực vốn đang hoạt động",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Lỗi hệ thống khi kích hoạt lại",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<Void>> reactivateArea(@PathVariable("id") UUID id) {
        areaService.reactivateArea(id);
        return ResponseEntity.ok(new ApiResponse<>(HttpStatus.OK.value(), AreaMessages.REACTIVATE_SUCCESS, null));
    }
}
