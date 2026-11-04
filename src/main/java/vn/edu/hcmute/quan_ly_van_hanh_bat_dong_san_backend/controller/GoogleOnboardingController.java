package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.*;
import java.util.UUID;
import java.util.function.Supplier;
import static org.springframework.http.HttpStatus.*;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.*;

@RestController
@RequestMapping("/api/v1/auth/google")
@RequiredArgsConstructor
@Tag(name = "Google onboarding", description = "Hoàn tất đăng nhập Google bằng yêu cầu tạm gắn với trình duyệt")
public class GoogleOnboardingController {
    private final GoogleOnboardingTransactions transactions;
    private final GoogleOnboardingService onboarding;
    private final AuthCookies cookies;
    private final MeterRegistry metrics;

    @GetMapping("/onboarding")
    @io.swagger.v3.oas.annotations.security.SecurityRequirements
    @Operation(summary = "Lấy ngữ cảnh hoàn tất Google", description = "Email và mục đích do máy chủ xác định; không tạo phiên đăng nhập.")
    public ApiResponse<GoogleOnboardingResponse> context(HttpServletRequest request) {
        return new ApiResponse<>(200, "Thông tin hoàn tất tài khoản", transactions.context(pendingId(request)));
    }

    @PostMapping("/register") @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Tạo Host và đăng nhập bằng Google", description = "Nhận flowId, fullName, phoneNumber, password và confirmPassword. Tạo Account, Host, liên kết và phiên nguyên tử.")
    public ApiResponse<AuthenticatedUserResponse> register(@Valid @RequestBody GoogleRegisterRequest body,
            HttpServletRequest request, HttpServletResponse response) {
        UUID id = boundId(request, body.flowId());
        return complete("register", () -> onboarding.register(id, body), request, response);
    }

    @PostMapping("/set-password") @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Đặt mật khẩu mới và tự liên kết Google", description = "Chỉ dành cho Account khớp email đã được Google xác minh. Không yêu cầu mật khẩu cũ; thu hồi phiên và token reset cũ.")
    public ApiResponse<AuthenticatedUserResponse> setPassword(@Valid @RequestBody GooglePasswordRequest body,
            HttpServletRequest request, HttpServletResponse response) {
        UUID id = boundId(request, body.flowId());
        return complete("set_password", () -> onboarding.setPassword(id, body), request, response);
    }

    @PostMapping("/cancel") @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Hủy yêu cầu hoàn tất Google")
    public ApiResponse<Void> cancel(@Valid @RequestBody GoogleFlowRequest body, HttpServletRequest request) {
        UUID current = pendingId(request);
        if (current != null) {
            boundId(request, body.flowId());
            transactions.cancel(current);
            request.getSession(false).invalidate();
        }
        return new ApiResponse<>(200, "Đã hủy đăng nhập Google", null);
    }

    private UUID boundId(HttpServletRequest request, UUID submitted) {
        UUID current = pendingId(request);
        if (current == null) throw new AuthFailure(UNAUTHORIZED, PENDING_EXPIRED);
        if (!current.equals(submitted)) throw new AuthFailure(CONFLICT, GOOGLE_FLOW_CHANGED);
        return current;
    }
    private UUID pendingId(HttpServletRequest request) {
        var session = request.getSession(false);
        Object id = session == null ? null : session.getAttribute(GoogleLoginHandlers.PENDING_ID);
        return id instanceof UUID uuid ? uuid : null;
    }
    private ApiResponse<AuthenticatedUserResponse> complete(String action, Supplier<SessionGrant> operation,
            HttpServletRequest request, HttpServletResponse response) {
        var timer = Timer.start(metrics);
        String outcome = "error";
        try {
            // The transaction proxy returns only after commit; never issue cookies before this call returns.
            var grant = operation.get();
            cookies.issue(response, grant);
            cookies.resetCsrf(request, response);
            if (request.getSession(false) != null) request.getSession(false).invalidate();
            outcome = "success";
            return new ApiResponse<>(200, LOGIN_SUCCESS, grant.user());
        } finally {
            metrics.counter("auth.google.completions", "action", action, "outcome", outcome).increment();
            timer.stop(metrics.timer("auth.google.completion", "action", action, "outcome", outcome));
        }
    }
}
