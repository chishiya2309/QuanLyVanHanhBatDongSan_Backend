package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.AuthCookies;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.PasswordResetService;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PasswordResetMessages.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Password recovery", description = "UC06 / FC-01-07. Khôi phục mật khẩu qua email Brevo, không cần đăng nhập.")
@SecurityRequirements(@SecurityRequirement(name = "csrfHeader"))
@ApiResponses({
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu hoặc yêu cầu khôi phục không hợp lệ",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class),
            examples = @ExampleObject(value = "{\"status\":400,\"error\":\"Bad Request\",\"message\":\"Dữ liệu không hợp lệ\",\"fieldErrors\":{}}"))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Thiếu hoặc sai CSRF token",
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class),
            examples = @ExampleObject(value = "{\"status\":403,\"error\":\"Forbidden\",\"message\":\"CSRF token bị thiếu hoặc không hợp lệ. Vui lòng lấy token mới và thử lại\",\"fieldErrors\":{}}")))
})
public class PasswordResetController {
    private final PasswordResetService service;
    private final AuthCookies cookies;

    @PostMapping("/forgot-password")
    @Operation(summary = "Yêu cầu khôi phục mật khẩu", description = "Gửi email nếu tài khoản đủ điều kiện. HTTP 200 không xác nhận tài khoản tồn tại hoặc email đã được gửi/nhận. Lấy CSRF trước khi gọi.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = ACCEPTED,
        content = @Content(mediaType = "application/json", examples = @ExampleObject(value = "{\"status\":200,\"message\":\"" + ACCEPTED + "\",\"data\":null}")))
    public ApiResponse<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest body) {
        service.requestReset(body.email());
        return new ApiResponse<>(200, ACCEPTED, null);
    }

    @PostMapping("/reset-password/validate")
    @Operation(summary = "Kiểm tra liên kết khôi phục", description = "Frontend đọc token từ fragment email rồi gửi trong JSON body. Chỉ hiển thị form khi hợp lệ; thao tác này không tiêu thụ hoặc gia hạn token.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = LINK_VALID,
        content = @Content(mediaType = "application/json", examples = @ExampleObject(value = "{\"status\":200,\"message\":\"" + LINK_VALID + "\",\"data\":null}")))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = FAILURE,
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class),
            examples = @ExampleObject(value = "{\"status\":500,\"error\":\"Internal Server Error\",\"message\":\"" + FAILURE + "\",\"fieldErrors\":{}}")))
    public ApiResponse<Void> validateToken(@RequestBody ValidatePasswordResetTokenRequest body) {
        service.validateToken(body.token());
        return new ApiResponse<>(200, LINK_VALID, null);
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Đặt lại mật khẩu", description = "Token dùng một lần, hiệu lực 30 phút. Cập nhật mật khẩu, vô hiệu hóa mọi token khác và thu hồi tất cả phiên trong cùng transaction. Không tự đăng nhập; Frontend chuyển đến trang đăng nhập sau HTTP 200 và lấy CSRF mới.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = SUCCESS,
        content = @Content(mediaType = "application/json", examples = @ExampleObject(value = "{\"status\":200,\"message\":\"" + SUCCESS + "\",\"data\":null}")))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = FAILURE,
        content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class),
            examples = @ExampleObject(value = "{\"status\":500,\"error\":\"Internal Server Error\",\"message\":\"" + FAILURE + "\",\"fieldErrors\":{}}")))
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest body,
                                         HttpServletRequest request, HttpServletResponse response) {
        service.reset(body);
        cookies.clear(response);
        SecurityContextHolder.clearContext();
        cookies.resetCsrf(request, response);
        if (request.getSession(false) != null) request.getSession(false).invalidate();
        return new ApiResponse<>(200, SUCCESS, null);
    }
}
