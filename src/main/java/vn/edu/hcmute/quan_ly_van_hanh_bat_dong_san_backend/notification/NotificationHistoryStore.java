package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class NotificationHistoryStore {
    private final EntityManager entities;

    public record NotificationHeaderRow(
        UUID id,
        String type,
        String title,
        String body,
        String actionUrl,
        Instant createdAt
    ) {}

    public record DeliveryStatRow(
        UUID notificationId,
        int recipientCount,
        String channelsCsv,
        boolean hasFailed,
        boolean hasInProgress
    ) {}

    public record RecipientAttemptRawRow(
        UUID receiptId,
        UUID customerId,
        UUID accountId,
        String customerName,
        String customerEmail,
        Instant readAt,
        UUID attemptId,
        Integer attemptNo,
        String channel,
        String status,
        String recipientAddress,
        Instant deliveredAt,
        String errorReason,
        Integer manualRetryCount
    ) {}

    public record LockedAttemptRow(
        UUID attemptId,
        String channel,
        String status,
        int manualRetryCount
    ) {}

    public long countHistory(UUID hostId, Instant fromInclusive, Instant toExclusive,
                             String type, UUID customerId, String keywordPattern) {
        StringBuilder sql = new StringBuilder("select count(distinct n.id) from notifications n where n.host_id = :hostId ");
        Map<String, Object> params = new HashMap<>();
        params.put("hostId", hostId);
        appendFilters(sql, params, fromInclusive, toExclusive, type, customerId, keywordPattern);

        Query query = entities.createNativeQuery(sql.toString());
        params.forEach(query::setParameter);
        Number count = (Number) query.getSingleResult();
        return count == null ? 0L : count.longValue();
    }

    public List<NotificationHeaderRow> findHistoryPage(UUID hostId, Instant fromInclusive, Instant toExclusive,
                                                       String type, UUID customerId, String keywordPattern,
                                                       int limit, int offset) {
        StringBuilder sql = new StringBuilder("""
            select n.id, n.type, n.title, n.body, n.action_url, n.created_at
            from notifications n
            where n.host_id = :hostId
            """);
        Map<String, Object> params = new HashMap<>();
        params.put("hostId", hostId);
        appendFilters(sql, params, fromInclusive, toExclusive, type, customerId, keywordPattern);
        sql.append(" order by n.created_at desc, n.id desc limit :limit offset :offset");

        Query query = entities.createNativeQuery(sql.toString());
        params.forEach(query::setParameter);
        query.setParameter("limit", limit);
        query.setParameter("offset", offset);

        List<?> rows = query.getResultList();
        return rows.stream().map(this::mapHeader).toList();
    }

    public Map<UUID, DeliveryStatRow> loadDeliveryStats(List<UUID> notificationIds) {
        Map<UUID, DeliveryStatRow> map = new LinkedHashMap<>();
        if (notificationIds == null || notificationIds.isEmpty()) {
            return map;
        }
        List<?> rows = entities.createNativeQuery("""
            select r.notification_id,
                   count(distinct r.id) as recipient_count,
                   string_agg(distinct a.channel, ',' order by a.channel) as channels_csv,
                   bool_or(a.status = 'FAILED') as has_failed,
                   bool_or(a.status in ('PENDING', 'RUNNING')) as has_in_progress
            from notification_receipts r
            left join notification_delivery_attempts a on a.receipt_id = r.id
            where r.notification_id in (:ids)
            group by r.notification_id
            """)
            .setParameter("ids", notificationIds)
            .getResultList();

        for (Object obj : rows) {
            Object[] row = (Object[]) obj;
            UUID nid = toUuid(row[0]);
            int recCount = row[1] == null ? 0 : ((Number) row[1]).intValue();
            String channelsCsv = row[2] != null ? row[2].toString() : "";
            boolean hasFailed = Boolean.TRUE.equals(row[3]);
            boolean hasInProgress = Boolean.TRUE.equals(row[4]);
            map.put(nid, new DeliveryStatRow(nid, recCount, channelsCsv, hasFailed, hasInProgress));
        }
        return map;
    }

    public Optional<NotificationHeaderRow> findNotificationByIdAndHost(UUID notificationId, UUID hostId) {
        List<?> rows = entities.createNativeQuery("""
            select n.id, n.type, n.title, n.body, n.action_url, n.created_at
            from notifications n
            where n.id = :nid and n.host_id = :hostId
            """)
            .setParameter("nid", notificationId)
            .setParameter("hostId", hostId)
            .getResultList();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(mapHeader(rows.getFirst()));
    }

    public List<RecipientAttemptRawRow> findRecipientAttempts(UUID notificationId) {
        List<?> rows = entities.createNativeQuery("""
            select r.id as receipt_id,
                   r.customer_id,
                   coalesce(r.account_id, c.account_id) as effective_account_id,
                   coalesce(c.full_name, h.business_name, acc.login_name) as recipient_name,
                   coalesce(c.email, h.business_email, acc.login_name) as recipient_email,
                   r.read_at,
                   a.id as attempt_id,
                   a.attempt_no,
                   a.channel,
                   a.status,
                   a.recipient_address,
                   a.delivered_at,
                   a.error_reason,
                   coalesce(a.manual_retry_count, 0) as manual_retry_count
            from notification_receipts r
            left join customers c on c.id = r.customer_id
            left join accounts acc on acc.id = r.account_id
            left join hosts h on h.account_id = r.account_id
            left join notification_delivery_attempts a on a.receipt_id = r.id
            where r.notification_id = :nid
            order by coalesce(c.full_name, h.business_name, acc.login_name) asc nulls last,
                     r.id asc,
                     a.attempt_no asc nulls last
            """)
            .setParameter("nid", notificationId)
            .getResultList();

        List<RecipientAttemptRawRow> result = new ArrayList<>(rows.size());
        for (Object obj : rows) {
            Object[] row = (Object[]) obj;
            result.add(new RecipientAttemptRawRow(
                toUuid(row[0]),
                toUuid(row[1]),
                toUuid(row[2]),
                row[3] != null ? row[3].toString() : null,
                row[4] != null ? row[4].toString() : null,
                toInstant(row[5]),
                toUuid(row[6]),
                row[7] != null ? ((Number) row[7]).intValue() : null,
                row[8] != null ? row[8].toString() : null,
                row[9] != null ? row[9].toString() : null,
                row[10] != null ? row[10].toString() : null,
                toInstant(row[11]),
                row[12] != null ? row[12].toString() : null,
                row[13] != null ? ((Number) row[13]).intValue() : 0
            ));
        }
        return result;
    }

    public Optional<LockedAttemptRow> lockAttemptForHost(UUID attemptId, UUID hostId) {
        List<?> rows = entities.createNativeQuery("""
            select a.id, a.channel, a.status, coalesce(a.manual_retry_count, 0)
            from notification_delivery_attempts a
            join notification_receipts r on r.id = a.receipt_id
            join notifications n on n.id = r.notification_id
            where a.id = :attemptId and n.host_id = :hostId
            for update of a
            """)
            .setParameter("attemptId", attemptId)
            .setParameter("hostId", hostId)
            .getResultList();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Object[] row = (Object[]) rows.getFirst();
        return Optional.of(new LockedAttemptRow(
            toUuid(row[0]),
            row[1] != null ? row[1].toString() : null,
            row[2] != null ? row[2].toString() : null,
            row[3] != null ? ((Number) row[3]).intValue() : 0
        ));
    }

    public int resetAttemptInPlaceForRetry(UUID attemptId, Instant scheduledAt) {
        return entities.createNativeQuery("""
            update notification_delivery_attempts
            set status = 'PENDING',
                scheduled_at = :scheduledAt,
                lease_until = null,
                error_reason = null,
                manual_retry_count = manual_retry_count + 1
            where id = :attemptId
            """)
            .setParameter("scheduledAt", OffsetDateTime.ofInstant(scheduledAt, ZoneOffset.UTC))
            .setParameter("attemptId", attemptId)
            .executeUpdate();
    }

    private void appendFilters(StringBuilder sql, Map<String, Object> params,
                               Instant fromInclusive, Instant toExclusive,
                               String type, UUID customerId, String keywordPattern) {
        if (fromInclusive != null) {
            sql.append(" and n.created_at >= :fromTs ");
            params.put("fromTs", OffsetDateTime.ofInstant(fromInclusive, ZoneOffset.UTC));
        }
        if (toExclusive != null) {
            sql.append(" and n.created_at < :toTs ");
            params.put("toTs", OffsetDateTime.ofInstant(toExclusive, ZoneOffset.UTC));
        }
        if (type != null && !type.isBlank()) {
            sql.append(" and n.type = :type ");
            params.put("type", type);
        }
        if (customerId != null) {
            sql.append(" and exists (select 1 from notification_receipts r_c where r_c.notification_id = n.id and r_c.customer_id = :customerId) ");
            params.put("customerId", customerId);
        }
        if (keywordPattern != null && !keywordPattern.isBlank()) {
            sql.append("""
                 and (
                     lower(n.title) like :kw
                     or exists (
                         select 1 from notification_receipts r_k
                         left join customers c_k on c_k.id = r_k.customer_id
                         left join notification_delivery_attempts a_k on a_k.receipt_id = r_k.id
                         where r_k.notification_id = n.id
                           and (
                               lower(coalesce(c_k.full_name, '')) like :kw
                               or lower(coalesce(c_k.email, '')) like :kw
                               or lower(coalesce(c_k.phone, '')) like :kw
                               or lower(coalesce(a_k.recipient_address, '')) like :kw
                           )
                     )
                 )
                """);
            params.put("kw", keywordPattern);
        }
    }

    private NotificationHeaderRow mapHeader(Object obj) {
        Object[] row = (Object[]) obj;
        return new NotificationHeaderRow(
            toUuid(row[0]),
            row[1] != null ? row[1].toString() : null,
            row[2] != null ? row[2].toString() : null,
            row[3] != null ? row[3].toString() : null,
            row[4] != null ? row[4].toString() : null,
            toInstant(row[5])
        );
    }

    private UUID toUuid(Object value) {
        if (value == null) return null;
        if (value instanceof UUID u) return u;
        return UUID.fromString(value.toString());
    }

    private Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof OffsetDateTime odt) return odt.toInstant();
        if (value instanceof Timestamp ts) return ts.toInstant();
        return Instant.parse(value.toString());
    }
}
