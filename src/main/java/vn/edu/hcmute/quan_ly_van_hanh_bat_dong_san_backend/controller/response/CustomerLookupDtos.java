package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.IdentityType;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class CustomerLookupDtos {
    public record CustomerItem(UUID id, String fullName, String phone, IdentityType identityType,
                               String identityNo, List<Stay> rentals) {}

    @Schema(description = "Một khoảng lưu trú thực tế; giữ riêng từng lần chuyển phòng")
    public record Stay(UUID tenancyId, UUID roomId, String roomCode, String roomName,
                       UUID buildingId, String buildingName, UUID contractId, String contractNumber,
                       LocalDate contractStartDate, LocalDate contractEndDate, LocalDate fromDate,
                       @Schema(description = "Ngày kết thúc thực tế, exclusive; null nếu chưa kết thúc", nullable = true)
                       LocalDate toDate, RentalStatus contractStatus, boolean current) {}

    public record LookupPage(List<CustomerItem> content, int page, int size, long totalElements,
                             int totalPages, boolean first, boolean last, int requestedPage, boolean pageReset) {}

    public record RentalHistory(UUID customerId, List<Stay> items) {}
    private CustomerLookupDtos() {}
}
