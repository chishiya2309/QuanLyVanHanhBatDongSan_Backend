package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class NotificationInboxStore {
    private final EntityManager entities;

    public record InboxRow(
        UUID receiptId,
        UUID notificationId,
        String title,
        String body,
        String type,
        Instant createdAt,
        Instant readAt,
        String actionUrl
    ) {}

    public record ReceiptOwnershipRow(UUID receiptId, Instant readAt) {}

    private static final String ELIGIBLE_IN_APP_FILTER = """
        from notification_receipts r
        join notifications n on n.id = r.notification_id
        left join customers c on c.id = r.customer_id
        where coalesce(r.account_id, c.account_id) = :accountId
          and exists (
              select 1 from notification_delivery_attempts a
              where a.receipt_id = r.id
                and a.channel = 'IN_APP'
                and a.status = 'SUCCEEDED'
          )
        """;

    public long countInbox(UUID accountId, boolean unreadOnly) {
        String sql = "select count(r.id) " + ELIGIBLE_IN_APP_FILTER
            + (unreadOnly ? " and r.read_at is null " : "");
        Number count = (Number) entities.createNativeQuery(sql)
            .setParameter("accountId", accountId)
            .getSingleResult();
        return count == null ? 0L : count.longValue();
    }

    public List<InboxRow> findInboxPage(UUID accountId, boolean unreadOnly, int limit, int offset) {
        String sql = """
            select r.id, n.id, n.title, n.body, n.type, n.created_at, r.read_at, n.action_url
            """ + ELIGIBLE_IN_APP_FILTER
            + (unreadOnly ? " and r.read_at is null " : "")
            + " order by n.created_at desc, r.id desc limit :limit offset :offset";

        List<?> rows = entities.createNativeQuery(sql)
            .setParameter("accountId", accountId)
            .setParameter("limit", limit)
            .setParameter("offset", offset)
            .getResultList();

        return rows.stream().map(obj -> {
            Object[] row = (Object[]) obj;
            return new InboxRow(
                toUuid(row[0]),
                toUuid(row[1]),
                row[2] != null ? row[2].toString() : "",
                row[3] != null ? row[3].toString() : "",
                row[4] != null ? row[4].toString() : "",
                toInstant(row[5]),
                toInstant(row[6]),
                row[7] != null ? row[7].toString() : null
            );
        }).toList();
    }

    public long countUnread(UUID accountId) {
        return countInbox(accountId, true);
    }

    public int markReadIfUnread(UUID receiptId, UUID accountId, Instant now) {
        entities.flush();
        int updated = entities.createNativeQuery("""
            update notification_receipts
            set read_at = :now
            where id = :receiptId
              and read_at is null
              and (
                  account_id = :accountId
                  or exists (
                      select 1 from customers c
                      where c.id = notification_receipts.customer_id
                        and c.account_id = :accountId
                  )
              )
            """)
            .setParameter("now", OffsetDateTime.ofInstant(now, ZoneOffset.UTC))
            .setParameter("receiptId", receiptId)
            .setParameter("accountId", accountId)
            .executeUpdate();
        entities.clear();
        return updated;
    }

    public Optional<ReceiptOwnershipRow> findReceiptByIdAndAccountId(UUID receiptId, UUID accountId) {
        List<?> rows = entities.createNativeQuery("""
            select r.id, r.read_at
            from notification_receipts r
            left join customers c on c.id = r.customer_id
            where r.id = :receiptId
              and coalesce(r.account_id, c.account_id) = :accountId
            """)
            .setParameter("receiptId", receiptId)
            .setParameter("accountId", accountId)
            .getResultList();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Object[] row = (Object[]) rows.getFirst();
        return Optional.of(new ReceiptOwnershipRow(toUuid(row[0]), toInstant(row[1])));
    }

    public int markAllRead(UUID accountId, Instant now) {
        entities.flush();
        int updated = entities.createNativeQuery("""
            update notification_receipts
            set read_at = :now
            where read_at is null
              and (
                  account_id = :accountId
                  or exists (
                      select 1 from customers c
                      where c.id = notification_receipts.customer_id
                        and c.account_id = :accountId
                  )
              )
              and exists (
                  select 1 from notification_delivery_attempts a
                  where a.receipt_id = notification_receipts.id
                    and a.channel = 'IN_APP'
                    and a.status = 'SUCCEEDED'
              )
            """)
            .setParameter("now", OffsetDateTime.ofInstant(now, ZoneOffset.UTC))
            .setParameter("accountId", accountId)
            .executeUpdate();
        entities.clear();
        return updated;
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
