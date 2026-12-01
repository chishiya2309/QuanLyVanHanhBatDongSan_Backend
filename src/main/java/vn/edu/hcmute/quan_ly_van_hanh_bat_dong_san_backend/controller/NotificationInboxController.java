package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.NotificationInboxException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationInboxService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationInboxService.InboxPageResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationInboxService.MarkAllReadResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationInboxService.MarkReadResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationInboxService.UnreadCountResponse;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@PreAuthorize("hasAnyRole('HOST', 'CUSTOMER')")
@RequiredArgsConstructor
public class NotificationInboxController {
    private final NotificationInboxService inboxService;

    @GetMapping("/inbox")
    public ResponseEntity<ApiResponse<InboxPageResponse>> inbox(
            @AuthenticationPrincipal SessionIdentity identity,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        UUID accountId = identity.principal().accountId();
        var data = inboxService.getInbox(accountId, unreadOnly, page, size);
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(new ApiResponse<>(200, "Tải hộp thư thông báo thành công", data));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<UnreadCountResponse>> unreadCount(
            @AuthenticationPrincipal SessionIdentity identity) {
        UUID accountId = identity.principal().accountId();
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(new ApiResponse<>(200, "Thành công", inboxService.getUnreadCount(accountId)));
    }

    @PatchMapping("/receipts/{receiptId}/read")
    public ResponseEntity<ApiResponse<MarkReadResponse>> markRead(
            @AuthenticationPrincipal SessionIdentity identity,
            @PathVariable UUID receiptId) {
        UUID accountId = identity.principal().accountId();
        var data = inboxService.markRead(accountId, receiptId);
        return ResponseEntity.ok(new ApiResponse<>(200, "Đã đánh dấu đã đọc.", data));
    }

    @PatchMapping("/read-all")
    public ResponseEntity<ApiResponse<MarkAllReadResponse>> markAllRead(
            @AuthenticationPrincipal SessionIdentity identity) {
        UUID accountId = identity.principal().accountId();
        var data = inboxService.markAllRead(accountId);
        return ResponseEntity.ok(new ApiResponse<>(200, "Đã đánh dấu tất cả thông báo là đã đọc.", data));
    }

    @RestControllerAdvice(assignableTypes = NotificationInboxController.class)
    public static class ExceptionMapping {
        @ExceptionHandler(NotificationInboxException.class)
        public ResponseEntity<ApiResponse<Void>> handleInboxException(NotificationInboxException ex) {
            return ResponseEntity.status(ex.getStatus())
                .body(new ApiResponse<>(ex.getStatus().value(), ex.getCode(), null));
        }

        @ExceptionHandler(AccessDeniedException.class)
        public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ApiResponse<>(403, "FORBIDDEN", null));
        }
    }
}
