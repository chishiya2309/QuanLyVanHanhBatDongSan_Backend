package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.HostRegistrationRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostRegistrationResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostRegistrationService;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Đăng ký và xác thực tài khoản")
public class AuthController {
    private final HostRegistrationService registration;

    @PostMapping("/register-host")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Đăng ký tài khoản Host", description = "UC01 / FC-01-01. Tạo Account HOST ACTIVE và hồ sơ Host trong cùng transaction. Không yêu cầu OTP.")
    @ApiResponse(responseCode = "201", description = "Đăng ký tài khoản Host thành công",
            content = @Content(schema = @Schema(implementation = HostRegistrationResponse.class)))
    @ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Email hoặc số điện thoại đã được đăng ký",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "500", description = "Đăng ký không thành công. Vui lòng thử lại sau",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public HostRegistrationResponse registerHost(@Valid @RequestBody HostRegistrationRequest request) {
        registration.register(request);
        return new HostRegistrationResponse();
    }
}
