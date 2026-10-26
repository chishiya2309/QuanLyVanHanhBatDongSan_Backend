package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountRoutes;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ErrorResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostAccountManagementService;
import java.util.List;
import java.util.UUID;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.HostAccountMessages.*;

@RestController
@RequestMapping(HostAccountRoutes.BASE)
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "accessCookie")
@Tag(name = "Host Account Management", description = "UC07 / FC-01-08: Admin quản lý tài khoản Host")
@ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = SESSION_INVALID,
                content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = FORBIDDEN,
                content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
})
public class HostAccountManagementController {
    private final HostAccountManagementService service;

    @GetMapping
    @Operation(summary = "Xem danh sách tài khoản Host", description = "Gồm ACTIVE và LOCKED; sắp xếp createdAt giảm dần, accountId tăng dần. Danh sách trống trả 200 và data: [].")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = LIST_SUCCESS),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = LIST_FAILURE,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<List<HostAccountSummaryResponse>> listHosts() {
        var hosts = service.listHosts();
        return new ApiResponse<>(200, hosts.isEmpty() ? EMPTY_LIST : LIST_SUCCESS, hosts);
    }

    @GetMapping("/{accountId}")
    @Operation(summary = "Xem chi tiết tài khoản Host", description = "accountId là ID của Account. Phân biệt loginEmail với businessEmail; dữ liệu tùy chọn không có giá trị trả null.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = DETAIL_SUCCESS),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = INVALID_DATA + "; " + WRONG_ROLE,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = NOT_FOUND,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = PROFILE_MISSING,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = DETAIL_FAILURE,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<HostAccountDetailResponse> getHost(@PathVariable UUID accountId) {
        return new ApiResponse<>(200, DETAIL_SUCCESS, service.getHost(accountId));
    }

    @PatchMapping("/{accountId}/lock")
    @Operation(summary = "Khóa tài khoản Host", description = "Yêu cầu CSRF. ACTIVE → LOCKED và thu hồi mọi phiên trong cùng transaction. JWT cũ bị từ chối ngay sau commit; tài khoản đã LOCKED trả 409.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = LOCK_SUCCESS,
                    content = @Content(examples = @ExampleObject(value = "{\"status\":200,\"message\":\"Khóa tài khoản Host thành công\",\"data\":null}"))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = INVALID_DATA + "; " + WRONG_ROLE,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = NOT_FOUND,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = ALREADY_LOCKED + "; " + PROFILE_MISSING,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = LOCK_FAILURE,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<Void> lockHost(@PathVariable UUID accountId) {
        service.lockHost(accountId);
        return new ApiResponse<>(200, LOCK_SUCCESS, null);
    }

    @PatchMapping("/{accountId}/unlock")
    @Operation(summary = "Mở khóa tài khoản Host", description = "Yêu cầu CSRF. LOCKED → ACTIVE, không khôi phục phiên đã thu hồi và không cấp token. Host phải đăng nhập mới; tài khoản đã ACTIVE trả 409.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = UNLOCK_SUCCESS,
                    content = @Content(examples = @ExampleObject(value = "{\"status\":200,\"message\":\"Mở khóa tài khoản Host thành công\",\"data\":null}"))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = INVALID_DATA + "; " + WRONG_ROLE,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = NOT_FOUND,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = ALREADY_ACTIVE + "; " + PROFILE_MISSING,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = UNLOCK_FAILURE,
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ApiResponse<Void> unlockHost(@PathVariable UUID accountId) {
        service.unlockHost(accountId);
        return new ApiResponse<>(200, UNLOCK_SUCCESS, null);
    }
}
