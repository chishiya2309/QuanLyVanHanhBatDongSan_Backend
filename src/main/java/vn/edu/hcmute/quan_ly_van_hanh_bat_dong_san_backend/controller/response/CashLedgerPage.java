package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CashLedgerPage(
        List<Entry> items,
        int page,
        int size,
        long totalElements,
        @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal totalContribution,
        @JsonInclude(JsonInclude.Include.NON_NULL) CashLedgerSummary summary,
        @JsonInclude(JsonInclude.Include.NON_NULL) String emptyState,
        @JsonInclude(JsonInclude.Include.NON_NULL) String emptyMessage
) {
    public CashLedgerPage(List<Entry> items, int page, int size, long totalElements) {
        this(items, page, size, totalElements, null, null, null, null);
    }

    public CashLedgerPage(List<Entry> items, int page, int size, long totalElements, BigDecimal totalContribution) {
        this(items, page, size, totalElements, totalContribution, null, null, null);
    }

    public record Entry(
            UUID id,
            UUID sourceId,
            long amount,
            String direction,
            String origin,
            String category,
            Instant occurredAt,
            Instant recordedAt,
            Instant confirmedAt,
            UUID confirmedBy,
            String method,
            UUID areaId,
            UUID buildingId,
            UUID roomId,
            UUID transferId,
            UUID adjustsId,
            String correctionKind,
            UUID depositId,
            UUID settlementId,
            UUID paymentId,
            String note,
            List<UUID> adjustments,
            String reportDirection,
            long reportAmount,
            String confirmationStatus,
            String voucherCode,
            String categoryName,
            String sourceName,
            String sourceType,
            String scopeLabel,
            String areaName,
            String buildingName,
            String roomCode,
            boolean affectsProfit,
            boolean isReversal,
            boolean isReversed,
            boolean hasAttachments,
            long attachmentCount
    ) {
        public Entry(UUID id, UUID sourceId, long amount, String direction, String origin, String category,
                     Instant occurredAt, Instant recordedAt, Instant confirmedAt, UUID confirmedBy,
                     String method, UUID areaId, UUID buildingId, UUID roomId, UUID transferId,
                     UUID adjustsId, String correctionKind, UUID depositId, UUID settlementId, UUID paymentId,
                     String note, List<UUID> adjustments, String reportDirection, long reportAmount,
                     String confirmationStatus) {
            this(id, sourceId, amount, direction, origin, category, occurredAt, recordedAt, confirmedAt, confirmedBy,
                    method, areaId, buildingId, roomId, transferId, adjustsId, correctionKind, depositId, settlementId,
                    paymentId, note, adjustments, reportDirection, reportAmount, confirmationStatus,
                    null, null, null, null, null, null, null, null,
                    false, "REVERSAL".equals(correctionKind), false, false, 0L);
        }
    }
}
