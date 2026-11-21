package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceCashLedger;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Payment;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InvoiceCashLedgerImpl implements InvoiceCashLedger {
    private final EntityManager entities;


    @Transactional(propagation = Propagation.MANDATORY)
    @Override
    public UUID record(UUID paymentId, Scope scope, String note, Instant recordedAt) {
        Payment payment = entities.find(Payment.class, paymentId, LockModeType.PESSIMISTIC_WRITE);
        if (payment == null || !"CONFIRMED".equals(payment.getStatus())) {
            throw new IllegalArgumentException("UC58 requires a confirmed Payment");
        }
        var existing = entities.createQuery("""
            select e.id from FundingCashEntry e where e.payment.id=:payment
            """, UUID.class).setParameter("payment", paymentId).getResultList();
        if (!existing.isEmpty()) return existing.getFirst();

        var entry = new CashEntry(payment, scope.areaId(), scope.buildingId(), scope.roomId(), note, recordedAt);
        entities.persist(entry);
        return entry.getId();
    }
}
