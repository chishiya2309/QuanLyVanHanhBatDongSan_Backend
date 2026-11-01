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
@Schema(description = "Chi tiết thông tin cấu hình và trạng thái phòng")
public class RoomDetailOverviewResponse {

    @Schema(description = "ID phòng")
    private UUID id;

    @Schema(description = "Mã phòng")
    private String code;

    @Schema(description = "Tên phòng")
    private String name;

    @Schema(description = "Diện tích phòng (m2)")
    private BigDecimal area;

    @Schema(description = "Giá thuê mặc định cấu hình (VNĐ/tháng)")
    private BigDecimal defaultRent;

    @Schema(description = "Tiền đặt cọc mặc định cấu hình (VNĐ)")
    private BigDecimal defaultDeposit;

    @Schema(description = "ID khu vực")
    private UUID areaId;

    @Schema(description = "Tên khu vực")
    private String areaName;

    @Schema(description = "ID tòa nhà")
    private UUID buildingId;

    @Schema(description = "Tên tòa nhà")
    private String buildingName;

    @Schema(description = "ID tầng")
    private UUID floorId;

    @Schema(description = "Tên tầng")
    private String floorName;

    @Schema(description = "Cấp tầng")
    private Integer floorLevel;

    @Schema(description = "Trạng thái phòng động (VACANT, RESERVED, OCCUPIED, MAINTENANCE)")
    private RoomStatus status;

    @Schema(description = "Cờ bảo trì")
    private Boolean isMaintenance;

    @Schema(description = "Thời gian tạo")
    private Instant createdAt;

    @Schema(description = "Thời gian cập nhật")
    private Instant updatedAt;

    public static RoomDetailOverviewResponse from(Room room, RoomStatus status) {
        if (room == null) return null;
        var floor = room.getFloor();
        var building = floor != null ? floor.getBuilding() : null;
        var area = building != null ? building.getArea() : null;

        return RoomDetailOverviewResponse.builder()
                .id(room.getId())
                .code(room.getCode())
                .name(room.getName())
                .area(room.getArea())
                .defaultRent(room.getDefaultRent())
                .defaultDeposit(room.getDefaultDeposit())
                .areaId(area != null ? area.getId() : null)
                .areaName(area != null ? area.getName() : null)
                .buildingId(building != null ? building.getId() : null)
                .buildingName(building != null ? building.getName() : null)
                .floorId(floor != null ? floor.getId() : null)
                .floorName(floor != null ? floor.getName() : null)
                .floorLevel(floor != null ? floor.getLevel() : null)
                .status(status)
                .isMaintenance(Boolean.TRUE.equals(room.getMaintenance()))
                .createdAt(room.getCreatedAt())
                .updatedAt(room.getUpdatedAt())
                .build();
    }
}

