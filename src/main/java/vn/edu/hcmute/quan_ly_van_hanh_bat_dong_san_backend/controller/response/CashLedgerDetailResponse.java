package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CashLedgerDetailResponse(
        UUID id,
        String voucherCode,
        Instant occurredAt,
        Instant recordedAt,
        Instant confirmedAt,
        UUID confirmedBy,
        String direction,
        long amount,
        String method,
        String categoryCode,
        String categoryName,
        UUID sourceId,
        String sourceName,
        String sourceType,
        String scopeLabel,
        UUID areaId,
        String areaName,
        UUID buildingId,
        String buildingName,
        UUID roomId,
        String roomCode,
        boolean affectsProfit,
        String origin,
        String note,
        String profitWarning,
        UUID invoiceId,
        String invoiceNumber,
        UUID depositId,
        UUID settlementId,
        boolean isReversal,
        boolean isReversed,
        String reversalReason,
        UUID originalEntryId,
        UUID reversalEntryId,
        UUID transferId,
        UUID fromSourceId,
        String fromSourceName,
        UUID toSourceId,
        String toSourceName,
        List<AttachmentItem> attachments
) {
    public record AttachmentItem(
            UUID id,
            String fileName,
            String contentType,
            long fileSize,
            String previewUrl,
            String downloadUrl
    ) {}
}
