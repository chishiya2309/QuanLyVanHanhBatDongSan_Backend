package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class InvoiceDispatchResponses {
    private InvoiceDispatchResponses() {}

    public record ChannelOption(
        boolean available,
        boolean defaultSelected,
        String destination,
        String disabledReason
    ) {}

    public record ChannelOptions(
        ChannelOption inApp,
        ChannelOption email
    ) {}

    public record CostSummaryLine(
        String name,
        BigDecimal quantity,
        BigDecimal unitPrice,
        Long amount
    ) {}

    public record SendInvoicePreviewResponse(
        UUID invoiceId,
        String invoiceNumber,
        String roomCode,
        String buildingName,
        UUID customerId,
        String customerName,
        String customerPhone,
        String customerEmail,
        LocalDate billingPeriodFrom,
        LocalDate billingPeriodTo,
        LocalDate dueDate,
        long totalAmount,
        long paidAmount,
        long remainingAmount,
        List<CostSummaryLine> costSummary,
        ChannelOptions channels,
        String defaultTitle,
        int maxCustomMessageLength,
        boolean paidResendWarningRequired,
        String paidResendWarningMessage,
        boolean cooldownActive,
        long cooldownRemainingSeconds,
        Instant lastSentAt
    ) {}

    public record SendInvoiceDispatchResponse(
        UUID dispatchId,
        UUID invoiceId,
        List<String> selectedChannels,
        String status,
        boolean paidResend,
        Instant createdAt,
        String message
    ) {}

    public record BatchEligibleItem(
        UUID invoiceId,
        String invoiceNumber,
        String roomCode,
        String buildingName,
        String customerName,
        long remainingAmount,
        List<String> availableChannels,
        boolean paidInvoice
    ) {}

    public record BatchSkippedItem(
        UUID invoiceId,
        String invoiceNumber,
        String roomCode,
        String reasonCode,
        String reasonMessage
    ) {}

    public record BatchSendPreviewResponse(
        int totalRequested,
        int eligibleCount,
        int skippedCount,
        int maxCustomMessageLength,
        List<BatchEligibleItem> eligibleItems,
        List<BatchSkippedItem> skippedItems
    ) {}

    public record BatchSendItemResult(
        UUID invoiceId,
        String invoiceNumber,
        boolean queued,
        UUID dispatchId,
        List<String> channelsQueued,
        String skipReasonCode,
        String skipReasonMessage
    ) {}

    public record BatchSendResultResponse(
        int totalRequested,
        int queuedCount,
        int skippedCount,
        List<BatchSendItemResult> results
    ) {}

    public record InvoiceDispatchHistoryItemResponse(
        UUID dispatchId,
        Instant sentAt,
        UUID sentByAccountId,
        String sentByName,
        List<String> selectedChannels,
        String customMessage,
        boolean paidResend,
        String status,
        Map<String, String> channelStates,
        int attemptCount,
        String lastError,
        Instant updatedAt
    ) {}
}
