package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.HandoverType;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Yêu cầu ghi nhận / xác nhận biên bản bàn giao nhận phòng (UC32)")
public class CreateHandoverReportRequest {

    @NotNull(message = "Loại biên bản không được để trống")
    @Schema(description = "Loại biên bản (MOVE_IN / MOVE_OUT)", example = "MOVE_IN", requiredMode = Schema.RequiredMode.REQUIRED)
    @Builder.Default
    private HandoverType type = HandoverType.MOVE_IN;

    @NotNull(message = "Thời điểm bàn giao không được để trống")
    @Schema(description = "Thời điểm thực hiện bàn giao", example = "2026-11-15T08:00:00Z", requiredMode = Schema.RequiredMode.REQUIRED)
    private Instant occurredAt;

    @Schema(description = "Mô tả hiện trạng chung của phòng (tường, trần, sàn, khóa cửa, vệ sinh... Bắt buộc khi confirm)", example = "Phòng sạch sẽ, tường mới sơn, chìa khóa đầy đủ 2 bộ")
    private String roomCondition;

    @NotNull(message = "Vui lòng chọn trạng thái xác nhận")
    @Schema(description = "true: Xác nhận bàn giao (khóa vĩnh viễn), false: Lưu nháp", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
    @Builder.Default
    private Boolean confirmed = false;

    @Valid
    @Schema(description = "Danh sách hiện trạng từng tài sản trong phòng")
    @Builder.Default
    private List<AssetConditionInput> assetItems = new ArrayList<>();

    @Valid
    @Schema(description = "Danh sách chỉ số công tơ các dịch vụ đo đếm")
    @Builder.Default
    private List<MeterSnapshotInput> meterItems = new ArrayList<>();
}
