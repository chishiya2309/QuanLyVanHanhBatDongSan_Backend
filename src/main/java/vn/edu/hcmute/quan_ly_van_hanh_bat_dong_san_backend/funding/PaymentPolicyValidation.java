package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding;

import java.util.Map;
import java.util.UUID;
import static vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.funding.FundingEntities.*;

final class PaymentPolicyValidation {
    static void methods(boolean cash, boolean transfer) {
        if (!cash && !transfer) throw PaymentPolicyFailure.invalid("allowCash", PaymentPolicyFailure.METHODS_REQUIRED);
    }
    static FundingSource source(Map<UUID, FundingSource> sources, UUID id, FundingType type, boolean enabled) {
        if (!enabled) return null;
        String field = type == FundingType.CASH ? "cashDefaultId" : "bankDefaultId";
        if (id == null) throw PaymentPolicyFailure.invalid(field, PaymentPolicyFailure.DEFAULT_REQUIRED);
        var source = sources.get(id);
        if (source == null) throw PaymentPolicyFailure.invalid(field, "Không tìm thấy nguồn tiền hợp lệ.");
        if (source.getType() != type) throw PaymentPolicyFailure.invalid(field, "Nguồn mặc định phải có loại " + type + ".");
        if (!source.isActive()) throw PaymentPolicyFailure.invalid(field, PaymentPolicyFailure.INACTIVE);
        return source;
    }
    static void configured(RoomPaymentPolicy policy) {
        if (policy == null) throw PaymentPolicyFailure.invalid("sourceRoomId", "Phòng chưa có cấu hình thanh toán đã lưu.");
        methods(policy.isAllowCash(), policy.isAllowTransfer());
    }
    private PaymentPolicyValidation() {}
}
