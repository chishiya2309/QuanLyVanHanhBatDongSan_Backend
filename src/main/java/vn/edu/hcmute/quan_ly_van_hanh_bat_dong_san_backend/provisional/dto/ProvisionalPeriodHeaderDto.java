package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.dto;
import java.time.LocalDate;
import java.util.UUID;
public record ProvisionalPeriodHeaderDto(UUID periodId, UUID roomId, String roomCode, String buildingName,
        LocalDate fromDate, LocalDate toDate, LocalDate cycleStart, LocalDate cycleEnd,
        String periodStatus, @io.swagger.v3.oas.annotations.media.Schema(nullable=true) String invoiceStatus) {}
