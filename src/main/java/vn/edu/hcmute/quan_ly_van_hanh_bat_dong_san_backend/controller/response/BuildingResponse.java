package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.model.Building;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Thông tin chi tiết tòa nhà")
public class BuildingResponse {

    @Schema(description = "Mã định danh tòa nhà", example = "e8392d4f-37c1-4cb5-827d-080c92cfef42")
    private UUID id;

    @Schema(description = "Mã định danh khu vực trực thuộc", example = "a1b2c3d4-e5f6-7a8b-9c0d-1e2f3a4b5c6d")
    private UUID areaId;

    @Schema(description = "Tên khu vực trực thuộc", example = "Khu đô thị Sala Thủ Thiêm")
    private String areaName;

    @Schema(description = "Tên tòa nhà", example = "Tòa tháp Landmark A")
    private String name;

    @Schema(description = "Địa chỉ chi tiết của tòa nhà", example = "Số 10 Đường Mai Chí Thọ, Phường An Khánh, TP. Thủ Đức")
    private String address;

    @Schema(description = "Trạng thái hoạt động", example = "true")
    private Boolean active;

    @Schema(description = "Thời điểm tạo")
    private Instant createdAt;

    @Schema(description = "Thời điểm cập nhật gần nhất")
    private Instant updatedAt;

    public static BuildingResponse from(Building building) {
        if (building == null) {
            return null;
        }
        return BuildingResponse.builder()
                .id(building.getId())
                .areaId(building.getArea() != null ? building.getArea().getId() : null)
                .areaName(building.getArea() != null ? building.getArea().getName() : null)
                .name(building.getName())
                .address(building.getAddress())
                .active(building.getActive())
                .createdAt(building.getCreatedAt())
                .updatedAt(building.getUpdatedAt())
                .build();
    }
}
