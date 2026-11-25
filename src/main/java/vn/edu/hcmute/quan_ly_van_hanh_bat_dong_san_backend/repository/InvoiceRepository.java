package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.meter.MeterEntities.Invoice;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore.CONTEXT;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore.INVOICE;

public interface InvoiceRepository extends Repository<Invoice, UUID> {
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
}
