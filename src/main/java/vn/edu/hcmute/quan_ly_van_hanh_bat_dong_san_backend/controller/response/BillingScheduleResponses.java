package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class BillingScheduleResponses {

    private BillingScheduleResponses() {
    }

    public enum BillingScheduleStatus {
        CHUA_DEN_KY,
        SAP_DEN_KY,
        DEN_KY,
        QUA_HAN,
        DA_CO_BAN_NHAP,
        DA_PHAT_HANH
    }

    public enum BillingScheduleActionType {
        CREATE_INVOICE,
        OPEN_DRAFT,
        VIEW_INVOICE,
        DISABLED
    }

    public record BillingScheduleOverviewResponse(
            BillingScheduleSummaryResponse summary,
            List<BillingScheduleItemResponse> items,
            String emptyStateMessage
    ) {
    }

    public record BillingScheduleSummaryResponse(
            long overdueCount,
            long dueCount,
            long upcomingCount,
            long draftCount,
            long issuedCount,
            long totalActiveContracts
    ) {
    }

    public record CycleSegmentResponse(
            UUID roomId,
            String roomName,
            LocalDate segmentStart,
            LocalDate segmentEnd,
            long actualDays
    ) {
    }

    public record BillingScheduleItemResponse(
            UUID contractId,
            UUID roomId,
            String roomName,
            UUID propertyId,
            String propertyName,
            String representativeTenantName,
            Integer billingCycleMonths,
            Integer anchorDay,
            LocalDate cycleStart,
            LocalDate cycleEnd,
            LocalDate expectedClosingDate,
            BillingScheduleStatus status,
            long overdueDays,
            BillingScheduleActionType actionType,
            UUID existingInvoiceId,
            boolean hasRoomTransferInCycle,
            List<CycleSegmentResponse> cycleSegments,
            boolean dataValid,
            String warningMessage
    ) {
    }
}
