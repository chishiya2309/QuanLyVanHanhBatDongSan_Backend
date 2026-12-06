package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.PaymentProof;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore.BALANCE;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore.CONTEXT;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore.INVOICE;

public interface PaymentProofApprovalRepository extends Repository<PaymentProof, UUID> {

    interface PendingProofRow {
        UUID getProofId();
        UUID getInvoiceId();
        String getInvoiceNumber();
        UUID getRoomId();
        String getRoomCode();
        UUID getBuildingId();
        String getBuildingName();
        String getCustomerName();
        Long getInvoiceTotal();
        BigDecimal getAlreadyPaid();
        long getSubmittedAmount();
        Long getOcrExtractedAmount();
        String getMatchStatus();
        Instant getCreatedAt();
    }

    interface ApprovalInvoiceContext {
        String getLifecycle();
        String getNumber();
        LocalDate getDueDate();
        UUID getRoomId();
        String getRoomCode();
        UUID getBuildingId();
        String getBuildingName();
        UUID getAreaId();
        UUID getCustomerId();
        String getCustomerName();
        Long getTotal();
        BigDecimal getPaid();
        Boolean getAllowTransfer();
        UUID getBankDefaultId();
    }

    @Query(value = """
        select pp.id as "proofId",
               i.id as "invoiceId",
               i.number as "invoiceNumber",
               r.id as "roomId",
               r.code as "roomCode",
               b.id as "buildingId",
               b.name as "buildingName",
               customer.full_name as "customerName",
               cast(i.issued_snapshot->>'total' as bigint) as "invoiceTotal",
               pay.paid as "alreadyPaid",
               pp.submitted_amount as "submittedAmount",
               pp.ocr_extracted_amount as "ocrExtractedAmount",
               pp.match_status as "matchStatus",
               pp.created_at as "createdAt"
        """ + CONTEXT + INVOICE + """
        join payment_proofs pp on pp.invoice_id = i.id and pp.host_id = c.host_id
        """ + BALANCE + """
        where pp.host_id = :hostId
          and pp.status = 'PENDING_HOST_APPROVAL'
          and (cast(:buildingId as uuid) is null or b.id = cast(:buildingId as uuid))
          and (cast(:roomId as uuid) is null or r.id = cast(:roomId as uuid))
          and (cast(:matchStatus as text) is null or pp.match_status = cast(:matchStatus as text))
        order by pp.created_at desc, pp.id desc
        """,
        countQuery = """
        select count(*)
        """ + CONTEXT + INVOICE + """
        join payment_proofs pp on pp.invoice_id = i.id and pp.host_id = c.host_id
        where pp.host_id = :hostId
          and pp.status = 'PENDING_HOST_APPROVAL'
          and (cast(:buildingId as uuid) is null or b.id = cast(:buildingId as uuid))
          and (cast(:roomId as uuid) is null or r.id = cast(:roomId as uuid))
          and (cast(:matchStatus as text) is null or pp.match_status = cast(:matchStatus as text))
        """,
        nativeQuery = true)
    Page<PendingProofRow> findPendingProofs(
            @Param("hostId") UUID hostId,
            @Param("buildingId") UUID buildingId,
            @Param("roomId") UUID roomId,
            @Param("matchStatus") String matchStatus,
            Pageable pageable
    );

    @Query(value = """
        select i.lifecycle,
               i.number,
               i.due_date as "dueDate",
               r.id as "roomId",
               r.code as "roomCode",
               b.id as "buildingId",
               b.name as "buildingName",
               a.id as "areaId",
               customer.id as "customerId",
               customer.full_name as "customerName",
               cast(i.issued_snapshot->>'total' as bigint) as total,
               pay.paid,
               policy.allow_transfer as "allowTransfer",
               source.id as "bankDefaultId"
        """ + CONTEXT + INVOICE + BALANCE + """
        left join room_payment_policies policy on policy.room_id = r.id and policy.host_id = c.host_id
        left join funding_sources source on source.id = policy.bank_default_id
            and source.host_id = c.host_id and source.type = 'BANK' and source.active
        where i.id = :invoiceId and c.host_id = :hostId
        """, nativeQuery = true)
    Optional<ApprovalInvoiceContext> findInvoiceContext(@Param("invoiceId") UUID invoiceId, @Param("hostId") UUID hostId);

    @Query("""
        select count(p) from FundingPayment p
        where p.invoiceId = :invoiceId and p.hostId = :hostId and p.status = 'CONFIRMED'
        """)
    long countConfirmedPayments(@Param("invoiceId") UUID invoiceId, @Param("hostId") UUID hostId);
}
