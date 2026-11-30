package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore.BALANCE;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore.CONTEXT;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore.INVOICE;

public interface CashPaymentRepository extends Repository<Payment, UUID> {
    interface InvoiceContext {
        String getLifecycle();
        String getNumber();
        LocalDate getDueDate();
        UUID getRoomId();
        String getRoomCode();
        UUID getBuildingId();
        String getBuildingName();
        UUID getAreaId();
        UUID getCustomerId();
        Long getTotal();
        BigDecimal getPaid();
        Boolean getAllowCash();
        UUID getDefaultSourceId();
    }

    @Query(value = """
        select i.lifecycle, i.number, i.due_date as "dueDate", r.id as "roomId", r.code as "roomCode",
               b.id as "buildingId", b.name as "buildingName", a.id as "areaId", customer.id as "customerId",
               cast(i.issued_snapshot->>'total' as bigint) as total, pay.paid,
               policy.allow_cash as "allowCash", source.id as "defaultSourceId"
        """ + CONTEXT + INVOICE + BALANCE + """
        left join room_payment_policies policy on policy.room_id=r.id and policy.host_id=c.host_id
        left join funding_sources source on source.id=policy.cash_default_id
            and source.host_id=c.host_id and source.type='CASH' and source.active
        where i.id=:id and c.host_id=:host
        """, nativeQuery = true)
    Optional<InvoiceContext> findInvoice(@Param("id") UUID id, @Param("host") UUID host);

    @Query(value = "select exists(select 1 from invoices where id=:id)", nativeQuery = true)
    boolean invoiceExists(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from FundingPayment p where p.id = :id")
    Optional<Payment> lockById(@Param("id") UUID id);
}
