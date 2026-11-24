package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Amendment;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AmendmentResponse {
    private UUID id;
    private UUID rentalContractId;
    private LocalDate oldEndDate;
    private LocalDate newEndDate;
    private String reason;
    private Instant recordedAt;
    private String createdByName;

    public static AmendmentResponse from(Amendment a) {
        if (a == null) return null;
        return AmendmentResponse.builder()
                .id(a.getId())
                .rentalContractId(a.getRentalContract() != null ? a.getRentalContract().getId() : null)
                .oldEndDate(a.getOldEndDate())
                .newEndDate(a.getNewEndDate())
                .reason(a.getReason())
                .recordedAt(a.getRecordedAt())
                .createdByName(a.getCreatedBy() != null ? a.getCreatedBy().getLoginName() : null)
                .build();
    }
}
