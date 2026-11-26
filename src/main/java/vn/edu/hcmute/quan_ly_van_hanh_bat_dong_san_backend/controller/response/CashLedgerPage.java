package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CashLedgerPage(List<Entry> items, int page, int size, long totalElements,
                             @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
                             java.math.BigDecimal totalContribution) {
    public CashLedgerPage(List<Entry> items, int page, int size, long totalElements) {
        this(items, page, size, totalElements, null);
    }

    public record Entry(UUID id, UUID sourceId, long amount, String direction, String origin, String category,
                        Instant occurredAt, Instant recordedAt, Instant confirmedAt, UUID confirmedBy,
                        String method, UUID areaId, UUID buildingId, UUID roomId, UUID transferId,
                        UUID adjustsId, String correctionKind, UUID depositId, UUID settlementId, UUID paymentId,
                        String note, List<UUID> adjustments, String reportDirection, long reportAmount,
                        String confirmationStatus) {}
}

