package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Room;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Chi tiết thông tin phòng và cấu hình quyền chỉnh sửa")
public class RoomDetailResponse {

    @Schema(description = "ID phòng")
    private UUID id;

    @Schema(description = "ID tòa nhà trực thuộc")
    private UUID buildingId;

    @Schema(description = "Tên tòa nhà trực thuộc")
    private String buildingName;

    @Schema(description = "ID tầng trực thuộc")
    private UUID floorId;

    @Schema(description = "Tên tầng trực thuộc")
    private String floorName;

    @Schema(description = "Cấp tầng")
    private Integer floorLevel;

    @Schema(description = "Mã phòng")
    private String code;

    @Schema(description = "Tên phòng")
    private String name;

    @Schema(description = "Diện tích phòng (m2)")
    private BigDecimal area;

    @Schema(description = "Giá thuê mặc định (VNĐ/tháng)")
    private BigDecimal defaultRent;

    @Schema(description = "Tiền đặt cọc mặc định (VNĐ)")
    private BigDecimal defaultDeposit;

    @Schema(description = "Trạng thái bảo trì")
    private Boolean maintenance;

    @Schema(description = "Trạng thái phòng tính toán động (VACANT, RESERVED, OCCUPIED, MAINTENANCE)")
    private RoomStatus status;

    @Schema(description = "Cờ cho phép chỉnh sửa thông tin cơ bản (code, name, area)")
    private boolean canEditBasicInfo;

    @Schema(description = "Cờ biểu thị phòng đang có hợp đồng hoặc giữ chỗ còn hiệu lực")
    private boolean hasActiveContractOrReservation;

    @Schema(description = "Thời gian tạo")
    private Instant createdAt;

    @Schema(description = "Thời gian cập nhật")
    private Instant updatedAt;

    public static RoomDetailResponse from(Room room, RoomStatus status, boolean hasActiveContractOrReservation) {
        if (room == null) {
            return null;
        }
        var floor = room.getFloor();
        var building = floor != null ? floor.getBuilding() : null;

        return RoomDetailResponse.builder()
                .id(room.getId())
                .buildingId(building != null ? building.getId() : null)
                .buildingName(building != null ? building.getName() : null)
                .floorId(floor != null ? floor.getId() : null)
                .floorName(floor != null ? floor.getName() : null)
                .floorLevel(floor != null ? floor.getLevel() : null)
                .code(room.getCode())
                .name(room.getName())
                .area(room.getArea())
                .defaultRent(room.getDefaultRent())
                .defaultDeposit(room.getDefaultDeposit())
                .maintenance(room.getMaintenance())
                .status(status != null ? status : (Boolean.TRUE.equals(room.getMaintenance()) ? RoomStatus.MAINTENANCE : RoomStatus.VACANT))
                .canEditBasicInfo(!hasActiveContractOrReservation)
                .hasActiveContractOrReservation(hasActiveContractOrReservation)
                .createdAt(room.getCreatedAt())
                .updatedAt(room.getUpdatedAt())
                .build();
    }
}

