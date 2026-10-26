package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.AreaMessages;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Yêu cầu cập nhật thông tin khu vực")
public class UpdateAreaRequest {

    @NotBlank(message = AreaMessages.NAME_REQUIRED)
    @Schema(description = "Tên khu vực", example = "Khu phức hợp An Phú Plaza", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;

    @Schema(description = "Mô tả chi tiết khu vực", example = "Khu đô thị sinh thái cao cấp cập nhật 2026")
    private String description;
}
