package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ServiceCatalogService;
import java.util.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CatalogMessages.*;

@RestController
@RequestMapping(CatalogRoutes.BASE)
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@SecurityRequirement(name = "accessCookie")
@Tag(name = "Service Catalog", description = "UC19. Danh mục theo Host; giá 0 khác chưa thiết lập; lịch sử [from,to).")
@ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = INVALID_DATA, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = SESSION_INVALID, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Chỉ HOST có phiên hợp lệ; thao tác ghi yêu cầu cookie CSRF và X-CSRF-TOKEN", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = NOT_FOUND, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
})
public class ServiceCatalogController {
    private final ServiceCatalogService service;

    @GetMapping
    @Operation(summary = "Xem toàn bộ danh mục dịch vụ", description = "Cả đang bật, đã tắt, chưa thiết lập giá. name ASC/id ASC; chưa phân trang. GET không ghi dữ liệu.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = LIST_SUCCESS),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = LIST_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<List<CatalogServiceResponse>> list() { return new ApiResponse<>(200, LIST_SUCCESS, service.list()); }

    @GetMapping("/{serviceId}")
    @Operation(summary = "Xem chi tiết dịch vụ", description = "Không tồn tại và thuộc Host khác cùng trả 404. Giá chỉ null khi UNCONFIGURED.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = DETAIL_SUCCESS),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = DETAIL_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<CatalogServiceResponse> get(@PathVariable UUID serviceId) {
        return new ApiResponse<>(200, DETAIL_SUCCESS, service.get(serviceId));
    }

    @PostMapping
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Thêm dịch vụ và giá ban đầu", description = "name/unit/method/defaultPrice bắt buộc; giá nguyên VND >=0. Cookie và CSRF bắt buộc. Tạo dịch vụ cùng revision nguyên tử.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = CREATE_SUCCESS + "; Location trỏ đến chi tiết"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = CREATE_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<CatalogServiceResponse>> create(@RequestBody CreateCatalogServiceRequest request) {
        var result = service.create(request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(result.id()).toUri();
        return ResponseEntity.created(location).body(new ApiResponse<>(201, CREATE_SUCCESS, result));
    }

    @PutMapping("/{serviceId}")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Cập nhật dịch vụ hoặc thiết lập giá lần đầu", description = "Gửi đủ name/unit/defaultPrice/version. Không nhận method. Chỉ đổi thông tin không tạo revision. "
            + "Thiết lập giá đầu cho Điện/Nước tự bật dịch vụ; sửa giá sau đó giữ trạng thái. Version cũ trả 409, cần tải lại.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = UPDATE_SUCCESS),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Version cũ hoặc thời điểm/lịch sử giá không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = UPDATE_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<CatalogServiceResponse> update(@PathVariable UUID serviceId, @RequestBody UpdateCatalogServiceRequest request) {
        return new ApiResponse<>(200, UPDATE_SUCCESS, service.update(serviceId, request));
    }

    @PatchMapping("/{serviceId}/status")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Bật hoặc tắt dịch vụ danh mục", description = "active/version bắt buộc. Không đảo trạng thái tự động. Chưa thiết lập giá, đã ở trạng thái yêu cầu hoặc version cũ trả 409. "
            + "Không thay lịch sử giá hoặc cấu hình phòng hiện hữu.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Bật lại dịch vụ thành công / Tắt dịch vụ thành công"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Version/trạng thái xung đột hoặc chưa có giá", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = STATUS_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<CatalogServiceResponse> changeStatus(@PathVariable UUID serviceId, @RequestBody ChangeCatalogServiceStatusRequest request) {
        var result = service.changeStatus(serviceId, request);
        return new ApiResponse<>(200, result.active() ? ACTIVATE_SUCCESS : DEACTIVATE_SUCCESS, result);
    }
}
