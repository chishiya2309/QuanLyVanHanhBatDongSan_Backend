package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface NotificationInboxService {
    record InboxNotificationResponse(
        UUID receiptId,
        UUID notificationId,
        String title,
        String excerpt,
        String body,
        String type,
        Instant createdAt,
        Instant readAt,
        String actionUrl,
        String actionLabel
    ) {}

    record InboxPageResponse(
        List<InboxNotificationResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
    ) {}

    record UnreadCountResponse(long unreadCount) {}

    record MarkReadResponse(UUID receiptId, Instant readAt, long unreadCount) {}

    record MarkAllReadResponse(int updatedCount, long unreadCount) {}

    InboxPageResponse getInbox(UUID accountId, boolean unreadOnly, int page, int size);

    UnreadCountResponse getUnreadCount(UUID accountId);

    MarkReadResponse markRead(UUID accountId, UUID receiptId);

    MarkAllReadResponse markAllRead(UUID accountId);
}
