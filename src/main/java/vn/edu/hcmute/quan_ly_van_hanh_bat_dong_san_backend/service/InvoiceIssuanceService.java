package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.InvoicePaymentStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.PaymentInstructions;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface InvoiceIssuanceService {
    enum ConfirmedPaymentMode { POLICY_DEFAULT, CASH_ONLY_OVERRIDE }
    enum BatchCategory { ELIGIBLE, NEEDS_CONFIRMATION, INELIGIBLE, ALREADY_ISSUED }
    enum BatchItemOutcome { ISSUED, ALREADY_ISSUED, SKIPPED, FAILED }

    UUID draft(UUID periodId);

    default void issue(UUID invoiceId, LocalDate dueDate) {
        issue(invoiceId, dueDate, false);
    }

    void issue(UUID invoiceId, LocalDate dueDate, boolean confirmPastDue);

    IssuanceResult issue(UUID invoiceId, IssueCommand command);

    IssuanceReview getIssuanceReview(UUID invoiceId);

    IssuanceResult getIssuanceStatus(UUID invoiceId);

    BatchIssuanceReview previewBatchIssue(List<UUID> invoiceIds);

    BatchIssuanceResult issueBatch(BatchIssueCommand command);

    record Line(String name, BigDecimal quantity, BigDecimal unitPrice, Long amount, Object basis) {}

    record HostSummary(UUID hostId, String businessName, String businessEmail, String businessPhone) {}

    record CustomerSummary(UUID customerId, String fullName, String phone, String email) {}

    record BuildingSummary(UUID buildingId, String name, String address) {}

    record RoomSummary(UUID roomId, String code, String name) {}

    record ContractSummary(UUID contractId, String contractNumber, String rentalStatus,
                           LocalDate startDate, LocalDate endDate, Integer paymentTermDays) {}

    record PeriodSummary(UUID periodId, UUID tenancyId, LocalDate fromDate, LocalDate toDate,
                         LocalDate cycleStart, LocalDate cycleEnd, String status) {}

    record CalculationMeta(String status, String sourceFingerprint, Map<String, String> sourceVersions,
                           boolean rentWaived) {}

    record Warning(String code, String message, boolean confirmationRequired) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Snapshot(
        long total,
        List<Line> lines,
        PaymentInstructions instructions,
        String bankBin,
        String roomCode,
        String buildingName,
        UUID invoiceId,
        String invoiceNumber,
        Instant issuedAt,
        UUID issuedBy,
        LocalDate dueDate,
        Long subtotal,
        Long surchargeTotal,
        Long discountTotal,
        Boolean rentWaived,
        HostSummary host,
        CustomerSummary customer,
        BuildingSummary building,
        RoomSummary room,
        ContractSummary contract,
        PeriodSummary period,
        CalculationMeta calculationMeta,
        String confirmedPaymentMode,
        Boolean pastDueConfirmed,
        String pastDueReason
    ) {
        public Snapshot(long total, List<Line> lines, PaymentInstructions instructions, String bankBin,
                        String roomCode, String buildingName) {
            this(total, lines, instructions, bankBin, roomCode, buildingName,
                null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null);
        }
    }

    record IssuanceReview(
        UUID invoiceId,
        String lifecycle,
        String projectedNumber,
        long version,
        String sourceFingerprint,
        boolean canIssue,
        boolean requiresConfirmation,
        String blockingMessage,
        HostSummary host,
        BuildingSummary building,
        RoomSummary room,
        ContractSummary contract,
        CustomerSummary customer,
        PeriodSummary period,
        List<InvoiceDraftService.Line> lines,
        List<InvoiceDraftService.Issue> blockingIssues,
        Long subtotalBeforeDiscounts,
        Long surchargeTotal,
        Long discountTotal,
        boolean rentWaived,
        Long total,
        long paidAmount,
        Long expectedRemaining,
        LocalDate dueDate,
        boolean pastDue,
        boolean pastDueConfirmed,
        PaymentInstructions paymentInstructions,
        boolean transferUnavailable,
        boolean canConfirmCashOnly,
        List<Warning> warnings,
        boolean defaultSendNotification,
        List<String> availableNotificationChannels,
        String immutabilityNotice
    ) {}

    record IssueCommand(
        LocalDate dueDate,
        boolean confirmPastDue,
        Long version,
        String sourceFingerprint,
        String pastDueReason,
        Boolean sendNotification,
        ConfirmedPaymentMode confirmedPaymentMode,
        String idempotencyKey
    ) {}

    record IssuanceResult(
        UUID invoiceId,
        UUID periodId,
        String invoiceNumber,
        String paymentReference,
        String lifecycle,
        long version,
        Instant issuedAt,
        UUID issuedBy,
        LocalDate dueDate,
        long total,
        long paidAmount,
        long remaining,
        InvoicePaymentStatus paymentStatus,
        boolean pastDueConfirmed,
        String pastDueReason,
        ConfirmedPaymentMode confirmedPaymentMode,
        boolean alreadyIssued,
        boolean replayed,
        boolean notificationRequested,
        String notificationStatus,
        UUID notificationOutboxId,
        String message
    ) {}

    record BatchIssuancePreviewItem(
        UUID invoiceId,
        UUID periodId,
        String invoiceNumber,
        String roomCode,
        String buildingName,
        String customerName,
        LocalDate fromDate,
        LocalDate toDate,
        LocalDate dueDate,
        Long total,
        long paidAmount,
        Long expectedRemaining,
        BatchCategory category,
        boolean pastDue,
        boolean transferUnavailable,
        boolean canConfirmCashOnly,
        Long version,
        String sourceFingerprint,
        String message,
        List<Warning> warnings,
        List<InvoiceDraftService.Issue> blockingIssues
    ) {}

    record BatchIssuanceReview(
        int totalSelected,
        Map<BatchCategory, Long> counts,
        long totalEligibleAmount,
        long totalExpectedRemaining,
        boolean defaultSendNotification,
        List<BatchIssuancePreviewItem> items
    ) {}

    record BatchIssueItemCommand(
        UUID invoiceId,
        LocalDate dueDate,
        Boolean confirmPastDue,
        Long version,
        String sourceFingerprint,
        String pastDueReason,
        ConfirmedPaymentMode confirmedPaymentMode
    ) {}

    record BatchIssueCommand(
        List<UUID> invoiceIds,
        boolean confirmPastDue,
        String pastDueReason,
        Boolean sendNotification,
        ConfirmedPaymentMode confirmedPaymentMode,
        List<BatchIssueItemCommand> items,
        String idempotencyKey
    ) {}

    record BatchIssuanceItemResult(
        UUID invoiceId,
        UUID periodId,
        String invoiceNumber,
        String paymentReference,
        BatchItemOutcome outcome,
        Long total,
        Long remaining,
        InvoicePaymentStatus paymentStatus,
        String notificationStatus,
        String reasonCode,
        String message
    ) {}

    record BatchIssuanceResult(
        int totalRequested,
        Map<BatchItemOutcome, Long> counts,
        long totalIssuedAmount,
        List<BatchIssuanceItemResult> items
    ) {}
}
