package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.NotificationType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.NotificationHistoryException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationHistoryStore;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationHistoryStore.DeliveryStatRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationHistoryStore.NotificationHeaderRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationHistoryStore.RecipientAttemptRawRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationHistoryService;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationHistoryServiceImpl implements NotificationHistoryService {
    public static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final NotificationHistoryStore store;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public NotificationHistoryPageResponse getHistory(UUID hostId,
                                                      LocalDate fromDate,
                                                      LocalDate toDate,
                                                      NotificationType type,
                                                      UUID customerId,
                                                      String keyword,
                                                      int page,
                                                      int size) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw NotificationHistoryException.invalidDateRange();
        }
        int safePage = Math.max(0, page);
        int safeSize = (size == 50) ? 50 : 20;

        Instant fromInclusive = fromDate != null ? fromDate.atStartOfDay(VN_ZONE).toInstant() : null;
        Instant toExclusive = toDate != null ? toDate.plusDays(1).atStartOfDay(VN_ZONE).toInstant() : null;
        String typeName = type != null ? type.name() : null;
        String keywordPattern = (keyword == null || keyword.isBlank())
            ? null
            : "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";

        long totalElements = store.countHistory(hostId, fromInclusive, toExclusive, typeName, customerId, keywordPattern);
        if (totalElements == 0L) {
            return new NotificationHistoryPageResponse(List.of(), safePage, safeSize, 0L, 0, true, true);
        }

        List<NotificationHeaderRow> headers = store.findHistoryPage(
            hostId, fromInclusive, toExclusive, typeName, customerId, keywordPattern, safeSize, safePage * safeSize
        );
        List<UUID> ids = headers.stream().map(NotificationHeaderRow::id).toList();
        Map<UUID, DeliveryStatRow> stats = store.loadDeliveryStats(ids);

        List<NotificationHistoryItemResponse> items = headers.stream().map(header -> {
            DeliveryStatRow stat = stats.get(header.id());
            int recipientCount = stat != null ? stat.recipientCount() : 0;
            List<String> channels = (stat == null || stat.channelsCsv() == null || stat.channelsCsv().isBlank())
                ? List.of()
                : Arrays.stream(stat.channelsCsv().split(",")).filter(s -> !s.isBlank()).toList();
            DeliveryAggregateStatus aggregate = DeliveryAggregateStatus.SUCCEEDED;
            if (stat != null) {
                if (stat.hasFailed()) {
                    aggregate = DeliveryAggregateStatus.FAILED;
                } else if (stat.hasInProgress()) {
                    aggregate = DeliveryAggregateStatus.IN_PROGRESS;
                }
            }
            return new NotificationHistoryItemResponse(
                header.id(),
                header.type(),
                header.title(),
                header.createdAt(),
                recipientCount,
                channels,
                aggregate
            );
        }).toList();

        int totalPages = (int) Math.ceil((double) totalElements / safeSize);
        return new NotificationHistoryPageResponse(
            items, safePage, safeSize, totalElements, totalPages, safePage == 0, safePage + 1 >= totalPages
        );
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationHistoryDetailResponse getDetail(UUID hostId, UUID notificationId) {
        NotificationHeaderRow header = store.findNotificationByIdAndHost(notificationId, hostId)
            .orElseThrow(NotificationHistoryException::notFound);

        List<RecipientAttemptRawRow> rawRows = store.findRecipientAttempts(notificationId);
        Map<UUID, RecipientAccumulator> byReceipt = new LinkedHashMap<>();

        for (RecipientAttemptRawRow row : rawRows) {
            var acc = byReceipt.computeIfAbsent(row.receiptId(), k -> new RecipientAccumulator(
                row.receiptId(),
                row.customerId(),
                row.customerName(),
                row.customerEmail(),
                row.accountId() != null,
                row.readAt()
            ));
            if ("IN_APP".equals(row.channel())) {
                acc.inAppStatus = row.status();
            } else if ("EMAIL".equals(row.channel())) {
                acc.emailAttemptId = row.attemptId();
                acc.emailStatus = row.status();
                acc.emailDeliveredAt = row.deliveredAt();
                acc.emailErrorReason = row.errorReason();
                acc.manualRetryCount = row.manualRetryCount() != null ? row.manualRetryCount() : 0;
                if (row.recipientAddress() != null && !row.recipientAddress().isBlank()) {
                    acc.email = row.recipientAddress();
                }
            }
        }

        List<RecipientDeliveryDetail> recipients = byReceipt.values().stream()
            .map(RecipientAccumulator::toDto)
            .toList();

        return new NotificationHistoryDetailResponse(
            header.id(),
            header.type(),
            header.title(),
            header.body(),
            header.actionUrl(),
            header.createdAt(),
            recipients
        );
    }

    @Override
    @Transactional
    public DeliveryAttemptResponse retryEmailAttempt(UUID hostId, UUID attemptId) {
        var locked = store.lockAttemptForHost(attemptId, hostId)
            .orElseThrow(NotificationHistoryException::notFound);

        if (!"EMAIL".equals(locked.channel()) || !"FAILED".equals(locked.status())) {
            throw NotificationHistoryException.notRetryable();
        }

        Instant now = clock.instant();
        store.resetAttemptInPlaceForRetry(attemptId, now);
        return new DeliveryAttemptResponse(
            attemptId,
            "EMAIL",
            "PENDING",
            now,
            locked.manualRetryCount() + 1,
            null
        );
    }

    private static final class RecipientAccumulator {
        final UUID receiptId;
        final UUID customerId;
        final String customerName;
        String email;
        final boolean hasAccount;
        final Instant readAt;
        String inAppStatus;
        UUID emailAttemptId;
        String emailStatus;
        Instant emailDeliveredAt;
        String emailErrorReason;
        int manualRetryCount;

        RecipientAccumulator(UUID receiptId, UUID customerId, String customerName,
                             String email, boolean hasAccount, Instant readAt) {
            this.receiptId = receiptId;
            this.customerId = customerId;
            this.customerName = customerName;
            this.email = email;
            this.hasAccount = hasAccount;
            this.readAt = readAt;
        }

        RecipientDeliveryDetail toDto() {
            return new RecipientDeliveryDetail(
                receiptId,
                customerId,
                customerName,
                email,
                hasAccount,
                readAt,
                inAppStatus,
                emailAttemptId,
                emailStatus,
                emailDeliveredAt,
                emailErrorReason,
                manualRetryCount
            );
        }
    }
}
