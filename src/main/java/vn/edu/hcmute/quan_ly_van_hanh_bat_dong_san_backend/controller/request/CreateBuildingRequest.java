package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.BuildingMessages;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Yêu cầu tạo tòa nhà mới")
public class CreateBuildingRequest {

    @NotNull(message = BuildingMessages.AREA_REQUIRED)
    @Schema(description = "ID của khu vực trực thuộc", example = "e8392d4f-37c1-4cb5-827d-080c92cfef42", requiredMode = Schema.RequiredMode.REQUIRED)
    private UUID areaId;

    @NotBlank(message = BuildingMessages.NAME_REQUIRED)
    @Size(max = 150, message = "Tên tòa nhà không được vượt quá 150 ký tự")
    @Schema(description = "Tên tòa nhà", example = "Tòa tháp Landmark A", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;

    @NotBlank(message = BuildingMessages.ADDRESS_REQUIRED)
    @Size(max = 255, message = "Địa chỉ tòa nhà không được vượt quá 255 ký tự")
    @Schema(description = "Địa chỉ chi tiết của tòa nhà", example = "Số 10 Đường Mai Chí Thọ, Phường An Khánh, TP. Thủ Đức", requiredMode = Schema.RequiredMode.REQUIRED)
    private String address;
}

