package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AutomaticPaymentService.EventResult;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AutomaticPaymentService.Status;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.AutomaticPaymentService.MockIngress;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl.MockBankingProvider;

import java.time.Instant;
import java.util.UUID;

@RestController
@Profile({"local", "test"})
@ConditionalOnProperty(name = "app.uc41.mock.enabled", havingValue = "true")
@RequestMapping(MockBankingProvider.ROUTE + "/sources/{sourceId}")
@PreAuthorize("hasRole('HOST')")
@Tag(name = "UC41 Mock", description = "Chỉ dùng cho kiểm thử cục bộ. Giữ xác thực Host và CSRF.")
@RequiredArgsConstructor
public class MockBankingController {
    private final MockIngress service;

    public record Callback(@NotBlank @Size(max = 64) String code,
                           @Size(max = 30) String bankCode, @Size(max = 25) String accountNumber,
                           boolean granted) {}

    public record Webhook(@NotBlank @Size(max = 100) String eventId, Instant occurredAt, Boolean manuallyHandled) {}

    @PostMapping("/sessions/{sessionId}/callback")
    public ResponseEntity<ApiResponse<Status>> callback(@PathVariable UUID sourceId, @PathVariable UUID sessionId,
                                                         @Valid @RequestBody Callback body) {
        var result = service.completeMock(sourceId, sessionId, body.code(), body.bankCode(), body.accountNumber(), body.granted());
        return AutomaticPaymentController.ok("Đã xác minh và lưu kết nối giả lập.", result);
    }

    @PostMapping("/connections/{connectionId}/webhook")
    public ResponseEntity<ApiResponse<EventResult>> webhook(@PathVariable UUID sourceId, @PathVariable UUID connectionId,
                                                               @RequestHeader("X-UC41-Mock-Key") String key,
                                                               @Valid @RequestBody Webhook body) {
        var result = service.acceptMock(sourceId, connectionId, body.eventId(), body.occurredAt(),
                Boolean.TRUE.equals(body.manuallyHandled()), key);
        return AutomaticPaymentController.ok("Đã xác minh sự kiện giả lập.", result);
    }
}
