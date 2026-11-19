package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.PaymentNotifications;

@RestController
@RequiredArgsConstructor
public class CustomerNotificationController {
    private final PaymentNotifications notifications;

    @GetMapping("/api/v1/notifications/customer")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<?> inbox(@RequestParam(defaultValue = "0") int page) {
        if (page < 0) {
            return ResponseEntity.badRequest().body(new ApiResponse<>(400, "Trang không hợp lệ.", null));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(new ApiResponse<>(200, "Thành công", notifications.inbox(page)));
    }
}
