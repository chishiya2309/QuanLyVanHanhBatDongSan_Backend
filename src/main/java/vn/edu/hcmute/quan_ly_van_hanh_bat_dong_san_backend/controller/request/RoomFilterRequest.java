package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Tiêu chí lọc và tra cứu phòng")
public class RoomFilterRequest {

    @Schema(description = "Từ khóa tìm kiếm tương đối theo mã hoặc tên phòng", example = "Studio")
    private String keyword;

    @Schema(description = "ID khu vực trực thuộc", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
    private UUID areaId;

    @Schema(description = "ID tòa nhà trực thuộc", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
    private UUID buildingId;

    @Schema(description = "ID tầng trực thuộc", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
    private UUID floorId;

    @Schema(description = "Trạng thái phòng (VACANT, RESERVED, OCCUPIED, MAINTENANCE)", example = "VACANT")
    private String status;
}

