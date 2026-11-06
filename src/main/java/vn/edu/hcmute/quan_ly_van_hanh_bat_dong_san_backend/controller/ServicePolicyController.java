package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.UpdateServicePolicyRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ServicePolicyService;
import java.util.UUID;

@RestController @RequestMapping(CatalogRoutes.BASE + "/{serviceId}/policy")
@RequiredArgsConstructor @PreAuthorize("hasRole('HOST')")
@SecurityRequirement(name = "accessCookie")
@Tag(name = "Service Policy", description = "UC20. Chính sách theo Host, lịch sử điều kiện và áp dụng mặc định cho phòng mới.")
@ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = CatalogMessages.INVALID_DATA, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = CatalogMessages.SESSION_INVALID, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Chỉ HOST; PATCH yêu cầu cookie CSRF và X-CSRF-TOKEN", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Không thể truy cập dịch vụ hoặc tòa nhà được yêu cầu", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
})
public class ServicePolicyController {
    private final ServicePolicyService service;
    @GetMapping
    @Operation(summary = "Xem chính sách dịch vụ", description = "Snapshot nhất quán: service giữ DTO UC19, prorate danh mục, methodChangeAllowed và toàn bộ cấu hình tòa nhà. "
            + "Giá/ngày lẻ null tại tòa nhà nghĩa là kế thừa; GET không sửa dữ liệu.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = PolicyMessages.GET_SUCCESS),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = PolicyMessages.GET_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<ServicePolicyResponse> get(@PathVariable UUID serviceId) {
        return new ApiResponse<>(200, PolicyMessages.GET_SUCCESS, service.get(serviceId));
    }
    @PatchMapping @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Thiết lập một hoặc nhiều nội dung chính sách nguyên tử", description = "version bắt buộc và ít nhất một nội dung. Thiếu trường nghĩa là giữ nguyên; null là lỗi. "
            + "buildings có tính bổ sung, không xóa tòa nhà vắng mặt; cấu hình mới phải có defaultForNewRoom. "
            + "UC20 nhập giá đầu giữ active=false. Ngày lẻ chỉ cho FIXED; đã sử dụng/hóa đơn không đổi phương pháp. Version cũ trả 409, không tự retry.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = PolicyMessages.SAVE_SUCCESS),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Version/cấu hình cũ, phương pháp đã khóa, dịch vụ chưa bật hoặc lịch sử/thời điểm không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = PolicyMessages.SAVE_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<ServicePolicyResponse> update(@PathVariable UUID serviceId, @RequestBody UpdateServicePolicyRequest request) {
        return new ApiResponse<>(200, PolicyMessages.SAVE_SUCCESS, service.update(serviceId, request));
    }
}
