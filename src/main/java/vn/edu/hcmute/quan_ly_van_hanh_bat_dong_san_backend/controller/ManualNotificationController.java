package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.ManualNotificationException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.ManualNotificationPreviewResult;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.ManualNotificationSendResult;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.RecipientTarget;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationService.RecipientTargetType;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/host/notifications/manual")
@RequiredArgsConstructor
public class ManualNotificationController {
    private final ProvisionalAccess access;
    private final NotificationService notificationService;

    public record ManualNotificationPreviewRequest(
        @NotNull(message = "NOTIFICATION_CONTENT_INVALID") RecipientTargetType targetType,
        UUID targetId
    ) {}

    public record SendManualNotificationRequest(
        @NotNull(message = "NOTIFICATION_CONTENT_INVALID") RecipientTargetType targetType,
        UUID targetId,
        @NotBlank(message = "NOTIFICATION_CONTENT_INVALID")
        @Size(max = 255, message = "NOTIFICATION_CONTENT_INVALID")
        String title,
        @NotBlank(message = "NOTIFICATION_CONTENT_INVALID")
        @Size(max = 5000, message = "NOTIFICATION_CONTENT_INVALID")
        String body
    ) {}

    @PostMapping("/preview")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<ApiResponse<ManualNotificationPreviewResult>> preview(
            @Valid @RequestBody ManualNotificationPreviewRequest request) {
        var actor = access.require(AccountRole.HOST);
        var result = notificationService.previewManual(
            actor.hostId(),
            new RecipientTarget(request.targetType(), request.targetId())
        );
        return ResponseEntity.ok(new ApiResponse<>(200, "Lấy danh sách người nhận thành công", result));
    }

    @PostMapping
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<ApiResponse<ManualNotificationSendResult>> send(
            @Valid @RequestBody SendManualNotificationRequest request) {
        var actor = access.require(AccountRole.HOST);
        var result = notificationService.manual(
            actor.hostId(),
            new RecipientTarget(request.targetType(), request.targetId()),
            request.title(),
            request.body()
        );
        return ResponseEntity.ok(new ApiResponse<>(200, "Gửi thông báo thành công", result));
    }

    @RestControllerAdvice(assignableTypes = ManualNotificationController.class)
    public static class ExceptionMapping {
        @ExceptionHandler(MethodArgumentNotValidException.class)
        public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiResponse<>(400, "NOTIFICATION_CONTENT_INVALID", null));
        }

        @ExceptionHandler(ManualNotificationException.class)
        public ResponseEntity<ApiResponse<Void>> handleManualException(ManualNotificationException ex) {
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
