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
