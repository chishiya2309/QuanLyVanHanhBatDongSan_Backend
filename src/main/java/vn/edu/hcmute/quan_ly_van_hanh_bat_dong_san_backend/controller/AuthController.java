package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.beans.factory.annotation.Autowired;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CsrfToken;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.HostRegistrationRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.HostRegistrationResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostRegistrationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AuthenticationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SessionService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.SessionGrant;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.AuthCookies;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.security.GoogleLoginHandlers;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.config.AuthProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.LoginRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.AuthenticatedUserResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.AuthFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.LogoutFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.ChangePasswordService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ChangePasswordRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChangePasswordMessages;
import java.util.Map;
import java.util.UUID;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AuthMessages.*;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Đăng ký và xác thực tài khoản")
public class AuthController {
    private final HostRegistrationService registration;
    private final AuthenticationService authentication;
    private final SessionService sessions;
    private final AuthCookies cookies;
    private final AuthProperties properties;
    private final ChangePasswordService changePasswordService;

    @Autowired
    public AuthController(HostRegistrationService registration, AuthenticationService authentication,
            SessionService sessions, AuthCookies cookies, AuthProperties properties,
            ChangePasswordService changePasswordService) {
        this.registration = registration;
        this.authentication = authentication;
        this.sessions = sessions;
        this.cookies = cookies;
        this.properties = properties;
        this.changePasswordService = changePasswordService;
    }

    public AuthController(HostRegistrationService registration, AuthenticationService authentication,
            SessionService sessions, AuthCookies cookies, AuthProperties properties) {
        this(registration, authentication, sessions, cookies, properties, null);
    }

    @GetMapping("/csrf")
    @SecurityRequirements
    @Operation(summary = "Lấy CSRF token", description = "Gọi với credentials, giữ token trong bộ nhớ và gửi bằng header được trả về. Lấy lại sau login/logout/OAuth callback.")
    public ApiResponse<Map<String, String>> csrf(
            CsrfToken token, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return new ApiResponse<>(200,
                "CSRF token", Map.of("token", token.getToken(), "headerName", token.getHeaderName()));
    }

