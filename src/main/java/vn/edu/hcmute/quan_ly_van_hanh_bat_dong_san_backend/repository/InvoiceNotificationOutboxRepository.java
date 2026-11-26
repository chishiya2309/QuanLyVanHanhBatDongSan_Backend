package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceNotificationOutboxRepository extends JpaRepository<InvoiceNotificationOutbox, UUID> {
    interface CustomerChannels {
        UUID getAccountId();
        String getEmail();
        String getFullName();
    }

    Optional<InvoiceNotificationOutbox> findByInvoiceIdAndEventType(UUID invoiceId, String eventType);

    List<InvoiceNotificationOutbox> findByInvoiceIdInAndEventType(Collection<UUID> invoiceIds, String eventType);

    @Modifying
    @Query(value = """
        insert into invoice_notification_outbox(
            id, event_key, invoice_id, host_id, customer_id, event_type, payload,
            status, channel_states, attempt_count, max_attempts, next_retry_at, created_at, updated_at
        )
        values (
            :id, :eventKey, :invoiceId, :hostId, :customerId, 'NEW_INVOICE', cast(:payload as jsonb),
            'PENDING', '{}'::jsonb, 0, :maxAttempts, :now, :now, :now
        )
        on conflict (event_key) do nothing
        """, nativeQuery = true)
    int enqueueIfAbsent(@Param("id") UUID id,
                        @Param("eventKey") String eventKey,
                        @Param("invoiceId") UUID invoiceId,
                        @Param("hostId") UUID hostId,
                        @Param("customerId") UUID customerId,
                        @Param("payload") String payload,
                        @Param("maxAttempts") int maxAttempts,
                        @Param("now") Instant now);

    @Query(value = """
        with eligible as (
            select id from invoice_notification_outbox
            where (status in ('PENDING', 'PARTIAL_FAILED') and next_retry_at <= :now)
               or (status = 'PROCESSING' and lease_until <= :now)
            order by next_retry_at asc, created_at asc
            limit :limit
            for update skip locked
        )
        update invoice_notification_outbox o
        set status = 'PROCESSING', lease_until = :leaseUntil, updated_at = :now
        from eligible e
        where o.id = e.id
        returning o.id
        """, nativeQuery = true)
    List<UUID> claimReadyBatch(@Param("now") Instant now,
                               @Param("leaseUntil") Instant leaseUntil,
                               @Param("limit") int limit);

    @Query(value = """
        with claimed as (
            select id from invoice_notification_outbox
            where id = :id
              and (status in ('PENDING', 'PARTIAL_FAILED')
                   or (status = 'PROCESSING' and (lease_until is null or lease_until <= :now)))
            for update skip locked
        )
        update invoice_notification_outbox o
        set status = 'PROCESSING', lease_until = :leaseUntil, updated_at = :now
        from claimed c
        where o.id = c.id
        returning o.id
        """, nativeQuery = true)
    Optional<UUID> claimSingle(@Param("id") UUID id,
                               @Param("now") Instant now,
                               @Param("leaseUntil") Instant leaseUntil);

    @Query(value = """
        select c.account_id as "accountId", c.email as "email", c.full_name as "fullName"
        from customers c where c.id = :customerId
        """, nativeQuery = true)
    Optional<CustomerChannels> findCustomerChannels(@Param("customerId") UUID customerId);
}
