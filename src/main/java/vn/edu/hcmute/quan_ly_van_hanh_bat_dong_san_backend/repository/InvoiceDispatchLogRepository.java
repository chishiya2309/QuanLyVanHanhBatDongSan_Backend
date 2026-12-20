package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceDispatchLogRepository extends JpaRepository<InvoiceDispatchLog, UUID> {

    interface InvoiceLastSentRow {
        UUID getInvoiceId();
        Instant getLastSentAt();
    }

    interface CustomerActiveChannelRow {
        UUID getCustomerId();
        UUID getAccountId();
        String getAccountStatus();
        String getEmail();
        String getFullName();
        String getPhone();
    }

    interface AccountDisplayNameRow {
        UUID getAccountId();
        String getDisplayName();
    }

    List<InvoiceDispatchLog> findByInvoiceIdAndHostIdOrderByCreatedAtDesc(UUID invoiceId, UUID hostId);

    @Query("""
        select max(d.createdAt)
        from InvoiceDispatchLog d
        where d.invoiceId = :invoiceId
        """)
    Optional<Instant> findLatestCreatedAtByInvoiceId(@Param("invoiceId") UUID invoiceId);

    @Query("""
        select d.invoiceId as invoiceId, max(d.createdAt) as lastSentAt
        from InvoiceDispatchLog d
        where d.invoiceId in :invoiceIds
        group by d.invoiceId
        """)
    List<InvoiceLastSentRow> findLatestCreatedAtByInvoiceIds(@Param("invoiceIds") Collection<UUID> invoiceIds);

    @Query(value = """
        select c.id as "customerId",
               c.account_id as "accountId",
               a.status as "accountStatus",
               c.email as "email",
               c.full_name as "fullName",
               c.phone as "phone"
        from customers c
        left join accounts a on a.id = c.account_id
        where c.id = :customerId
        """, nativeQuery = true)
    Optional<CustomerActiveChannelRow> findCustomerActiveChannels(@Param("customerId") UUID customerId);

    @Query(value = """
        select c.id as "customerId",
               c.account_id as "accountId",
               a.status as "accountStatus",
               c.email as "email",
               c.full_name as "fullName",
               c.phone as "phone"
        from customers c
        left join accounts a on a.id = c.account_id
        where c.id in (:customerIds)
        """, nativeQuery = true)
    List<CustomerActiveChannelRow> findCustomerActiveChannelsByIds(@Param("customerIds") Collection<UUID> customerIds);

    @Query(value = """
        select a.id as "accountId",
               coalesce(nullif(trim(ap.full_name), ''), nullif(trim(h.business_name), ''), nullif(trim(c.full_name), ''), a.login_name) as "displayName"
        from accounts a
        left join admin_profiles ap on ap.account_id = a.id
        left join hosts h on h.account_id = a.id
        left join customers c on c.account_id = a.id
        where a.id in (:accountIds)
        """, nativeQuery = true)
    List<AccountDisplayNameRow> findAccountDisplayNames(@Param("accountIds") Collection<UUID> accountIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints({@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2")})
    @Query("""
        select d from InvoiceDispatchLog d
        where (d.status in (vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog$Status.PENDING,
                            vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog$Status.PARTIAL_FAILED)
               and d.attemptCount < d.maxAttempts
               and d.nextRetryAt <= :now)
           or (d.status = vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog$Status.PROCESSING
               and (d.leaseUntil is null or d.leaseUntil <= :now))
        order by d.nextRetryAt asc, d.createdAt asc
        """)
    List<InvoiceDispatchLog> findReadyForClaim(@Param("now") Instant now, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints({@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2")})
    @Query("""
        select d from InvoiceDispatchLog d
        where d.id = :id
          and ((d.status in (vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog$Status.PENDING,
                             vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog$Status.PARTIAL_FAILED)
                and d.attemptCount < d.maxAttempts)
               or (d.status = vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.InvoiceDispatchLog$Status.PROCESSING
                   and (d.leaseUntil is null or d.leaseUntil <= :now)))
        """)
    Optional<InvoiceDispatchLog> findSingleForClaim(@Param("id") UUID id, @Param("now") Instant now);
}
