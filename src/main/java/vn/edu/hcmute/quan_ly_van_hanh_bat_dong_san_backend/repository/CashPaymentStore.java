package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashPaymentRepository.InvoiceContext;

import java.sql.SQLException;
import java.util.UUID;

import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore.CONTEXT;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.InvoiceStore.INVOICE;

@Repository
@RequiredArgsConstructor
public class CashPaymentStore {
    private final EntityManager entities;
    private final CashPaymentRepository payments;

    public InvoiceContext invoice(UUID id, UUID host) {
        return payments.findInvoice(id, host).orElseThrow(() -> payments.invoiceExists(id)
            ? new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền truy cập vào hóa đơn này.")
            : new ResponseStatusException(HttpStatus.NOT_FOUND, "Hóa đơn không tồn tại hoặc chưa được phát hành."));
    }

    public boolean lockInvoice(UUID invoice, UUID host) {
        try {
            entities.createNativeQuery("select i.id " + CONTEXT + INVOICE
                + " where i.id=?1 and c.host_id=?2 for no key update of i nowait")
                .setParameter(1, invoice).setParameter(2, host).getResultList();
            return true;
        } catch (PersistenceException failure) {
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                if (cause instanceof SQLException sql && "55P03".equals(sql.getSQLState())) return false;
            }
            throw failure;
        }
    }

    public void lockRoom(UUID room) {
        entities.createNativeQuery("select id from rooms where id=?1 for share").setParameter(1, room).getResultList();
    }

    public boolean reserve(UUID host, String key, UUID invoice, String body) {
        return entities.createNativeQuery("""
            insert into cash_payment_requests(host_id,request_key,invoice_id,request_body)
            values (?1,?2,?3,cast(?4 as jsonb)) on conflict(host_id,request_key) do nothing
            """).setParameter(1, host).setParameter(2, key).setParameter(3, invoice).setParameter(4, body)
            .executeUpdate() != 0;
    }

    public String replay(UUID host, String key, UUID invoice, String body) {
        var rows = entities.createNativeQuery("""
            select cast(result as text) from cash_payment_requests
            where host_id=?1 and request_key=?2 and invoice_id=?3 and request_body=cast(?4 as jsonb)
            """, String.class).setParameter(1, host).setParameter(2, key).setParameter(3, invoice).setParameter(4, body)
            .getResultList();
        return rows.isEmpty() ? null : (String) rows.getFirst();
    }

    public void saveResult(UUID host, String key, String result) {
        entities.createNativeQuery("""
            update cash_payment_requests set result=cast(?1 as jsonb) where host_id=?2 and request_key=?3
            """).setParameter(1, result).setParameter(2, host).setParameter(3, key).executeUpdate();
    }
}
