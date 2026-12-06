package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.notification;

import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Component
public class NotificationQueueStore {
    private final EntityManager entities;
    private final TransactionTemplate requiresNewTx;

    public NotificationQueueStore(EntityManager entities, PlatformTransactionManager transactionManager) {
        this.entities = entities;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public record CustomerContact(UUID accountId, String email, String fullName) {}

    public record UniqueRecipient(UUID customerId, UUID accountId, String fullName, String email) {}

    public record ManualRecipientDispatch(UUID customerId, UUID accountId, String email,
                                          boolean queueInApp, boolean queueEmail) {}

    public boolean hostOwnsCustomer(UUID hostId, UUID customerId) {
        Boolean exists = (Boolean) entities.createNativeQuery(
            "select exists(select 1 from customers where id = ?1 and host_id = ?2)"
        ).setParameter(1, customerId).setParameter(2, hostId).getSingleResult();
        return Boolean.TRUE.equals(exists);
    }

    public boolean hostOwnsRoom(UUID hostId, UUID roomId) {
        Boolean exists = (Boolean) entities.createNativeQuery("""
            select exists(
                select 1 from rooms r
                join floors f on f.id = r.floor_id
                join buildings b on b.id = f.building_id
                join areas a on a.id = b.area_id
                where r.id = ?1 and a.host_id = ?2
            )
            """).setParameter(1, roomId).setParameter(2, hostId).getSingleResult();
        return Boolean.TRUE.equals(exists);
    }

    public boolean hostOwnsBuilding(UUID hostId, UUID buildingId) {
        Boolean exists = (Boolean) entities.createNativeQuery("""
            select exists(
                select 1 from buildings b
                join areas a on a.id = b.area_id
                where b.id = ?1 and a.host_id = ?2
            )
            """).setParameter(1, buildingId).setParameter(2, hostId).getSingleResult();
        return Boolean.TRUE.equals(exists);
    }

    public List<UniqueRecipient> findActiveRecipientsForCustomer(UUID hostId, UUID customerId) {
        List<?> rows = entities.createNativeQuery("""
            select distinct cust.id, cust.account_id, cust.full_name, cust.email
            from contracts c
            join rental_contracts rc on rc.id = c.id
            join customers cust on cust.id = c.customer_id
            where c.host_id = ?1 and cust.id = ?2 and rc.status = 'ACTIVE'
            """).setParameter(1, hostId).setParameter(2, customerId).getResultList();
        return mapRecipients(rows);
    }

    public List<UniqueRecipient> findActiveRecipientsForRoom(UUID hostId, UUID roomId, java.time.LocalDate today) {
        List<?> rows = entities.createNativeQuery("""
            select distinct cust.id, cust.account_id, cust.full_name, cust.email
            from room_tenancies t
            join contracts c on c.id = t.rental_contract_id
            join rental_contracts rc on rc.id = c.id
            join customers cust on cust.id = c.customer_id
            where c.host_id = ?1
              and t.room_id = ?2
              and rc.status = 'ACTIVE'
              and t.from_date <= ?3
              and (t.to_date is null or t.to_date >= ?3)
            """).setParameter(1, hostId).setParameter(2, roomId).setParameter(3, today).getResultList();
        return mapRecipients(rows);
    }

    public List<UniqueRecipient> findActiveRecipientsForBuilding(UUID hostId, UUID buildingId, java.time.LocalDate today) {
        List<?> rows = entities.createNativeQuery("""
            select distinct cust.id, cust.account_id, cust.full_name, cust.email
            from room_tenancies t
            join rooms r on r.id = t.room_id
            join floors f on f.id = r.floor_id
            join contracts c on c.id = t.rental_contract_id
            join rental_contracts rc on rc.id = c.id
            join customers cust on cust.id = c.customer_id
            where c.host_id = ?1
              and f.building_id = ?2
              and rc.status = 'ACTIVE'
              and t.from_date <= ?3
              and (t.to_date is null or t.to_date >= ?3)
            """).setParameter(1, hostId).setParameter(2, buildingId).setParameter(3, today).getResultList();
        return mapRecipients(rows);
    }

    public List<UniqueRecipient> findActiveRecipientsForAllCustomers(UUID hostId) {
        List<?> rows = entities.createNativeQuery("""
            select distinct cust.id, cust.account_id, cust.full_name, cust.email
            from contracts c
            join rental_contracts rc on rc.id = c.id
            join customers cust on cust.id = c.customer_id
            where c.host_id = ?1 and rc.status = 'ACTIVE'
            """).setParameter(1, hostId).getResultList();
        return mapRecipients(rows);
    }

    public UUID enqueueManualNotification(UUID hostId,
                                          String title,
                                          String sanitizedBody,
                                          List<ManualRecipientDispatch> recipients,
                                          Instant now) {
        var event = NotificationEntities.Event.of(
            "MANUAL", hostId, null, null, title, sanitizedBody, null, now
        );
        entities.persist(event);
        entities.flush();

        OffsetDateTime scheduledAt = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        int batchCount = 0;
        for (ManualRecipientDispatch recipient : recipients) {
            var receipt = new NotificationEntities.Receipt(event, recipient.customerId(), recipient.accountId(), null);
            entities.persist(receipt);
            entities.flush();
            int attemptNo = 1;
            if (recipient.queueInApp()) {
                insertPendingAttempt(receipt.id(), attemptNo++, "IN_APP", null, scheduledAt);
            }
            if (recipient.queueEmail()) {
                insertPendingAttempt(receipt.id(), attemptNo, "EMAIL", recipient.email(), scheduledAt);
            }
            batchCount++;
            if (batchCount % 50 == 0) {
                entities.flush();
            }
        }
        return event.id();
    }

    private List<UniqueRecipient> mapRecipients(List<?> rows) {
        return rows.stream().map(v -> {
            Object[] row = (Object[]) v;
            UUID customerId = row[0] instanceof UUID u ? u : UUID.fromString(row[0].toString());
            UUID accountId = row[1] instanceof UUID u ? u : (row[1] != null ? UUID.fromString(row[1].toString()) : null);
            String fullName = row[2] != null ? row[2].toString() : null;
            String email = row[3] != null ? row[3].toString() : null;
            return new UniqueRecipient(customerId, accountId, fullName, email);
        }).toList();
    }

    public long countByInvoiceAndType(UUID invoiceId, String type) {
        Number count = (Number) entities.createNativeQuery(
            "select count(*) from notifications where invoice_id = ?1 and type = ?2"
        ).setParameter(1, invoiceId).setParameter(2, type).getSingleResult();
        return count == null ? 0L : count.longValue();
    }

    public boolean existsByEventKey(String eventKey) {
        Number count = (Number) entities.createNativeQuery(
            "select count(*) from notifications where event_key = ?1"
        ).setParameter(1, eventKey).getSingleResult();
        return count != null && count.longValue() > 0L;
    }

    public boolean existsByEventKeyOrPaymentId(String eventKey, UUID paymentId) {
        Number count = (Number) entities.createNativeQuery("""
            select count(*) from notifications
            where event_key = ?1 or (?2 is not null and payment_id = ?2)
            """)
            .setParameter(1, eventKey)
            .setParameter(2, paymentId)
            .getSingleResult();
        return count != null && count.longValue() > 0L;
    }

    public CustomerContact findCustomerContact(UUID customerId) {
        if (customerId == null) {
            return null;
        }
        List<?> rows = entities.createNativeQuery("""
            select account_id, email, full_name from customers where id = ?1
            """).setParameter(1, customerId).getResultList();
        if (rows.isEmpty()) {
            return null;
        }
        Object[] row = (Object[]) rows.getFirst();
        UUID accountId = row[0] instanceof UUID u ? u : (row[0] != null ? UUID.fromString(row[0].toString()) : null);
        String email = row[1] != null ? row[1].toString() : null;
        String fullName = row[2] != null ? row[2].toString() : null;
        return new CustomerContact(accountId, email, fullName);
    }

    /**
     * Runs inside the caller's active transaction (Unit of Work) for atomic commit/rollback with UC44/UC46.
     */
    public UUID enqueuePaymentConfirmedInCurrentTx(UUID paymentId,
                                                   UUID hostId,
                                                   UUID invoiceId,
                                                   UUID customerId,
                                                   UUID accountId,
                                                   String email,
                                                   String eventKey,
                                                   String title,
                                                   String plainBody,
                                                   String actionUrl,
                                                   boolean queueInApp,
                                                   boolean queueEmail,
                                                   Instant now) {
        var event = NotificationEntities.Event.paymentConfirmed(
            paymentId, hostId, invoiceId, eventKey, title, plainBody, actionUrl, now
        );
        entities.persist(event);
        entities.flush();

        var receipt = new NotificationEntities.Receipt(event, customerId, accountId, null);
        entities.persist(receipt);
        entities.flush();

        OffsetDateTime scheduledAt = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        int attemptNo = 1;
        if (queueInApp) {
            insertPendingAttempt(receipt.id(), attemptNo++, "IN_APP", null, scheduledAt);
        }
        if (queueEmail) {
            insertPendingAttempt(receipt.id(), attemptNo, "EMAIL", email, scheduledAt);
        }
        return receipt.id();
    }

    public UUID enqueueInCurrentTx(String type,
                                   UUID hostId,
                                   UUID invoiceId,
                                   UUID customerId,
                                   UUID accountId,
                                   String email,
                                   String eventKey,
                                   String title,
                                   String plainBody,
                                   String actionUrl,
                                   boolean queueInApp,
                                   boolean queueEmail,
                                   Instant now) {
        var event = NotificationEntities.Event.of(
            type, hostId, invoiceId, eventKey, title, plainBody, actionUrl, now
        );
        entities.persist(event);
        entities.flush();

        var receipt = new NotificationEntities.Receipt(event, customerId, accountId, null);
        entities.persist(receipt);
        entities.flush();

        OffsetDateTime scheduledAt = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        int attemptNo = 1;
        if (queueInApp) {
            insertPendingAttempt(receipt.id(), attemptNo++, "IN_APP", null, scheduledAt);
        }
        if (queueEmail) {
            insertPendingAttempt(receipt.id(), attemptNo, "EMAIL", email, scheduledAt);
        }
        return receipt.id();
    }

    public boolean enqueueIsolated(String type,
                                   UUID hostId,
                                   UUID invoiceId,
                                   UUID customerId,
                                   UUID accountId,
                                   String email,
                                   String eventKey,
                                   String title,
                                   String plainBody,
                                   String actionUrl,
                                   boolean queueInApp,
                                   boolean queueEmail,
                                   Instant now) {
        try {
            Boolean inserted = requiresNewTx.execute(status -> {
                var event = NotificationEntities.Event.of(
                    type, hostId, invoiceId, eventKey, title, plainBody, actionUrl, now
                );
                entities.persist(event);
                entities.flush();

                var receipt = new NotificationEntities.Receipt(event, customerId, accountId, null);
                entities.persist(receipt);
                entities.flush();

                OffsetDateTime scheduledAt = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
                int attemptNo = 1;
                if (queueInApp) {
                    insertPendingAttempt(receipt.id(), attemptNo++, "IN_APP", null, scheduledAt);
                }
                if (queueEmail) {
                    insertPendingAttempt(receipt.id(), attemptNo, "EMAIL", email, scheduledAt);
                }
                return Boolean.TRUE;
            });
            return Boolean.TRUE.equals(inserted);
        } catch (DataIntegrityViolationException duplicate) {
            return false;
        }
    }

    private void insertPendingAttempt(UUID receiptId, int attemptNo, String channel,
                                      String recipientAddress, OffsetDateTime scheduledAt) {
        entities.createNativeQuery("""
            insert into notification_delivery_attempts(
                receipt_id, attempt_no, channel, status, scheduled_at, recipient_address
            ) values (?1, ?2, ?3, 'PENDING', ?4, ?5)
            """)
            .setParameter(1, receiptId)
            .setParameter(2, attemptNo)
            .setParameter(3, channel)
            .setParameter(4, scheduledAt)
            .setParameter(5, recipientAddress)
            .executeUpdate();
    }
}
