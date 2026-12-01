package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.NotificationType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.NotificationHistoryException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationHistoryService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationHistoryService.DeliveryAttemptResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationHistoryService.NotificationHistoryDetailResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationHistoryService.NotificationHistoryPageResponse;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/host/notifications")
@RequiredArgsConstructor
public class NotificationHistoryController {
    private final ProvisionalAccess access;
    private final NotificationHistoryService historyService;

    @GetMapping("/history")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<ApiResponse<NotificationHistoryPageResponse>> history(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) NotificationType type,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var actor = access.require(AccountRole.HOST);
        var result = historyService.getHistory(actor.hostId(), fromDate, toDate, type, customerId, keyword, page, size);
        return ResponseEntity.ok(new ApiResponse<>(200, "Tải lịch sử thông báo thành công", result));
    }

    @GetMapping("/{notificationId}")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<ApiResponse<NotificationHistoryDetailResponse>> detail(
            @PathVariable UUID notificationId) {
        var actor = access.require(AccountRole.HOST);
        var result = historyService.getDetail(actor.hostId(), notificationId);
        return ResponseEntity.ok(new ApiResponse<>(200, "Tải chi tiết thông báo thành công", result));
    }

    @PostMapping("/delivery-attempts/{attemptId}/retry")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<ApiResponse<DeliveryAttemptResponse>> retryEmail(
            @PathVariable UUID attemptId) {
        var actor = access.require(AccountRole.HOST);
        var result = historyService.retryEmailAttempt(actor.hostId(), attemptId);
        return ResponseEntity.ok(new ApiResponse<>(200, "Đã đưa lượt gửi Email vào hàng đợi gửi lại.", result));
    }

    @RestControllerAdvice(assignableTypes = NotificationHistoryController.class)
    public static class ExceptionMapping {
        @ExceptionHandler(NotificationHistoryException.class)
        public ResponseEntity<ApiResponse<Void>> handleHistoryException(NotificationHistoryException ex) {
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
