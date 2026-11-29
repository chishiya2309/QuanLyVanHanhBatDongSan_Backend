package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.MeterEntities.Invoice;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore.CONTEXT;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore.INVOICE;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {
    interface ScopeView {
        UUID getInvoiceId();
        UUID getHostId();
        String getLifecycle();
    }

    interface IssuanceContext {
        UUID getInvoiceId();
        UUID getPeriodId();
        String getLifecycle();
        Long getInvoiceVersion();
        String getInvoiceNumber();
        LocalDate getDueDate();
        Instant getIssuedAt();
        UUID getIssuedBy();
        Boolean getDraftPastDueConfirmed();
        String getPastDueReason();
        String getConfirmedPaymentMode();
        String getPaymentReference();
        String getIssuedSnapshot();
        String getDraftCalculation();

        String getPeriodStatus();
        LocalDate getFromDate();
        LocalDate getToDate();
        LocalDate getCycleStart();
        LocalDate getCycleEnd();

        UUID getTenancyId();
        LocalDate getTenancyFrom();
        LocalDate getTenancyTo();
        BigDecimal getTenancyRent();

        UUID getContractId();
        String getContractNumber();
        String getRentalStatus();
        LocalDate getContractStartDate();
        LocalDate getContractEndDate();
        Integer getPaymentTermDays();

        UUID getHostId();
        String getHostBusinessName();
        String getHostBusinessEmail();
        String getHostBusinessPhone();
        UUID getRoomHostId();
        UUID getCustomerHostId();

        UUID getRoomId();
        String getRoomCode();
        String getRoomName();
        UUID getBuildingId();
        String getBuildingName();
        String getBuildingAddress();

        UUID getCustomerId();
        String getCustomerFullName();
        String getCustomerPhone();
        String getCustomerEmail();
        UUID getCustomerAccountId();
    }

    boolean existsById(UUID id);

    @Query("select i.id from UC37Invoice i where i.periodId=:periodId")
    Optional<UUID> findIdByPeriod(UUID periodId);

    @Query(value = "select p.id " + CONTEXT + INVOICE + " where i.id=:invoice and c.host_id=:host", nativeQuery = true)
    Optional<UUID> scopedPeriod(UUID invoice, UUID host);

    @Modifying
    @Query(value = "insert into invoices(id,period_id,lifecycle,number) values(:id,:periodId,'DRAFT',:number)", nativeQuery = true)
    void createDraft(UUID id, UUID periodId, String number);

    @Modifying
    @Query(value = """
        update invoices set draft_calculation=cast(:calculation as jsonb), due_date=:due, draft_past_due_confirmed=:pastDue,
            draft_created_by=coalesce(draft_created_by,:actor),
            draft_created_at=coalesce(draft_created_at,current_timestamp), version=version+1
        where id=:id and lifecycle='DRAFT'
        """, nativeQuery = true)
    void saveDraft(UUID id, UUID actor, LocalDate due, boolean pastDue, String calculation);

    @Modifying
    @Query(value = """
        insert into invoice_draft_history(invoice_id,period_id,actor_id,operation,previous_state,new_state)
        values (:id,:period,:actor,:action,cast(:previous as jsonb),cast(:next as jsonb))
        """, nativeQuery = true)
    void auditDraft(UUID id, UUID period, UUID actor, String action, String previous, String next);

    @Modifying
    @Query(value = """
        update rental_contracts rc set payment_term_days=:days
        where rc.id=:contract and exists (select 1 from contracts c where c.id=rc.id and c.host_id=:host)
        """, nativeQuery = true)
    int updatePaymentTerm(UUID contract, UUID host, Integer days);

    @Modifying
    @Query(value = """
        insert into period_rent_waiver_events(period_id,active,reason,recorded_by)
        values (:period,:active,:reason,:actor)
        """, nativeQuery = true)
    void recordRentWaiver(UUID period, boolean active, String reason, UUID actor);

    @Modifying
    @Query(value = "delete from invoices where id=:id and lifecycle='DRAFT'", nativeQuery = true)
    void deleteDraft(UUID id);

    @Modifying
    @Query(value = """
        update invoices set number=coalesce(number,:number), due_date=:due, payment_reference=:reference,
            issued_snapshot=cast(:snapshot as jsonb), issued_at=:at, lifecycle='ISSUED', version=version+1
        where id=:id
        """, nativeQuery = true)
    void issue(UUID id, String number, LocalDate due, String reference, String snapshot, Instant at);

    @Modifying
    @Query(value = "update billing_periods set status='SEALED', version=version+1 where id=:periodId", nativeQuery = true)
    void sealPeriod(UUID periodId);

    // --- UC50 JPA Repository Queries & Commands ---

    @Query(value = """
        select i.id as "invoiceId", c.host_id as "hostId", i.lifecycle as "lifecycle"
        from invoices i
        left join billing_periods p on p.id = i.period_id
        left join room_tenancies t on t.id = p.tenancy_id
        left join contracts c on c.id = t.rental_contract_id
        where i.id = :invoiceId
        """, nativeQuery = true)
    Optional<ScopeView> findScopeView(@Param("invoiceId") UUID invoiceId);

    @Query(value = """
        select i.id as "invoiceId", i.period_id as "periodId", i.lifecycle as "lifecycle",
               i.version as "invoiceVersion", i.number as "invoiceNumber", i.due_date as "dueDate",
               i.issued_at as "issuedAt", i.issued_by as "issuedBy",
               i.draft_past_due_confirmed as "draftPastDueConfirmed",
               i.past_due_reason as "pastDueReason", i.confirmed_payment_mode as "confirmedPaymentMode",
               i.payment_reference as "paymentReference",
               cast(i.issued_snapshot as text) as "issuedSnapshot",
               cast(i.draft_calculation as text) as "draftCalculation",
               p.status as "periodStatus", p.from_date as "fromDate", p.to_date as "toDate",
               p.cycle_start as "cycleStart", p.cycle_end as "cycleEnd",
               t.id as "tenancyId", t.from_date as "tenancyFrom", t.to_date as "tenancyTo", t.rent as "tenancyRent",
               c.id as "contractId", c.contract_number as "contractNumber",
               rc.status as "rentalStatus", rc.start_date as "contractStartDate",
               rc.end_date as "contractEndDate", rc.payment_term_days as "paymentTermDays",
               c.host_id as "hostId", h.business_name as "hostBusinessName",
               h.business_email as "hostBusinessEmail", h.business_phone as "hostBusinessPhone",
               a.host_id as "roomHostId", cust.host_id as "customerHostId",
               r.id as "roomId", r.code as "roomCode", r.name as "roomName",
               b.id as "buildingId", b.name as "buildingName", b.address as "buildingAddress",
               cust.id as "customerId", cust.full_name as "customerFullName",
               cust.phone as "customerPhone", cust.email as "customerEmail", cust.account_id as "customerAccountId"
        from invoices i
        left join billing_periods p on p.id = i.period_id
        left join room_tenancies t on t.id = p.tenancy_id
        left join contracts c on c.id = t.rental_contract_id
        left join rental_contracts rc on rc.id = c.id
        left join hosts h on h.id = c.host_id
        left join customers cust on cust.id = c.customer_id
        left join rooms r on r.id = t.room_id
        left join floors f on f.id = r.floor_id
        left join buildings b on b.id = f.building_id
        left join areas a on a.id = b.area_id
        where i.id = :invoiceId and c.host_id = :hostId
        """, nativeQuery = true)
    Optional<IssuanceContext> findIssuanceContext(@Param("invoiceId") UUID invoiceId, @Param("hostId") UUID hostId);

    @Query(value = """
        select i.id as "invoiceId", i.period_id as "periodId", i.lifecycle as "lifecycle",
               i.version as "invoiceVersion", i.number as "invoiceNumber", i.due_date as "dueDate",
               i.issued_at as "issuedAt", i.issued_by as "issuedBy",
               i.draft_past_due_confirmed as "draftPastDueConfirmed",
               i.past_due_reason as "pastDueReason", i.confirmed_payment_mode as "confirmedPaymentMode",
               i.payment_reference as "paymentReference",
               cast(i.issued_snapshot as text) as "issuedSnapshot",
               cast(i.draft_calculation as text) as "draftCalculation",
               p.status as "periodStatus", p.from_date as "fromDate", p.to_date as "toDate",
               p.cycle_start as "cycleStart", p.cycle_end as "cycleEnd",
               t.id as "tenancyId", t.from_date as "tenancyFrom", t.to_date as "tenancyTo", t.rent as "tenancyRent",
               c.id as "contractId", c.contract_number as "contractNumber",
               rc.status as "rentalStatus", rc.start_date as "contractStartDate",
               rc.end_date as "contractEndDate", rc.payment_term_days as "paymentTermDays",
               c.host_id as "hostId", h.business_name as "hostBusinessName",
               h.business_email as "hostBusinessEmail", h.business_phone as "hostBusinessPhone",
               a.host_id as "roomHostId", cust.host_id as "customerHostId",
               r.id as "roomId", r.code as "roomCode", r.name as "roomName",
               b.id as "buildingId", b.name as "buildingName", b.address as "buildingAddress",
               cust.id as "customerId", cust.full_name as "customerFullName",
               cust.phone as "customerPhone", cust.email as "customerEmail", cust.account_id as "customerAccountId"
        from invoices i
        left join billing_periods p on p.id = i.period_id
        left join room_tenancies t on t.id = p.tenancy_id
        left join contracts c on c.id = t.rental_contract_id
        left join rental_contracts rc on rc.id = c.id
        left join hosts h on h.id = c.host_id
        left join customers cust on cust.id = c.customer_id
        left join rooms r on r.id = t.room_id
        left join floors f on f.id = r.floor_id
        left join buildings b on b.id = f.building_id
        left join areas a on a.id = b.area_id
        where i.id in :invoiceIds and c.host_id = :hostId
        """, nativeQuery = true)
    List<IssuanceContext> findIssuanceContexts(@Param("invoiceIds") Collection<UUID> invoiceIds, @Param("hostId") UUID hostId);

    @Query(value = """
        select r.id from rooms r
        join floors f on f.id = r.floor_id
        join buildings b on b.id = f.building_id
        join areas a on a.id = b.area_id
        where r.id = :roomId and a.host_id = :hostId
        for update of r
        """, nativeQuery = true)
    Optional<UUID> lockRoomForIssuance(@Param("roomId") UUID roomId, @Param("hostId") UUID hostId);

    @Query(value = """
        select p.id from billing_periods p
        join room_tenancies t on t.id = p.tenancy_id
        join contracts c on c.id = t.rental_contract_id
        where p.id = :periodId and c.host_id = :hostId
        for update of p
        """, nativeQuery = true)
    Optional<UUID> lockPeriodForIssuance(@Param("periodId") UUID periodId, @Param("hostId") UUID hostId);

    @Query(value = """
        select exists(
            select 1 from invoices where period_id = :periodId and id <> :excludeInvoiceId and lifecycle = 'ISSUED'
        )
        """, nativeQuery = true)
    boolean existsOtherIssuedInvoiceInPeriod(@Param("periodId") UUID periodId, @Param("excludeInvoiceId") UUID excludeInvoiceId);

    @Query(value = """
        select coalesce(sum(amount) filter (where status = 'CONFIRMED'), 0)
        from payments where invoice_id = :invoiceId and host_id = :hostId
        """, nativeQuery = true)
    long sumConfirmedPayments(@Param("invoiceId") UUID invoiceId, @Param("hostId") UUID hostId);

    @Modifying
    @Query(value = """
        update invoices
        set number = coalesce(number, :number),
            due_date = :dueDate,
            payment_reference = :reference,
            issued_snapshot = cast(:snapshot as jsonb),
            issued_at = :issuedAt,
            issued_by = :issuedBy,
            past_due_reason = :pastDueReason,
            confirmed_payment_mode = :confirmedPaymentMode,
            lifecycle = 'ISSUED',
            version = version + 1
        where id = :id and lifecycle = 'DRAFT'
        """, nativeQuery = true)
    int issueInvoiceWithMetadata(@Param("id") UUID id,
                                 @Param("number") String number,
                                 @Param("dueDate") LocalDate dueDate,
                                 @Param("reference") String reference,
                                 @Param("snapshot") String snapshot,
                                 @Param("issuedAt") Instant issuedAt,
                                 @Param("issuedBy") UUID issuedBy,
                                 @Param("pastDueReason") String pastDueReason,
                                 @Param("confirmedPaymentMode") String confirmedPaymentMode);

    @Modifying
    @Query(value = """
        update billing_periods set status = 'SEALED', version = version + 1
        where id = :periodId and status = 'OPEN'
        """, nativeQuery = true)
    int sealOpenPeriod(@Param("periodId") UUID periodId);

    @Query(value = """
        select count(*) > 0 from invoices where number = :number and id <> :excludeId
        """, nativeQuery = true)
    boolean existsOtherWithNumber(@Param("number") String number, @Param("excludeId") UUID excludeId);

    @Query(value = """
        select count(*) > 0 from invoices where payment_reference = :reference and id <> :excludeId
        """, nativeQuery = true)
    boolean existsOtherWithPaymentReference(@Param("reference") String reference, @Param("excludeId") UUID excludeId);

    // --- UC62: Payment Reminder & Overdue Alert Batch Query ---

    interface PaymentReminderCandidate {
        UUID getInvoiceId();
        UUID getHostId();
        UUID getCustomerId();
        UUID getCustomerAccountId();
        String getCustomerFullName();
        String getCustomerEmail();
        String getInvoiceNumber();
        LocalDate getDueDate();
        String getPaymentReference();
        String getIssuedSnapshot();
        String getRoomCode();
        String getBuildingName();
        long getPaidAmount();
    }

    @Query(value = """
        select i.id as "invoiceId",
               c.host_id as "hostId",
               cust.id as "customerId",
               cust.account_id as "customerAccountId",
               cust.full_name as "customerFullName",
               cust.email as "customerEmail",
               i.number as "invoiceNumber",
               i.due_date as "dueDate",
               i.payment_reference as "paymentReference",
               cast(i.issued_snapshot as text) as "issuedSnapshot",
               r.code as "roomCode",
               b.name as "buildingName",
               coalesce((
                   select sum(pay.amount)
                   from payments pay
                   where pay.invoice_id = i.id
                     and pay.host_id = c.host_id
                     and pay.status = 'CONFIRMED'
               ), 0) as "paidAmount"
        from invoices i
        join billing_periods p on p.id = i.period_id
        join room_tenancies t on t.id = p.tenancy_id
        join contracts c on c.id = t.rental_contract_id
        join rental_contracts rc on rc.id = c.id
        join customers cust on cust.id = c.customer_id
        join rooms r on r.id = t.room_id
        join floors f on f.id = r.floor_id
        join buildings b on b.id = f.building_id
        where i.lifecycle = 'ISSUED'
          and i.due_date is not null
          and rc.status = 'ACTIVE'
        order by i.id asc
        limit :limit offset :offset
        """, nativeQuery = true)
    List<PaymentReminderCandidate> findPaymentReminderCandidates(@Param("limit") int limit, @Param("offset") int offset);
}
