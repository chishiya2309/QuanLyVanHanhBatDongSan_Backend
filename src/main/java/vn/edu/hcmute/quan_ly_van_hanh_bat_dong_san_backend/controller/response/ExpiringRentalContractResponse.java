package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalContract;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExpiringRentalContractResponse {
    private UUID id;
    private String contractNumber;
    private RentalStatus status;
    private UUID customerId;
    private String customerName;
    private String customerPhone;
    private UUID roomId;
    private String roomCode;
    private String roomName;
    private String buildingName;
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal currentRent;
    private BigDecimal depositRequired;
    private Integer cycleMonths;
    private Integer billingAnchor;
    private long daysRemaining;
    private String urgencyLevel; // CRITICAL (<= 7 days), WARNING (<= 15 days), INFO (<= 30 days)
    private Instant createdAt;

    public static ExpiringRentalContractResponse from(RentalContract rc, LocalDate today) {
        if (rc == null) return null;
        var customer = rc.getCustomer();
        var tenancies = rc.getTenancies();
        var currentTenancy = (tenancies != null && !tenancies.isEmpty()) ? tenancies.get(tenancies.size() - 1) : null;
        var room = currentTenancy != null ? currentTenancy.getRoom() : null;
        var floor = room != null ? room.getFloor() : null;
        var building = floor != null ? floor.getBuilding() : null;

        long daysRemaining = 0;
        if (rc.getEndDate() != null && today != null) {
            daysRemaining = ChronoUnit.DAYS.between(today, rc.getEndDate());
        }

        String urgencyLevel = "INFO";
        if (daysRemaining <= 7) {
            urgencyLevel = "CRITICAL";
        } else if (daysRemaining <= 15) {
            urgencyLevel = "WARNING";
        }

        return ExpiringRentalContractResponse.builder()
                .id(rc.getId())
                .contractNumber(rc.getContractNumber())
                .status(rc.getStatus())
                .customerId(customer != null ? customer.getId() : null)
                .customerName(customer != null ? customer.getFullName() : null)
                .customerPhone(customer != null ? customer.getPhone() : null)
                .roomId(room != null ? room.getId() : null)
                .roomCode(room != null ? room.getCode() : null)
                .roomName(room != null ? room.getName() : null)
                .buildingName(building != null ? building.getName() : null)
                .startDate(rc.getStartDate())
                .endDate(rc.getEndDate())
                .currentRent(currentTenancy != null ? currentTenancy.getRent() : null)
                .depositRequired(rc.getDepositRequired())
                .cycleMonths(rc.getCycleMonths())
                .billingAnchor(rc.getBillingAnchor())
                .daysRemaining(daysRemaining)
                .urgencyLevel(urgencyLevel)
                .createdAt(rc.getCreatedAt())
                .build();
    }
}

