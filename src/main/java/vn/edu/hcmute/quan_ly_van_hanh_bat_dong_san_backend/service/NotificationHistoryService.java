package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.NotificationType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface NotificationHistoryService {
    enum DeliveryAggregateStatus {
        SUCCEEDED,
        IN_PROGRESS,
        FAILED
    }

    record NotificationHistoryItemResponse(
        UUID id,
        String type,
        String title,
        Instant createdAt,
        int recipientCount,
        List<String> channels,
        DeliveryAggregateStatus overallStatus
    ) {}

    record NotificationHistoryPageResponse(
        List<NotificationHistoryItemResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
    ) {}

    record RecipientDeliveryDetail(
        UUID receiptId,
        UUID customerId,
        String customerName,
        String email,
        boolean hasAccount,
        Instant readAt,
        String inAppStatus,
        UUID emailAttemptId,
        String emailStatus,
        Instant emailDeliveredAt,
        String emailErrorReason,
        int manualRetryCount
    ) {}

    record NotificationHistoryDetailResponse(
        UUID id,
        String type,
        String title,
        String body,
        String actionUrl,
        Instant createdAt,
        List<RecipientDeliveryDetail> recipients
    ) {}

    record DeliveryAttemptResponse(
        UUID attemptId,
        String channel,
        String status,
        Instant scheduledAt,
        int manualRetryCount,
        String errorReason
    ) {}

    NotificationHistoryPageResponse getHistory(UUID hostId,
                                               LocalDate fromDate,
                                               LocalDate toDate,
                                               NotificationType type,
                                               UUID customerId,
                                               String keyword,
                                               int page,
                                               int size);

    NotificationHistoryDetailResponse getDetail(UUID hostId, UUID notificationId);

    DeliveryAttemptResponse retryEmailAttempt(UUID hostId, UUID attemptId);
}