    @PostMapping("/login")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Đăng nhập bằng tài khoản CRM", description = "UC02. JWT và refresh token chỉ được cấp qua cookie HttpOnly sau khi commit transaction.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = LOGIN_SUCCESS)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = INVALID_PAYLOAD)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = INVALID_CREDENTIALS)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Tài khoản bị khóa, thiếu hồ sơ hoặc CSRF không hợp lệ")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = LOGIN_FAILURE)
    public ApiResponse<AuthenticatedUserResponse> login(
            @Valid @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        return completeLogin(authentication.login(body), request, response);
    }

    @GetMapping("/google")
    @SecurityRequirements
    @Operation(summary = "Bắt đầu đăng nhập Google", description = "Redirect tới Google; callback redirect Frontend với status=success/link_required/cancelled/error/account_locked, không chứa token.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "302", description = "Redirect OAuth2 Authorization Code với PKCE")
    public void google(HttpServletResponse response) throws java.io.IOException {
        if (!properties.googleEnabled()) throw new AuthFailure(HttpStatus.SERVICE_UNAVAILABLE, GOOGLE_FAILURE);
        response.setHeader("Cache-Control", "no-store");
        response.sendRedirect("/oauth2/authorization/google");
    }

    @PostMapping("/google/link")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Xác nhận liên kết Google", description = "Cần HttpSession của luồng Google chưa liên kết và CSRF. Body chỉ có loginName/password; không nhận Google subject hay role.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = LOGIN_SUCCESS)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Thông tin xác nhận sai hoặc yêu cầu liên kết hết hạn/đã dùng")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = GOOGLE_CONFLICT)
    public ApiResponse<AuthenticatedUserResponse> link(
            @Valid @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        var httpSession = request.getSession(false);
        Object pending = httpSession == null ? null : httpSession.getAttribute(GoogleLoginHandlers.PENDING_ID);
        return completeLogin(authentication.link(pending instanceof UUID id ? id : null, body), request, response);
    }

    @PostMapping("/refresh")
    @SecurityRequirement(name = "refreshCookie")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Làm mới token", description = "Dùng refresh cookie và CSRF; hoạt động refresh không gia hạn mốc không hoạt động. Dùng lại token cũ thu hồi toàn phiên.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Token được làm mới qua cookie")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = SESSION_INVALID)
    public ApiResponse<AuthenticatedUserResponse> refresh(
            HttpServletRequest request, HttpServletResponse response) {
        try {
            var grant = authentication.refresh(cookies.read(request, AuthCookies.REFRESH));
            cookies.issue(response, grant);
            response.setHeader("Cache-Control", "no-store");
            return new ApiResponse<>(200, "Làm mới phiên thành công", grant.user());
        } catch (AuthFailure failure) { cookies.clear(response); throw failure; }
    }

    @PostMapping("/logout")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Đăng xuất phiên hiện tại", description = "UC03 / FC-01-03. Không có body; yêu cầu CSRF. "
            + "Ưu tiên crm_refresh (kể cả lịch sử rotation), sau đó crm_access còn hợp lệ. Chỉ thu hồi một phiên; "
            + "phiên hết hạn/đã thu hồi hoặc không còn cookie trả 200 idempotent. Xóa cookie sau khi commit; "
            + "không ảnh hưởng phiên khác hoặc đăng xuất Google. Lấy lại CSRF sau logout.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = LOGOUT_SUCCESS,
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {"status":200,"message":"Đăng xuất thành công","data":null}
                    """)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = CSRF_INVALID,
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class), examples = @ExampleObject(value = """
                    {"timestamp":"2026-10-24T00:00:00.000Z","status":403,"path":"/api/v1/auth/logout",
                    "error":"Forbidden","message":"CSRF token bị thiếu hoặc không hợp lệ. Vui lòng lấy token mới và thử lại","fieldErrors":{}}
                    """)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = LOGOUT_FAILURE,
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class), examples = @ExampleObject(value = """
                    {"timestamp":"2026-10-24T00:00:00.000Z","status":500,"path":"/api/v1/auth/logout",
                    "error":"Internal Server Error","message":"Đăng xuất không thành công. Vui lòng thử lại sau","fieldErrors":{}}
                    """)))
    public ApiResponse<Void> logout(
            HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        try {
            sessions.logout(cookies.read(request, AuthCookies.REFRESH), cookies.read(request, AuthCookies.ACCESS));
        } catch (RuntimeException failure) {
            throw new LogoutFailure(failure);
        }
        SecurityContextHolder.clearContext();
        cookies.clear(response);
        cookies.resetCsrf(request, response);
        if (request.getSession(false) != null) request.getSession(false).invalidate();
        return new ApiResponse<>(200, LOGOUT_SUCCESS, null);
    }

    @PostMapping("/change-password")
    @SecurityRequirement(name = "accessCookie")
    @SecurityRequirement(name = "csrfHeader")
    @Operation(summary = "Đổi mật khẩu tài khoản", description = "UC05 / FC-01-06. Đổi mật khẩu tài khoản đang sử dụng, xác thực mật khẩu hiện tại, băm mật khẩu mới bằng BCrypt và thu hồi toàn bộ phiên đăng nhập của tài khoản.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = ChangePasswordMessages.SUCCESS,
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {"status":200,"message":"Đổi mật khẩu thành công. Vui lòng đăng nhập lại bằng mật khẩu mới","data":null}
                    """)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ hoặc mật khẩu hiện tại không chính xác",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = ChangePasswordMessages.SESSION_INVALID,
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Tài khoản không được phép hoặc CSRF không hợp lệ",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = ChangePasswordMessages.CHANGE_PASSWORD_FAILURE,
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    public ApiResponse<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest body,
            @AuthenticationPrincipal SessionIdentity identity,
            HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        changePasswordService.changePassword(identity.principal().accountId(), body);
        SecurityContextHolder.clearContext();
        cookies.clear(response);
        cookies.resetCsrf(request, response);
        if (request.getSession(false) != null) request.getSession(false).invalidate();
        return new ApiResponse<>(200, ChangePasswordMessages.SUCCESS, null);
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "accessCookie")
    @Operation(summary = "Lấy người dùng hiện tại", description = "Kiểm tra JWT, phiên và trạng thái Account từ DB; không gia hạn hoạt động.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = SESSION_INVALID)
    public ApiResponse<AuthenticatedUserResponse> me(
            @AuthenticationPrincipal SessionIdentity identity, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return new ApiResponse<>(200, "Thông tin tài khoản", identity.user());
    }

    private ApiResponse<AuthenticatedUserResponse> completeLogin(
            SessionGrant grant, HttpServletRequest request, HttpServletResponse response) {
        cookies.issue(response, grant);
        cookies.resetCsrf(request, response);
        if (request.getSession(false) != null) request.getSession(false).invalidate();
        response.setHeader("Cache-Control", "no-store");
        return new ApiResponse<>(200, LOGIN_SUCCESS, grant.user());
    }

    @PostMapping("/register-host")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Đăng ký tài khoản Host", description = "UC01 / FC-01-01. Tạo Account HOST ACTIVE và hồ sơ Host trong cùng transaction. Không yêu cầu OTP.")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Đăng ký tài khoản Host thành công",
            content = @Content(schema = @Schema(implementation = HostRegistrationResponse.class)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Email hoặc số điện thoại đã được đăng ký",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "Đăng ký không thành công. Vui lòng thử lại sau",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public HostRegistrationResponse registerHost(@Valid @RequestBody HostRegistrationRequest request) {
        registration.register(request);
        return new HostRegistrationResponse();
    }
}
