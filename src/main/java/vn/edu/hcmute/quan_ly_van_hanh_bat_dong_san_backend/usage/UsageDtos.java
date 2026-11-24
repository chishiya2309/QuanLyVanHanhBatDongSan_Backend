package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.usage;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class UsageDtos {

    public record QuantityServiceItem(
        UUID roomServiceId,
        String serviceName,
        String unit,
        BigDecimal defaultQuantity,
        boolean isRecorded,
        BigDecimal recordedQuantity
    ) {}

    public record CustomServiceItem(
        UUID roomServiceId,
        String serviceName,
        String unit,
        boolean isRecorded,
        Long recordedAmount
    ) {}

    public record ServiceUsageItem(
        UUID id,
        UUID periodId,
        UUID roomServiceId,
        String serviceName,
        String method,
        BigDecimal quantity,
        Long manualAmount,
        Instant recordedAt
    ) {}

    public record AdjustmentItem(
        UUID id,
        UUID periodId,
        String type,
        String description,
        Long amount,
        Instant recordedAt
    ) {}

    public record UsageContext(
        UUID periodId,
        UUID roomId,
        String roomCode,
        UUID buildingId,
        String buildingName,
        LocalDate fromDate,
        LocalDate toDate,
        LocalDate cycleStart,
        LocalDate cycleEnd,
        String periodStatus,
        String invoiceStatus,
        boolean canRecord,
        String concurrencyVersion,
        List<QuantityServiceItem> quantityServices,
        List<CustomServiceItem> customServices,
        List<ServiceUsageItem> existingUsages,
        List<AdjustmentItem> existingAdjustments
    ) {}

    public record SavedUsageResponse(
        UUID id,
        UUID periodId,
        UUID roomServiceId,
        String serviceName,
        BigDecimal quantity,
        Long manualAmount,
        Instant recordedAt
    ) {}

    public record SavedAdjustmentResponse(
        UUID id,
        UUID periodId,
        String type,
        String description,
        Long amount,
        Instant recordedAt
    ) {}

    private UsageDtos() {}
}
