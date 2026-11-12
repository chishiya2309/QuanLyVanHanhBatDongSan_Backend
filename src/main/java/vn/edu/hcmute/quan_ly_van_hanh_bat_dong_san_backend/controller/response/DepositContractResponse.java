package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DepositContract;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.DepositStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ContractParties;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DepositContractResponse {
    private UUID id;
    private String contractNumber;
    private DepositStatus status;
    private UUID customerId;
    private String customerName;
    private String customerPhone;
    private UUID roomId;
    private String roomCode;
    private String roomName;
    private String buildingName;
    private Integer floorLevel;
    private BigDecimal amountRequired;
    private LocalDate reservedFrom;
    private LocalDate moveInDate;
    private String note;
    private ContractParties partySnapshot;
    private Instant cancelledAt;
    private String cancelReason;
    private UUID convertedToRentalId;
    private String convertedToRentalNumber;
    private Instant createdAt;
    private Instant updatedAt;

    public static DepositContractResponse from(DepositContract dc) {
        return from(dc, null, null);
    }

    public static DepositContractResponse from(DepositContract dc, UUID convertedToRentalId, String convertedToRentalNumber) {
        var room = dc.getRoom();
        var floor = room != null ? room.getFloor() : null;
        var building = floor != null ? floor.getBuilding() : null;
        var customer = dc.getCustomer();

        return DepositContractResponse.builder()
                .id(dc.getId())
                .contractNumber(dc.getContractNumber())
                .status(dc.getStatus())
                .customerId(customer != null ? customer.getId() : null)
                .customerName(customer != null ? customer.getFullName() : null)
                .customerPhone(customer != null ? customer.getPhone() : null)
                .roomId(room != null ? room.getId() : null)
                .roomCode(room != null ? room.getCode() : null)
                .roomName(room != null ? room.getName() : null)
                .buildingName(building != null ? building.getName() : null)
                .floorLevel(floor != null ? floor.getLevel() : null)
                .amountRequired(dc.getAmountRequired())
                .reservedFrom(dc.getReservedFrom())
                .moveInDate(dc.getMoveInDate())
                .note(dc.getNote())
                .partySnapshot(dc.getPartySnapshot())
                .cancelledAt(dc.getCancelledAt())
                .cancelReason(dc.getCancelReason())
                .convertedToRentalId(convertedToRentalId)
                .convertedToRentalNumber(convertedToRentalNumber)
                .createdAt(dc.getCreatedAt())
                .updatedAt(dc.getUpdatedAt())
                .build();
    }
}

