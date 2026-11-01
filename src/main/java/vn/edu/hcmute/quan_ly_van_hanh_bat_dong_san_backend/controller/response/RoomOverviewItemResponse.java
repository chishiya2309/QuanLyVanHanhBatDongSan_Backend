package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Room;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Thẻ thông tin phòng trong sơ đồ tổng quan tầng")
public class RoomOverviewItemResponse {

    @Schema(description = "ID phòng")
    private UUID id;

    @Schema(description = "Mã phòng")
    private String code;

    @Schema(description = "Tên phòng")
    private String name;

    @Schema(description = "Trạng thái nghiệp vụ tính toán động (VACANT, RESERVED, OCCUPIED, MAINTENANCE)")
    private RoomStatus status;

    @Schema(description = "Cờ bảo trì")
    private Boolean isMaintenance;

    public static RoomOverviewItemResponse from(Room room, RoomStatus status) {
        if (room == null) return null;
        return RoomOverviewItemResponse.builder()
                .id(room.getId())
                .code(room.getCode())
                .name(room.getName())
                .status(status)
                .isMaintenance(Boolean.TRUE.equals(room.getMaintenance()))
                .build();
    }
}

