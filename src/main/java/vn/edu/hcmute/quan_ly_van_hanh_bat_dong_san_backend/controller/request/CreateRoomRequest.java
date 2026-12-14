package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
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
@Schema(description = "Yêu cầu khai báo (tạo) phòng mới")
public class CreateRoomRequest {

    @NotNull(message = PropertyMessages.ROOM_FLOOR_REQUIRED)
    @Schema(description = "ID của tầng trực thuộc", example = "c1f74812-78d1-4db3-a9c6-8f24a0d9b41a")
    private UUID floorId;

    @NotNull(message = "Vui lòng chọn lại tầng trước khi lưu.")
    @tools.jackson.databind.annotation.JsonDeserialize(using = FloorLevelDeserializer.class)
    private Integer expectedFloorLevel;

    @NotBlank(message = PropertyMessages.ROOM_CODE_REQUIRED)
    @Size(max = 50, message = "Mã phòng không được vượt quá 50 ký tự")
    @Schema(description = "Mã phòng (duy nhất trong tầng)", example = "P101")
    private String code;

    @NotBlank(message = PropertyMessages.ROOM_NAME_REQUIRED)
    @Size(max = 150, message = "Tên phòng không được vượt quá 150 ký tự")
    @Schema(description = "Tên phòng", example = "Phòng Studio Ban Công 101")
    private String name;

    @NotNull(message = PropertyMessages.ROOM_AREA_REQUIRED)
    @DecimalMin(value = "0.01", message = PropertyMessages.ROOM_AREA_MIN)
    @Schema(description = "Diện tích phòng (m2)", example = "28.5")
    @tools.jackson.databind.annotation.JsonDeserialize(using = RoomAreaDeserializer.class)
    private BigDecimal area;

    @NotNull(message = PropertyMessages.ROOM_RENT_REQUIRED)
    @DecimalMin(value = "0.0", message = PropertyMessages.ROOM_RENT_MIN)
    @Schema(description = "Giá thuê mặc định (VNĐ/tháng)", example = "4500000.0")
    private BigDecimal defaultRent;

    @NotNull(message = PropertyMessages.ROOM_DEPOSIT_REQUIRED)
    @DecimalMin(value = "0.0", message = PropertyMessages.ROOM_DEPOSIT_MIN)
    @Schema(description = "Tiền đặt cọc mặc định (VNĐ)", example = "4500000.0")
    private BigDecimal defaultDeposit;
}

