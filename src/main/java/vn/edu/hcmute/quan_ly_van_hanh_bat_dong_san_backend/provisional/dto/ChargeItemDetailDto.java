package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.dto;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.common.ChargeMethod;
import vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.provisional.model.*;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
public record ChargeItemDetailDto(ChargeItemType itemType, String itemCode, String itemName, String unit,
        @Schema(nullable=true) UUID serviceId, @Schema(nullable=true) UUID roomServiceId,
        @Schema(nullable=true) UUID adjustmentId, ChargeMethod chargeMethod,
        @Schema(nullable=true) BigDecimal startIndex, @Schema(nullable=true) BigDecimal endIndex,
        @Schema(nullable=true) BigDecimal consumption, @Schema(nullable=true) BigDecimal quantity,
        @Schema(nullable=true) Long manualAmount, @Schema(nullable=true) Long unitPrice,
        @Schema(nullable=true) BigDecimal prorateFactor, @Schema(nullable=true) LocalDate basisDate,
        @Schema(nullable=true) String pricingSource,
        @Schema(description = "VND có dấu; null nếu thiếu dữ liệu", nullable = true) Long amount,
        ItemChargeStatus status, @Schema(nullable = true) String missingReason) {}
