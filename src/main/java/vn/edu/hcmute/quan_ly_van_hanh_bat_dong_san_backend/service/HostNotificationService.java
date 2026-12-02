package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.SessionIdentity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface HostNotificationService {
    record HostNotificationItem(
            UUID id,
            String type,
            String title,
            String body,
            Map<String, Object> metadata,
            LocalDate runDate,
            boolean read,
            Instant createdAt
    ) {}

    record HostNotificationPage(List<HostNotificationItem> items, int page, boolean hasNext) {}

    record AutoDraftHostSummary(
            LocalDate runDate,
            int createdCount,
            List<String> waitingMeterRooms,
            List<String> errorRooms,
            List<String> expiredContracts
    ) {
        public boolean hasAnythingToReport() {
            return createdCount > 0
                    || !waitingMeterRooms.isEmpty()
                    || !errorRooms.isEmpty()
                    || !expiredContracts.isEmpty();
        }
    }

    HostNotificationPage getInbox(SessionIdentity identity, int page);

    void markAsRead(SessionIdentity identity, UUID notificationId);

    void sendAutoDraftSummary(UUID hostId, AutoDraftHostSummary summary);

    void sendPaymentProofSubmitted(
            UUID hostId,
            UUID invoiceId,
            UUID proofId,
            String invoiceNumber,
            String roomCode,
            long submittedAmount,
            String matchStatus,
            String mismatchWarning
    );
}
