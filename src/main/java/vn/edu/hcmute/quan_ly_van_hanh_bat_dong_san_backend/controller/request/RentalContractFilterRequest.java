package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import org.springframework.format.annotation.DateTimeFormat;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RentalStatus;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RentalContractFilterRequest {

    @Schema(description = "Từ khóa tìm kiếm (Mã HĐ, tên khách, số điện thoại, mã phòng)", example = "HDT")
    private String keyword;

    @Schema(description = "Lọc theo trạng thái hợp đồng (DRAFT, ACTIVE, TERMINATED)", example = "ACTIVE")
    private RentalStatus status;

    @Schema(description = "Lọc theo ID khu vực", example = "5c000750-7881-4564-b4a8-793a4d7e90a0")
    private UUID areaId;

    @Schema(description = "Lọc theo ID tòa nhà", example = "5fa95d0e-ad97-4e58-bd98-01eccde6c6e6")
    private UUID buildingId;

    @Schema(description = "Lọc theo ID phòng", example = "696a0b01-bb4e-4d46-97e3-9cf36f5cdfa9")
    private UUID roomId;

    @Schema(description = "Ngày bắt đầu thuê từ", example = "2026-01-01")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDateFrom;

    @Schema(description = "Ngày bắt đầu thuê đến", example = "2026-12-31")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDateTo;

    @Schema(description = "Ngày kết thúc thuê từ", example = "2026-01-01")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDateFrom;

    @Schema(description = "Ngày kết thúc thuê đến", example = "2026-12-31")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDateTo;

    @Schema(description = "Trang cần xem (bắt đầu từ 0)", example = "0")
    private int page = 0;

    @Schema(description = "Số lượng bản ghi mỗi trang", example = "20")
    private int size = 20;
}

