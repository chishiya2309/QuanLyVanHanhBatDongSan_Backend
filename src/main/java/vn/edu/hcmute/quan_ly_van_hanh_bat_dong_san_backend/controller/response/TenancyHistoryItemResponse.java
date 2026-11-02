package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Mục lịch sử lưu trú / thuê phòng")
public class TenancyHistoryItemResponse {

    @Schema(description = "ID lượt thuê")
    private UUID tenancyId;

    @Schema(description = "Mã số hợp đồng thuê")
    private String contractNumber;

    @Schema(description = "Họ tên khách đại diện")
    private String customerName;

    @Schema(description = "Số điện thoại liên hệ")
    private String customerPhone;

    @Schema(description = "Ngày bắt đầu lưu trú thực tế")
    private LocalDate fromDate;

    @Schema(description = "Ngày kết thúc lưu trú thực tế (null nếu đang ở)")
    private LocalDate toDate;

    @Schema(description = "Cờ biểu thị lượt thuê hiện tại đang diễn ra")
    private boolean isCurrent;
}

