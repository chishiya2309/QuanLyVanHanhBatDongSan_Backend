package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public interface NotificationService {
    enum PaymentMethodType {
        CASH,
        BANK_TRANSFER
    }

    record PaymentReminderSummary(
        LocalDate referenceDate,
        int scannedInvoices,
        int paymentDueCreated,
        int overdueCreated,
        int skippedDuplicate,
        int skippedNoContact
    ) {}

    record PaymentConfirmedEvent(
        UUID paymentId,
        UUID invoiceId,
        UUID hostId,
        UUID customerId,
        String invoiceNumber,
        String roomCode,
        String buildingName,
        BigDecimal amount,
        PaymentMethodType method,
        Instant paidAt,
        BigDecimal paidAmount,
        BigDecimal remaining,
        InvoicePaymentStatus paymentStatus,
        LocalDate dueDate
    ) {}

    record ContractExpirySummary(
        LocalDate referenceDate,
        int scannedContracts,
        int created,
        int skippedDisabledHost,
        int skippedDuplicate,
        int skippedNoContact
    ) {}

    record BillingDueSummary(
        LocalDate referenceDate,
        int scannedContracts,
        int createdNewBilling,
        int createdDraftReview,
        int skippedIssued,
        int skippedDisabledHost,
        int skippedDuplicate,
        int skippedNoContact
    ) {}

    PaymentReminderSummary schedulePaymentReminders(LocalDate referenceDate);

    ContractExpirySummary scheduleContractExpiryReminders(LocalDate referenceDate);

    BillingDueSummary scheduleBillingDueReminders(LocalDate at);

    UUID notifyPaymentConfirmed(PaymentConfirmedEvent event);
}
