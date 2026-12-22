package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalContract;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.dto.ContractParties;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RentalContractResponse {
    private UUID id;
    private String contractNumber;
    private RentalStatus status;
    private UUID customerId;
    private String customerName;
    private String customerPhone;
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal depositRequired;
    private BigDecimal depositHeld;
    private Integer cycleMonths;
    private Integer billingAnchor;
    private String note;
    private String contactInfo;
    private Boolean billingCycleLocked;
    private String billingCycleLockReason;
    private BigDecimal outstandingDebt;
    private List<UnpaidInvoiceSummaryResponse> unpaidInvoices;
    private UUID convertedFromDepositId;
    private String convertedFromDepositNumber;
    private ContractParties partySnapshot;
    private List<RoomTenancyResponse> tenancies;
    private List<AmendmentResponse> amendments;
    private UUID currentRoomId;
    private String currentRoomCode;
    private String currentRoomName;
    private String currentBuildingName;
    private BigDecimal currentRent;
    private Instant createdAt;
    private Instant updatedAt;

    public static RentalContractResponse from(RentalContract rc) {
        if (rc == null) {
            return null;
        }
        var customer = rc.getCustomer();
        var deposit = rc.getConvertedFrom();
        List<RoomTenancyResponse> tenancyResponses = rc.getTenancies() != null
                ? rc.getTenancies().stream().map(RoomTenancyResponse::from).collect(Collectors.toList())
                : Collections.emptyList();

        List<AmendmentResponse> amendmentResponses = rc.getAmendments() != null
                ? rc.getAmendments().stream().map(AmendmentResponse::from).collect(Collectors.toList())
                : Collections.emptyList();

        // Lấy lượt ở đang hiệu lực làm thông tin phòng hiện tại
        var currentTenancyModel = rc.getCurrentTenancy();
        RoomTenancyResponse currentTenancy = currentTenancyModel != null ? RoomTenancyResponse.from(currentTenancyModel) : null;

        return RentalContractResponse.builder()
                .id(rc.getId())
                .contractNumber(rc.getContractNumber())
                .status(rc.getStatus())
                .customerId(customer != null ? customer.getId() : null)
                .customerName(customer != null ? customer.getFullName() : null)
                .customerPhone(customer != null ? customer.getPhone() : null)
                .startDate(rc.getStartDate())
                .endDate(rc.getEndDate())
                .depositRequired(rc.getDepositRequired())
                .cycleMonths(rc.getCycleMonths())
                .billingAnchor(rc.getBillingAnchor())
                .note(rc.getNote())
                .contactInfo(rc.getContactInfo())
                .convertedFromDepositId(deposit != null ? deposit.getId() : null)
                .convertedFromDepositNumber(deposit != null ? deposit.getContractNumber() : null)
                .partySnapshot(rc.getPartySnapshot())
                .tenancies(tenancyResponses)
                .amendments(amendmentResponses)
                .currentRoomId(currentTenancy != null ? currentTenancy.getRoomId() : null)
                .currentRoomCode(currentTenancy != null ? currentTenancy.getRoomCode() : null)
                .currentRoomName(currentTenancy != null ? currentTenancy.getRoomName() : null)
                .currentBuildingName(currentTenancy != null ? currentTenancy.getBuildingName() : null)
                .currentRent(currentTenancy != null ? currentTenancy.getRent() : null)
                .createdAt(rc.getCreatedAt())
                .updatedAt(rc.getUpdatedAt())
                .build();
    }
}

