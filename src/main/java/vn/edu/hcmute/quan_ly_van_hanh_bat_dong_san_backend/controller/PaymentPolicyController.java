package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;
import java.util.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.PaymentPolicyDtos;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.PaymentPolicyRequests;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PaymentPolicyService;

@RestController @RequiredArgsConstructor @PreAuthorize("hasRole('HOST')")
@RequestMapping("/api/v1/rooms/{roomId}/payment-policy")
@Tag(name="Room Payment Policy", description="UC42. Cấu hình nhận thanh toán và sao chép trong cùng tòa nhà.")
@SecurityRequirement(name="accessCookie")
@ApiResponses({
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="400", description="Request hoặc nguồn mặc định không hợp lệ", content=@Content(schema=@Schema(implementation=ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="401", description="Chưa đăng nhập hoặc phiên hết hạn"),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="403", description="Cần vai trò HOST; request ghi cần cookie crm_csrf và X-CSRF-TOKEN"),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="404", description="Phòng không tồn tại hoặc ngoài quyền quản lý"),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="409", description="Phiên bản cũ hoặc tranh chấp dữ liệu; tải lại trước khi thử lại"),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="500", description="Lỗi lưu trữ; rollback và thử lại sau")})
public class PaymentPolicyController {
    private final PaymentPolicyService service;

    @GetMapping @Operation(summary="Xem cấu hình thanh toán", description="configured=false và policy/version=null khi chưa cấu hình. Không tạo dữ liệu. Hiển thị cả nguồn mặc định inactive. Chọn nguồn qua GET /api/v1/funding-sources?type=CASH|BANK&active=true.")
    public ApiResponse<PaymentPolicyDtos.RoomPolicy> get(@PathVariable UUID roomId) {
        return ok("Lấy cấu hình thanh toán thành công", service.get(roomId));
    }

    @PutMapping @SecurityRequirement(name="csrfHeader")
    @Operation(summary="Tạo hoặc cập nhật cấu hình phòng", description="Tạo mới version=null; cập nhật lấy version từ GET. Phương thức tắt được xóa default. Chỉ ảnh hưởng hóa đơn phát hành mới.")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required=true, content=@Content(schema=@Schema(implementation=PaymentPolicyRequests.Save.class), examples={
        @ExampleObject(name="Cả hai", value="{\"allowCash\":true,\"allowTransfer\":true,\"cashDefaultId\":\"00000000-0000-0000-0000-000000000001\",\"bankDefaultId\":\"00000000-0000-0000-0000-000000000002\",\"version\":null}"),
        @ExampleObject(name="Tiền mặt", value="{\"allowCash\":true,\"allowTransfer\":false,\"cashDefaultId\":\"00000000-0000-0000-0000-000000000001\",\"version\":0}"),
        @ExampleObject(name="Chuyển khoản", value="{\"allowCash\":false,\"allowTransfer\":true,\"bankDefaultId\":\"00000000-0000-0000-0000-000000000002\",\"version\":1}")}))
    public ApiResponse<PaymentPolicyDtos.RoomPolicy> save(@PathVariable UUID roomId, @RequestBody JsonNode body) {
        return ok("Lưu cấu hình thanh toán thành công", service.save(roomId, PaymentPolicyRequests.save(body)));
    }

    @GetMapping("/applicable-rooms") @Operation(summary="Danh sách phòng có thể áp dụng", description="Cùng tòa nhà và thuộc Host; loại phòng mẫu. Thứ tự tầng, mã phòng, UUID. Kèm cấu hình hiện tại.")
    public ApiResponse<List<PaymentPolicyDtos.RoomPolicy>> applicable(@PathVariable UUID roomId) {
        return ok("Lấy danh sách phòng thành công", service.applicable(roomId));
    }

    @PostMapping("/applications") @SecurityRequirement(name="csrfHeader")
    @Operation(summary="Sao chép cấu hình đã lưu", description="Một transaction cho tất cả đích. confirmed=true bắt buộc. Giao diện phải xác nhận: ghi đè cấu hình các phòng, hóa đơn mới áp dụng chính sách mới, hóa đơn đã phát hành không bị ảnh hưởng. Hủy không gọi API ghi. Không có đích khi applyToAll trả count=0.")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required=true, content=@Content(schema=@Schema(implementation=PaymentPolicyRequests.Apply.class), examples={
        @ExampleObject(name="Phòng được chọn", value="{\"applyToAll\":false,\"roomIds\":[\"00000000-0000-0000-0000-000000000003\"],\"sourcePolicyVersion\":0,\"confirmed\":true}"),
        @ExampleObject(name="Tất cả", value="{\"applyToAll\":true,\"sourcePolicyVersion\":0,\"confirmed\":true}")}))
    public ApiResponse<PaymentPolicyDtos.Application> apply(@PathVariable UUID roomId, @RequestBody JsonNode body) {
        return ok("Áp dụng cấu hình thanh toán thành công", service.apply(roomId, PaymentPolicyRequests.apply(body)));
    }

    private static <T> ApiResponse<T> ok(String message, T data) { return new ApiResponse<>(200, message, data); }
}
