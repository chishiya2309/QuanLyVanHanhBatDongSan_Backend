package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.usage;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

public final class UsageRequests {

    public record RecordQuantity(
        @Schema(description = "ID của BillingPeriod", requiredMode = Schema.RequiredMode.REQUIRED)
        UUID periodId,

        @Schema(description = "ID của RoomServiceConfig (phải là dịch vụ QUANTITY)", requiredMode = Schema.RequiredMode.REQUIRED)
        UUID roomServiceId,

        @Schema(description = "Số lượng sử dụng thực tế (không âm, 0 là hợp lệ)", requiredMode = Schema.RequiredMode.REQUIRED)
        BigDecimal quantity,

        @Schema(description = "Token kiểm soát đồng thời lấy từ GET context", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String concurrencyVersion
    ) {
        public void validate() {
            if (periodId == null) throw UsageFailure.invalid("periodId", "Vui lòng chọn kỳ tính phí hợp lệ");
            if (roomServiceId == null) throw UsageFailure.invalid("roomServiceId", "Vui lòng chọn dịch vụ hợp lệ");
            if (quantity == null || quantity.compareTo(BigDecimal.ZERO) < 0) {
                throw UsageFailure.invalidQuantity("Vui lòng cung cấp số lượng hợp lệ (không âm)");
            }
        }
    }

    public record RecordCustomFee(
        @Schema(description = "ID của BillingPeriod", requiredMode = Schema.RequiredMode.REQUIRED)
        UUID periodId,

        @Schema(description = "ID của RoomServiceConfig (phải là dịch vụ CUSTOM)", requiredMode = Schema.RequiredMode.REQUIRED)
        UUID roomServiceId,

        @Schema(description = "Số tiền thực tế VND không âm, không có phần lẻ (0 là hợp lệ)", requiredMode = Schema.RequiredMode.REQUIRED)
        Long amount,

        @Schema(description = "Token kiểm soát đồng thời lấy từ GET context", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String concurrencyVersion
    ) {
        public void validate() {
            if (periodId == null) throw UsageFailure.invalid("periodId", "Vui lòng chọn kỳ tính phí hợp lệ");
            if (roomServiceId == null) throw UsageFailure.invalid("roomServiceId", "Vui lòng chọn dịch vụ hợp lệ");
            if (amount == null || amount < 0) {
                throw UsageFailure.invalidAmount("Vui lòng nhập số tiền VND không âm và không có phần lẻ");
            }
        }
    }

    public record AddFeeAdjustment(
        @Schema(description = "ID của BillingPeriod", requiredMode = Schema.RequiredMode.REQUIRED)
        UUID periodId,

        @Schema(description = "Nội dung nhận biết khoản phí phát sinh", requiredMode = Schema.RequiredMode.REQUIRED)
        String description,

        @Schema(description = "Số tiền thực tế VND không âm, không có phần lẻ (0 là hợp lệ)", requiredMode = Schema.RequiredMode.REQUIRED)
        Long amount,

        @Schema(description = "Token kiểm soát đồng thời lấy từ GET context", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String concurrencyVersion
    ) {
        public void validate() {
            if (periodId == null) throw UsageFailure.invalid("periodId", "Vui lòng chọn kỳ tính phí hợp lệ");
            if (description == null || description.trim().isEmpty()) {
                throw UsageFailure.emptyDescription("Vui lòng nhập nội dung cho khoản điều chỉnh để nhận biết thực tế");
            }
            if (amount == null || amount < 0) {
                throw UsageFailure.invalidAmount("Vui lòng nhập số tiền VND không âm và không có phần lẻ");
            }
        }
    }

    public record AddDiscountAdjustment(
        @Schema(description = "ID của BillingPeriod", requiredMode = Schema.RequiredMode.REQUIRED)
        UUID periodId,

        @Schema(description = "Nội dung giảm giá hoặc hỗ trợ", requiredMode = Schema.RequiredMode.REQUIRED)
        String description,

        @Schema(description = "Độ lớn khoản tiền giảm trừ không âm (0 là hợp lệ, không nhập số âm)", requiredMode = Schema.RequiredMode.REQUIRED)
        Long amount,

        @Schema(description = "Token kiểm soát đồng thời lấy từ GET context", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String concurrencyVersion,
        Boolean rentDiscount
    ) {
        public AddDiscountAdjustment(UUID periodId, String description, Long amount, String concurrencyVersion) {
            this(periodId, description, amount, concurrencyVersion, false);
        }

        public void validate() {
            if (periodId == null) throw UsageFailure.invalid("periodId", "Vui lòng chọn kỳ tính phí hợp lệ");
            if (description == null || description.trim().isEmpty()) {
                throw UsageFailure.emptyDescription("Vui lòng nhập nội dung cho khoản điều chỉnh để nhận biết thực tế");
            }
            if (amount == null || amount < 0) {
                throw UsageFailure.invalidAmount("Vui lòng nhập số tiền VND không âm và không có phần lẻ");
            }
        }
    }

    private UsageRequests() {}
}
