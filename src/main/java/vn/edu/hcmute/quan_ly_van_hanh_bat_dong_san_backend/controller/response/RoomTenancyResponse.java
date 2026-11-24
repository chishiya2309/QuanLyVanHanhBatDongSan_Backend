package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.RoomTenancy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RoomTenancyResponse {
    private UUID id;
    private UUID roomId;
    private String roomCode;
    private String roomName;
    private String buildingName;
    private LocalDate fromDate;
    private LocalDate toDate;
    private BigDecimal rent;
    private BigDecimal startElectricityIndex;
    private BigDecimal startWaterIndex;
    private BigDecimal endElectricityIndex;
    private BigDecimal endWaterIndex;
    private String handoverNote;

    public static RoomTenancyResponse from(RoomTenancy tenancy) {
        if (tenancy == null) {
            return null;
        }
        var room = tenancy.getRoom();
        var floor = room != null ? room.getFloor() : null;
        var building = floor != null ? floor.getBuilding() : null;
        return RoomTenancyResponse.builder()
                .id(tenancy.getId())
                .roomId(room != null ? room.getId() : null)
                .roomCode(room != null ? room.getCode() : null)
                .roomName(room != null ? room.getName() : null)
                .buildingName(building != null ? building.getName() : null)
                .fromDate(tenancy.getFromDate())
                .toDate(tenancy.getToDate())
                .rent(tenancy.getRent())
                .startElectricityIndex(tenancy.getStartElectricityIndex())
                .startWaterIndex(tenancy.getStartWaterIndex())
                .endElectricityIndex(tenancy.getEndElectricityIndex())
                .endWaterIndex(tenancy.getEndWaterIndex())
                .handoverNote(tenancy.getHandoverNote())
                .build();
    }
}

