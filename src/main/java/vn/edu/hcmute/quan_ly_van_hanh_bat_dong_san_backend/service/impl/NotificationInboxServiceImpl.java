package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.NotificationInboxException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationInboxStore;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification.NotificationInboxStore.InboxRow;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.NotificationInboxService;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationInboxServiceImpl implements NotificationInboxService {
    private static final int EXCERPT_MAX_LENGTH = 140;

    private final NotificationInboxStore store;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public InboxPageResponse getInbox(UUID accountId, boolean unreadOnly, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 50));

        long totalElements = store.countInbox(accountId, unreadOnly);
        if (totalElements == 0L) {
            return new InboxPageResponse(List.of(), safePage, safeSize, 0L, 0, true, true);
        }

        List<InboxRow> rows = store.findInboxPage(accountId, unreadOnly, safeSize, safePage * safeSize);
        List<InboxNotificationResponse> items = rows.stream()
            .map(NotificationInboxServiceImpl::toResponse)
            .toList();

        int totalPages = (int) Math.ceil((double) totalElements / safeSize);
        return new InboxPageResponse(
            items, safePage, safeSize, totalElements, totalPages, safePage == 0, safePage + 1 >= totalPages
        );
    }

    @Override
    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(UUID accountId) {
        return new UnreadCountResponse(store.countUnread(accountId));
    }

    @Override
    @Transactional
    public MarkReadResponse markRead(UUID accountId, UUID receiptId) {
        Instant now = clock.instant();
        int updated = store.markReadIfUnread(receiptId, accountId, now);
        if (updated > 0) {
            return new MarkReadResponse(receiptId, now, store.countUnread(accountId));
        }

        // Distinguish between 404 (not found / belongs to another account) vs 200 idempotent (already read)
        var existing = store.findReceiptByIdAndAccountId(receiptId, accountId)
            .orElseThrow(NotificationInboxException::receiptNotFound);

        return new MarkReadResponse(receiptId, existing.readAt(), store.countUnread(accountId));
    }

    @Override
    @Transactional
    public MarkAllReadResponse markAllRead(UUID accountId) {
        Instant now = clock.instant();
        int updated = store.markAllRead(accountId, now);
        return new MarkAllReadResponse(updated, 0L);
    }

    public static InboxNotificationResponse toResponse(InboxRow row) {
        String actionLabel = resolveActionLabel(row.type(), row.actionUrl());
        String excerpt = buildExcerpt(row.body());
        return new InboxNotificationResponse(
            row.receiptId(),
            row.notificationId(),
            row.title(),
            excerpt,
            row.body(),
            row.type(),
            row.createdAt(),
            row.readAt(),
            row.actionUrl(),
            actionLabel
        );
    }

    public static String resolveActionLabel(String type, String actionUrl) {
        if (type == null) {
            return null;
        }
        return switch (type) {
            case "NEW_INVOICE", "PAYMENT_DUE", "OVERDUE" -> "Thanh toán ngay";
            case "PAYMENT_CONFIRMED" -> "Xem biên nhận";
            case "CONTRACT_EXPIRY" -> "Xem hợp đồng";
            case "BILLING_DUE" -> "Lập hóa đơn";
            case "MANUAL" -> (actionUrl != null && !actionUrl.isBlank()) ? "Xem chi tiết" : null;
            default -> (actionUrl != null && !actionUrl.isBlank()) ? "Xem chi tiết" : null;
        };
    }

    private static String buildExcerpt(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        String withSpaces = body.replaceAll("(?i)<br\\s*/?>", " ");
        String plain = Jsoup.clean(withSpaces, Safelist.none()).replaceAll("\\s+", " ").trim();
        if (plain.length() <= EXCERPT_MAX_LENGTH) {
            return plain;
        }
        return plain.substring(0, EXCERPT_MAX_LENGTH - 1).trim() + "…";
    }
}
