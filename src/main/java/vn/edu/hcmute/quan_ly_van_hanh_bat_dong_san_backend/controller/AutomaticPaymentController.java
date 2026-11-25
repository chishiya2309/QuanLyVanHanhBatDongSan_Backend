package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AutomaticPaymentService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AutomaticPaymentService.Setup;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AutomaticPaymentService.Status;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.BankHubSandboxService;

import java.util.UUID;

@RestController
@RequestMapping(FundingController.BASE + "/{sourceId}/automatic-payment")
@PreAuthorize("hasRole('HOST')")
@SecurityRequirement(name = "accessCookie")
@Tag(name = "Automatic Payments", description = "UC41. Quản lý vòng đời kết nối ngân hàng.")
@RequiredArgsConstructor
public class AutomaticPaymentController {
    private final AutomaticPaymentService service;
    private final ObjectProvider<BankHubSandboxService> bankHub;

    public record Confirmation(boolean confirmed, String accountType) {}

    @GetMapping
    @Operation(summary = "Xem trạng thái và khả năng thiết lập")
    public ResponseEntity<ApiResponse<Status>> get(@PathVariable UUID sourceId, @RequestParam(required = false) String accountType) {
        var sandbox = bankHub.getIfAvailable();
        return ok("Lấy thông tin kết nối thành công.", sandbox == null ? service.get(sourceId) : sandbox.get(sourceId, accountType));
    }

    @PostMapping("/sessions")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Bắt đầu thiết lập hoặc khắc phục kết nối")
    public ResponseEntity<? extends ApiResponse<?>> start(@PathVariable UUID sourceId, @RequestBody Confirmation body) {
        var sandbox = bankHub.getIfAvailable();
        if (sandbox != null) {
            var result = sandbox.start(sourceId, body.accountType(), body.confirmed(), false);
            if (result instanceof Status status) return ok("Đã kiểm tra kết nối.", status);
            return ResponseEntity.status(201).cacheControl(CacheControl.noStore())
                    .body(new ApiResponse<>(201, "Đã khởi tạo phiên Bank Hub Sandbox.", result));
        }
        var setup = service.start(sourceId, body.confirmed());
        return ResponseEntity.status(201).cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(201, "Đã khởi tạo phiên liên kết.", setup));
    }

    @PostMapping("/sessions/{sessionId}/cancel")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Hủy phiên thiết lập")
    public ResponseEntity<ApiResponse<Status>> cancel(@PathVariable UUID sourceId, @PathVariable UUID sessionId) {
        var sandbox = bankHub.getIfAvailable();
        var result = sandbox == null ? service.cancel(sourceId, sessionId) : sandbox.cancel(sourceId, sessionId);
        return ok(result.sessionId() != null
                ? "Phiên liên kết đã bị vô hiệu hóa và đang chờ dọn dẹp." : "Đã hủy phiên liên kết.", result);
    }

    @PostMapping("/check")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Kiểm tra tình trạng kỹ thuật của kết nối")
    public ResponseEntity<ApiResponse<Status>> check(@PathVariable UUID sourceId) {
        var sandbox = bankHub.getIfAvailable();
        var result = sandbox == null ? service.check(sourceId) : sandbox.check(sourceId, false);
        return ok("HEALTHY".equals(result.state()) ? "Kết nối thanh toán đang hoạt động bình thường." : result.reason(), result);
    }

    @PostMapping("/pause")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Tạm dừng xác nhận thanh toán tự động")
    public ResponseEntity<ApiResponse<Status>> pause(@PathVariable UUID sourceId, @RequestBody Confirmation body) {
        var sandbox = bankHub.getIfAvailable();
        return ok("Đã tạm dừng xác nhận thanh toán tự động. Khách thuê vẫn có thể chuyển khoản và bạn có thể xác nhận thanh toán thủ công.",
                sandbox == null ? service.pause(sourceId, body.confirmed()) : sandbox.pause(sourceId, body.confirmed()));
    }

    @PostMapping("/resume")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Kiểm tra và bật lại xác nhận thanh toán tự động")
    public ResponseEntity<ApiResponse<Status>> resume(@PathVariable UUID sourceId) {
        var sandbox = bankHub.getIfAvailable();
        return ok("Đã bật lại xác nhận thanh toán tự động.", sandbox == null ? service.resume(sourceId) : sandbox.check(sourceId, true));
    }

    @PostMapping("/unlink")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Ngừng sử dụng liên kết và yêu cầu thu hồi quyền")
    public ResponseEntity<? extends ApiResponse<?>> unlink(@PathVariable UUID sourceId, @RequestBody Confirmation body) {
        var sandbox = bankHub.getIfAvailable();
        if (sandbox != null) {
            return ResponseEntity.accepted().cacheControl(CacheControl.noStore())
                    .body(new ApiResponse<>(202, "Tiếp tục hủy liên kết trong Bank Hub Sandbox.",
                            sandbox.start(sourceId, null, body.confirmed(), true)));
        }
        var result = service.unlink(sourceId, body.confirmed());
        if ("REVOCATION_PENDING".equals(result.state())) {
            return ResponseEntity.accepted().cacheControl(CacheControl.noStore())
                    .body(new ApiResponse<>(202, result.reason(), result));
        }
        return ok("Đã hủy liên kết.", result);
    }

    static <T> ResponseEntity<ApiResponse<T>> ok(String message, T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponse<>(200, message, data));
    }
}
