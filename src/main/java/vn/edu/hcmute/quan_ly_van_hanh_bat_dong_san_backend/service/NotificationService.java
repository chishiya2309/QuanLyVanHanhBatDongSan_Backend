package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface NotificationService {
    enum PaymentMethodType {
        CASH,
        BANK_TRANSFER
    }

    enum RecipientTargetType {
        CUSTOMER,
        ROOM,
        BUILDING,
        ALL_CUSTOMERS
    }

    record RecipientTarget(RecipientTargetType targetType, UUID targetId) {}

    record RecipientSummary(
        UUID customerId,
        String fullName,
        String email,
        boolean hasInApp,
        boolean hasEmail
    ) {}

    record ManualNotificationPreviewResult(
        int uniqueRecipientCount,
        int skippedNoContactCount,
        List<RecipientSummary> recipients
    ) {}

    record ManualNotificationSendResult(
        UUID notificationId,
        int recipientCount,
        int skippedNoContactCount,
        Instant createdAt
    ) {}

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

    record PaymentProofRejectedEvent(
        UUID proofId,
        UUID invoiceId,
        UUID hostId,
        UUID customerId,
        String invoiceNumber,
        String roomCode,
        String buildingName,
        String reason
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

    ManualNotificationPreviewResult previewManual(UUID hostId, RecipientTarget target);

    ManualNotificationSendResult manual(UUID hostId, RecipientTarget target, String title, String body);

    UUID notifyPaymentConfirmed(PaymentConfirmedEvent event);

    UUID notifyPaymentProofRejected(PaymentProofRejectedEvent event);
}
