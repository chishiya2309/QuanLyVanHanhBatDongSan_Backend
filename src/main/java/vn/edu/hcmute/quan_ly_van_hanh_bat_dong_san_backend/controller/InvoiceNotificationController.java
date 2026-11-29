package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AccountRole;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response.ApiResponse;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.security.ProvisionalAccess;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.HostNotificationSettingsRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceNotificationOutboxRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceNotificationTrigger.InvoiceIssuedNotificationEvent;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class InvoiceNotificationController {
    private final ProvisionalAccess access;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceNotificationOutboxRepository outboxRepository;
    private final HostNotificationSettingsRepository hostSettingsRepository;
    private final ApplicationEventPublisher events;
    private final ObjectMapper json;
    private final Clock clock;

    public record InvoiceNotificationDispatchResponse(
            UUID outboxId,
            UUID invoiceId,
            List<String> channelsQueued,
            String status) {
    }

    @PostMapping("/api/v1/invoices/{invoiceId}/send-notification")
    @PreAuthorize("hasRole('HOST')")
    @Transactional
    public ResponseEntity<ApiResponse<InvoiceNotificationDispatchResponse>> sendManualNotification(
            @PathVariable UUID invoiceId) {
        var actor = access.require(AccountRole.HOST);
        var ctx = invoiceRepository.findIssuanceContext(invoiceId, actor.hostId()).orElse(null);
        if (ctx == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(new ApiResponse<>(404, "INVOICE_NOT_FOUND", null));
        }
        if (!"ISSUED".equals(ctx.getLifecycle())) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ApiResponse<>(409, "INVOICE_NOT_ISSUED_CANNOT_NOTIFY", null));
        }

        var customer = outboxRepository.findCustomerChannels(ctx.getCustomerId()).orElse(null);
        var settings = hostSettingsRepository.getOrDefault(actor.hostId());
        boolean hasInApp = customer != null && customer.getAccountId() != null;
        boolean hasEmail = settings.isEmailEnabled()
                && customer != null && customer.getEmail() != null && !customer.getEmail().isBlank();

        if (!hasInApp && !hasEmail) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new ApiResponse<>(400, "NOTIFICATION_NO_CONTACT_DESTINATION", null));
        }

        long total = extractIssuedTotal(ctx.getIssuedSnapshot());
        long paidAmount = invoiceRepository.sumConfirmedPayments(invoiceId, actor.hostId());
        long remaining = Math.max(0L, total - paidAmount);
        Instant now = clock.instant();

        var payload = new LinkedHashMap<String, Object>();
        payload.put("invoiceId", invoiceId);
        payload.put("invoiceNumber", ctx.getInvoiceNumber());
        payload.put("paymentReference", ctx.getPaymentReference());
        payload.put("total", total);
        payload.put("paidAmount", paidAmount);
        payload.put("remaining", remaining);
        payload.put("dueDate", ctx.getDueDate());
        payload.put("roomCode", ctx.getRoomCode());
        payload.put("buildingName", ctx.getBuildingName());
        payload.put("issuedAt", ctx.getIssuedAt() != null ? ctx.getIssuedAt() : now);
        payload.put("zeroAmount", total == 0L);

        var existing = outboxRepository.findByInvoiceIdAndEventType(invoiceId, "NEW_INVOICE").orElse(null);
        UUID outboxId;
        if (existing != null) {
            existing.resetForManualResend(payload, now);
            outboxId = existing.getId();
        } else {
            var created = InvoiceNotificationOutbox.newInvoice(invoiceId, actor.hostId(), ctx.getCustomerId(), payload,
                    now);
            outboxRepository.save(created);
            outboxId = created.getId();
        }

        events.publishEvent(new InvoiceIssuedNotificationEvent(outboxId));

        List<String> channels = new ArrayList<>();
        if (hasInApp)
            channels.add("IN_APP");
        if (hasEmail)
            channels.add("EMAIL");

        return ResponseEntity.ok(new ApiResponse<>(
                200,
                "Đã đưa thông báo hóa đơn vào hàng đợi chuyển phát.",
                new InvoiceNotificationDispatchResponse(outboxId, invoiceId, channels, "PENDING")));
    }

    private long extractIssuedTotal(String issuedSnapshot) {
        if (issuedSnapshot == null || issuedSnapshot.isBlank()) {
            return 0L;
        }
        try {
            var root = json.readTree(issuedSnapshot);
            if (root.has("total")) {
                return root.get("total").asLong(0L);
            }
            if (root.has("calculation") && root.get("calculation").has("total")) {
                return root.get("calculation").get("total").asLong(0L);
            }
        } catch (Exception ignored) {
            return 0L;
        }
        return 0L;
    }
}
