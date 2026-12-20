package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ProvisionCustomerAccountRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.ResetCustomerAccountPasswordRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.CustomerAccountResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.CustomerAccountService;

import java.net.URI;
import java.util.UUID;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.CustomerAccountMessages.*;

@RestController
@RequestMapping(value = "/api/v1/customers/{customerId}/account", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@PreAuthorize("hasRole('HOST')")
@SecurityRequirement(name = "accessCookie")
@Tag(name = "Customer Account Management", description = "UC08 / FC-01-09–FC-01-10: Cấp và quản lý tài khoản Customer trong phạm vi Host")
@ApiResponses({
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = INVALID_DATA, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = SESSION_INVALID, content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Chỉ HOST; thao tác ghi yêu cầu crm_csrf và X-CSRF-TOKEN", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = NOT_FOUND, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
})
public class CustomerAccountController {
    private final CustomerAccountService service;

    @GetMapping
    @Operation(summary = "Xem thông tin tài khoản Customer", description = "Xem tình trạng tài khoản liên kết của Customer thuộc Host. Chưa có tài khoản trả 200 với hasAccount = false.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = DETAIL_SUCCESS),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = DETAIL_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<CustomerAccountResponse> getAccount(@PathVariable UUID customerId) {
        return new ApiResponse<>(200, DETAIL_SUCCESS, service.getAccount(customerId));
    }

    @PostMapping
    @Operation(summary = "Cấp tài khoản Customer", description = "Tạo Account mới có vai trò CUSTOMER, trạng thái ACTIVE và liên kết với Customer. Yêu cầu CSRF.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = PROVISION_SUCCESS),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Customer đã có Account, trùng email hoặc xung đột version", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = PROVISION_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ApiResponse<CustomerAccountResponse>> provisionAccount(
            @PathVariable UUID customerId,
            @RequestBody ProvisionCustomerAccountRequest request) {
        var response = service.provisionAccount(customerId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().build().toUri();
        return ResponseEntity.created(location).body(new ApiResponse<>(201, PROVISION_SUCCESS, response));
    }

    @PatchMapping("/lock")
    @Operation(summary = "Khóa tài khoản Customer", description = "ACTIVE → LOCKED và thu hồi mọi phiên đăng nhập của tài khoản trong cùng transaction. Yêu cầu CSRF.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = LOCK_SUCCESS),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Chưa có tài khoản hoặc đã bị khóa", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = LOCK_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<CustomerAccountResponse> lockAccount(@PathVariable UUID customerId) {
        return new ApiResponse<>(200, LOCK_SUCCESS, service.lockAccount(customerId));
    }

    @PatchMapping("/unlock")
    @Operation(summary = "Mở khóa tài khoản Customer", description = "LOCKED → ACTIVE, không phục hồi các phiên đã thu hồi. Yêu cầu CSRF.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = UNLOCK_SUCCESS),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Chưa có tài khoản hoặc đang hoạt động", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = UNLOCK_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<CustomerAccountResponse> unlockAccount(@PathVariable UUID customerId) {
        return new ApiResponse<>(200, UNLOCK_SUCCESS, service.unlockAccount(customerId));
    }

    @PatchMapping("/reset-password")
    @Operation(summary = "Đặt lại mật khẩu tài khoản khách thuê", description = "Host cấp mật khẩu mới cho tài khoản khách thuê, thu hồi mọi phiên đăng nhập hiện tại và vô hiệu hóa token reset cũ trong cùng transaction. Giữ nguyên trạng thái ACTIVE/LOCKED. Yêu cầu CSRF.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = RESET_PASSWORD_SUCCESS),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Chưa có tài khoản", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = RESET_PASSWORD_FAILURE, content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<CustomerAccountResponse> resetPassword(
            @PathVariable UUID customerId,
            @RequestBody ResetCustomerAccountPasswordRequest request) {
        return new ApiResponse<>(200, RESET_PASSWORD_SUCCESS, service.resetPassword(customerId, request));
    }
}
