package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceDispatchRequests.BatchSendInvoiceRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceDispatchRequests.BatchSendPreviewRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request.InvoiceDispatchRequests.SendInvoiceRequest;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.InvoiceDispatchResponses.BatchSendPreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.InvoiceDispatchResponses.BatchSendResultResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.InvoiceDispatchResponses.InvoiceDispatchHistoryItemResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.InvoiceDispatchResponses.SendInvoiceDispatchResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.InvoiceDispatchResponses.SendInvoicePreviewResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.InvoiceDispatchException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceDispatchService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class InvoiceNotificationController {
    private final InvoiceDispatchService dispatchService;

    public record InvoiceNotificationDispatchResponse(
        UUID outboxId,
        UUID invoiceId,
        List<String> channelsQueued,
        String status
    ) {}

    @GetMapping("/api/v1/invoices/host/{invoiceId}/send-preview")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<ApiResponse<SendInvoicePreviewResponse>> getSendPreview(@PathVariable UUID invoiceId) {
        var preview = dispatchService.getSendPreview(invoiceId);
        return ResponseEntity.ok(new ApiResponse<>(200, "Lấy thông tin gửi hóa đơn thành công.", preview));
    }

    @PostMapping("/api/v1/invoices/host/{invoiceId}/send")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<ApiResponse<SendInvoiceDispatchResponse>> sendInvoice(
            @PathVariable UUID invoiceId,
            @Valid @RequestBody SendInvoiceRequest request) {
        var result = dispatchService.sendInvoice(invoiceId, request);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
            .body(new ApiResponse<>(HttpStatus.ACCEPTED.value(), result.message(), result));
    }

    @PostMapping("/api/v1/invoices/host/send/batch-preview")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<ApiResponse<BatchSendPreviewResponse>> previewBatchSend(
            @Valid @RequestBody BatchSendPreviewRequest request) {
        var preview = dispatchService.previewBatchSend(request);
        return ResponseEntity.ok(new ApiResponse<>(200, "Kiểm tra danh sách gửi hóa đơn hàng loạt thành công.", preview));
    }

    @PostMapping("/api/v1/invoices/host/send/batch")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<ApiResponse<BatchSendResultResponse>> sendInvoiceBatch(
            @Valid @RequestBody BatchSendInvoiceRequest request) {
        var result = dispatchService.sendInvoiceBatch(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
            .body(new ApiResponse<>(
                HttpStatus.ACCEPTED.value(),
                "Đã tiếp nhận gửi hàng loạt " + result.queuedCount() + "/" + result.totalRequested() + " hóa đơn.",
                result
            ));
    }

    @GetMapping("/api/v1/invoices/host/{invoiceId}/dispatch-history")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<ApiResponse<List<InvoiceDispatchHistoryItemResponse>>> getDispatchHistory(
            @PathVariable UUID invoiceId) {
        var history = dispatchService.getDispatchHistory(invoiceId);
        return ResponseEntity.ok(new ApiResponse<>(200, "Lấy lịch sử gửi hóa đơn thành công.", history));
    }

    @PostMapping("/api/v1/invoices/{invoiceId}/send-notification")
    @PreAuthorize("hasRole('HOST')")
    public ResponseEntity<ApiResponse<InvoiceNotificationDispatchResponse>> sendManualNotification(
            @PathVariable UUID invoiceId) {
        var result = dispatchService.sendInvoiceDefaultChannels(invoiceId);
        return ResponseEntity.ok(new ApiResponse<>(
            200,
            "Đã đưa thông báo hóa đơn vào hàng đợi chuyển phát.",
            new InvoiceNotificationDispatchResponse(
                result.dispatchId(),
                result.invoiceId(),
                result.selectedChannels(),
                result.status()
            )
        ));
    }

    @RestControllerAdvice(assignableTypes = InvoiceNotificationController.class)
    public static class ExceptionMapping {

        @ExceptionHandler(InvoiceDispatchException.class)
        public ResponseEntity<ApiResponse<Map<String, String>>> handleDispatchException(InvoiceDispatchException ex) {
            return ResponseEntity.status(ex.getStatus())
                .body(new ApiResponse<>(
                    ex.getStatus().value(),
                    ex.getMessage(),
                    Map.of("code", ex.getCode())
                ));
        }

        @ExceptionHandler(MethodArgumentNotValidException.class)
        public ResponseEntity<ApiResponse<Map<String, String>>> handleValidation(MethodArgumentNotValidException ex) {
            String message = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(err -> err.getDefaultMessage() != null ? err.getDefaultMessage() : "Dữ liệu gửi hóa đơn không hợp lệ.")
                .orElse("Dữ liệu gửi hóa đơn không hợp lệ.");
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiResponse<>(400, message, Map.of("code", "VALIDATION_ERROR")));
        }

        @ExceptionHandler(AccessDeniedException.class)
        public ResponseEntity<ApiResponse<Map<String, String>>> handleAccessDenied(AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new ApiResponse<>(403, "Bạn không có quyền thao tác trên hóa đơn này.", Map.of("code", "FORBIDDEN")));
        }
    }
}
