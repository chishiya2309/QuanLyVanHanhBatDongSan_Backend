package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.FundingType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.exception.CashPaymentFailure;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.CashEntry;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.FundingSource;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Payment;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashEntryJpaRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.CashPaymentRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.repository.FundingSourceRepository;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service.InvoiceCashLedger;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class InvoiceCashLedgerImpl implements InvoiceCashLedger {
    private static final String STATUS_CONFIRMED = "CONFIRMED";
    private static final String METHOD_CASH = "CASH";
    private static final String METHOD_BANK_TRANSFER = "BANK_TRANSFER";
    private static final String METHOD_BANK = "BANK";

    private final CashPaymentRepository cashPaymentRepository;
    private final CashEntryJpaRepository cashEntryJpaRepository;
    private final FundingSourceRepository fundingSourceRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    @Override
    public UUID record(UUID paymentId, Scope scope, String note, Instant recordedAt) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("UC58 requires an active atomic transaction");
        }
        if (paymentId == null || recordedAt == null) {
            throw new IllegalArgumentException("UC58 requires paymentId and recordedAt");
        }

        Payment payment = cashPaymentRepository.lockById(paymentId)
                .orElseThrow(() -> new IllegalArgumentException("UC58 requires an existing Payment"));
        validateConfirmedPayment(payment);

        // 3b: Idempotency check — return existing 1-1 CashEntry if already recorded
        var existing = cashEntryJpaRepository.findByPayment_Id(paymentId);
        if (existing.isPresent()) {
            return existing.get().getId();
        }

        // E1a & 1a: Lock and validate active FundingSource matching payment method
        validateActiveFundingSource(payment);

        // 4 & 3a: Capture immutable property scope (roomId may be null for common service invoices)
        Scope effectiveScope = scope != null ? scope : new Scope(null, null, null);
        CashEntry entry = new CashEntry(
                payment,
                effectiveScope.areaId(),
                effectiveScope.buildingId(),
                effectiveScope.roomId(),
                note,
                recordedAt
        );
        return cashEntryJpaRepository.save(entry).getId();
    }

    private void validateConfirmedPayment(Payment payment) {
        if (!STATUS_CONFIRMED.equals(payment.getStatus())) {
            throw new IllegalArgumentException("UC58 requires a confirmed Payment");
        }
        if (payment.getAmount() <= 0) {
            throw new IllegalArgumentException("UC58 requires a positive Payment amount");
        }
        String method = payment.getMethod();
        if (!METHOD_CASH.equals(method) && !METHOD_BANK_TRANSFER.equals(method) && !METHOD_BANK.equals(method)) {
            throw new IllegalArgumentException("UC58 unsupported payment method: " + method);
        }
    }

    private void validateActiveFundingSource(Payment payment) {
        if (payment.getSource() == null || payment.getSource().getId() == null) {
            log.error("UC58 failed: payment {} has no funding source", payment.getId());
            throw new CashPaymentFailure(HttpStatus.CONFLICT, "CASH_PAYMENT_SOURCE_INACTIVE",
                    "Nguồn tiền nhận không khả dụng hoặc đã ngừng hoạt động.");
        }
        FundingSource source = fundingSourceRepository.lock(payment.getHostId(), payment.getSource().getId())
                .orElseThrow(() -> {
                    log.error("UC58 failed: funding source {} not found for host {}",
                            payment.getSource().getId(), payment.getHostId());
                    return new CashPaymentFailure(HttpStatus.CONFLICT, "CASH_PAYMENT_SOURCE_INACTIVE",
                            "Nguồn tiền nhận không khả dụng hoặc đã ngừng hoạt động.");
                });
        if (!source.isActive()) {
            log.error("UC58 failed: funding source {} is inactive for payment {}", source.getId(), payment.getId());
            throw new CashPaymentFailure(HttpStatus.CONFLICT, "CASH_PAYMENT_SOURCE_INACTIVE",
                    "Nguồn tiền nhận đang ngừng hoạt động. Vui lòng chọn nguồn tiền khác.");
        }
        FundingType expectedType = METHOD_CASH.equals(payment.getMethod()) ? FundingType.CASH : FundingType.BANK;
        if (source.getType() != expectedType) {
            throw new IllegalArgumentException("UC58 funding source type mismatch for payment method " + payment.getMethod());
        }
    }
}
