package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Floor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Thông tin tầng trong sơ đồ tổng quan tòa nhà")
public class FloorOverviewResponse {

    @Schema(description = "ID tầng")
    private UUID floorId;

    @Schema(description = "Tên tầng")
    private String floorName;

    @Schema(description = "Cấp tầng")
    private Integer floorLevel;

    @Schema(description = "Danh sách các phòng thuộc tầng")
    @Builder.Default
    private List<RoomOverviewItemResponse> rooms = new ArrayList<>();

    public static FloorOverviewResponse from(Floor floor, List<RoomOverviewItemResponse> rooms) {
        if (floor == null) return null;
        return FloorOverviewResponse.builder()
                .floorId(floor.getId())
                .floorName(floor.getName())
                .floorLevel(floor.getLevel())
                .rooms(rooms != null ? rooms : new ArrayList<>())
                .build();
    }
}

