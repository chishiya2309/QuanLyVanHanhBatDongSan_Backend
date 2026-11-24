package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ExpiringLeaseReport(LocalDate asOfDate, Instant generatedAt, AppliedFilter filter, Kpi kpi,
                                  List<Group> expiryGroups, Page page, List<Warning> warnings) {
    public enum Bucket {
        OVERDUE, DAYS_0_TO_7, DAYS_8_TO_30, OVER_30
    }

    public record AppliedFilter(UUID areaId, UUID buildingId, LocalDate fromDate, LocalDate toDate,
                                boolean includesEarlierOverdue, String sort) {}

    public record Kpi(int expiringContracts, int expiringRooms, int overdueContracts) {}

    public record Group(Bucket bucket, int total, List<LeaseView> items) {}

    public record Page(int page, int size, int totalElements, int totalPages) {}

    public record Warning(String code, UUID contractId, UUID roomId) {}

    public record LeaseView(UUID contractId, String contractNumber, UUID roomId, String roomCode,
                            String buildingName, String customerName, String customerPhone,
                            LocalDate effectiveEndDate, long daysRemaining, String handoverStatus,
                            BigDecimal depositRequired, BigDecimal depositHeld) {}
}
