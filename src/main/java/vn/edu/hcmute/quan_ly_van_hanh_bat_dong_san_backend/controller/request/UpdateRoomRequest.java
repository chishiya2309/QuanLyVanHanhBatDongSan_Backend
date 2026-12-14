package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Yêu cầu cập nhật thông tin phòng")
public class UpdateRoomRequest {

    @Size(max = 50, message = "Mã phòng không được vượt quá 50 ký tự")
    @Schema(description = "Mã phòng mới (chỉ được cập nhật khi phòng chưa có hợp đồng/giữ chỗ)", example = "P101-A")
    private String code;

    @Size(max = 150, message = "Tên phòng không được vượt quá 150 ký tự")
    @Schema(description = "Tên phòng mới", example = "Phòng Studio Ban Công VIP 101")
    private String name;

    @DecimalMin(value = "0.01", message = PropertyMessages.ROOM_AREA_MIN)
    @Schema(description = "Diện tích phòng mới (m2)", example = "32.0")
    @tools.jackson.databind.annotation.JsonDeserialize(using = RoomAreaDeserializer.class)
    private BigDecimal area;

    @NotNull(message = PropertyMessages.ROOM_RENT_REQUIRED)
    @DecimalMin(value = "0.0", message = PropertyMessages.ROOM_RENT_MIN)
    @Schema(description = "Giá thuê mặc định mới (VNĐ/tháng)", example = "5000000.0")
    private BigDecimal defaultRent;

    @NotNull(message = PropertyMessages.ROOM_DEPOSIT_REQUIRED)
    @DecimalMin(value = "0.0", message = PropertyMessages.ROOM_DEPOSIT_MIN)
    @Schema(description = "Tiền đặt cọc mặc định mới (VNĐ)", example = "5000000.0")
    private BigDecimal defaultDeposit;

    // Các trường cấm thay đổi trong UC14 (Nếu client cố tình truyền sẽ bị từ chối với 400 Bad Request - Ngoại lệ 10e)
    @Schema(description = "ID phòng (Cấm truyền)", hidden = true)
    private UUID id;

    @Schema(description = "ID tòa nhà (Cấm truyền)", hidden = true)
    private UUID buildingId;

    @Schema(description = "ID tầng (Cấm truyền)", hidden = true)
    private UUID floorId;

    @Schema(description = "Trạng thái bảo trì (Cấm truyền)", hidden = true)
    private Boolean maintenance;

    @Schema(description = "Trạng thái phòng (Cấm truyền)", hidden = true)
    private String status;

    public boolean hasDisallowedFields() {
        return id != null || buildingId != null || floorId != null || maintenance != null || status != null;
    }
}
