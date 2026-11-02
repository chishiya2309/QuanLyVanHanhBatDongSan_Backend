package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.BuildingMessages;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Yêu cầu cập nhật thông tin tòa nhà")
public class UpdateBuildingRequest {

    @NotBlank(message = BuildingMessages.NAME_REQUIRED)
    @Size(max = 150, message = "Tên tòa nhà không được vượt quá 150 ký tự")
    @Schema(description = "Tên tòa nhà", example = "Tòa tháp Landmark A (Cập nhật)", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;

    @NotBlank(message = BuildingMessages.ADDRESS_REQUIRED)
    @Size(max = 255, message = "Địa chỉ tòa nhà không được vượt quá 255 ký tự")
    @Schema(description = "Địa chỉ chi tiết của tòa nhà", example = "Số 12 Đường Mai Chí Thọ, Phường An Khánh, TP. Thủ Đức", requiredMode = Schema.RequiredMode.REQUIRED)
    private String address;
}

