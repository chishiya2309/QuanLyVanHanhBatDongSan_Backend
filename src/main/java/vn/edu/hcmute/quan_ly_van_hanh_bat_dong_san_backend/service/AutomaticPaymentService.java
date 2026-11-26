package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.AutomaticPaymentEvent.Decision;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.BankingProvider.Eligibility;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AutomaticPaymentService {
    record Status(UUID sourceId, UUID connectionId, String provider, String mode, String state,
                  boolean enabled, Eligibility eligibility, String reason, String guidance,
                  Instant connectedAt, Instant lastCheckedAt, UUID sessionId, String sessionState,
                  Integer pendingReconciliationCount, List<String> actions) {}
    record Setup(UUID sessionId, String callbackPath, String code, Instant expiresAt, String provider, String mode) {}
    record EventResult(UUID sourceId, UUID connectionId, String provider, String mode,
                       String eventId, Instant occurredAt, Decision decision, boolean duplicate) {}

    Status get(UUID sourceId);
    Setup start(UUID sourceId, boolean confirmed);
    Status cancel(UUID sourceId, UUID sessionId);
    Status check(UUID sourceId);
    Status pause(UUID sourceId, boolean confirmed);
    Status resume(UUID sourceId);
    Status unlink(UUID sourceId, boolean confirmed);

    interface MockIngress {
        Status completeMock(UUID sourceId, UUID sessionId, String code, String bankCode, String accountNumber, boolean granted);
        EventResult acceptMock(UUID sourceId, UUID connectionId, String eventId, Instant occurredAt,
                               boolean manuallyHandled, String key);
    }
}
