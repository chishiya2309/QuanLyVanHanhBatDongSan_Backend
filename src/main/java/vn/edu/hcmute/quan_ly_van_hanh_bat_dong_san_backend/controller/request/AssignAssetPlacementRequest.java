package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record AssignAssetPlacementRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Phòng đích thuộc Host hiện tại") UUID roomId
) {}
