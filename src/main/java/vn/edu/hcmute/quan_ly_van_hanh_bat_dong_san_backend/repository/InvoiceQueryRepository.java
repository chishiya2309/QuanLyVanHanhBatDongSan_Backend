package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.MeterEntities.Invoice;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceQueryRepository extends JpaRepository<Invoice, UUID> {
    interface LocationRow {
        UUID getBuildingId();
        String getBuildingName();
        UUID getRoomId();
        String getRoomCode();
    }

    interface SummaryRow {
        BigDecimal getTotalReceivable();
        BigDecimal getTotalPaid();
        BigDecimal getTotalRemaining();
        long getOverdueCount();
        long getIssuedCount();
    }

    interface InvoiceRow {
        UUID getId();
        UUID getPeriodId();
        String getNumber();
        LocalDate getDueDate();
        Instant getIssuedAt();
        UUID getIssuedBy();
        String getLifecycle();
        String getPaymentReference();
        Instant getDraftCreatedAt();
        Boolean getPastDueConfirmed();
        String getPastDueReason();
        String getConfirmedPaymentMode();
        LocalDate getFromDate();
        LocalDate getToDate();
        LocalDate getCycleStart();
        LocalDate getCycleEnd();
        LocalDate getScheduledBillingDate();
        UUID getRoomId();
        String getRoomCode();
        UUID getBuildingId();
        String getBuildingName();
        String getCustomerName();
        String getContractNumber();
        String getRentalStatus();
        BigDecimal getTotal();
        BigDecimal getPaidAmount();
        BigDecimal getRemaining();
        String getPaymentStatus();
        Boolean getIsOverdue();
        Integer getOverdueDays();
    }

    interface DetailRow extends InvoiceRow {
        String getSnapshot();
    }

    interface PaymentRow {
        UUID getId();
        Instant getPaidAt();
        BigDecimal getAmount();
        String getMethod();
        String getStatus();
        UUID getReceiptId();
        String getNote();
        String getCancelReason();
    }

    interface PendingTransferRow {
        UUID getId();
        BigDecimal getAmount();
        Instant getOccurredAt();
        Instant getReceivedAt();
        String getStatus();
        String getContent();
        String getSourceName();
    }

    String CONTEXT_SQL = """
        from billing_periods p
        join room_tenancies t on t.id = p.tenancy_id
        join contracts c on c.id = t.rental_contract_id
        left join rental_contracts rc on rc.id = c.id
        join customers customer on customer.id = c.customer_id and customer.host_id = c.host_id
        join rooms r on r.id = t.room_id
        join floors f on f.id = r.floor_id
        join buildings b on b.id = f.building_id
        join areas a on a.id = b.area_id and a.host_id = c.host_id
        join invoices i on i.period_id = p.id
        """;

    String BALANCE_LATERAL = """
        cross join (select cast(:today as date) as today) d
        left join lateral (
            select coalesce(sum(amount) filter (where status = 'CONFIRMED'), 0) as paid
            from payments where invoice_id = i.id and host_id = c.host_id
        ) pay on true
        """;

    String TOTAL_EXPR = "cast(i.issued_snapshot->>'total' as numeric)";

    String PAYMENT_STATUS_EXPR = """
        case when i.issued_snapshot is null then null
             when pay.paid >= cast(i.issued_snapshot->>'total' as numeric) then 'PAID'
             when pay.paid = 0 then 'UNPAID'
             else 'PARTIALLY_PAID' end
        """;

    String OVERDUE_EXPR = """
        coalesce(i.lifecycle = 'ISSUED' and i.due_date < d.today
            and greatest(cast(i.issued_snapshot->>'total' as numeric) - pay.paid, 0) > 0, false)
        """;

    String OVERDUE_DAYS_EXPR = """
        case when i.lifecycle = 'ISSUED' and i.due_date < d.today and i.issued_snapshot is not null
                  and greatest(cast(i.issued_snapshot->>'total' as numeric) - pay.paid, 0) > 0
             then cast((d.today - i.due_date) as integer)
             else 0 end
        """;

    String ROW_SELECT = """
        select i.id as "id", i.period_id as "periodId", i.number as "number",
               i.due_date as "dueDate", i.issued_at as "issuedAt", i.issued_by as "issuedBy",
               i.lifecycle as "lifecycle", i.payment_reference as "paymentReference",
               i.draft_created_at as "draftCreatedAt",
               coalesce(i.draft_past_due_confirmed, false) as "pastDueConfirmed",
               i.past_due_reason as "pastDueReason",
               i.confirmed_payment_mode as "confirmedPaymentMode",
               p.from_date as "fromDate", p.to_date as "toDate",
               p.cycle_start as "cycleStart", p.cycle_end as "cycleEnd",
               cast((p.to_date - 1) as date) as "scheduledBillingDate",
               r.id as "roomId", r.code as "roomCode",
               b.id as "buildingId", b.name as "buildingName",
               customer.full_name as "customerName",
               c.contract_number as "contractNumber",
               rc.status as "rentalStatus",
        """;

    @Query(value = """
        select distinct b.id as "buildingId", b.name as "buildingName",
               r.id as "roomId", r.code as "roomCode"
        """ + CONTEXT_SQL + """
        where c.host_id = :hostId
        order by b.name, r.code, r.id
        """, nativeQuery = true)
    List<LocationRow> findHostLocations(@Param("hostId") UUID hostId);

    @Query(value = """
        select distinct b.id as "buildingId", b.name as "buildingName",
               r.id as "roomId", r.code as "roomCode"
        """ + CONTEXT_SQL + """
        where c.host_id = :hostId and c.customer_id = :customerId and i.lifecycle = 'ISSUED'
        order by b.name, r.code, r.id
        """, nativeQuery = true)
    List<LocationRow> findCustomerLocations(@Param("hostId") UUID hostId, @Param("customerId") UUID customerId);

    // Preserves the 4-argument left join lateral query shape verified by ProvisionalChargeServiceIntegrationTest.
    @Query(value = ROW_SELECT +
        TOTAL_EXPR + " as \"total\", " +
        "pay.paid as \"paidAmount\", " +
        "case when i.issued_snapshot is not null then greatest(" + TOTAL_EXPR + " - pay.paid, 0) end as \"remaining\", " +
        PAYMENT_STATUS_EXPR + " as \"paymentStatus\", " +
        OVERDUE_EXPR + " as \"isOverdue\", " +
        OVERDUE_DAYS_EXPR + " as \"overdueDays\" " +
        CONTEXT_SQL + BALANCE_LATERAL + """
        where c.host_id = :hostId and c.customer_id = :customerId and i.lifecycle = 'ISSUED'
        order by p.from_date desc, i.id limit 21 offset :offset
        """, nativeQuery = true)
    List<InvoiceRow> findCustomerIssuedPage(@Param("today") LocalDate today,
                                            @Param("hostId") UUID hostId,
                                            @Param("customerId") UUID customerId,
                                            @Param("offset") long offset);

    @Query(value = ROW_SELECT +
        TOTAL_EXPR + " as \"total\", " +
        "pay.paid as \"paidAmount\", " +
        "case when i.issued_snapshot is not null then greatest(" + TOTAL_EXPR + " - pay.paid, 0) end as \"remaining\", " +
        PAYMENT_STATUS_EXPR + " as \"paymentStatus\", " +
        OVERDUE_EXPR + " as \"isOverdue\", " +
        OVERDUE_DAYS_EXPR + " as \"overdueDays\" " +
        CONTEXT_SQL + BALANCE_LATERAL + """
        where c.host_id = :hostId and c.customer_id = :customerId and i.lifecycle = 'ISSUED'
          and (cast(:roomId as uuid) is null or r.id = cast(:roomId as uuid))
          and (cast(:monthStart as date) is null or p.from_date >= cast(:monthStart as date))
          and (cast(:monthEnd as date) is null or p.from_date < cast(:monthEnd as date))
          and (cast(:paymentStatus as varchar) is null or (""" + PAYMENT_STATUS_EXPR + ") = cast(:paymentStatus as varchar)) " +
        """
          and (cast(:debtOnly as boolean) is null or cast(:debtOnly as boolean) = false
               or (i.issued_snapshot is not null and greatest(""" + TOTAL_EXPR + " - pay.paid, 0) > 0)) " +
        "order by p.from_date desc, i.id limit 21 offset :offset", nativeQuery = true)
    List<InvoiceRow> findCustomerFilteredPage(@Param("today") LocalDate today,
                                              @Param("hostId") UUID hostId,
                                              @Param("customerId") UUID customerId,
                                              @Param("roomId") UUID roomId,
                                              @Param("monthStart") LocalDate monthStart,
                                              @Param("monthEnd") LocalDate monthEnd,
                                              @Param("paymentStatus") String paymentStatus,
                                              @Param("debtOnly") Boolean debtOnly,
                                              @Param("offset") long offset);

    @Query(value = """
        select exists(
            select 1
            """ + CONTEXT_SQL + """
            where c.host_id = :hostId and c.customer_id = :customerId and i.lifecycle = 'ISSUED'
        )
        """, nativeQuery = true)
    boolean hasAnyCustomerIssuedInvoice(@Param("hostId") UUID hostId, @Param("customerId") UUID customerId);

    @Query(value = ROW_SELECT +
        TOTAL_EXPR + " as \"total\", " +
        "pay.paid as \"paidAmount\", " +
        "case when i.issued_snapshot is not null then greatest(" + TOTAL_EXPR + " - pay.paid, 0) end as \"remaining\", " +
        PAYMENT_STATUS_EXPR + " as \"paymentStatus\", " +
        OVERDUE_EXPR + " as \"isOverdue\", " +
        OVERDUE_DAYS_EXPR + " as \"overdueDays\" " +
        CONTEXT_SQL + BALANCE_LATERAL + """
        where c.host_id = :hostId
          and (cast(:buildingId as uuid) is null or b.id = cast(:buildingId as uuid))
          and (cast(:roomId as uuid) is null or r.id = cast(:roomId as uuid))
          and (cast(:monthStart as date) is null or p.from_date >= cast(:monthStart as date))
          and (cast(:monthEnd as date) is null or p.from_date < cast(:monthEnd as date))
          and (cast(:lifecycle as varchar) is null or i.lifecycle = cast(:lifecycle as varchar))
          and (cast(:paymentStatus as varchar) is null or (""" + PAYMENT_STATUS_EXPR + ") = cast(:paymentStatus as varchar)) " +
        "  and (cast(:overdue as boolean) is null or (" + OVERDUE_EXPR + ") = cast(:overdue as boolean)) " +
        """
          and (cast(:search as varchar) is null or strpos(lower(concat_ws(' ', i.number, customer.full_name, i.payment_reference)), lower(cast(:search as varchar))) > 0)
        order by p.from_date desc, i.id limit 21 offset :offset
        """, nativeQuery = true)
    List<InvoiceRow> findHostPage(@Param("today") LocalDate today,
                                  @Param("hostId") UUID hostId,
                                  @Param("buildingId") UUID buildingId,
                                  @Param("roomId") UUID roomId,
                                  @Param("monthStart") LocalDate monthStart,
                                  @Param("monthEnd") LocalDate monthEnd,
                                  @Param("lifecycle") String lifecycle,
                                  @Param("paymentStatus") String paymentStatus,
                                  @Param("overdue") Boolean overdue,
                                  @Param("search") String search,
                                  @Param("offset") long offset);

    @Query(value = """
        select coalesce(sum(cast(i.issued_snapshot->>'total' as numeric)), 0) as "totalReceivable",
               coalesce(sum(pay.paid), 0) as "totalPaid",
               coalesce(sum(greatest(cast(i.issued_snapshot->>'total' as numeric) - pay.paid, 0)), 0) as "totalRemaining",
               coalesce(count(*) filter (where i.due_date < :today
                   and greatest(cast(i.issued_snapshot->>'total' as numeric) - pay.paid, 0) > 0), 0) as "overdueCount",
               count(*) as "issuedCount"
        """ + CONTEXT_SQL + BALANCE_LATERAL + """
        where c.host_id = :hostId
          and i.lifecycle = 'ISSUED'
          and i.issued_snapshot is not null
          and (cast(:buildingId as uuid) is null or b.id = cast(:buildingId as uuid))
          and (cast(:roomId as uuid) is null or r.id = cast(:roomId as uuid))
          and (cast(:monthStart as date) is null or p.from_date >= cast(:monthStart as date))
          and (cast(:monthEnd as date) is null or p.from_date < cast(:monthEnd as date))
          and (cast(:lifecycle as varchar) is null or i.lifecycle = cast(:lifecycle as varchar))
          and (cast(:paymentStatus as varchar) is null or (""" + PAYMENT_STATUS_EXPR + ") = cast(:paymentStatus as varchar)) " +
        "  and (cast(:overdue as boolean) is null or (" + OVERDUE_EXPR + ") = cast(:overdue as boolean)) " +
        """
          and (cast(:search as varchar) is null or strpos(lower(concat_ws(' ', i.number, customer.full_name, i.payment_reference)), lower(cast(:search as varchar))) > 0)
        """, nativeQuery = true)
    SummaryRow summarizeHostInvoices(@Param("today") LocalDate today,
                                     @Param("hostId") UUID hostId,
                                     @Param("buildingId") UUID buildingId,
                                     @Param("roomId") UUID roomId,
                                     @Param("monthStart") LocalDate monthStart,
                                     @Param("monthEnd") LocalDate monthEnd,
                                     @Param("lifecycle") String lifecycle,
                                     @Param("paymentStatus") String paymentStatus,
                                     @Param("overdue") Boolean overdue,
                                     @Param("search") String search);

    @Query(value = "select i.lifecycle from invoices i where i.id = :invoiceId", nativeQuery = true)
    Optional<String> findLifecycleById(@Param("invoiceId") UUID invoiceId);

    @Query(value = """
        select c.customer_id
        from invoices i
        join billing_periods p on p.id = i.period_id
        join room_tenancies t on t.id = p.tenancy_id
        join contracts c on c.id = t.rental_contract_id
        where i.id = :invoiceId
        """, nativeQuery = true)
    Optional<UUID> findCustomerIdByInvoiceId(@Param("invoiceId") UUID invoiceId);

    @Query(value = ROW_SELECT +
        "cast(null as numeric) as \"total\", cast(0 as numeric) as \"paidAmount\", cast(null as numeric) as \"remaining\", " +
        "cast(null as varchar) as \"paymentStatus\", false as \"isOverdue\", 0 as \"overdueDays\", " +
        "cast(i.issued_snapshot as text) as \"snapshot\" " +
        CONTEXT_SQL + """
        where c.host_id = :hostId and i.id = :invoiceId
          and (cast(:customerId as uuid) is null or c.customer_id = cast(:customerId as uuid))
        """, nativeQuery = true)
    Optional<DetailRow> findDetail(@Param("invoiceId") UUID invoiceId,
                                   @Param("hostId") UUID hostId,
                                   @Param("customerId") UUID customerId);

    @Query(value = """
        select pay.id as "id", pay.paid_at as "paidAt", cast(pay.amount as numeric) as "amount",
               pay.method as "method", pay.status as "status", entry.id as "receiptId",
               pay.note as "note", pay.cancel_reason as "cancelReason"
        """ + CONTEXT_SQL + """
        join payments pay on pay.invoice_id = i.id and pay.host_id = c.host_id
        left join cash_entries entry on entry.payment_id = pay.id and entry.host_id = c.host_id
        where c.host_id = :hostId and i.id = :invoiceId
          and (cast(:customerId as uuid) is null or (c.customer_id = cast(:customerId as uuid) and i.lifecycle = 'ISSUED'))
        order by pay.paid_at desc, pay.id
        """, nativeQuery = true)
    List<PaymentRow> findPaymentHistory(@Param("invoiceId") UUID invoiceId,
                                        @Param("hostId") UUID hostId,
                                        @Param("customerId") UUID customerId);

    @Query(value = """
        select bt.id as "id", cast(bt.amount as numeric) as "amount",
               bt.occurred_at as "occurredAt", bt.received_at as "receivedAt",
               bt.status as "status", bt.content as "content", fs.name as "sourceName"
        from bank_transfers bt
        join funding_sources fs on fs.id = bt.source_id and fs.host_id = bt.host_id
        where bt.host_id = :hostId
          and bt.direction = 'IN'
          and bt.status in ('RECEIVED', 'NEEDS_REVIEW')
          and strpos(lower(coalesce(bt.content, '')), lower(:paymentReference)) > 0
        order by bt.occurred_at desc
        """, nativeQuery = true)
    List<PendingTransferRow> findPendingBankTransfers(@Param("hostId") UUID hostId,
                                                      @Param("paymentReference") String paymentReference);

    @Modifying
    @Query(value = """
        insert into security_audit_logs(
            id, actor_account_id, actor_role, host_id, customer_id,
            resource_type, resource_id, event_type, detail, occurred_at
        ) values (
            :id, :actorAccountId, :actorRole, :hostId, :customerId,
            :resourceType, :resourceId, :eventType, :detail, :occurredAt
        )
        """, nativeQuery = true)
    void insertSecurityAudit(@Param("id") UUID id,
                             @Param("actorAccountId") UUID actorAccountId,
                             @Param("actorRole") String actorRole,
                             @Param("hostId") UUID hostId,
                             @Param("customerId") UUID customerId,
                             @Param("resourceType") String resourceType,
                             @Param("resourceId") UUID resourceId,
                             @Param("eventType") String eventType,
                             @Param("detail") String detail,
                             @Param("occurredAt") Instant occurredAt);
}
