package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Floor;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Thông tin phản hồi của tầng")
public class FloorResponse {

    @Schema(description = "ID tầng")
    private UUID id;

    @Schema(description = "ID tòa nhà trực thuộc")
    private UUID buildingId;

    @Schema(description = "Tên tầng")
    private String name;

    @Schema(description = "Cấp tầng")
    private Integer level;
    private Long version;

    @Schema(description = "Số lượng phòng trong tầng")
    private Integer roomCount;

    @Schema(description = "Thời gian tạo")
    private Instant createdAt;

    @Schema(description = "Thời gian cập nhật gần nhất")
    private Instant updatedAt;

    public static FloorResponse from(Floor floor) {
        if (floor == null) {
            return null;
        }
        return FloorResponse.builder()
                .id(floor.getId())
                .buildingId(floor.getBuilding() != null ? floor.getBuilding().getId() : null)
                .name(floor.getName())
                .level(floor.getLevel())
                .version(floor.getVersion())
                .roomCount(floor.getRooms() != null ? floor.getRooms().size() : 0)
                .createdAt(floor.getCreatedAt())
                .updatedAt(floor.getUpdatedAt())
                .build();
    }
}

