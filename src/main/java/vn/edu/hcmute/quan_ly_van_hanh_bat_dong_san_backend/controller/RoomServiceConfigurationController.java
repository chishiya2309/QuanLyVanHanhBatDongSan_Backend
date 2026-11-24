package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.RoomServiceRequests.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.RoomServiceConfigurationResponse.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.RoomServiceConfigurationService;
import java.util.UUID;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.RoomServiceMessages.*;

@RestController @RequestMapping("/api/v1/rooms/{roomId}/services")
@RequiredArgsConstructor @PreAuthorize("hasRole('HOST')")
@SecurityRequirement(name = "accessCookie")
@Tag(name = "Room Service Configuration", description = "UC36. Dịch vụ và giá tại phòng; bảo toàn lịch sử, không tính lại kỳ/hóa đơn.")
@ApiResponses({
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ; xem fieldErrors", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Phiên không hợp lệ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Chỉ HOST; ghi yêu cầu CSRF", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = NOT_FOUND, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Dữ liệu cũ, dịch vụ trùng/không đủ điều kiện, nguồn kế thừa hoặc lịch sử không nhất quán", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Không thể tải hoặc lưu cấu hình dịch vụ", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
})
public class RoomServiceConfigurationController {
    private final RoomServiceConfigurationService service;
    @GetMapping @Operation(summary = "Xem dịch vụ của phòng", description = "Bao gồm dịch vụ đang tắt; giá cấu hình vẫn được trả. serviceSource độc lập priceSource. GET không ghi dữ liệu.")
    public ApiResponse<RoomServiceConfigurationResponse> get(@PathVariable UUID roomId) {
        var data = service.get(roomId);
        return new ApiResponse<>(200, data.services().isEmpty() ? EMPTY : GET_SUCCESS, data);
    }
    @GetMapping("/available") @Operation(summary = "Dịch vụ đủ điều kiện thêm", description = "Danh mục của Host, đang bật, có giá hợp lệ và chưa áp dụng. version trên từng lựa chọn được gửi khi thêm.")
    public ApiResponse<Available> available(@PathVariable UUID roomId) {
        var data = service.available(roomId);
        return new ApiResponse<>(200, data.services().isEmpty() ? NONE_AVAILABLE : AVAILABLE, data);
    }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Thêm dịch vụ riêng", description = "Chỉ serviceId và version từ GET available. Trạng thái đầu bật, giá riêng null để kế thừa. Không nhận thời điểm hoặc Host từ client.")
    public ApiResponse<Item> add(@PathVariable UUID roomId, @RequestBody Add request) {
        return new ApiResponse<>(201, ADD_SUCCESS, service.add(roomId, request));
    }
    @PatchMapping("/{serviceId}/status") @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Đặt trạng thái dịch vụ riêng", description = "enabled là boolean mong muốn, version từ GET phòng. Không bật/tắt nguồn kế thừa kể cả có giá riêng. Không đổi thực tế thì không thêm revision.")
    public ApiResponse<Item> status(@PathVariable UUID roomId, @PathVariable UUID serviceId, @RequestBody Status request) {
        var result = service.setStatus(roomId, serviceId, request);
        return new ApiResponse<>(200, result.changed() ? SAVE_SUCCESS : SAME_STATUS, result.configuration());
    }
    @PutMapping("/{serviceId}/price") @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Thiết lập/cập nhật giá riêng", description = "unitPrice là JSON number nguyên VND không âm; 0 hợp lệ, null/bỏ trống không phải bỏ ghi đè. version từ GET phòng. Giữ nguyên nguồn và trạng thái. Thay đổi giữa kỳ dùng từ chu kỳ kế tiếp.")
    public ApiResponse<Item> price(@PathVariable UUID roomId, @PathVariable UUID serviceId, @RequestBody Price request) {
        return new ApiResponse<>(200, SAVE_SUCCESS, service.setPrice(roomId, serviceId, request));
    }
}
