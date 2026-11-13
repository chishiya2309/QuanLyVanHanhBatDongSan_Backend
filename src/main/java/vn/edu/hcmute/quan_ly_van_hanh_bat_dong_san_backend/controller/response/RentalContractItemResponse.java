package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalContract;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RentalContractItemResponse {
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
    private Instant createdAt;

    public static RentalContractItemResponse from(RentalContract rc) {
        if (rc == null) return null;
        var customer = rc.getCustomer();
        var tenancies = rc.getTenancies();
        var currentTenancy = (tenancies != null && !tenancies.isEmpty()) ? tenancies.get(tenancies.size() - 1) : null;
        var room = currentTenancy != null ? currentTenancy.getRoom() : null;
        var floor = room != null ? room.getFloor() : null;
        var building = floor != null ? floor.getBuilding() : null;

        return RentalContractItemResponse.builder()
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
                .createdAt(rc.getCreatedAt())
                .build();
    }
}

