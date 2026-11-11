package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Room;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomStatus;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AvailableRoomForDepositResponse {
    private UUID id;
    private String code;
    private String name;
    private UUID buildingId;
    private String buildingName;
    private UUID floorId;
    private Integer floorLevel;
    private BigDecimal area;
    private BigDecimal defaultRent;
    private BigDecimal defaultDeposit;
    private RoomStatus status;

    public static AvailableRoomForDepositResponse from(Room room) {
        var floor = room.getFloor();
        var building = floor != null ? floor.getBuilding() : null;
        return AvailableRoomForDepositResponse.builder()
                .id(room.getId())
                .code(room.getCode())
                .name(room.getName())
                .buildingId(building != null ? building.getId() : null)
                .buildingName(building != null ? building.getName() : null)
                .floorId(floor != null ? floor.getId() : null)
                .floorLevel(floor != null ? floor.getLevel() : null)
                .area(room.getArea())
                .defaultRent(room.getDefaultRent())
                .defaultDeposit(room.getDefaultDeposit())
                .status(RoomStatus.VACANT)
                .build();
    }
}

