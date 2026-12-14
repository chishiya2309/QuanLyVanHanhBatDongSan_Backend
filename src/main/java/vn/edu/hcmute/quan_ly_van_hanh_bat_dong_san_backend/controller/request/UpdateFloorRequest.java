package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import tools.jackson.databind.annotation.JsonDeserialize;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.PropertyMessages;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Yêu cầu cập nhật thông tin tầng")
public class UpdateFloorRequest {

    @NotBlank(message = PropertyMessages.FLOOR_NAME_REQUIRED)
    @Size(max = 100, message = "Tên tầng không được vượt quá 100 ký tự")
    @Schema(description = "Tên tầng", example = "Tầng Trệt & Lửng")
    private String name;

    @NotNull(message = PropertyMessages.FLOOR_LEVEL_REQUIRED)
    @Schema(description = "Cấp tầng", example = "1")
    @JsonDeserialize(using = FloorLevelDeserializer.class)
    private Integer level;

    @NotNull(message = "Vui lòng tải lại thông tin tầng trước khi lưu.")
    @JsonDeserialize(using = CatalogRequestFields.Version.class)
    private Long version;
}

