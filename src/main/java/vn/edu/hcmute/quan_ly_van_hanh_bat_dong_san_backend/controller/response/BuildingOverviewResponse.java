package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Building;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Tổng quan cấu trúc phòng theo từng tầng của tòa nhà")
public class BuildingOverviewResponse {

    @Schema(description = "ID tòa nhà")
    private UUID buildingId;

    @Schema(description = "Tên tòa nhà")
    private String buildingName;

    @Schema(description = "Địa chỉ tòa nhà")
    private String address;
    private boolean active;

    @Schema(description = "Danh sách các tầng thuộc tòa nhà")
    @Builder.Default
    private List<FloorOverviewResponse> floors = new ArrayList<>();

    public static BuildingOverviewResponse from(Building building, List<FloorOverviewResponse> floors) {
        if (building == null) return null;
        return BuildingOverviewResponse.builder()
                .buildingId(building.getId())
                .buildingName(building.getName())
                .address(building.getAddress())
                .active(Boolean.TRUE.equals(building.getActive()) && Boolean.TRUE.equals(building.getArea().getActive()))
                .floors(floors != null ? floors : new ArrayList<>())
                .build();
    }
}

