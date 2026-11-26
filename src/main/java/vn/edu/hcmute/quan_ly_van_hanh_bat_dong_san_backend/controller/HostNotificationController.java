package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostNotificationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.HostNotificationService.HostNotificationPage;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/host/notifications")
@PreAuthorize("hasRole('HOST')")
@RequiredArgsConstructor
public class HostNotificationController {

    private final HostNotificationService notificationService;

    @GetMapping
    @Operation(summary = "Xem hòm thư thông báo nội bộ của Host")
    public ResponseEntity<ApiResponse<HostNotificationPage>> inbox(
            @AuthenticationPrincipal SessionIdentity identity,
            @RequestParam(defaultValue = "0") int page
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(200, "Thành công", notificationService.getInbox(identity, page)));
    }

    @PatchMapping("/{notificationId}/read")
    @Operation(summary = "Đánh dấu thông báo đã đọc")
    public ApiResponse<Void> markAsRead(
            @AuthenticationPrincipal SessionIdentity identity,
            @PathVariable UUID notificationId
    ) {
        notificationService.markAsRead(identity, notificationId);
        return new ApiResponse<>(200, "Đã đánh dấu đã đọc.", null);
    }
}
