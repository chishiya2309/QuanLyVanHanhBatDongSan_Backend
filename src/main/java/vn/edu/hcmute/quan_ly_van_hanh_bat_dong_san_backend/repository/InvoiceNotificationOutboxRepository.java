package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints({@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2")})
    @Query("""
        select o from InvoiceNotificationOutbox o
        where (o.status in (vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox$Status.PENDING,
                            vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox$Status.PARTIAL_FAILED)
               and o.nextRetryAt <= :now)
           or (o.status = vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox$Status.PROCESSING
               and (o.leaseUntil is null or o.leaseUntil <= :now))
        order by o.nextRetryAt asc, o.createdAt asc
        """)
    List<InvoiceNotificationOutbox> findReadyForClaim(@Param("now") Instant now, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints({@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2")})
    @Query("""
        select o from InvoiceNotificationOutbox o
        where o.id = :id
          and (o.status in (vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox$Status.PENDING,
                            vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox$Status.PARTIAL_FAILED)
               or (o.status = vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceNotificationOutbox$Status.PROCESSING
                   and (o.leaseUntil is null or o.leaseUntil <= :now)))
        """)
    Optional<InvoiceNotificationOutbox> findSingleForClaim(@Param("id") UUID id, @Param("now") Instant now);

    interface InvoiceLastSentRow {
        UUID getInvoiceId();
        Instant getLastSentAt();
    }

    @Query(value = """
        select c.account_id as "accountId", c.email as "email", c.full_name as "fullName"
        from customers c where c.id = :customerId
        """, nativeQuery = true)
    Optional<CustomerChannels> findCustomerChannels(@Param("customerId") UUID customerId);

    @Query("""
        select max(o.createdAt)
        from InvoiceNotificationOutbox o
        where o.invoiceId = :invoiceId
        """)
    Optional<Instant> findLatestCreatedAtByInvoiceId(@Param("invoiceId") UUID invoiceId);

    @Query("""
        select o.invoiceId as invoiceId, max(o.createdAt) as lastSentAt
        from InvoiceNotificationOutbox o
        where o.invoiceId in :invoiceIds
        group by o.invoiceId
        """)
    List<InvoiceLastSentRow> findLatestCreatedAtByInvoiceIds(@Param("invoiceIds") Collection<UUID> invoiceIds);
}
