package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.dto;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;
import java.util.*;
public record ProvisionalChargeDetailResponse(UUID periodId, UUID roomId, String roomCode, String buildingName,
        LocalDate fromDate, LocalDate toDate, LocalDate cycleStart, LocalDate cycleEnd,
        String periodStatus, @io.swagger.v3.oas.annotations.media.Schema(nullable=true) String invoiceStatus,
        UUID rentalContractId, UUID tenancyId, LocalDate tenancyFromDate,
        @io.swagger.v3.oas.annotations.media.Schema(nullable=true) LocalDate tenancyToDate, List<ChargeItemDetailDto> items,
        ProvisionalSummaryDto summary, String concurrencyToken, @JsonProperty("isStale") boolean isStale) {
    public ProvisionalChargeDetailResponse { items = List.copyOf(items); }
}
