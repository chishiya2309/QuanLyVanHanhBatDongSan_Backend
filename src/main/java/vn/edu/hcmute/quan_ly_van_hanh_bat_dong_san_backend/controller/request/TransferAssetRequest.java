package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record TransferAssetRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID roomId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
                description = "placementId nguồn đã xem; nguồn thay đổi trả 409, không tự chuyển từ nguồn mới") UUID sourcePlacementId
) {}
